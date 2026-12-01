package com.rexity.mobilestudio.feature.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
            onCreatePart = viewModel::createInstance,
            onDuplicateInstance = viewModel::duplicateInstance,
            onDeleteInstance = viewModel::deleteInstance,
            onTransformInstance = viewModel::updateInstanceProperties,
            onUpdateTerrain = viewModel::updateTerrain,
            modifier = mod
        )
    }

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
                    onCreateChild = viewModel::createInstance,
                    onRename = { id, name -> viewModel.updateInstanceProperties(id) { it.copy(name = name) } },
                    onDuplicate = viewModel::duplicateInstance,
                    onReparent = viewModel::reparentInstance,
                    onDelete = viewModel::deleteInstance,
                    modifier = Modifier.width(230.dp)
                )
                VerticalDivider(color = StudioPalette.GlassBorderDark)
            }

            // Center Workspace Area
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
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
