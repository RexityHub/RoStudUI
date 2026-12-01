package com.rexity.mobilestudio.feature.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.LogSeverity
import com.rexity.mobilestudio.feature.ai.AiAssistantPanel
import com.rexity.mobilestudio.feature.assets.AssetManagerPanel
import com.rexity.mobilestudio.feature.assets.PluginManagerPanel
import com.rexity.mobilestudio.feature.debug.ConsoleAndPerfPanel
import com.rexity.mobilestudio.feature.editor.LuauEditorPane

@Composable
fun StudioWorkspaceScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    viewportSlot: (@Composable (Modifier) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val project = state.project ?: return

    var showExplorer by remember { mutableStateOf(true) }
    var showProperties by remember { mutableStateOf(true) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/xml")
    ) { uri -> uri?.let { viewModel.exportProjectRbxlx(it) } }

    val renderViewport: @Composable (Modifier) -> Unit = viewportSlot ?: { mod ->
        Viewport3DPanel(
            rootInstances = project.rootInstances,
            terrain = project.terrain,
            selectedInstanceId = state.selectedInstanceId,
            onSelectInstance = viewModel::selectInstance,
            onCreatePart = { parentId, clazz -> viewModel.createInstance(parentId, clazz) },
            onDuplicateInstance = viewModel::duplicateInstance,
            onDeleteInstance = viewModel::deleteInstance,
            onTransformInstance = viewModel::updateInstanceProperties,
            onUpdateTerrain = viewModel::updateTerrain,
            modifier = mod
        )
    }

    val errorCount = remember(state.logs) { state.logs.count { it.severity == LogSeverity.ERROR } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioPalette.DarkBg)
    ) {
        // Top IDE Ribbon Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioPalette.DarkElevated)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = {
                    viewModel.saveNow()
                    onNavigateBack()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Dashboard")
                }
                Column {
                    Text(project.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = if (state.isSaving) "Saving..." else state.statusMessage,
                        fontSize = 11.sp,
                        color = StudioPalette.ElectricBlueGlow
                    )
                }
            }

            // Center View Mode Switcher
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = state.workspaceMode == WorkspaceMode.VIEWPORT_3D,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.VIEWPORT_3D) },
                    shape = SegmentedButtonDefaults.itemShape(0, 3)
                ) { Text("3D World", fontSize = 11.sp) }

                SegmentedButton(
                    selected = state.workspaceMode == WorkspaceMode.SPLIT,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.SPLIT) },
                    shape = SegmentedButtonDefaults.itemShape(1, 3)
                ) { Text("Split", fontSize = 11.sp) }

                SegmentedButton(
                    selected = state.workspaceMode == WorkspaceMode.CODE_EDITOR,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.CODE_EDITOR) },
                    shape = SegmentedButtonDefaults.itemShape(2, 3)
                ) { Text("Luau", fontSize = 11.sp) }
            }

            // Right Studio Controls
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showExplorer = !showExplorer }) {
                    Icon(
                        Icons.Default.AccountTree,
                        contentDescription = "Toggle Explorer",
                        tint = if (showExplorer) StudioPalette.ElectricBlueGlow else StudioPalette.TextSecondary
                    )
                }
                IconButton(onClick = { showProperties = !showProperties }) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Toggle Properties",
                        tint = if (showProperties) StudioPalette.ElectricBlueGlow else StudioPalette.TextSecondary
                    )
                }
                IconButton(onClick = { viewModel.runValidation() }) {
                    Icon(Icons.Default.FactCheck, contentDescription = "Validate Project")
                }
                IconButton(onClick = { viewModel.saveNow() }) {
                    Icon(Icons.Default.Save, contentDescription = "Save Project")
                }
                IconButton(onClick = { exportLauncher.launch("${project.name}.rbxlx") }) {
                    Icon(Icons.Default.IosShare, contentDescription = "Export .rbxlx")
                }
            }
        }

        // Main 3-Column IDE Docking Area
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (showExplorer) {
                ExplorerPanel(
                    rootInstances = project.rootInstances,
                    selectedId = state.selectedInstanceId,
                    onSelect = viewModel::selectInstance,
                    onCreateChild = { parentId, clazz -> viewModel.createInstance(parentId, clazz) },
                    onRename = { id, name -> viewModel.updateInstanceProperties(id) { it.copy(name = name) } },
                    onDuplicate = viewModel::duplicateInstance,
                    onReparent = viewModel::reparentInstance,
                    onDelete = viewModel::deleteInstance,
                    modifier = Modifier.width(230.dp)
                )
                VerticalDivider(color = StudioPalette.GlassBorderDark)
            }

            // Center Workspace + Optional Phase 4 Bottom Drawer
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val mainAreaWeight = if (state.bottomDock == StudioBottomDock.NONE) 1f else 0.56f

                Column(modifier = Modifier.weight(mainAreaWeight).fillMaxWidth()) {
                    when (state.workspaceMode) {
                        WorkspaceMode.VIEWPORT_3D -> {
                            renderViewport(Modifier.fillMaxSize())
                        }
                        WorkspaceMode.CODE_EDITOR -> {
                            LuauEditorPane(
                                openScripts = state.openScripts,
                                activeScriptId = state.activeScriptId,
                                onSelectTab = viewModel::selectScriptTab,
                                onCloseTab = viewModel::closeScriptTab,
                                onSourceChanged = viewModel::updateScriptSource
                            )
                        }
                        WorkspaceMode.SPLIT -> {
                            renderViewport(Modifier.weight(0.48f).fillMaxWidth())
                            HorizontalDivider(color = StudioPalette.GlassBorderDark)
                            Box(modifier = Modifier.weight(0.52f).fillMaxWidth()) {
                                LuauEditorPane(
                                    openScripts = state.openScripts,
                                    activeScriptId = state.activeScriptId,
                                    onSelectTab = viewModel::selectScriptTab,
                                    onCloseTab = viewModel::closeScriptTab,
                                    onSourceChanged = viewModel::updateScriptSource
                                )
                            }
                        }
                    }
                }

                // Expandable Phase 4 Tool Dock (AI, Console, Assets, Plugins)
                if (state.bottomDock != StudioBottomDock.NONE) {
                    HorizontalDivider(color = StudioPalette.GlassBorderDark)
                    Box(modifier = Modifier.weight(0.44f).fillMaxWidth()) {
                        when (state.bottomDock) {
                            StudioBottomDock.AI -> AiAssistantPanel(
                                config = state.aiConfig,
                                onUpdateConfig = viewModel::updateAiConfig,
                                activeScriptSource = state.activeScript?.source,
                                onInsertIntoActiveScript = viewModel::insertCodeIntoActiveScript,
                                onCreateNewScriptWithCode = viewModel::createScriptWithCode
                            )
                            StudioBottomDock.CONSOLE -> ConsoleAndPerfPanel(
                                entries = state.logs,
                                onRunValidation = viewModel::runValidation,
                                onClearLogs = viewModel::clearLogs
                            )
                            StudioBottomDock.ASSETS -> AssetManagerPanel(
                                projectId = project.id,
                                assets = state.assets,
                                onAssetImported = viewModel::addAsset,
                                onInsertAssetToWorkspace = viewModel::insertAssetIntoWorkspace
                            )
                            StudioBottomDock.PLUGINS -> PluginManagerPanel(
                                plugins = state.filteredPlugins,
                                searchQuery = state.pluginSearchQuery,
                                onSearchQueryChanged = viewModel::updatePluginSearch,
                                onToggleInstall = viewModel::togglePluginInstalled,
                                onToggleEnabled = viewModel::togglePluginEnabled,
                                onExecutePlugin = viewModel::executePlugin
                            )
                            StudioBottomDock.NONE -> Unit
                        }
                    }
                }

                // Bottom Tool Drawer Selector Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPalette.DarkElevated)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        StudioBottomDock.AI,
                        StudioBottomDock.CONSOLE,
                        StudioBottomDock.ASSETS,
                        StudioBottomDock.PLUGINS
                    ).forEach { dock ->
                        val active = state.bottomDock == dock
                        val badgeSuffix = if (dock == StudioBottomDock.CONSOLE && errorCount > 0) " ($errorCount)" else ""
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.toggleBottomDock(dock) },
                            label = { Text("${dock.label}$badgeSuffix", fontSize = 11.sp) }
                        )
                    }
                }
            }

            if (showProperties) {
                VerticalDivider(color = StudioPalette.GlassBorderDark)
                PropertiesPanel(
                    instance = state.selectedInstance,
                    onUpdate = viewModel::updateInstanceProperties,
                    modifier = Modifier.width(240.dp)
                )
            }
        }
    }
}
