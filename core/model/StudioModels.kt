package com.rexity.mobilestudio.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class StudioProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val template: ProjectTemplate = ProjectTemplate.BASEPLATE,
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
    val sizeBytes: Long = 0L,
    val rootInstances: List<RobloxInstance> = defaultHierarchy(template),
    val terrain: StudioTerrain = StudioTerrain()
)

@Serializable
enum class ProjectTemplate(val displayName: String, val description: String) {
    BASEPLATE("Classic Baseplate", "SpawnLocation, Baseplate, and default Lighting."),
    OBBY("Obby Starter", "Checkpoints, kill-bricks, and stage progression script."),
    EMPTY("Empty World", "Clean DataModel services with no default parts."),
    UI_FRAMEWORK("UI Sandbox", "StarterGui ScreenGui with sample LocalScript controller.")
}

@Serializable
enum class InstanceClass(val iconTag: String, val isScript: Boolean = false) {
    Workspace("WSP"),
    Players("PLR"),
    ReplicatedStorage("REP"),
    ServerStorage("SRV"),
    ServerScriptService("SSS"),
    StarterGui("GUI"),
    StarterPack("PCK"),
    StarterPlayer("SPL"),
    Lighting("LGT"),
    SoundService("SND"),
    Folder("FLD"),
    Model("MDL"),
    Part("PRT"),
    SpawnLocation("SPW"),
    ScreenGui("SCR"),
    Frame("FRM"),
    TextLabel("TXT"),
    Script("LUA", isScript = true),
    LocalScript("LOC", isScript = true),
    ModuleScript("MOD", isScript = true)
}

@Serializable
data class Vector3Data(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f)

@Serializable
data class Color3Data(val r: Int = 163, val g: Int = 162, val b: Int = 165)

@Serializable
data class RobloxInstance(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val className: InstanceClass,
    val children: List<RobloxInstance> = emptyList(),
    // Spatial & Part Properties
    val position: Vector3Data = Vector3Data(0f, 0f, 0f),
    val orientation: Vector3Data = Vector3Data(0f, 0f, 0f),
    val size: Vector3Data = Vector3Data(4f, 1f, 2f),
    val anchored: Boolean = true,
    val canCollide: Boolean = true,
    val transparency: Float = 0f,
    val reflectance: Float = 0f,
    val color: Color3Data = Color3Data(),
    val material: String = "Plastic",
    val shape: String = "Block",
    // Script Source
    val source: String = ""
)

fun defaultHierarchy(template: ProjectTemplate): List<RobloxInstance> {
    val workspaceChildren = mutableListOf<RobloxInstance>()
    val sssChildren = mutableListOf<RobloxInstance>()

    if (template == ProjectTemplate.BASEPLATE || template == ProjectTemplate.OBBY) {
        workspaceChildren.add(
            RobloxInstance(
                name = "Baseplate",
                className = InstanceClass.Part,
                position = Vector3Data(0f, -8f, 0f),
                size = Vector3Data(512f, 16f, 512f),
                color = Color3Data(91, 93, 105),
                material = "SmoothPlastic"
            )
        )
        workspaceChildren.add(
            RobloxInstance(
                name = "SpawnLocation",
                className = InstanceClass.SpawnLocation,
                position = Vector3Data(0f, 0.5f, 0f),
                size = Vector3Data(12f, 1f, 12f),
                color = Color3Data(163, 162, 165)
            )
        )
    }

    sssChildren.add(
        RobloxInstance(
            name = "GameManager",
            className = InstanceClass.Script,
            source = """
                --!strict
                local Players = game:GetService("Players")
                local ReplicatedStorage = game:GetService("ReplicatedStorage")

                Players.PlayerAdded:Connect(function(player: Player)
                	print(`{player.Name} joined the experience!`)
                end)
            """.trimIndent()
        )
    )

    return listOf(
        RobloxInstance(name = "Workspace", className = InstanceClass.Workspace, children = workspaceChildren),
        RobloxInstance(name = "Players", className = InstanceClass.Players),
        RobloxInstance(name = "Lighting", className = InstanceClass.Lighting),
        RobloxInstance(name = "ReplicatedStorage", className = InstanceClass.ReplicatedStorage),
        RobloxInstance(name = "ServerScriptService", className = InstanceClass.ServerScriptService, children = sssChildren),
        RobloxInstance(name = "ServerStorage", className = InstanceClass.ServerStorage),
        RobloxInstance(name = "StarterGui", className = InstanceClass.StarterGui),
        RobloxInstance(name = "StarterPack", className = InstanceClass.StarterPack),
        RobloxInstance(name = "StarterPlayer", className = InstanceClass.StarterPlayer),
        RobloxInstance(name = "SoundService", className = InstanceClass.SoundService)
    )
}
