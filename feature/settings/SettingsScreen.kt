package com.rexity.mobilestudio.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.GlassPanel
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.designsystem.StudioThemeMode
import com.rexity.mobilestudio.core.storage.StudioSettings
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    storageUsageMb: Double,
    onUpdateSettings: (StudioSettings) -> Unit,
    onBackupAllProjects: () -> Unit,
    onBack: () -> Unit
) {
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val accentOptions = listOf(
        0xFF2979FF to "Electric Blue",
        0xFF00B0FF to "Cyan Pulse",
        0xFF7C4DFF to "Violet",
        0xFF00E676 to "Emerald",
        0xFFFF6D00 to "Amber Orange"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        statusBanner?.let { msg ->
            Text(msg, color = StudioPalette.SuccessGreen, fontSize = 12.sp)
        }

        // Theme & Accent Section
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StudioPalette.ElectricBlueGlow)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                            label = { Text(mode.name, fontSize = 12.sp) }
                        )
                    }
                }

                Text("Accent Color", fontSize = 12.sp, color = StudioPalette.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    accentOptions.forEach { (hex, label) ->
                        val active = settings.accentHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) Color.White else StudioPalette.GlassBorderDark,
                                    shape = CircleShape
                                )
                                .clickable { onUpdateSettings(settings.copy(accentHex = hex)) }
                        )
                        if (active) {
                            Text(label, fontSize = 12.sp, color = StudioPalette.TextPrimary)
                        }
                    }
                }
            }
        }

        // Luau Editor & Autosave Section
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Luau Editor & Autosave", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StudioPalette.ElectricBlueGlow)

                Text("Editor Font Size: ${settings.editorFontSizeSp} sp", fontSize = 12.sp)
                Slider(
                    value = settings.editorFontSizeSp.toFloat(),
                    onValueChange = { onUpdateSettings(settings.copy(editorFontSizeSp = it.toInt())) },
                    valueRange = 11f..22f
                )

                Text("Autosave Delay: ${settings.autosaveIntervalSec}s", fontSize = 12.sp)
                Slider(
                    value = settings.autosaveIntervalSec.toFloat(),
                    onValueChange = { onUpdateSettings(settings.copy(autosaveIntervalSec = it.toInt().coerceAtLeast(1))) },
                    valueRange = 1f..10f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Indentation", fontSize = 13.sp)
                    Switch(
                        checked = settings.autoIndent,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoIndent = it)) }
                    )
                }
            }
        }

        // Storage & Backups Section
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Storage & Backups", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StudioPalette.ElectricBlueGlow)
                Text(
                    text = "Local Projects & Backups Size: ${String.format(Locale.US, "%.2f", storageUsageMb)} MB",
                    fontSize = 12.sp,
                    color = StudioPalette.TextSecondary
                )
                Button(
                    onClick = {
                        onBackupAllProjects()
                        statusBanner = "Created backups for all local projects."
                    }
                ) {
                    Text("Back Up All Projects", fontSize = 12.sp)
                }
            }
        }

        // About Section
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("About Mobile Studio", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StudioPalette.ElectricBlueGlow)
                Text("Mobile Studio — Roblox Development Environment", fontSize = 13.sp)
                Text("Version 1.0.0 • Jetpack Compose & Kotlin", fontSize = 12.sp, color = StudioPalette.TextSecondary)
                Text(
                    text = "Note: Direct Roblox live playtest execution is not bundled on Android; use .rbxlx export to open places in desktop Roblox Studio.",
                    fontSize = 11.sp,
                    color = StudioPalette.TextSecondary
                )
            }
        }
    }
}
