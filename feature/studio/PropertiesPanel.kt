package com.rexity.mobilestudio.feature.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.*

@Composable
fun PropertiesPanel(
    instance: RobloxInstance?,
    onUpdate: (String, (RobloxInstance) -> RobloxInstance) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(StudioPalette.DarkSurface)
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("PROPERTIES", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.TextSecondary)

        if (instance == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                Text("Select an instance to inspect", fontSize = 12.sp, color = StudioPalette.TextSecondary)
            }
            return@Column
        }

        // Data Category
        SectionHeader("Data")
        PropertyTextRow(
            label = "Name",
            value = instance.name,
            enabled = !InstanceTreeMutator.isProtectedService(instance.className)
        ) { newName ->
            onUpdate(instance.id) { it.copy(name = newName) }
        }
        ReadOnlyRow("ClassName", instance.className.name)

        // Spatial & Part Properties
        if (instance.className == InstanceClass.Part || instance.className == InstanceClass.SpawnLocation) {
            SectionHeader("Transform")
            Vector3Editor(
                label = "Position",
                value = instance.position,
                onChanged = { vec -> onUpdate(instance.id) { it.copy(position = vec) } }
            )
            Vector3Editor(
                label = "Orientation",
                value = instance.orientation,
                onChanged = { vec -> onUpdate(instance.id) { it.copy(orientation = vec) } }
            )
            Vector3Editor(
                label = "Size",
                value = instance.size,
                onChanged = { vec -> onUpdate(instance.id) { it.copy(size = vec) } }
            )

            SectionHeader("Appearance")
            MaterialDropdown(
                selected = instance.material,
                onSelected = { mat -> onUpdate(instance.id) { it.copy(material = mat) } }
            )
            ShapeDropdown(
                selected = instance.shape,
                onSelected = { shp -> onUpdate(instance.id) { it.copy(shape = shp) } }
            )
            ColorPaletteRow(
                current = instance.color,
                onColorPicked = { c -> onUpdate(instance.id) { it.copy(color = c) } }
            )
            SliderPropertyRow(
                label = "Transparency",
                value = instance.transparency,
                onValueChange = { v -> onUpdate(instance.id) { it.copy(transparency = v) } }
            )
            SliderPropertyRow(
                label = "Reflectance",
                value = instance.reflectance,
                onValueChange = { v -> onUpdate(instance.id) { it.copy(reflectance = v) } }
            )

            SectionHeader("Behavior")
            BoolPropertyRow(
                label = "Anchored",
                checked = instance.anchored,
                onCheckedChange = { b -> onUpdate(instance.id) { it.copy(anchored = b) } }
            )
            BoolPropertyRow(
                label = "CanCollide",
                checked = instance.canCollide,
                onCheckedChange = { b -> onUpdate(instance.id) { it.copy(canCollide = b) } }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = StudioPalette.ElectricBlueGlow,
        modifier = Modifier.padding(top = 4.dp)
    )
    HorizontalDivider(color = StudioPalette.GlassBorderDark)
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = StudioPalette.TextSecondary)
        Text(value, fontSize = 12.sp, color = StudioPalette.TextPrimary)
    }
}

@Composable
private fun PropertyTextRow(label: String, value: String, enabled: Boolean, onCommit: (String) -> Unit) {
    var draft by remember(value) { mutableStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 11.sp, color = StudioPalette.TextSecondary)
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                if (it.isNotBlank()) onCommit(it)
            },
            enabled = enabled,
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Vector3Editor(label: String, value: Vector3Data, onChanged: (Vector3Data) -> Unit) {
    var xStr by remember(value) { mutableStateOf(value.x.toString()) }
    var yStr by remember(value) { mutableStateOf(value.y.toString()) }
    var zStr by remember(value) { mutableStateOf(value.z.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, color = StudioPalette.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                Triple("X", xStr) { s: String -> xStr = s; s.toFloatOrNull()?.let { onChanged(value.copy(x = it)) } },
                Triple("Y", yStr) { s: String -> yStr = s; s.toFloatOrNull()?.let { onChanged(value.copy(y = it)) } },
                Triple("Z", zStr) { s: String -> zStr = s; s.toFloatOrNull()?.let { onChanged(value.copy(z = it)) } }
            ).forEach { (axis, text, handler) ->
                OutlinedTextField(
                    value = text,
                    onValueChange = handler,
                    label = { Text(axis, fontSize = 10.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BoolPropertyRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = StudioPalette.TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderPropertyRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = StudioPalette.TextSecondary)
            Text(String.format("%.2f", value), fontSize = 12.sp, color = StudioPalette.TextPrimary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = 0f..1f)
    }
}

@Composable
private fun MaterialDropdown(selected: String, onSelected: (String) -> Unit) {
    val materials = listOf("Plastic", "SmoothPlastic", "Neon", "Wood", "WoodPlanks", "Metal", "CorrodedMetal", "Glass", "Brick", "Cobblestone", "Grass", "Concrete")
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Material: $selected", fontSize = 12.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            materials.forEach { mat ->
                DropdownMenuItem(text = { Text(mat) }, onClick = { expanded = false; onSelected(mat) })
            }
        }
    }
}

@Composable
private fun ShapeDropdown(selected: String, onSelected: (String) -> Unit) {
    val shapes = listOf("Block", "Sphere", "Cylinder", "Wedge", "CornerWedge")
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Shape: $selected", fontSize = 12.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            shapes.forEach { shp ->
                DropdownMenuItem(text = { Text(shp) }, onClick = { expanded = false; onSelected(shp) })
            }
        }
    }
}

@Composable
private fun ColorPaletteRow(current: Color3Data, onColorPicked: (Color3Data) -> Unit) {
    val swatches = listOf(
        Color3Data(163, 162, 165), // Medium stone grey
        Color3Data(218, 133, 65),  // Bright orange
        Color3Data(196, 40, 28),   // Bright red
        Color3Data(13, 105, 172),  // Bright blue
        Color3Data(75, 151, 75),   // Bright green
        Color3Data(245, 205, 48),  // Bright yellow
        Color3Data(107, 50, 124),  // Bright violet
        Color3Data(27, 42, 53)     // Black
    )

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Color3 (${current.r}, ${current.g}, ${current.b})", fontSize = 11.sp, color = StudioPalette.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            swatches.forEach { swatch ->
                val isSelected = swatch == current
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(swatch.r, swatch.g, swatch.b))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color.White else StudioPalette.GlassBorderDark,
                            shape = CircleShape
                        )
                        .clickable { onColorPicked(swatch) }
                )
            }
        }
    }
}
