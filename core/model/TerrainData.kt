package com.rexity.mobilestudio.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TerrainMaterial(val displayName: String, val r: Int, val g: Int, val b: Int) {
    GRASS("Grass", 75, 151, 75),
    ROCK("Rock", 105, 102, 92),
    SAND("Sand", 215, 197, 154),
    SNOW("Snow", 232, 238, 245),
    MUD("Mud", 92, 67, 46),
    WATER("Water", 32, 118, 196)
}

@Serializable
data class TerrainCell(
    val gridX: Int,
    val gridZ: Int,
    val height: Float = 0f,
    val material: TerrainMaterial = TerrainMaterial.GRASS
)

@Serializable
data class StudioTerrain(
    val enabled: Boolean = false,
    val gridRadius: Int = 12, // covers (-12..12) in world units with step 2
    val cellSize: Float = 2f,
    val cells: List<TerrainCell> = emptyList()
) {
    companion object {
        fun generateFlat(radius: Int = 12, cellSize: Float = 2f, material: TerrainMaterial = TerrainMaterial.GRASS): StudioTerrain {
            val generated = buildList {
                for (x in -radius..radius) {
                    for (z in -radius..radius) {
                        add(TerrainCell(gridX = x, gridZ = z, height = 0f, material = material))
                    }
                }
            }
            return StudioTerrain(enabled = true, gridRadius = radius, cellSize = cellSize, cells = generated)
        }
    }
}
