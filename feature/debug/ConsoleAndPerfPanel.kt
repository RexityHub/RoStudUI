package com.rexity.mobilestudio.feature.debug

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.ConsoleEntry
import com.rexity.mobilestudio.core.model.LogSeverity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MemorySnapshot(
    val appHeapMb: Long,
    val nativeHeapMb: Long,
    val availSystemMb: Long,
    val totalSystemMb: Long,
    val lowMemory: Boolean
)

private fun readMemorySnapshot(context: Context): MemorySnapshot {
    val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    actMgr.getMemoryInfo(memInfo)

    val runtime = Runtime.getRuntime()
    val usedJavaMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
    val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)

    return MemorySnapshot(
        appHeapMb = usedJavaMb,
        nativeHeapMb = nativeMb,
        availSystemMb = memInfo.availMem / (1024L * 1024L),
        totalSystemMb = memInfo.totalMem / (1024L * 1024L),
        lowMemory = memInfo.lowMemory
    )
}

@Composable
fun ConsoleAndPerfPanel(
    entries: List<ConsoleEntry>,
    onRunValidation: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var filterSeverity by remember { mutableStateOf<LogSeverity?>(null) }
    var memSnapshot by remember { mutableStateOf(readMemorySnapshot(context)) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LaunchedEffect(entries.size) {
        memSnapshot = readMemorySnapshot(context)
    }

    val filtered = remember(entries, filterSeverity) {
        filterSeverity?.let { sev -> entries.filter { it.severity == sev } } ?: entries
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPalette.DarkSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("OUTPUT & DIAGNOSTICS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.ElectricBlueGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onRunValidation()
                        memSnapshot = readMemorySnapshot(context)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Validate", fontSize = 11.sp)
                }
                IconButton(onClick = onClearLogs, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Console", tint = StudioPalette.TextSecondary)
                }
            }
        }

        // Performance & Memory Telemetry Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(StudioPalette.DarkElevated)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("JVM Heap: ${memSnapshot.appHeapMb} MB", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("Native: ${memSnapshot.nativeHeapMb} MB", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("Avail RAM: ${memSnapshot.availSystemMb}/${memSnapshot.totalSystemMb} MB", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text(
                text = if (memSnapshot.lowMemory) "LOW MEM" else "MEM OK",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (memSnapshot.lowMemory) StudioPalette.ErrorRed else StudioPalette.SuccessGreen
            )
        }

        // Severity Filter Chips
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = filterSeverity == null,
                onClick = { filterSeverity = null },
                label = { Text("All (${entries.size})", fontSize = 11.sp) }
            )
            LogSeverity.entries.forEach { sev ->
                val count = entries.count { it.severity == sev }
                FilterChip(
                    selected = filterSeverity == sev,
                    onClick = { filterSeverity = if (filterSeverity == sev) null else sev },
                    label = { Text("${sev.name} ($count)", fontSize = 11.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(StudioPalette.DarkBg)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(filtered, key = { it.id }) { entry ->
                val color = when (entry.severity) {
                    LogSeverity.INFO -> StudioPalette.TextPrimary
                    LogSeverity.WARNING -> StudioPalette.WarningAmber
                    LogSeverity.ERROR -> StudioPalette.ErrorRed
                }
                Text(
                    text = "[${timeFormatter.format(Date(entry.timestamp))}] [${entry.severity.name}] ${entry.source}: ${entry.message}",
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}
