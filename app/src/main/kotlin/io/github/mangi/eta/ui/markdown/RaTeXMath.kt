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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.roundToInt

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
    // RaTeXView 的 fontSize 语义是「字号数值」，内部按密度自行换算。
    // 早先这里传的是 fp.toPx()，真机上公式被放大到约 2.75 倍、一屏放不下还压住别的行。
    val fontSizeValue = remember(fontSize) { fontSize.value }
    AndroidView(
        modifier = modifier.then(Modifier.fitWidthScale()),
        factory = { ctx -> RaTeXView(ctx) },
        update = { view ->
            view.fontSize = fontSizeValue
            view.onError = { failure -> onError?.invoke(failure.message.orEmpty()) }
            if (view.latex != latex) view.latex = latex
        },
    )
}

/**
 * 让公式按可用宽度等比缩小。
 *
 * RaTeXView 不提供 scale / fitWidth 参数，只能自己量：先按无约束测量拿到自然尺寸，
 * 超过可用宽度就按比例缩，并用 [TransformOrigin] 左上为原点放置。
 *
 * 缩放下限 [minScale] 是刻意的：矩阵、长推导这类公式无下限会缩成看不清的细线，
 * 宁可让它横向溢出、由调用方的 clipToBounds 截断（或外层横向滚动查看）。
 */
private fun Modifier.fitWidthScale(minScale: Float = 0.55f): Modifier = layout { measurable, constraints ->
    // 必须给有限宽再测量：宽度无界时 RaTeXView 算不出高度，返回 0，
    // 结果就是公式画到自己的边界之外、压住上面的代码块与下面的正文。
    val probeWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 1080
    val placeable = measurable.measure(Constraints(maxWidth = probeWidth))
    val naturalWidth = placeable.width.coerceAtLeast(1)
    val available = constraints.maxWidth
    val scale = if (available != Constraints.Infinity && naturalWidth > available) {
        (available.toFloat() / naturalWidth).coerceAtLeast(minScale)
    } else {
        1f
    }
    layout(
        width = (naturalWidth * scale).roundToInt(),
        height = (placeable.height * scale).roundToInt(),
    ) {
        placeable.placeRelativeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}
