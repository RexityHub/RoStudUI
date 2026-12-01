package com.rexity.mobilestudio.feature.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.AiProviderConfig
import com.rexity.mobilestudio.core.model.AiTaskMode
import kotlinx.coroutines.launch

@Composable
fun AiAssistantPanel(
    config: AiProviderConfig,
    onUpdateConfig: (AiProviderConfig) -> Unit,
    activeScriptSource: String?,
    onInsertIntoActiveScript: (String) -> Unit,
    onCreateNewScriptWithCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var selectedMode by remember { mutableStateOf(AiTaskMode.GENERATE_SCRIPT) }
    var prompt by remember { mutableStateOf("") }
    var outputText by remember { mutableStateOf("Enter a prompt and tap Run to generate, explain, debug, or optimize Luau code.") }
    var isLoading by remember { mutableStateOf(false) }
    var showApiSettings by remember { mutableStateOf(false) }

    var endpointDraft by remember(config.endpointUrl) { mutableStateOf(config.endpointUrl) }
    var modelDraft by remember(config.model) { mutableStateOf(config.model) }
    var keyDraft by remember(config.apiKey) { mutableStateOf(config.apiKey) }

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
            Text("AI ASSISTANT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioPalette.ElectricBlueGlow)
            IconButton(onClick = { showApiSettings = !showApiSettings }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Key, contentDescription = "AI API Settings", tint = StudioPalette.TextPrimary)
            }
        }

        if (showApiSettings) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioPalette.DarkElevated)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("AI Endpoint Settings (Stored in runtime memory)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    label = { Text("Endpoint URL", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelDraft,
                    onValueChange = { modelDraft = it },
                    label = { Text("Model", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("API Key", fontSize = 11.sp) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onUpdateConfig(AiProviderConfig(endpointDraft, modelDraft, keyDraft))
                        showApiSettings = false
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Save Config", fontSize = 11.sp)
                }
            }
        }

        // Task Mode Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiTaskMode.entries.forEach { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode },
                    label = { Text(mode.title, fontSize = 11.sp) }
                )
            }
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            placeholder = { Text("e.g., Create a leaderboard script or coin collector...", fontSize = 12.sp) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val effectivePrompt = prompt.ifBlank { selectedMode.title }
                    isLoading = true
                    scope.launch {
                        val res = AiAssistantEngine.requestCompletion(config, selectedMode, effectivePrompt, activeScriptSource)
                        outputText = res.getOrElse { "Error: ${it.message}" }
                        isLoading = false
                    }
                },
                enabled = !isLoading
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isLoading) "Working..." else "Run", fontSize = 12.sp)
            }

            OutlinedButton(onClick = { onInsertIntoActiveScript(outputText) }) {
                Text("Insert to Tab", fontSize = 11.sp)
            }

            OutlinedButton(onClick = { onCreateNewScriptWithCode(outputText) }) {
                Text("New Script", fontSize = 11.sp)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(StudioPalette.DarkBg)
                .padding(8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = outputText,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = StudioPalette.TextPrimary
            )
        }
    }
}
