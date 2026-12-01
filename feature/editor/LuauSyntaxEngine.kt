package com.rexity.mobilestudio.feature.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

object LuauSyntaxEngine {

    val keywords = setOf(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function",
        "if", "in", "local", "nil", "not", "or", "repeat", "return", "then",
        "true", "until", "while", "continue", "export", "type"
    )

    val robloxGlobals = setOf(
        "game", "workspace", "script", "plugin", "task", "math", "string", "table",
        "os", "debug", "coroutine", "utf8", "bit32", "Vector3", "Vector2", "CFrame",
        "Color3", "UDim2", "UDim", "Instance", "Enum", "Ray", "Region3", "TweenInfo",
        "NumberRange", "NumberSequence", "ColorSequence", "print", "warn", "error",
        "require", "typeof", "pcall", "xpcall", "pairs", "ipairs", "next", "select"
    )

    val autocompleteDictionary: List<CompletionItem> = listOf(
        CompletionItem("game:GetService(\"\")", "Method", "Retrieve a Roblox singleton service"),
        CompletionItem("Instance.new(\"\")", "Constructor", "Instantiate a new Roblox object"),
        CompletionItem("task.wait()", "Function", "Yield current thread without throttling"),
        CompletionItem("task.spawn(function()\n\t\nend)", "Function", "Run function immediately on new thread"),
        CompletionItem("Players.PlayerAdded:Connect(function(player)\n\t\nend)", "Event", "Fires when a player enters the server"),
        CompletionItem("Vector3.new(0, 0, 0)", "Type", "3D spatial vector"),
        CompletionItem("CFrame.new(0, 0, 0)", "Type", "Coordinate frame position & rotation"),
        CompletionItem("Color3.fromRGB(255, 255, 255)", "Type", "RGB color constructor"),
        CompletionItem("local ", "Keyword", "Declare a block-scoped variable"),
        CompletionItem("function ", "Keyword", "Define a Luau function"),
        CompletionItem("--!strict", "Directive", "Enable strict Luau typechecking")
    )

    data class CompletionItem(val insertText: String, val kind: String, val detail: String)

    data class SyntaxDiagnostic(val line: Int, val message: String, val isError: Boolean)

    fun validateLuau(source: String): List<SyntaxDiagnostic> {
        val diagnostics = mutableListOf<SyntaxDiagnostic>()
        val lines = source.lines()
        var blockDepth = 0
        var parenDepth = 0

        lines.forEachIndexed { index, rawLine ->
            val lineNum = index + 1
            val trimmed = rawLine.substringBefore("--").trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            // Count block openers vs closers
            val tokens = trimmed.split(Regex("[^A-Za-z0-9_]+"))
            tokens.forEach { tok ->
                if (tok in setOf("function", "if", "for", "while", "repeat")) blockDepth++
                if (tok in setOf("end", "until")) blockDepth--
            }
            if (blockDepth < 0) {
                diagnostics.add(SyntaxDiagnostic(lineNum, "Unexpected 'end' or 'until' without matching block", true))
                blockDepth = 0
            }

            parenDepth += trimmed.count { it == '(' } - trimmed.count { it == ')' }
            if (parenDepth < 0) {
                diagnostics.add(SyntaxDiagnostic(lineNum, "Unmatched closing parenthesis ')'", true))
                parenDepth = 0
            }
        }

        if (blockDepth > 0) {
            diagnostics.add(SyntaxDiagnostic(lines.size, "Missing $blockDepth 'end' statement(s) before EOF", true))
        }
        if (parenDepth > 0) {
            diagnostics.add(SyntaxDiagnostic(lines.size, "Unclosed '(' parenthesis", true))
        }
        return diagnostics
    }

    fun highlight(code: String): AnnotatedString = buildAnnotatedString {
        append(code)

        val commentRegex = Regex("--\\[\\[[\\s\\S]*?\\]\\]|--.*")
        val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'|`([^`\\\\]|\\\\.)*`")
        val numberRegex = Regex("\\b(0x[0-9a-fA-F]+|0b[01]+|\\d+(\\.\\d+)?([eE][+-]?\\d+)?)\\b")
        val wordRegex = Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b")

        wordRegex.findAll(code).forEach { match ->
            val word = match.value
            when {
                word in keywords -> addStyle(
                    SpanStyle(color = Color(0xFFFF7B72), fontWeight = FontWeight.SemiBold),
                    match.range.first,
                    match.range.last + 1
                )
                word in robloxGlobals -> addStyle(
                    SpanStyle(color = Color(0xFF79C0FF)),
                    match.range.first,
                    match.range.last + 1
                )
            }
        }

        numberRegex.findAll(code).forEach { match ->
            addStyle(SpanStyle(color = Color(0xFFA5D6FF)), match.range.first, match.range.last + 1)
        }

        stringRegex.findAll(code).forEach { match ->
            addStyle(SpanStyle(color = Color(0xFFA5D6FF)), match.range.first, match.range.last + 1)
        }

        commentRegex.findAll(code).forEach { match ->
            addStyle(SpanStyle(color = Color(0xFF8B949E)), match.range.first, match.range.last + 1)
        }
    }

    val visualTransformation = VisualTransformation { text ->
        TransformedText(highlight(text.text), OffsetMapping.Identity)
    }
}
