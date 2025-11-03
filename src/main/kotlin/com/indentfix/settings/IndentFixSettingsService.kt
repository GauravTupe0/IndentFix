package com.indentfix.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.*

@State(name = "IndentFixSettings", storages = [Storage("indentfix.xml")])
@Service
class IndentFixSettingsService : PersistentStateComponent<IndentFixSettingsService.State> {
    data class State(
        var indentSize: Int = 4,
        var useTabs: Boolean = false,
        var runOnSave: Boolean = false,
        var languagesWhitelist: MutableList<String> = mutableListOf(
            "python", "javascript", "typescript", "json", "html", "css"
        ),
        var preferredFormatterPerLanguage: MutableMap<String, String> = mutableMapOf()
    )

    private var myState = State()

    var indentSize: Int
        get() = myState.indentSize
        set(value) {
            myState.indentSize = value
        }

    var useTabs: Boolean
        get() = myState.useTabs
        set(value) {
            myState.useTabs = value
        }

    var runOnSave: Boolean
        get() = myState.runOnSave
        set(value) {
            myState.runOnSave = value
        }

    var languagesWhitelist: List<String>
        get() = myState.languagesWhitelist
        set(value) {
            myState.languagesWhitelist = value.toMutableList()
        }

    var preferredFormatterPerLanguage: Map<String, String>
        get() = myState.preferredFormatterPerLanguage
        set(value) {
            myState.preferredFormatterPerLanguage = value.toMutableMap()
        }

    override fun getState(): State {
        return myState
    }

    override fun loadState(state: State) {
        myState = state
    }

    companion object {
        fun getInstance(): IndentFixSettingsService {
            return ApplicationManager.getApplication().getService(IndentFixSettingsService::class.java)
        }
    }
}

