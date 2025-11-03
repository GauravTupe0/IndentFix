package com.indentfix.config

import com.indentfix.settings.IndentFixSettingsService
import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.fields.IntegerField
import com.intellij.ui.layout.*
import javax.swing.JComponent

class IndentFixConfigurable : Configurable {
    private val settings = IndentFixSettingsService.getInstance()
    
    private lateinit var indentSizeField: IntegerField
    private lateinit var useTabsCheckBox: JBCheckBox
    private lateinit var runOnSaveCheckBox: JBCheckBox

    override fun getDisplayName(): String {
        return "IndentFix"
    }

    override fun createComponent(): JComponent? {
        return panel {
            row {
                label("Number of spaces per indent level:")
                indentSizeField = intField(settings.indentSize, 1..16).component
            }
            
            row {
                useTabsCheckBox = checkBox("Use tabs instead of spaces").component
                useTabsCheckBox.isSelected = settings.useTabs
            }
            
            row {
                runOnSaveCheckBox = checkBox("Run IndentFix automatically on save (opt-in)").component
                runOnSaveCheckBox.isSelected = settings.runOnSave
            }
            
            row {
                label("<html>Note: Language whitelist and formatter preferences<br/>can be configured via code.</html>")
            }
        }
    }

    override fun isModified(): Boolean {
        return indentSizeField.number != settings.indentSize ||
                useTabsCheckBox.isSelected != settings.useTabs ||
                runOnSaveCheckBox.isSelected != settings.runOnSave
    }

    override fun apply() {
        settings.indentSize = indentSizeField.number ?: 4
        settings.useTabs = useTabsCheckBox.isSelected
        settings.runOnSave = runOnSaveCheckBox.isSelected
    }

    override fun reset() {
        indentSizeField.number = settings.indentSize
        useTabsCheckBox.isSelected = settings.useTabs
        runOnSaveCheckBox.isSelected = settings.runOnSave
    }
}

