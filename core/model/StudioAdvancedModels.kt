package com.rexity.mobilestudio.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class LogSeverity { INFO, WARNING, ERROR }

@Serializable
data class ConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val severity: LogSeverity,
    val source: String,
    val message: String
)

@Serializable
enum class AssetKind(val label: String, val targetClass: InstanceClass) {
    MODEL("Models", InstanceClass.Model),
    IMAGE("Images", InstanceClass.ScreenGui),
    AUDIO("Audio", InstanceClass.SoundService),
    TEXTURE("Textures", InstanceClass.Part)
}

@Serializable
data class StudioAsset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: AssetKind,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long
)

@Serializable
enum class PluginActionType {
    INSERT_OBBY_CHECKPOINT,
    RUN_PROJECT_AUDIT
}

@Serializable
data class StudioPlugin(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val description: String,
    val actionType: PluginActionType,
    val installed: Boolean = false,
    val enabled: Boolean = false
)

@Serializable
data class AiProviderConfig(
    val endpointUrl: String = "https://api.openai.com/v1/chat/completions",
    val model: String = "gpt-4o-mini",
    val apiKey: String = ""
)

enum class AiTaskMode(val title: String, val systemHint: String) {
    GENERATE_SCRIPT("Generate Script", "Write clean, strictly typed Roblox Luau code."),
    EXPLAIN_SCRIPT("Explain Code", "Explain what the Luau script and Roblox APIs do step by step."),
    DEBUG_FIX("Debug & Fix", "Find bugs, logic flaws, or Roblox API misuse and provide fixed Luau code."),
    OPTIMIZE("Optimize", "Optimize Luau performance, connections, and memory usage."),
    GENERATE_UI("Generate UI", "Generate Luau code that constructs a Roblox ScreenGui/Frame hierarchy."),
    GAME_SYSTEM("Game System", "Design and write a modular Roblox server/client/module system.")
}
