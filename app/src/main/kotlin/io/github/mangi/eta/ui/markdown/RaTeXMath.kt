package io.github.mangi.eta.ui.markdown

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.viewinterop.AndroidView
import io.ratex.RaTeXView

/**
 * 用 RaTeX（纯 Rust 的 KaTeX 兼容引擎）渲染一段公式。
 *
 * 之前公式是当文本显示的：TexMathDelimiters 只把行内定界符归一成块定界符，
 * 交给 GFM 后仍然是等宽字符，矩阵、根号、分式全靠想象。
 *
 * 这里只做一次性渲染，不参与流式增量：调用方应当只在公式块闭合之后才用它，
 * 半截 LaTeX 交给渲染器只会得到错误占位。
 *
 * @param latex 单条公式的 LaTeX 源码，不含定界符
 * @param fontSize 基准字号（sp）
 * @param onError 渲染失败回调；失败时视图内部退化为错误占位，不影响消息其它部分
 */
@Composable
internal fun RaTeXMath(
    latex: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    onError: ((String) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val fontSizePx = remember(fontSize, density) { with(density) { fontSize.toPx() } }
    AndroidView(
        modifier = modifier.wrapContentWidth(),
        factory = { ctx -> RaTeXView(ctx) },
        update = { view ->
            view.fontSize = fontSizePx
            view.onError = { failure -> onError?.invoke(failure.message.orEmpty()) }
            if (view.latex != latex) view.latex = latex
        },
    )
}
