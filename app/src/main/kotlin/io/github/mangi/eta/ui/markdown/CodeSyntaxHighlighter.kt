package io.github.mangi.eta.ui.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** 代码块配色；由调用方从主题取色，保持与界面一致。 */
internal data class CodeHighlightPalette(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val type: Color,
)

/**
 * 轻量词法着色：只做「注释 / 字符串 / 数字 / 关键字 / 类型名」五类。
 *
 * 不引入完整语法解析器：手机上的代码块通常不长，五类着色已能显著提高可读性，
 * 且没有额外依赖与体积成本。未识别的语言只做注释/字符串/数字。
 */
internal object CodeSyntaxHighlighter {
    private data class Rule(val regex: Regex, val colorOf: (CodeHighlightPalette) -> Color)

    private val COMMENT = Rule(Regex("(?m)(//[^\\n]*|/\\*[\\s\\S]*?\\*/|#[^\\n]*|--[^\\n]*)")) { it.comment }

    private val STRING = Rule(
        Regex(
            "(?s)(\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''" +
                "|\"(?:\\\\.|[^\"\\\\])*\"" +
                "|'(?:\\\\.|[^'\\\\])*'" +
                "|`[^`]*`)",
        ),
    ) { it.string }

    private val NUMBER = Rule(
        Regex("(?<![\\w.])(0[xX][0-9a-fA-F]+|\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)(?![\\w.])"),
    ) { it.number }

    private val KEYWORDS = mapOf(
        "kotlin" to setOf(
            "package", "import", "fun", "val", "var", "class", "object", "interface", "data", "sealed",
            "enum", "if", "else", "when", "for", "while", "return", "try", "catch", "finally", "throw",
            "is", "in", "as", "null", "true", "false", "override", "private", "public", "internal",
            "suspend", "inline", "companion", "init", "by", "where", "lateinit", "const", "typealias",
        ),
        "java" to setOf(
            "package", "import", "class", "interface", "enum", "extends", "implements", "public", "private",
            "protected", "static", "final", "void", "int", "long", "double", "float", "boolean", "char",
            "if", "else", "for", "while", "switch", "case", "return", "try", "catch", "finally", "throw",
            "new", "null", "true", "false", "this", "super", "record", "var",
        ),
        "python" to setOf(
            "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while", "return", "yield",
            "try", "except", "finally", "raise", "with", "lambda", "None", "True", "False", "and", "or",
            "not", "in", "is", "global", "nonlocal", "async", "await", "pass", "break", "continue",
        ),
        "javascript" to setOf(
            "const", "let", "var", "function", "class", "extends", "import", "export", "default", "if",
            "else", "for", "while", "return", "try", "catch", "finally", "throw", "new", "null",
            "undefined", "true", "false", "async", "await", "of", "in", "typeof", "instanceof", "this",
        ),
        "typescript" to setOf(
            "const", "let", "var", "function", "class", "interface", "type", "enum", "extends", "implements",
            "import", "export", "default", "if", "else", "for", "while", "return", "try", "catch", "throw",
            "new", "null", "undefined", "true", "false", "async", "await", "readonly", "public", "private",
        ),
        "shell" to setOf(
            "if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac", "function",
            "return", "export", "local", "readonly", "source", "shift", "exit", "set", "unset",
        ),
        "sql" to setOf(
            "SELECT", "FROM", "WHERE", "JOIN", "LEFT", "RIGHT", "INNER", "OUTER", "ON", "GROUP", "BY",
            "ORDER", "LIMIT", "OFFSET", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE",
            "TABLE", "INDEX", "ALTER", "DROP", "AND", "OR", "NOT", "NULL", "AS", "DISTINCT", "HAVING",
        ),
        "json" to setOf("true", "false", "null"),
    )

    private val ALIASES = mapOf(
        "kt" to "kotlin", "kts" to "kotlin", "py" to "python", "js" to "javascript",
        "jsx" to "javascript", "ts" to "typescript", "tsx" to "typescript",
        "sh" to "shell", "bash" to "shell", "zsh" to "shell", "console" to "shell",
        "mysql" to "sql", "postgres" to "sql", "sqlite" to "sql",
    )

    fun highlight(code: String, language: String?, palette: CodeHighlightPalette): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val normalized = language?.trim()?.lowercase().orEmpty()
        val lang = ALIASES[normalized] ?: normalized
        val occupied = BooleanArray(code.length)
        val spans = ArrayList<Triple<Int, Int, Color>>()

        fun mark(rule: Rule) {
            rule.regex.findAll(code).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                if (start < 0 || end > code.length) return@forEach
                if ((start until end).any { occupied[it] }) return@forEach
                for (i in start until end) occupied[i] = true
                spans += Triple(start, end, rule.colorOf(palette))
            }
        }

        mark(STRING)
        mark(COMMENT)
        mark(NUMBER)

        val keywords = KEYWORDS[lang]
        if (keywords != null) {
            val pattern = Regex(
                "(?<![\\w])(?:" + keywords.joinToString("|") { Regex.escape(it) } + ")(?![\\w])",
            )
            pattern.findAll(code).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                if ((start until end).any { occupied[it] }) return@forEach
                for (i in start until end) occupied[i] = true
                spans += Triple(start, end, palette.keyword)
            }
        }

        Regex("(?<![\\w])[A-Z][A-Za-z0-9_]{2,}").findAll(code).forEach { match ->
            val start = match.range.first
            val end = match.range.last + 1
            if ((start until end).any { occupied[it] }) return@forEach
            for (i in start until end) occupied[i] = true
            spans += Triple(start, end, palette.type)
        }

        if (spans.isEmpty()) return AnnotatedString(code)
        spans.sortBy { it.first }
        return buildAnnotatedString {
            var cursor = 0
            spans.forEach { (start, end, color) ->
                if (start > cursor) append(code.substring(cursor, start))
                pushStyle(SpanStyle(color = color))
                append(code.substring(start, end))
                pop()
                cursor = end
            }
            if (cursor < code.length) append(code.substring(cursor))
        }
    }
}

/** 顶层包装：聊天代码块直接调用。 */
internal fun codeSyntaxHighlight(
    code: String,
    language: String?,
    palette: CodeHighlightPalette,
): AnnotatedString = CodeSyntaxHighlighter.highlight(code, language, palette)

/**
 * 高对比语法色板。
 *
 * 之前直接用主题的 primary/secondary：在浅绿这类动态色主题下与正文色几乎一致，
 * 肉眼看起来跟没上色一样。这里改用固定的语法配色，深色底另配一套亮版。
 */
internal fun codePaletteFor(darkTheme: Boolean): CodeHighlightPalette = if (darkTheme) {
    CodeHighlightPalette(
        keyword = Color(0xFFFF7B72),
        string = Color(0xFF7EE787),
        comment = Color(0xFF8B949E),
        number = Color(0xFF79C0FF),
        type = Color(0xFFD2A8FF),
    )
} else {
    CodeHighlightPalette(
        keyword = Color(0xFFC7254E),
        string = Color(0xFF22863A),
        comment = Color(0xFF6A737D),
        number = Color(0xFF005CC5),
        type = Color(0xFF6F42C1),
    )
}
