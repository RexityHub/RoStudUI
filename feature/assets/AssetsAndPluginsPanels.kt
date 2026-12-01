package com.rexity.mobilestudio.feature.assets

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.*
import java.io.File
import java.util.UUID

object AssetStorageHelper {
    fun importAsset(context: Context, projectId: String, kind: AssetKind, uri: Uri): Result<StudioAsset> = runCatching {
        val resolver = context.contentResolver
        var displayName = "asset_${UUID.randomUUID().toString().take(6)}"
        var fileSize = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) cursor.getString(nameIdx)?.let { if (it.isNotBlank()) displayName = it }
                if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
            }
        }

        val targetDir = File(context.filesDir, "projects/$projectId/assets/${kind.name.lowercase()}").apply { mkdirs() }
        val destFile = File(targetDir, displayName)
        resolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Could not open input stream for asset")

        val actualSize = if (fileSize > 0L) fileSize else destFile.length()
        val mime = resolver.getType(uri) ?: "application/octet-stream"

        StudioAsset(
            name = displayName,
            kind = kind,
            filePath = destFile.absolutePath,
            mimeType = mime,
            sizeBytes = actualSize
        )
    }
}

@Composable
fun AssetManagerPanel(
    projectId: String,
    assets: List<StudioAsset>,
    onAssetImported: (StudioAsset) -> Unit,
    onInsertAssetToWorkspace: (StudioAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedKind by remember { mutableStateOf<AssetKind?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var importKindForPicker by remember { mutableStateOf(AssetKind.MODEL) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val res = AssetStorageHelper.importAsset(context, projectId, importKindForPicker, uri)
            res.onSuccess {
                errorMsg = null
                onAssetImported(it)
            }.onFailure {
                errorMsg = it.message ?: "Import failed"
            }
        }
    }

    val visibleAssets = remember(assets, selectedKind, searchQuery) {
        assets.filter { asset ->
            val kindOk = selectedKind == null || asset.kind == selectedKind
            val q = searchQuery.trim().lowercase()
            val queryOk = q.isEmpty() || asset.name.lowercase().contains(q)
            kindOk && queryOk
        }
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
            Text("ASSET MANAGER", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.ElectricBlueGlow)
            Button(
                onClick = {
                    importKindForPicker = selectedKind ?: AssetKind.MODEL
                    pickerLauncher.launch(arrayOf("*/*"))
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import", fontSize = 11.sp)
            }
        }

        if (errorMsg != null) {
            Text(errorMsg.orEmpty(), color = StudioPalette.ErrorRed, fontSize = 11.sp)
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search assets...", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedKind == null,
                onClick = { selectedKind = null },
                label = { Text("All (${assets.size})", fontSize = 11.sp) }
            )
            AssetKind.entries.forEach { kind ->
                FilterChip(
                    selected = selectedKind == kind,
                    onClick = { selectedKind = if (selectedKind == kind) null else kind },
                    label = { Text(kind.label, fontSize = 11.sp) }
                )
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(visibleAssets, key = { it.id }) { asset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPalette.DarkElevated)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(asset.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                        Text(
                            text = "${asset.kind.label} • ${(asset.sizeBytes / 1024).coerceAtLeast(1)} KB",
                            fontSize = 11.sp,
                            color = StudioPalette.TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = { onInsertAssetToWorkspace(asset) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Insert", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PluginManagerPanel(
    plugins: List<StudioPlugin>,
    onSearchQueryChanged: (String) -> Unit,
    searchQuery: String,
    onToggleInstall: (String) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onExecutePlugin: (StudioPlugin) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPalette.DarkSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("PLUGIN MARKETPLACE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.ElectricBlueGlow)

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChanged,
            placeholder = { Text("Search studio plugins...", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plugins, key = { it.id }) { plugin ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPalette.DarkElevated)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${plugin.name} v${plugin.version}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("by ${plugin.author}", fontSize = 11.sp, color = StudioPalette.TextSecondary)
                        }
                        if (plugin.installed) {
                            Switch(
                                checked = plugin.enabled,
                                onCheckedChange = { onToggleEnabled(plugin.id) }
                            )
                        }
                    }

                    Text(plugin.description, fontSize = 12.sp, color = StudioPalette.TextPrimary)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onToggleInstall(plugin.id) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (plugin.installed) "Uninstall" else "Install", fontSize = 11.sp)
                        }

                        if (plugin.installed && plugin.enabled) {
                            OutlinedButton(
                                onClick = { onExecutePlugin(plugin) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Run Action", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
