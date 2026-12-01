package com.rexity.mobilestudio.feature.studio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rexity.mobilestudio.core.model.*
import com.rexity.mobilestudio.core.storage.ProjectRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceMode { VIEWPORT_3D, CODE_EDITOR, SPLIT }

data class StudioUiState(
    val project: StudioProject? = null,
    val selectedInstanceId: String? = null,
    val openScriptIds: List<String> = emptyList(),
    val activeScriptId: String? = null,
    val workspaceMode: WorkspaceMode = WorkspaceMode.SPLIT,
    val isSaving: Boolean = false,
    val statusMessage: String = "Ready"
) {
    val selectedInstance: RobloxInstance?
        get() = project?.let { p -> selectedInstanceId?.let { InstanceTreeMutator.findById(p.rootInstances, it) } }

    val openScripts: List<RobloxInstance>
        get() = project?.let { p ->
            openScriptIds.mapNotNull { id -> InstanceTreeMutator.findById(p.rootInstances, id) }
        } ?: emptyList()
}

class StudioViewModel(private val repository: ProjectRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var autosaveJob: Job? = null

    fun openProject(project: StudioProject) {
        val initialScripts = InstanceTreeMutator.collectAllScripts(project.rootInstances)
        val firstScript = initialScripts.firstOrNull()
        _uiState.value = StudioUiState(
            project = project,
            selectedInstanceId = project.rootInstances.firstOrNull()?.id,
            openScriptIds = listOfNotNull(firstScript?.id),
            activeScriptId = firstScript?.id,
            statusMessage = "Loaded ${project.name}"
        )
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

    fun createInstance(parentId: String, className: InstanceClass) {
        val defaultSource = when (className) {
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

    fun exportProjectRbxlx(uri: Uri) {
        val current = _uiState.value.project ?: return
        viewModelScope.launch {
            val result = repository.exportToRbxlx(current, uri)
            _uiState.update {
                it.copy(statusMessage = if (result.isSuccess) "Exported .rbxlx successfully" else "Export failed: ${result.exceptionOrNull()?.message}")
            }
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
