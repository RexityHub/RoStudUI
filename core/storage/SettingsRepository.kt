package com.rexity.mobilestudio.core.storage

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.designsystem.StudioThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class StudioSettings(
    val themeMode: StudioThemeMode = StudioThemeMode.DARK,
    val accentHex: Long = 0xFF2979FF,
    val editorFontSizeSp: Int = 14,
    val autosaveIntervalSec: Int = 2,
    val showLineNumbers: Boolean = true,
    val autoIndent: Boolean = true
) {
    fun accentColor(): Color = Color(accentHex)
}

class SettingsRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("mobile_studio_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadSettings(): StudioSettings {
        val raw = prefs.getString("settings_json", null) ?: return StudioSettings()
        return runCatching { json.decodeFromString<StudioSettings>(raw) }.getOrDefault(StudioSettings())
    }

    fun saveSettings(settings: StudioSettings) {
        prefs.edit().putString("settings_json", json.encodeToString(settings)).apply()
    }

    fun computeStorageUsageMb(): Double {
        val baseDir = File(context.filesDir, "projects")
        val backupDir = File(context.filesDir, "backups")
        val totalBytes = dirSizeBytes(baseDir) + dirSizeBytes(backupDir)
        return totalBytes / (1024.0 * 1024.0)
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
