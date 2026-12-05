
/** 顶层包装：聊天代码块直接调用。 */
internal fun codeSyntaxHighlight(
    code: String,
    language: String?,
    palette: CodeHighlightPalette,
): androidx.compose.ui.text.AnnotatedString = CodeSyntaxHighlighter.highlight(code, language, palette)
