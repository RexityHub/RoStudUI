package com.rexity.mobilestudio.feature.studio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rexity.mobilestudio.core.model.*
import com.rexity.mobilestudio.core.storage.ProjectRepository
import com.rexity.mobilestudio.feature.ai.ProjectValidator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceMode { VIEWPORT_3D, CODE_EDITOR, SPLIT }

enum class StudioBottomDock(val label: String) {
    NONE("Hidden"),
    AI("AI Assistant"),
    CONSOLE("Output"),
    ASSETS("Assets"),
    PLUGINS("Plugins")
}

data class StudioUiState(
    val project: StudioProject? = null,
    val selectedInstanceId: String? = null,
    val openScriptIds: List<String> = emptyList(),
    val activeScriptId: String? = null,
    val workspaceMode: WorkspaceMode = WorkspaceMode.SPLIT,
    val bottomDock: StudioBottomDock = StudioBottomDock.NONE,
    val isSaving: Boolean = false,
    val statusMessage: String = "Ready",
    val logs: List<ConsoleEntry> = emptyList(),
    val assets: List<StudioAsset> = emptyList(),
    val plugins: List<StudioPlugin> = defaultCatalogPlugins(),
    val pluginSearchQuery: String = "",
    val aiConfig: AiProviderConfig = AiProviderConfig()
) {
    val selectedInstance: RobloxInstance?
        get() = project?.let { p -> selectedInstanceId?.let { InstanceTreeMutator.findById(p.rootInstances, it) } }

    val openScripts: List<RobloxInstance>
        get() = project?.let { p ->
            openScriptIds.mapNotNull { id -> InstanceTreeMutator.findById(p.rootInstances, id) }
        } ?: emptyList()

    val activeScript: RobloxInstance?
        get() = activeScriptId?.let { id -> openScripts.find { it.id == id } } ?: openScripts.firstOrNull()

    val filteredPlugins: List<StudioPlugin>
        get() {
            val q = pluginSearchQuery.trim().lowercase()
            return if (q.isEmpty()) plugins else plugins.filter {
                it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
        }
}

private fun defaultCatalogPlugins(): List<StudioPlugin> = listOf(
    StudioPlugin(
        id = "obby-checkpoint-tool",
        name = "Checkpoint Builder",
        author = "MobileStudio Core",
        version = "1.0.0",
        description = "Inserts a new SpawnLocation checkpoint directly into Workspace.",
        actionType = PluginActionType.INSERT_OBBY_CHECKPOINT
    ),
    StudioPlugin(
        id = "place-health-auditor",
        name = "Place Health Auditor",
        author = "MobileStudio Core",
        version = "1.0.0",
        description = "Audits all Luau scripts and place hierarchy for errors and warnings.",
        actionType = PluginActionType.RUN_PROJECT_AUDIT
    )
)

class StudioViewModel(private val repository: ProjectRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var autosaveJob: Job? = null

    fun openProject(project: StudioProject) {
        val initialScripts = InstanceTreeMutator.collectAllScripts(project.rootInstances)
        val firstScript = initialScripts.firstOrNull()
        _uiState.update { current ->
            current.copy(
                project = project,
                selectedInstanceId = project.rootInstances.firstOrNull()?.id,
                openScriptIds = listOfNotNull(firstScript?.id),
                activeScriptId = firstScript?.id,
                statusMessage = "Loaded ${project.name}",
                logs = listOf(
                    ConsoleEntry(
                        severity = LogSeverity.INFO,
                        source = "Studio",
                        message = "Opened project '${project.name}'"
                    )
                )
            )
        }
    }

    fun selectInstance(instanceId: String) {
        val project = _uiState.value.project ?: return
        val instance = InstanceTreeMutator.findById(project.rootInstances, instanceId) ?: return

        _uiState.update { state ->
            if (instance.className.isScript) {
                val updatedTabs = if (instance.id in state.openScriptIds) state.openScriptIds else state.openScriptIds + instance.id
                state.copy(
                    selectedInstanceId = instance.id,
                    openScriptIds = updatedTabs,
                    activeScriptId = instance.id,
                    workspaceMode = if (state.workspaceMode == WorkspaceMode.VIEWPORT_3D) WorkspaceMode.SPLIT else state.workspaceMode
                )
            } else {
                state.copy(selectedInstanceId = instance.id)
            }
        }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _uiState.update { it.copy(workspaceMode = mode) }
    }

    fun toggleBottomDock(dock: StudioBottomDock) {
        _uiState.update { state ->
            val next = if (state.bottomDock == dock) StudioBottomDock.NONE else dock
            state.copy(bottomDock = next)
        }
    }

    fun selectScriptTab(scriptId: String) {
        _uiState.update { it.copy(activeScriptId = scriptId, selectedInstanceId = scriptId) }
    }

    fun closeScriptTab(scriptId: String) {
        _uiState.update { state ->
            val remaining = state.openScriptIds.filterNot { it == scriptId }
            val nextActive = if (state.activeScriptId == scriptId) remaining.lastOrNull() else state.activeScriptId
            state.copy(openScriptIds = remaining, activeScriptId = nextActive)
        }
    }

    fun createInstance(parentId: String, className: InstanceClass, customSource: String? = null) {
        val defaultSource = customSource ?: when (className) {
            InstanceClass.Script -> "-- Server Script\nprint(\"Hello from Server!\")\n"
            InstanceClass.LocalScript -> "-- Client LocalScript\nlocal player = game:GetService(\"Players\").LocalPlayer\nprint(\"Hello\", player.Name)\n"
            InstanceClass.ModuleScript -> "local Module = {}\n\nfunction Module.Init()\n\t\nend\n\nreturn Module\n"
            else -> ""
        }
        val newInstance = RobloxInstance(
            name = className.name,
            className = className,
            source = defaultSource
        )
        mutateProject("Inserted ${className.name}") { roots ->
            InstanceTreeMutator.insertChild(roots, parentId, newInstance)
        }
        selectInstance(newInstance.id)
    }

    fun createScriptWithCode(code: String) {
        val sssId = _uiState.value.project?.rootInstances
            ?.firstOrNull { it.className == InstanceClass.ServerScriptService }?.id
            ?: _uiState.value.project?.rootInstances?.firstOrNull()?.id
            ?: return
        createInstance(sssId, InstanceClass.Script, customSource = code)
        appendLog(LogSeverity.INFO, "AI Assistant", "Created new Script in ServerScriptService.")
    }

    fun insertCodeIntoActiveScript(code: String) {
        val target = _uiState.value.activeScript
        if (target == null) {
            createScriptWithCode(code)
            return
        }
        val merged = if (target.source.isBlank()) code else "${target.source}\n\n$code"
        updateScriptSource(target.id, merged)
        appendLog(LogSeverity.INFO, "AI Assistant", "Inserted generated Luau into '${target.name}'.")
    }

    fun deleteInstance(instanceId: String) {
        mutateProject("Deleted instance") { roots ->
            InstanceTreeMutator.deleteInstance(roots, instanceId)
        }
        closeScriptTab(instanceId)
        if (_uiState.value.selectedInstanceId == instanceId) {
            _uiState.update { it.copy(selectedInstanceId = null) }
        }
    }

    fun duplicateInstance(instanceId: String) {
        mutateProject("Duplicated instance") { roots ->
            InstanceTreeMutator.duplicateInstance(roots, instanceId)
        }
    }

    fun reparentInstance(instanceId: String, newParentId: String) {
        mutateProject("Moved instance") { roots ->
            InstanceTreeMutator.reparentInstance(roots, instanceId, newParentId)
        }
    }

    fun updateInstanceProperties(instanceId: String, transform: (RobloxInstance) -> RobloxInstance) {
        mutateProject("Updated properties") { roots ->
            InstanceTreeMutator.updateInstance(roots, instanceId, transform)
        }
    }

    fun updateTerrain(transform: (StudioTerrain) -> StudioTerrain) {
        val current = _uiState.value.project ?: return
        val updatedProject = current.copy(terrain = transform(current.terrain))
        _uiState.update { it.copy(project = updatedProject, statusMessage = "Updated terrain") }
        scheduleAutosave()
    }

    fun updateScriptSource(scriptId: String, newSource: String) {
        mutateProject("Edited script") { roots ->
            InstanceTreeMutator.updateInstance(roots, scriptId) { it.copy(source = newSource) }
        }
    }

    fun appendLog(severity: LogSeverity, source: String, message: String) {
        _uiState.update { state ->
            state.copy(logs = listOf(ConsoleEntry(severity = severity, source = source, message = message)) + state.logs)
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun runValidation() {
        val proj = _uiState.value.project ?: return
        val found = ProjectValidator.validate(proj)
        _uiState.update { it.copy(logs = found + it.logs, bottomDock = StudioBottomDock.CONSOLE) }
    }

    fun addAsset(asset: StudioAsset) {
        _uiState.update { it.copy(assets = listOf(asset) + it.assets, statusMessage = "Imported ${asset.name}") }
        appendLog(LogSeverity.INFO, "AssetManager", "Imported '${asset.name}' (${asset.kind.label}).")
    }

    fun insertAssetIntoWorkspace(asset: StudioAsset) {
        val proj = _uiState.value.project ?: return
        val targetParent = when (asset.kind.targetClass) {
            InstanceClass.SoundService -> proj.rootInstances.firstOrNull { it.className == InstanceClass.SoundService }
            InstanceClass.ScreenGui -> proj.rootInstances.firstOrNull { it.className == InstanceClass.StarterGui }
            else -> proj.rootInstances.firstOrNull { it.className == InstanceClass.Workspace }
        } ?: proj.rootInstances.firstOrNull() ?: return

        val instance = RobloxInstance(
            name = asset.name.substringBeforeLast('.').ifBlank { asset.kind.label },
            className = asset.kind.targetClass
        )
        mutateProject("Inserted ${instance.name}") { roots ->
            InstanceTreeMutator.insertChild(roots, targetParent.id, instance)
        }
        appendLog(LogSeverity.INFO, "AssetManager", "Inserted '${instance.name}' into${targetParent.name}.")
    }

    fun updatePluginSearch(query: String) {
        _uiState.update { it.copy(pluginSearchQuery = query) }
    }

    fun togglePluginInstalled(pluginId: String) {
        _uiState.update { state ->
            val updated = state.plugins.map { p ->
                if (p.id == pluginId) {
                    val nextInstalled = !p.installed
                    p.copy(installed = nextInstalled, enabled = nextInstalled)
                } else p
            }
            state.copy(plugins = updated)
        }
    }

    fun togglePluginEnabled(pluginId: String) {
        _uiState.update { state ->
            val updated = state.plugins.map { p ->
                if (p.id == pluginId) p.copy(enabled = !p.enabled) else p
            }
            state.copy(plugins = updated)
        }
    }

    fun executePlugin(plugin: StudioPlugin) {
        if (!plugin.installed || !plugin.enabled) return
        when (plugin.actionType) {
            PluginActionType.INSERT_OBBY_CHECKPOINT -> {
                val wsId = _uiState.value.project?.rootInstances
                    ?.firstOrNull { it.className == InstanceClass.Workspace }?.id
                if (wsId != null) {
                    createInstance(wsId, InstanceClass.SpawnLocation)
                    appendLog(LogSeverity.INFO, plugin.name, "Inserted Checkpoint SpawnLocation into Workspace.")
                }
            }
            PluginActionType.RUN_PROJECT_AUDIT -> runValidation()
        }
    }

    fun updateAiConfig(newConfig: AiProviderConfig) {
        _uiState.update { it.copy(aiConfig = newConfig, statusMessage = "Updated AI configuration") }
    }

    fun exportProjectRbxlx(uri: Uri) {
        val current = _uiState.value.project ?: return
        viewModelScope.launch {
            val result = repository.exportToRbxlx(current, uri)
            val msg = if (result.isSuccess) "Exported .rbxlx successfully" else "Export failed: ${result.exceptionOrNull()?.message}"
            _uiState.update { it.copy(statusMessage = msg) }
            appendLog(
                if (result.isSuccess) LogSeverity.INFO else LogSeverity.ERROR,
                "Exporter",
                msg
            )
        }
    }

    fun saveNow() {
        val current = _uiState.value.project ?: return
        autosaveJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val saved = repository.saveProject(current)
            _uiState.update { it.copy(project = saved, isSaving = false, statusMessage = "Saved") }
        }
    }

    private fun mutateProject(actionLabel: String, mutator: (List<RobloxInstance>) -> List<RobloxInstance>) {
        val current = _uiState.value.project ?: return
        val updatedProject = current.copy(rootInstances = mutator(current.rootInstances))
        _uiState.update { it.copy(project = updatedProject, statusMessage = actionLabel) }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1500L)
            saveNow()
        }
    }
}
