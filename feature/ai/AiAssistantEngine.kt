package com.rexity.mobilestudio.feature.ai

import com.rexity.mobilestudio.core.model.*
import com.rexity.mobilestudio.feature.editor.LuauSyntaxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ProjectValidator {

    fun validate(project: StudioProject): List<ConsoleEntry> {
        val logs = mutableListOf<ConsoleEntry>()
        val allInstances = mutableListOf<RobloxInstance>()

        fun walk(nodes: List<RobloxInstance>) {
            for (node in nodes) {
                allInstances.add(node)
                walk(node.children)
            }
        }
        walk(project.rootInstances)

        val hasSpawn = allInstances.any { it.className == InstanceClass.SpawnLocation }
        if (!hasSpawn) {
            logs.add(
                ConsoleEntry(
                    severity = LogSeverity.WARNING,
                    source = "ProjectValidator",
                    message = "No SpawnLocation found in place hierarchy; players may spawn at world origin."
                )
            )
        }

        val unanchoredParts = allInstances.filter {
            (it.className == InstanceClass.Part || it.className == InstanceClass.SpawnLocation) && !it.anchored
        }
        if (unanchoredParts.isNotEmpty()) {
            logs.add(
                ConsoleEntry(
                    severity = LogSeverity.INFO,
                    source = "ProjectValidator",
                    message = "${unanchoredParts.size} part(s) have Anchored = false."
                )
            )
        }

        val scripts = allInstances.filter { it.className.isScript }
        for (script in scripts) {
            val issues = LuauSyntaxEngine.validateLuau(script.source)
            for (issue in issues) {
                logs.add(
                    ConsoleEntry(
                        severity = if (issue.isError) LogSeverity.ERROR else LogSeverity.WARNING,
                        source = script.name,
                        message = "Line ${issue.line}: ${issue.message}"
                    )
                )
            }
        }

        if (logs.isEmpty()) {
            logs.add(
                ConsoleEntry(
                    severity = LogSeverity.INFO,
                    source = "ProjectValidator",
                    message = "Validation passed with 0 errors across ${scripts.size} script(s) and ${allInstances.size} instance(s)."
                )
            )
        }
        return logs
    }
}

object AiAssistantEngine {

    suspend fun requestCompletion(
        config: AiProviderConfig,
        mode: AiTaskMode,
        prompt: String,
        activeScriptSource: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank() || config.endpointUrl.isBlank()) {
            return@withContext Result.success(generateLocalFallback(mode, prompt, activeScriptSource))
        }

        runCatching {
            val url = URL(config.endpointUrl.trim())
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            val contextBlock = if (!activeScriptSource.isNullOrBlank()) {
                "\n\nCurrent Script Context:\n```luau\n$activeScriptSource\n```"
            } else {
                ""
            }

            val messages = JSONArray().apply {
                put(
                    JSONObject()
                        .put("role", "system")
                        .put("content", "You are an expert Roblox Luau developer and game architect. ${mode.systemHint}")
                )
                put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", "${mode.title}: $prompt$contextBlock")
                )
            }

            val payload = JSONObject()
                .put("model", config.model.trim().ifEmpty { "gpt-4o-mini" })
                .put("messages", messages)
                .put("temperature", 0.3)

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val responseCode = conn.responseCode
            val stream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val rawBody = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()

            if (responseCode !in 200..299) {
                error("API HTTP $responseCode: $rawBody")
            }

            val jsonResp = JSONObject(rawBody)
            val choices = jsonResp.optJSONArray("choices")
            val content = choices
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")

            if (content.isNullOrBlank()) error("Empty response from AI endpoint")
            content.trim()
        }.recoverCatching { err ->
            "${generateLocalFallback(mode, prompt, activeScriptSource)}\n\n-- [Note: Remote request failed (${err.message}); local template generated instead.]"
        }
    }

    fun generateLocalFallback(mode: AiTaskMode, prompt: String, activeScriptSource: String?): String {
        return when (mode) {
            AiTaskMode.GENERATE_UI -> """
                --!strict
                -- Generated Roblox UI Builder: $prompt
                local Players = game:GetService("Players")
                local playerGui = Players.LocalPlayer:WaitForChild("PlayerGui")

                local screenGui = Instance.new("ScreenGui")
                screenGui.Name = "GeneratedHud"
                screenGui.ResetOnSpawn = false
                screenGui.Parent = playerGui

                local container = Instance.new("Frame")
                container.Name = "MainPanel"
                container.Size = UDim2.fromOffset(320, 180)
                container.Position = UDim2.new(0.5, -160, 0.5, -90)
                container.BackgroundColor3 = Color3.fromRGB(24, 29, 38)
                container.BorderSizePixel = 0
                container.Parent = screenGui

                local title = Instance.new("TextLabel")
                title.Size = UDim2.new(1, -24, 0, 36)
                title.Position = UDim2.fromOffset(12, 12)
                title.BackgroundTransparency = 1
                title.TextColor3 = Color3.fromRGB(240, 246, 252)
                title.TextScaled = true
                title.Text = "$prompt"
                title.Parent = container
            """.trimIndent()

            AiTaskMode.EXPLAIN_SCRIPT -> {
                val lines = activeScriptSource?.lines()?.size ?: 0
                "Script Summary ($lines lines): Inspects services/instances, hooks Roblox events or loops, and executes server/client logic. Check connections and guard nil instances with WaitForChild/FindFirstChild."
            }

            AiTaskMode.DEBUG_FIX -> {
                val base = activeScriptSource ?: ""
                "--!strict\n-- Reviewed & guarded script for: $prompt\n$base"
            }

            AiTaskMode.OPTIMIZE -> {
                val base = activeScriptSource ?: ""
                "--!strict\n-- Cache services & reuse connections for: $prompt\nlocal RunService = game:GetService(\"RunService\")\n$base"
            }

            AiTaskMode.GAME_SYSTEM, AiTaskMode.GENERATE_SCRIPT -> """
                --!strict
                -- System: $prompt
                local ReplicatedStorage = game:GetService("ReplicatedStorage")
                local Players = game:GetService("Players")

                local SystemController = {}
                SystemController.__index = SystemController

                function SystemController.new()
                	return setmetatable({ Active = true }, SystemController)
                end

                function SystemController:Start()
                	Players.PlayerAdded:Connect(function(player: Player)
                		print("Initialized for", player.Name)
                	end)
                end

                local controller = SystemController.new()
                controller:Start()
            """.trimIndent()
        }
    }
}
