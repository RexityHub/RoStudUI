package com.rexity.mobilestudio.feature.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.InstanceClass
import com.rexity.mobilestudio.core.model.InstanceTreeMutator
import com.rexity.mobilestudio.core.model.RobloxInstance

private data class FlattenedNode(
    val instance: RobloxInstance,
    val depth: Int,
    val hasChildren: Boolean
)

@Composable
fun ExplorerPanel(
    rootInstances: List<RobloxInstance>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onCreateChild: (parentId: String, InstanceClass) -> Unit,
    onRename: (id: String, newName: String) -> Unit,
    onDuplicate: (id: String) -> Unit,
    onReparent: (id: String, newParentId: String) -> Unit,
    onDelete: (id: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val expandedIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            rootInstances.forEach { put(it.id, true) }
        }
    }

    var insertTargetId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<RobloxInstance?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var moveTarget by remember { mutableStateOf<RobloxInstance?>(null) }

    val visibleNodes = remember(rootInstances, expandedIds.toMap(), searchQuery) {
        val list = mutableListOf<FlattenedNode>()
        val query = searchQuery.trim().lowercase()

        fun flatten(nodes: List<RobloxInstance>, depth: Int) {
            for (node in nodes) {
                val matchesSearch = query.isEmpty() ||
                    node.name.lowercase().contains(query) ||
                    node.className.name.lowercase().contains(query)

                if (matchesSearch) {
                    list.add(FlattenedNode(node, depth, node.children.isNotEmpty()))
                }
                if (query.isNotEmpty() || expandedIds[node.id] == true) {
                    flatten(node.children, depth + 1)
                }
            }
        }
        flatten(rootInstances, 0)
        list
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(StudioPalette.DarkSurface)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("EXPLORER", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.TextSecondary)
            IconButton(
                onClick = {
                    val parentId = selectedId ?: rootInstances.firstOrNull()?.id
                    if (parentId != null) insertTargetId = parentId
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Default.AddCircleOutline, contentDescription = "Insert Object", tint = StudioPalette.ElectricBlueGlow)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Filter workspace...", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                    }
                }
            },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        )

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(visibleNodes, key = { it.instance.id }) { flatNode ->
                val inst = flatNode.instance
                val isSelected = inst.id == selectedId
                val isExpanded = expandedIds[inst.id] == true
                var menuOpen by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) StudioPalette.ElectricBlue.copy(alpha = 0.25f) else Color.Transparent,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelect(inst.id) }
                        .padding(start = (flatNode.depth * 14).dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (flatNode.hasChildren) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                            contentDescription = "Expand",
                            tint = StudioPalette.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { expandedIds[inst.id] = !isExpanded }
                        )
                    } else {
                        Spacer(Modifier.width(18.dp))
                    }

                    // Class Badge
                    Surface(
                        color = classBadgeColor(inst.className).copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = inst.className.iconTag,
                            color = classBadgeColor(inst.className),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = inst.name,
                        fontSize = 13.sp,
                        color = if (isSelected) Color.White else StudioPalette.TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "Actions", tint = StudioPalette.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Insert Object...") },
                                onClick = { menuOpen = false; insertTargetId = inst.id }
                            )
                            if (!InstanceTreeMutator.isProtectedService(inst.className)) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = {
                                        menuOpen = false
                                        renameTarget = inst
                                        renameDraft = inst.name
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate") },
                                    onClick = { menuOpen = false; onDuplicate(inst.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Move To...") },
                                    onClick = { menuOpen = false; moveTarget = inst }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = StudioPalette.ErrorRed) },
                                    onClick = { menuOpen = false; onDelete(inst.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Insert Object Picker Dialog
    insertTargetId?.let { parentId ->
        val creatableClasses = listOf(
            InstanceClass.Part,
            InstanceClass.SpawnLocation,
            InstanceClass.Model,
            InstanceClass.Folder,
            InstanceClass.Script,
            InstanceClass.LocalScript,
            InstanceClass.ModuleScript,
            InstanceClass.ScreenGui,
            InstanceClass.Frame,
            InstanceClass.TextLabel
        )
        AlertDialog(
            onDismissRequest = { insertTargetId = null },
            title = { Text("Insert Object") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    creatableClasses.forEach { clazz ->
                        TextButton(
                            onClick = {
                                expandedIds[parentId] = true
                                onCreateChild(parentId, clazz)
                                insertTargetId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("[${clazz.iconTag}]", fontFamily = FontFamily.Monospace, color = classBadgeColor(clazz))
                                Text(clazz.name, color = StudioPalette.TextPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { insertTargetId = null }) { Text("Close") }
            }
        )
    }

    // Rename Instance Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename ${target.className.name}") },
            text = {
                OutlinedTextField(value = renameDraft, onValueChange = { renameDraft = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (renameDraft.isNotBlank()) onRename(target.id, renameDraft.trim())
                    renameTarget = null
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Reparent ("Move To") Dialog
    moveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move '${target.name}' To") },
            text = {
                Column {
                    rootInstances.forEach { service ->
                        TextButton(
                            onClick = {
                                expandedIds[service.id] = true
                                onReparent(target.id, service.id)
                                moveTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(service.name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveTarget = null }) { Text("Cancel") }
            }
        )
    }
}

private fun classBadgeColor(clazz: InstanceClass): Color = when {
    clazz.isScript -> Color(0xFF58A6FF)
    clazz == InstanceClass.Part || clazz == InstanceClass.SpawnLocation -> Color(0xFF3FB950)
    clazz == InstanceClass.ScreenGui || clazz == InstanceClass.Frame || clazz == InstanceClass.TextLabel -> Color(0xFFD2A8FF)
    else -> Color(0xFFE3B341)
}
