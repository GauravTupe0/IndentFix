package com.indentfix.actions

import com.indentfix.reindenter.Reindenter
import com.indentfix.settings.IndentFixSettingsService
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.psi.codeStyle.FormatTextRanges
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile

class FixIndentationAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val virtualFile = e.getData(CommonDataKeys.VIRTUAL_FILE) ?: return

        // Check file size (skip if > 1MB)
        if (virtualFile.length > 1_048_576) {
            Messages.showWarningDialog(
                project,
                "File is too large (>1MB). IndentFix skipped.",
                "IndentFix"
            )
            return
        }

        val document = editor.document
        val psiFile = PsiDocumentManager.getInstance(project).getPsiFile(document) ?: return

        // Skip binary files
        if (virtualFile.fileType.isBinary) {
            Messages.showInfoMessage(project, "Binary files are not supported.", "IndentFix")
            return
        }

        val settings = IndentFixSettingsService.getInstance()
        
        // Get language ID from PsiFile
        val languageId = psiFile.language.id.lowercase()
        
        // Map common IntelliJ language IDs to our expected format
        val languageIdMap = mapOf(
            "python" to "python",
            "javascript" to "javascript",
            "typescript" to "typescript",
            "json" to "json",
            "html" to "html",
            "css" to "css",
            "java" to "java",
            "kotlin" to "kotlin",
            "c" to "c",
            "cpp" to "cpp",
            "csharp" to "csharp",
            "xml" to "xml"
        )
        val normalizedLanguageId = languageIdMap.getOrDefault(languageId, languageId)

        // Check whitelist if runOnSave is enabled
        if (settings.runOnSave && !settings.languagesWhitelist.contains(normalizedLanguageId)) {
            Messages.showInfoMessage(
                project,
                "Language '$normalizedLanguageId' is not in the whitelist.",
                "IndentFix"
            )
            return
        }

        val originalText = document.text
        var changed = false
        var changedLines = 0

        // Formatter-first strategy
        try {
            val codeStyleManager = CodeStyleManager.getInstance(project)
            val psiDocumentManager = PsiDocumentManager.getInstance(project)
            psiDocumentManager.commitDocument(document)
            
            // Format the entire file
            codeStyleManager.reformatText(
                psiFile,
                FormatTextRanges(0 to document.textLength, true)
            )
            
            psiDocumentManager.commitDocument(document)
            val afterFormatterText = document.text
            
            if (afterFormatterText != originalText) {
                changedLines = countChangedLines(originalText, afterFormatterText)
                changed = true
                showStatusMessage(project, "Indentation fixed via formatter ($changedLines lines changed).")
                return
            }
        } catch (ex: Exception) {
            // Formatter failed, proceed to fallback
        }

        // Fallback: Heuristic reindenter
        try {
            val reindenter = Reindenter()
            val reindentOptions = Reindenter.ReindentOptions(
                indentSize = settings.indentSize,
                useTabs = settings.useTabs
            )
            
            val reindentedText = reindenter.reindentText(originalText, normalizedLanguageId, reindentOptions)
            
            if (reindentedText != originalText) {
                changedLines = countChangedLines(originalText, reindentedText)
                
                // Safety check: if too many lines changed, prompt user
                if (changedLines > 100) {
                    val result = Messages.showYesNoDialog(
                        project,
                        "IndentFix would change $changedLines lines. This is a large change.\n\n" +
                                "Options:\n" +
                                "Yes: Apply changes\n" +
                                "No: Cancel",
                        "IndentFix - Large Change Detected",
                        Messages.getQuestionIcon()
                    )
                    
                    if (result != Messages.YES) {
                        return
                    }
                }

                // Apply as single edit (preserves single undo)
                WriteCommandAction.runWriteCommandAction(project) {
                    document.setText(reindentedText)
                }
                
                changed = true
                showStatusMessage(project, "Indentation fixed ($changedLines lines changed).")
            } else {
                showStatusMessage(project, "No indentation changes required.")
            }
        } catch (ex: Exception) {
            Messages.showErrorDialog(
                project,
                "IndentFix failed: ${ex.message}",
                "IndentFix Error"
            )
        }
    }

    override fun update(e: AnActionEvent) {
        val project = e.project
        val editor = e.getData(CommonDataKeys.EDITOR)
        e.presentation.isEnabledAndVisible = project != null && editor != null
    }

    private fun countChangedLines(original: String, modified: String): Int {
        val originalLines = original.lines()
        val modifiedLines = modified.lines()
        var count = 0
        val maxLines = maxOf(originalLines.size, modifiedLines.size)
        
        for (i in 0 until maxLines) {
            val origLine = originalLines.getOrNull(i) ?: ""
            val modLine = modifiedLines.getOrNull(i) ?: ""
            if (origLine != modLine) {
                count++
            }
        }
        return count
    }

    private fun showStatusMessage(project: Project, message: String) {
        com.intellij.openapi.ui.Messages.showInfoMessage(project, message, "IndentFix")
    }
}

