package com.indentfix.listeners

import com.indentfix.actions.FixIndentationAction
import com.indentfix.settings.IndentFixSettingsService
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent

class IndentFixFileListener : BulkFileListener {
    override fun after(events: MutableList<out VFileEvent>) {
        val settings = IndentFixSettingsService.getInstance()
        
        if (!settings.runOnSave) {
            return
        }

        for (event in events) {
            if (event.isFromRefresh) {
                continue
            }

            val virtualFile = event.file ?: continue
            val project = event.requestor as? Project ?: continue

            // Only handle beforeSave events for documents
            if (virtualFile.fileType.isBinary) {
                continue
            }

            val languageId = virtualFile.fileType.defaultExtension.lowercase()
            if (!settings.languagesWhitelist.contains(languageId)) {
                continue
            }

            // This would require additional setup to trigger on save
            // For now, this is a placeholder for future implementation
            // The run-on-save feature can be implemented using FileDocumentManagerListener
        }
    }
}

