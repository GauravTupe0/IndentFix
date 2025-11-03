import * as vscode from 'vscode';
import { reindentText } from './reindenter';

const MAX_FILE_SIZE = 1_048_576; // 1MB
const LARGE_CHANGE_THRESHOLD = 100; // lines

export async function activate(context: vscode.ExtensionContext) {
  const disposable = vscode.commands.registerCommand('indentfix.fixIndentation', async () => {
    await fixIndentationInternal(false);
  });

  // Run-on-save listener
  const saveListener = vscode.workspace.onWillSaveTextDocument(async (e) => {
    const config = vscode.workspace.getConfiguration('indentfix');
    const runOnSave = config.get<boolean>('runOnSave', false);
    
    if (!runOnSave) {
      return;
    }

    const document = e.document;
    const languagesWhitelist = config.get<string[]>('languagesWhitelist', [
      'python', 'javascript', 'typescript', 'json', 'html', 'css'
    ]);

    if (!languagesWhitelist.includes(document.languageId)) {
      return;
    }

    // Prevent default save, then fix indentation and save
    e.waitUntil(fixIndentationInternal(true));
  });

  context.subscriptions.push(disposable, saveListener);
}

async function fixIndentationInternal(isSaveOperation: boolean): Promise<void> {
  const editor = vscode.window.activeTextEditor;
  if (!editor) {
    if (!isSaveOperation) {
      vscode.window.showInformationMessage('No active editor to fix indentation.');
    }
    return;
  }

  const document = editor.document;

  // Skip binary files
  if (document.uri.scheme === 'file') {
    try {
      const fileStats = await vscode.workspace.fs.stat(document.uri);
      if (fileStats.size > MAX_FILE_SIZE) {
        vscode.window.showWarningMessage(
          `File is too large (>1MB). IndentFix skipped.`,
          'OK'
        );
        return;
      }
    } catch (e) {
      // Continue if stat fails
    }
  }

  const config = vscode.workspace.getConfiguration('indentfix');
  const indentSize = config.get<number>('indentSize', 4);
  const useTabs = config.get<boolean>('useTabs', false);
  const languagesWhitelist = config.get<string[]>('languagesWhitelist', [
    'python', 'javascript', 'typescript', 'json', 'html', 'css'
  ]);

  // Check whitelist if runOnSave is enabled
  if (isSaveOperation && !languagesWhitelist.includes(document.languageId)) {
    return;
  }

  // Snapshot original text
  const originalText = document.getText();

  // Formatter-first strategy
  let formatterSucceeded = false;
  try {
    await vscode.commands.executeCommand('editor.action.formatDocument');
    // Wait for formatter to apply edits
    await new Promise(resolve => setTimeout(resolve, 300));
    
    // Check if formatter actually changed the document
    const afterFormatterText = document.getText();
    if (afterFormatterText !== originalText) {
      formatterSucceeded = true;
      const changedLines = countChangedLines(originalText, afterFormatterText);
      if (!isSaveOperation) {
        vscode.window.showInformationMessage(
          `Indentation fixed via formatter (${changedLines} lines changed).`,
          'OK'
        );
      }
      // Formatter already applied changes, we're done
      return;
    }
  } catch (e) {
    // Formatter failed or not available, proceed to fallback
  }

  // Fallback: Heuristic reindenter
  // Use current document text (may have been partially formatted)
  const textToProcess = document.getText();
  const newText = await reindentText(textToProcess, document.languageId, { indentSize, useTabs });

  if (newText === textToProcess) {
    if (!isSaveOperation) {
      vscode.window.showInformationMessage('No indentation changes required.');
    }
    return;
  }

  // Count changes from original (in case formatter partially ran)
  const changedLines = countChangedLines(originalText, newText);

  // Safety check: if too many lines changed, prompt user
  if (changedLines > LARGE_CHANGE_THRESHOLD && !isSaveOperation) {
    const result = await vscode.window.showWarningMessage(
      `IndentFix would change ${changedLines} lines. This is a large change.`,
      { modal: true },
      'Cancel',
      'Backup + Apply',
      'Apply'
    );

    if (result === 'Cancel') {
      return;
    }

    if (result === 'Backup + Apply') {
      // Create backup as untitled file
      const backupDoc = await vscode.workspace.openTextDocument({
        content: originalText,
        language: document.languageId
      });
      await vscode.window.showTextDocument(backupDoc, vscode.ViewColumn.Beside);
      vscode.window.showInformationMessage(
        `Backup created. Applying changes to original file...`,
        'OK'
      );
    }
  }

  // Apply as single WorkspaceEdit to preserve single undo
  const fullRange = new vscode.Range(
    document.positionAt(0),
    document.positionAt(originalText.length)
  );
  const edit = new vscode.WorkspaceEdit();
  edit.replace(document.uri, fullRange, newText);
  
  const applied = await vscode.workspace.applyEdit(edit);
  if (applied) {
    // Ensure document is saved if this was a save operation
    if (isSaveOperation) {
      await document.save();
    }
    
    if (!isSaveOperation) {
      vscode.window.showInformationMessage(
        `Indentation fixed (${changedLines} lines changed).`,
        'OK'
      );
    }
  } else {
    if (!isSaveOperation) {
      vscode.window.showWarningMessage('Failed to apply indentation changes.');
    }
  }
}

function countChangedLines(original: string, modified: string): number {
  const originalLines = original.split('\n');
  const modifiedLines = modified.split('\n');
  let count = 0;
  const maxLines = Math.max(originalLines.length, modifiedLines.length);

  for (let i = 0; i < maxLines; i++) {
    const origLine = originalLines[i] || '';
    const modLine = modifiedLines[i] || '';
    if (origLine !== modLine) {
      count++;
    }
  }
  return count;
}

export function deactivate() {}
