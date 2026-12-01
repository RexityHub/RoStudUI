package com.rexity.mobilestudio.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexity.mobilestudio.core.designsystem.GlassPanel
import com.rexity.mobilestudio.core.designsystem.StudioPalette
import com.rexity.mobilestudio.core.model.RobloxInstance

@Composable
fun LuauEditorPane(
    openScripts: List<RobloxInstance>,
    activeScriptId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onSourceChanged: (scriptId: String, newSource: String) -> Unit
) {
    val activeScript = openScripts.find { it.id == activeScriptId } ?: openScripts.firstOrNull()
    val clipboard = LocalClipboardManager.current

    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var fontSizeSp by remember { mutableIntStateOf(14) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        // 1. Multi-Script Tab Bar + Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioPalette.DarkSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                openScripts.forEach { script ->
                    val selected = script.id == activeScript?.id
                    Surface(
                        color = if (selected) StudioPalette.ElectricBlue.copy(alpha = 0.22f) else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onSelectTab(script.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "[${script.className.iconTag}]",
                                color = StudioPalette.ElectricBlueGlow,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = script.name,
                                color = if (selected) Color.White else StudioPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close tab",
                                tint = StudioPalette.TextSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onCloseTab(script.id) }
                            )
                        }
                    }
                }
            }

            IconButton(onClick = { showFindReplace = !showFindReplace }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Search, contentDescription = "Find & Replace", tint = StudioPalette.TextPrimary)
            }
            IconButton(
                onClick = { activeScript?.let { clipboard.setText(AnnotatedString(it.source)) } },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Script", tint = StudioPalette.TextPrimary)
            }
            IconButton(onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(22) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ZoomIn, contentDescription = "Increase Font", tint = StudioPalette.TextPrimary)
            }
        }

        // 2. Find & Replace Bar
        if (showFindReplace && activeScript != null) {
            GlassPanel(modifier = Modifier.fillMaxWidth().padding(6.dp), cornerRadius = 8.dp) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = { findQuery = it },
                        placeholder = { Text("Find", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = { Text("Replace", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (findQuery.isNotEmpty()) {
                            onSourceChanged(activeScript.id, activeScript.source.replace(findQuery, replaceQuery))
                        }
                    }) {
                        Text("Replace All", fontSize = 12.sp)
                    }
                }
            }
        }

        if (activeScript == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select a Script, LocalScript, or ModuleScript from Explorer", color = StudioPalette.TextSecondary)
            }
            return@Column
        }

        var textFieldValue by remember(activeScript.id) {
            mutableStateOf(TextFieldValue(text = activeScript.source))
        }

        // Sync external source updates (e.g. Replace All)
        LaunchedEffect(activeScript.source) {
            if (textFieldValue.text != activeScript.source) {
                textFieldValue = textFieldValue.copy(text = activeScript.source)
            }
        }

        val diagnostics = remember(textFieldValue.text) {
            LuauSyntaxEngine.validateLuau(textFieldValue.text)
        }
        val lines = remember(textFieldValue.text) { textFieldValue.text.lines() }
        val verticalScroll = rememberScrollState()
        val horizontalScroll = rememberScrollState()

        // 3. Code Area with Gutter Line Numbers
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(verticalScroll)
        ) {
            // Line Number Gutter
            Column(
                modifier = Modifier
                    .background(Color(0xFF0F131A))
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.End
            ) {
                lines.forEachIndexed { idx, _ ->
                    val hasError = diagnostics.any { it.line == idx + 1 }
                    Text(
                        text = "${idx + 1}",
                        color = if (hasError) StudioPalette.ErrorRed else StudioPalette.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp + 6).sp
                    )
                }
            }

            // Luau Text Editor
            BasicTextField(
                value = textFieldValue,
                onValueChange = { updated ->
                    // Auto-indent on newline
                    val newText = if (
                        updated.text.length == textFieldValue.text.length + 1 &&
                        updated.selection.start > 0 &&
                        updated.text[updated.selection.start - 1] == '\n'
                    ) {
                        val beforeCursor = updated.text.substring(0, updated.selection.start - 1)
                        val prevLine = beforeCursor.substringAfterLast('\n')
                        val leadingTabs = prevLine.takeWhile { it == '\t' || it == ' ' }
                        val extraTab = if (prevLine.trimEnd().endsWith("then") ||
                            prevLine.trimEnd().endsWith("do") ||
                            prevLine.trimEnd().contains("function(")
                        ) "\t" else ""
                        val indent = leadingTabs + extraTab
                        val inserted = updated.text.substring(0, updated.selection.start) +
                            indent + updated.text.substring(updated.selection.start)
                        textFieldValue = TextFieldValue(
                            text = inserted,
                            selection = TextRange(updated.selection.start + indent.length)
                        )
                        inserted
                    } else {
                        textFieldValue = updated
                        updated.text
                    }
                    onSourceChanged(activeScript.id, newText)
                },
                visualTransformation = LuauSyntaxEngine.visualTransformation,
                cursorBrush = SolidColor(StudioPalette.ElectricBlue),
                textStyle = TextStyle(
                    color = StudioPalette.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 6).sp
                ),
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
                    .padding(12.dp)
                    .defaultMinSize(minHeight = 360.dp)
            )
        }

        // 4. Diagnostics Banner
        if (diagnostics.isNotEmpty()) {
            val first = diagnostics.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioPalette.ErrorRed.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StudioPalette.ErrorRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Line ${first.line}: ${first.message}", color = StudioPalette.ErrorRed, fontSize = 12.sp)
            }
        }

        // 5. Autocomplete + Mobile Coding Symbol Toolbar
        Column(modifier = Modifier.fillMaxWidth().background(StudioPalette.DarkSurface)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LuauSyntaxEngine.autocompleteDictionary.take(6).forEach { item ->
                    AssistChip(
                        onClick = {
                            val pos = textFieldValue.selection.start.coerceIn(0, textFieldValue.text.length)
                            val nextText = textFieldValue.text.substring(0, pos) +
                                item.insertText + textFieldValue.text.substring(pos)
                            textFieldValue = TextFieldValue(
                                text = nextText,
                                selection = TextRange(pos + item.insertText.length)
                            )
                            onSourceChanged(activeScript.id, nextText)
                        },
                        label = { Text(item.insertText.substringBefore('\n'), fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val quickSymbols = listOf("TAB", "(", ")", "{", "}", "[", "]", ":", "=", "==", "~=", "\"", "--", "end")
                quickSymbols.forEach { sym ->
                    FilledTonalButton(
                        onClick = {
                            val token = if (sym == "TAB") "\t" else sym
                            val pos = textFieldValue.selection.start.coerceIn(0, textFieldValue.text.length)
                            val nextText = textFieldValue.text.substring(0, pos) + token + textFieldValue.text.substring(pos)
                            textFieldValue = TextFieldValue(
                                text = nextText,
                                selection = TextRange(pos + token.length)
                            )
                            onSourceChanged(activeScript.id, nextText)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(sym, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
