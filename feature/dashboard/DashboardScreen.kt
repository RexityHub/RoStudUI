package com.rexity.mobilestudio.feature.dashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.GlassPanel
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.ProjectTemplate
import com.rexity.mobilestudio.core.model.StudioProject
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(
    projects: List<StudioProject>,
    onOpenProject: (StudioProject) -> Unit,
    onCreateProject: (name: String, template: ProjectTemplate) -> Unit,
    onImportProject: (Uri) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onBackupProject: (StudioProject) -> Unit,
    onOpenSettings: () -> Unit
) {
    var showNewDialog by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplate.BASEPLATE) }
    var newProjectName by remember { mutableStateOf("My Roblox Experience") }
    var renameTarget by remember { mutableStateOf<StudioProject?>(null) }
    var renameText by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportProject) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "MOBILE STUDIO",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioPalette.ElectricBlueGlow,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "Roblox Development Environment • v1.0.0",
                    fontSize = 12.sp,
                    color = StudioPalette.TextSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .rbxlx")
                }
                Button(
                    onClick = {
                        selectedTemplate = ProjectTemplate.BASEPLATE
                        showNewDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioPalette.ElectricBlue)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Project")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = StudioPalette.TextPrimary)
                }
            }
        }

        // Templates Strip
        Text("Project Templates", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = StudioPalette.TextPrimary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(ProjectTemplate.entries) { template ->
                GlassPanel(
                    modifier = Modifier
                        .width(220.dp)
                        .clickable {
                            selectedTemplate = template
                            newProjectName = template.displayName
                            showNewDialog = true
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(template.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(template.description, fontSize = 11.sp, color = StudioPalette.TextSecondary, maxLines = 2)
                    }
                }
            }
        }

        // Recent Projects Grid
        Text(
            text = "Recent Projects (${projects.size})",
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = StudioPalette.TextPrimary
        )

        if (projects.isEmpty()) {
            GlassPanel(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No projects yet. Create a new place or import a .rbxlx file.", color = StudioPalette.TextSecondary)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 260.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(projects, key = { it.id }) { project ->
                    ProjectCard(
                        project = project,
                        onOpen = { onOpenProject(project) },
                        onRename = {
                            renameTarget = project
                            renameText = project.name
                        },
                        onDuplicate = { onDuplicateProject(project.id) },
                        onBackup = { onBackupProject(project) },
                        onDelete = { onDeleteProject(project.id) }
                    )
                }
            }
        }
    }

    // Create Project Dialog
    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("Create New Place") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Template: ${selectedTemplate.displayName}", fontSize = 13.sp, color = StudioPalette.ElectricBlueGlow)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateProject(newProjectName, selectedTemplate)
                    showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(target.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProjectCard(
    project: StudioProject,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onBackup: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()) }

    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Thumbnail Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(StudioPalette.ElectricBlue.copy(alpha = 0.35f), StudioPalette.DarkElevated)
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(10.dp)
            ) {
                Text(
                    text = project.template.displayName.uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioPalette.ElectricBlueGlow
                )
            }

            Text(project.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
            Text(
                text = "Modified: ${dateFormat.format(Date(project.lastModified))} • ${(project.sizeBytes / 1024).coerceAtLeast(1)} KB",
                fontSize = 11.sp,
                color = StudioPalette.TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioPalette.ElectricBlue),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text("Open Studio", fontSize = 12.sp)
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuExpanded = false; onDuplicate() })
                        DropdownMenuItem(text = { Text("Create Backup") }, onClick = { menuExpanded = false; onBackup() })
                        DropdownMenuItem(
                            text = { Text("Delete", color = StudioPalette.ErrorRed) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}
