package com.rexity.mobilestudio.feature.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.GlassPanel
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.*
import kotlin.math.hypot

enum class TransformTool(val label: String) {
    SELECT("Select"),
    MOVE("Move"),
    ROTATE("Rotate"),
    SCALE("Scale")
}

private enum class EditorTab { PARTS, TERRAIN }

private enum class GizmoAxis { NONE, X, Y, Z }

private data class QuadFace(
    val a: Vec3,
    val b: Vec3,
    val c: Vec3,
    val d: Vec3,
    val shadeMultiplier: Float
)

private data class ProjectedBoxPart(
    val instance: RobloxInstance,
    val centerScreen: Offset,
    val depth: Float,
    val screenRadius: Float,
    val projectedFaces: List<Triple<List<Offset>, Float, Float>> // points, avgDepth, shade
)

@Composable
fun Viewport3DPanel(
    rootInstances: List<RobloxInstance>,
    terrain: StudioTerrain = StudioTerrain(),
    selectedInstanceId: String?,
    onSelectInstance: (String) -> Unit,
    onCreatePart: (parentId: String, InstanceClass) -> Unit,
    onDuplicateInstance: (String) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onTransformInstance: (String, (RobloxInstance) -> RobloxInstance) -> Unit,
    onUpdateTerrain: ((StudioTerrain) -> StudioTerrain)? = null,
    modifier: Modifier = Modifier
) {
    var editorTab by remember { mutableStateOf(EditorTab.PARTS) }
    var activeTool by remember { mutableStateOf(TransformTool.MOVE) }
    var camera by remember { mutableStateOf(OrbitCamera()) }

    // Terrain brush state
    var selectedTerrainMaterial by remember { mutableStateOf(TerrainMaterial.GRASS) }
    var brushHeightStep by remember { mutableFloatStateOf(1.5f) }

    // Active drag gizmo axis
    var draggedAxis by remember { mutableStateOf(GizmoAxis.NONE) }
    var axisScreenDirs by remember { mutableStateOf>(emptyMap()) }
    var projectedPartsCache by remember { mutableStateOf<List<ProjectedBoxPart>>(emptyList()) }

    val workspaceId = remember(rootInstances) {
        rootInstances.firstOrNull { it.className == InstanceClass.Workspace }?.id
            ?: rootInstances.firstOrNull()?.id.orEmpty()
    }

    val spatialParts = remember(rootInstances) {
        buildList {
            fun walk(nodes: List<RobloxInstance>) {
                for (n in nodes) {
                    if (n.className == InstanceClass.Part || n.className == InstanceClass.SpawnLocation) {
                        add(n)
                    }
                    walk(n.children)
                }
            }
            walk(rootInstances)
        }
    }

    val selectedPart = spatialParts.find { it.id == selectedInstanceId }

    fun applyAxisDelta(axis: GizmoAxis, stepMultiplier: Float) {
        val target = selectedPart ?: return
        val delta = stepMultiplier
        onTransformInstance(target.id) { inst ->
            when (activeTool) {
                TransformTool.SELECT, TransformTool.MOVE -> when (axis) {
                    GizmoAxis.X -> inst.copy(position = inst.position.copy(x = inst.position.x + delta))
                    GizmoAxis.Y -> inst.copy(position = inst.position.copy(y = inst.position.y + delta))
                    GizmoAxis.Z -> inst.copy(position = inst.position.copy(z = inst.position.z + delta))
                    GizmoAxis.NONE -> inst
                }
                TransformTool.ROTATE -> {
                    val degStep = delta * 15f
                    when (axis) {
                        GizmoAxis.X -> inst.copy(orientation = inst.orientation.copy(x = (inst.orientation.x + degStep) % 360f))
                        GizmoAxis.Y -> inst.copy(orientation = inst.orientation.copy(y = (inst.orientation.y + degStep) % 360f))
                        GizmoAxis.Z -> inst.copy(orientation = inst.orientation.copy(z = (inst.orientation.z + degStep) % 360f))
                        GizmoAxis.NONE -> inst
                    }
                }
                TransformTool.SCALE -> {
                    val scaleStep = delta * 1f
                    when (axis) {
                        GizmoAxis.X -> inst.copy(size = inst.size.copy(x = (inst.size.x + scaleStep).coerceAtLeast(0.5f)))
                        GizmoAxis.Y -> inst.copy(size = inst.size.copy(y = (inst.size.y + scaleStep).coerceAtLeast(0.5f)))
                        GizmoAxis.Z -> inst.copy(size = inst.size.copy(z = (inst.size.z + scaleStep).coerceAtLeast(0.5f)))
                        GizmoAxis.NONE -> inst
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090D14))
            // One-finger tap: select part in viewport
            .pointerInput(projectedPartsCache) {
                detectTapGestures { tap ->
                    val hit = projectedPartsCache
                        .sortedBy { it.depth }
                        .firstOrNull { part ->
                            val dist = hypot(
                                (tap.x - part.centerScreen.x).toDouble(),
                                (tap.y - part.centerScreen.y).toDouble()
                            )
                            dist <= part.screenRadius.coerceAtLeast(28f)
                        }
                    if (hit != null) {
                        onSelectInstance(hit.instance.id)
                    }
                }
            }
            // One-finger drag: transform along active axis if gizmo is grabbed, otherwise orbit camera
            .pointerInput(selectedPart?.id, activeTool, axisScreenDirs) {
                detectDragGestures(
                    onDragStart = { startPos ->
                        if (selectedPart != null && activeTool != TransformTool.SELECT) {
                            val center = projectedPartsCache.find { it.instance.id == selectedPart.id }?.centerScreen
                            if (center != null) {
                                val matchedAxis = axisScreenDirs.entries.firstOrNull { (_, dir) ->
                                    val tip = center + dir * 68f
                                    hypot((startPos.x - tip.x).toDouble(), (startPos.y - tip.y).toDouble()) < 34.0
                                }?.key
                                draggedAxis = matchedAxis ?: GizmoAxis.NONE
                            }
                        } else {
                            draggedAxis = GizmoAxis.NONE
                        }
                    },
                    onDragEnd = { draggedAxis = GizmoAxis.NONE },
                    onDragCancel = { draggedAxis = GizmoAxis.NONE },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (draggedAxis != GizmoAxis.NONE && selectedPart != null) {
                            val dir = axisScreenDirs[draggedAxis] ?: Offset(1f, 0f)
                            val projectedMove = (dragAmount.x * dir.x + dragAmount.y * dir.y) * 0.08f
                            if (kotlin.math.abs(projectedMove) > 0.05f) {
                                applyAxisDelta(draggedAxis, projectedMove)
                            }
                        } else {
                            camera = camera.copy(
                                yaw = camera.yaw - dragAmount.x * 0.007f,
                                pitch = (camera.pitch + dragAmount.y * 0.006f).coerceIn(-1.35f, 1.45f)
                            )
                        }
                    }
                )
            }
            // Two-finger pinch-to-zoom & pan/orbit
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomFactor, _ ->
                    val nextDist = (camera.distance / zoomFactor.coerceAtLeast(0.5f)).coerceIn(6f, 120f)
                    val right = camera.rightVector()
                    val up = camera.cameraUpVector()
                    val panScale = camera.distance * 0.0018f
                    val nextTarget = camera.target - right * (pan.x * panScale) + up * (pan.y * panScale)
                    camera = camera.copy(distance = nextDist, target = nextTarget)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Ground Reference Grid
            val gridExtent = 32f
            val gridStep = 4f
            var coord = -gridExtent
            while (coord <= gridExtent) {
                val a1 = Viewport3DMath.worldToScreen(Vec3(coord, 0f, -gridExtent), camera, w, h)
                val a2 = Viewport3DMath.worldToScreen(Vec3(coord, 0f, gridExtent), camera, w, h)
                if (a1 != null && a2 != null) {
                    drawLine(Color(0x1CFFFFFF), a1.first, a2.first, strokeWidth = 1f)
                }

                val b1 = Viewport3DMath.worldToScreen(Vec3(-gridExtent, 0f, coord), camera, w, h)
                val b2 = Viewport3DMath.worldToScreen(Vec3(gridExtent, 0f, coord), camera, w, h)
                if (b1 != null && b2 != null) {
                    drawLine(Color(0x1CFFFFFF), b1.first, b2.first, strokeWidth = 1f)
                }
                coord += gridStep
            }

            // 2. World Origin Axes (X = Red, Y = Green, Z = Blue)
            drawWorldAxisSegment(Vec3(0f, 0.05f, 0f), Vec3(6f, 0.05f, 0f), Color(0xFFFF4D4F), camera, w, h)
            drawWorldAxisSegment(Vec3(0f, 0.05f, 0f), Vec3(0f, 6.05f, 0f), Color(0xFF52C41A), camera, w, h)
            drawWorldAxisSegment(Vec3(0f, 0.05f, 0f), Vec3(0f, 0.05f, 6f), Color(0xFF1890FF), camera, w, h)

            // 3. Render Terrain Cells if enabled
            if (terrain.enabled && terrain.cells.isNotEmpty()) {
                for (cell in terrain.cells) {
                    val wx = cell.gridX * terrain.cellSize
                    val wz = cell.gridZ * terrain.cellSize
                    val half = terrain.cellSize * 0.5f
                    val topY = cell.height.coerceAtLeast(0.2f)
                    val p0 = Viewport3DMath.worldToScreen(Vec3(wx - half, topY, wz - half), camera, w, h)
                    val p1 = Viewport3DMath.worldToScreen(Vec3(wx + half, topY, wz - half), camera, w, h)
                    val p2 = Viewport3DMath.worldToScreen(Vec3(wx + half, topY, wz + half), camera, w, h)
                    val p3 = Viewport3DMath.worldToScreen(Vec3(wx - half, topY, wz + half), camera, w, h)
                    if (p0 != null && p1 != null && p2 != null && p3 != null) {
                        val quadPath = Path().apply {
                            moveTo(p0.first.x, p0.first.y)
                            lineTo(p1.first.x, p1.first.y)
                            lineTo(p2.first.x, p2.first.y)
                            lineTo(p3.first.x, p3.first.y)
                            close()
                        }
                        val matColor = Color(cell.material.r, cell.material.g, cell.material.b).copy(alpha = 0.72f)
                        drawPath(quadPath, color = matColor)
                        drawPath(quadPath, color = Color.Black.copy(alpha = 0.2f), style = Stroke(width = 0.8f))
                    }
                }
            }

            // 4. Build & Depth-Sort 3D Parts
            val computedParts = spatialParts.mapNotNull { part ->
                val centerWorld = Vec3(part.position.x, part.position.y, part.position.z)
                val centerProj = Viewport3DMath.worldToScreen(centerWorld, camera, w, h) ?: return@mapNotNull null

                val faces = buildPartFaces(part)
                val projectedFaces = faces.mapNotNull { face ->
                    val pts = listOf(face.a, face.b, face.c, face.d).map { localPt ->
                        val rotated = Viewport3DMath.rotateEulerDegrees(localPt, part.orientation)
                        Viewport3DMath.worldToScreen(centerWorld + rotated, camera, w, h) ?: return@mapNotNull null
                    }
                    val avgDepth = pts.map { it.second }.average().toFloat()
                    Triple(pts.map { it.first }, avgDepth, face.shadeMultiplier)
                }.sortedByDescending { it.second }

                val screenRadius = projectedFaces.flatMap { it.first }
                    .maxOfOrNull { hypot((it.x - centerProj.first.x).toDouble(), (it.y - centerProj.first.y).toDouble()).toFloat() }
                    ?: 24f

                ProjectedBoxPart(
                    instance = part,
                    centerScreen = centerProj.first,
                    depth = centerProj.second,
                    screenRadius = screenRadius,
                    projectedFaces = projectedFaces
                )
            }.sortedByDescending { it.depth }

            projectedPartsCache = computedParts

            for (proj in computedParts) {
                val p = proj.instance
                val isSelected = p.id == selectedInstanceId
                val alpha = (1f - p.transparency).coerceIn(0.12f, 1f)
                val baseColor = Color(p.color.r, p.color.g, p.color.b)

                for ((screenPts, _, shade) in proj.projectedFaces) {
                    val shadedColor = baseColor.copy(
                        red = (baseColor.red * shade).coerceIn(0f, 1f),
                        green = (baseColor.green * shade).coerceIn(0f, 1f),
                        blue = (baseColor.blue * shade).coerceIn(0f, 1f),
                        alpha = alpha
                    )
                    val path = Path().apply {
                        moveTo(screenPts[0].x, screenPts[0].y)
                        for (i in 1 until screenPts.size) {
                            lineTo(screenPts[i].x, screenPts[i].y)
                        }
                        close()
                    }
                    drawPath(path, color = shadedColor)
                    drawPath(
                        path,
                        color = if (isSelected) StudioPalette.ElectricBlueGlow else Color.White.copy(alpha = 0.25f),
                        style = Stroke(width = if (isSelected) 2.6f else 1f)
                    )
                }
            }

            // 5. Render Transform Gizmo on Selected Part
            if (selectedPart != null && activeTool != TransformTool.SELECT) {
                val centerWorld = Vec3(selectedPart.position.x, selectedPart.position.y, selectedPart.position.z)
                val origin = Viewport3DMath.worldToScreen(centerWorld, camera, w, h)
                val xTip = Viewport3DMath.worldToScreen(centerWorld + Vec3(4.5f, 0f, 0f), camera, w, h)
                val yTip = Viewport3DMath.worldToScreen(centerWorld + Vec3(0f, 4.5f, 0f), camera, w, h)
                val zTip = Viewport3DMath.worldToScreen(centerWorld + Vec3(0f, 0f, 4.5f), camera, w, h)

                if (origin != null) {
                    val dirs = mutableMapOf<GizmoAxis, Offset>()
                    xTip?.let {
                        drawLine(Color(0xFFFF4D4F), origin.first, it.first, strokeWidth = 4.5f, cap = StrokeCap.Round)
                        drawCircle(Color(0xFFFF4D4F), radius = 8f, center = it.first)
                        val delta = it.first - origin.first
                        val len = hypot(delta.x.toDouble(), delta.y.toDouble()).toFloat().coerceAtLeast(1f)
                        dirs[GizmoAxis.X] = Offset(delta.x / len, delta.y / len)
                    }
                    yTip?.let {
                        drawLine(Color(0xFF52C41A), origin.first, it.first, strokeWidth = 4.5f, cap = StrokeCap.Round)
                        drawCircle(Color(0xFF52C41A), radius = 8f, center = it.first)
                        val delta = it.first - origin.first
                        val len = hypot(delta.x.toDouble(), delta.y.toDouble()).toFloat().coerceAtLeast(1f)
                        dirs[GizmoAxis.Y] = Offset(delta.x / len, delta.y / len)
                    }
                    zTip?.let {
                        drawLine(Color(0xFF1890FF), origin.first, it.first, strokeWidth = 4.5f, cap = StrokeCap.Round)
                        drawCircle(Color(0xFF1890FF), radius = 8f, center = it.first)
                        val delta = it.first - origin.first
                        val len = hypot(delta.x.toDouble(), delta.y.toDouble()).toFloat().coerceAtLeast(1f)
                        dirs[GizmoAxis.Z] = Offset(delta.x / len, delta.y / len)
                    }
                    axisScreenDirs = dirs
                }
            }
        }

        // Top Bar: Mode Switcher (Parts vs Terrain) + Transform Tools + Part Creation
        GlassPanel(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            cornerRadius = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = editorTab == EditorTab.PARTS,
                    onClick = { editorTab = EditorTab.PARTS },
                    label = { Text("Parts", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = editorTab == EditorTab.TERRAIN,
                    onClick = { editorTab = EditorTab.TERRAIN },
                    label = { Text("Terrain", fontSize = 11.sp) }
                )

                VerticalDivider(modifier = Modifier.height(24.dp))

                if (editorTab == EditorTab.PARTS) {
                    TransformTool.entries.forEach { tool ->
                        FilterChip(
                            selected = activeTool == tool,
                            onClick = { activeTool = tool },
                            label = { Text(tool.label, fontSize = 11.sp) }
                        )
                    }

                    FilledTonalButton(
                        onClick = { if (workspaceId.isNotEmpty()) onCreatePart(workspaceId, InstanceClass.Part) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Part", fontSize = 11.sp)
                    }

                    if (selectedPart != null) {
                        IconButton(
                            onClick = { onDuplicateInstance(selectedPart.id) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { onDeleteInstance(selectedPart.id) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioPalette.ErrorRed, modifier = Modifier.size(16.dp))
                        }
                    }
                } else {
                    // Terrain Controls
                    Button(
                        onClick = {
                            onUpdateTerrain?.invoke { current ->
                                if (!current.enabled || current.cells.isEmpty()) {
                                    StudioTerrain.generateFlat(material = selectedTerrainMaterial)
                                } else {
                                    current.copy(enabled = !current.enabled)
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (terrain.enabled) "Terrain: ON" else "Generate Terrain", fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateTerrain?.invoke { current ->
                                val base = if (current.cells.isEmpty()) StudioTerrain.generateFlat(material = selectedTerrainMaterial) else current
                                val updated = base.cells.map { cell ->
                                    val dist = hypot(
                                        (cell.gridX * base.cellSize - camera.target.x).toDouble(),
                                        (cell.gridZ * base.cellSize - camera.target.z).toDouble()
                                    )
                                    if (dist <= 7.0) {
                                        cell.copy(height = cell.height + brushHeightStep, material = selectedTerrainMaterial)
                                    } else cell
                                }
                                base.copy(enabled = true, cells = updated)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Raise +", fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateTerrain?.invoke { current ->
                                val updated = current.cells.map { cell ->
                                    val dist = hypot(
                                        (cell.gridX * current.cellSize - camera.target.x).toDouble(),
                                        (cell.gridZ * current.cellSize - camera.target.z).toDouble()
                                    )
                                    if (dist <= 7.0) {
                                        cell.copy(height = (cell.height - brushHeightStep).coerceAtLeast(-6f), material = selectedTerrainMaterial)
                                    } else cell
                                }
                                current.copy(enabled = true, cells = updated)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Lower -", fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateTerrain?.invoke { current ->
                                val updated = current.cells.map { cell ->
                                    val dist = hypot(
                                        (cell.gridX * current.cellSize - camera.target.x).toDouble(),
                                        (cell.gridZ * current.cellSize - camera.target.z).toDouble()
                                    )
                                    if (dist <= 8.0) cell.copy(material = selectedTerrainMaterial) else cell
                                }
                                current.copy(enabled = true, cells = updated)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Paint ${selectedTerrainMaterial.displayName}", fontSize = 11.sp)
                    }
                }

                IconButton(
                    onClick = { camera = OrbitCamera() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset Camera", modifier = Modifier.size(16.dp))
                }
            }
        }

        // Bottom Bar: Shape/Material quick-pick for selected Part OR Terrain Material swatches
        if (editorTab == EditorTab.PARTS && selectedPart != null) {
            GlassPanel(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                cornerRadius = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedPart.name,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StudioPalette.ElectricBlueGlow
                    )
                    listOf("Block", "Sphere", "Cylinder", "Wedge", "CornerWedge").forEach { shp ->
                        FilterChip(
                            selected = selectedPart.shape == shp,
                            onClick = { onTransformInstance(selectedPart.id) { it.copy(shape = shp) } },
                            label = { Text(shp, fontSize = 10.sp) }
                        )
                    }
                    listOf("X+" to 1f, "X-" to -1f, "Y+" to 1f, "Y-" to -1f, "Z+" to 1f, "Z-" to -1f).forEach { (tag, dir) ->
                        OutlinedButton(
                            onClick = {
                                val axis = when (tag.first()) {
                                    'X' -> GizmoAxis.X
                                    'Y' -> GizmoAxis.Y
                                    else -> GizmoAxis.Z
                                }
                                applyAxisDelta(axis, dir * 2f)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(tag, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else if (editorTab == EditorTab.TERRAIN) {
            GlassPanel(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                cornerRadius = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TerrainMaterial.entries.forEach { mat ->
                        val active = mat == selectedTerrainMaterial
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) StudioPalette.ElectricBlue.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { selectedTerrainMaterial = mat }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(mat.r, mat.g, mat.b))
                                    .border(1.dp, if (active) Color.White else Color.Transparent, CircleShape)
                            )
                            Text(mat.displayName, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawWorldAxisSegment(
    start: Vec3,
    end: Vec3,
    color: Color,
    camera: OrbitCamera,
    w: Float,
    h: Float
) {
    val p1 = Viewport3DMath.worldToScreen(start, camera, w, h) ?: return
    val p2 = Viewport3DMath.worldToScreen(end, camera, w, h) ?: return
    drawLine(color = color, start = p1.first, end = p2.first, strokeWidth = 2.5f)
}

private fun buildPartFaces(part: RobloxInstance): List<QuadFace> {
    val hx = (part.size.x * 0.5f).coerceAtLeast(0.25f)
    val hy = (part.size.y * 0.5f).coerceAtLeast(0.25f)
    val hz = (part.size.z * 0.5f).coerceAtLeast(0.25f)

    // For Wedge, taper top front edge toward +Z
    val topFrontInsetZ = if (part.shape == "Wedge") hz * 1.9f else 0f

    val p000 = Vec3(-hx, -hy, -hz)
    val p100 = Vec3(hx, -hy, -hz)
    val p110 = Vec3(hx, hy, -hz)
    val p010 = Vec3(-hx, hy, -hz)

    val p001 = Vec3(-hx, -hy, hz)
    val p101 = Vec3(hx, -hy, hz)
    val p111 = Vec3(hx, hy, hz - topFrontInsetZ)
    val p011 = Vec3(-hx, hy, hz - topFrontInsetZ)

    return listOf(
        QuadFace(p011, p111, p110, p010, 1.15f), // Top (brightest)
        QuadFace(p000, p100, p101, p001, 0.55f), // Bottom
        QuadFace(p001, p101, p111, p011, 0.95f), // Front
        QuadFace(p100, p000, p010, p110, 0.70f), // Back
        QuadFace(p101, p100, p110, p111, 0.85f), // Right
        QuadFace(p000, p001, p011, p010, 0.78f)  // Left
    )
}                    
