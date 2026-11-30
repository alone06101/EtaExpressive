package io.github.mangi.eta.ui.markdown

import android.widget.TextView
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.viewinterop.AndroidView
import io.ratex.RaTeXSpan
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import android.text.Spannable
import android.text.SpannableStringBuilder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 用 RaTeX（纯 Rust 的 KaTeX 兼容引擎）渲染一段公式。
 *
 * 这里刻意用 [RaTeXSpan] + [TextView]，而不是 RaTeXView：真机上 RaTeXView 的
 * onMeasure 返回 0，Compose 拿不到高度，公式就画到自己的边界之外、压住上下内容
 * （先试过 clipToBounds 与有限宽测量，都治不了「高度恒为 0」）。
 * TextView 能按 span 正确测量，Compose 布局随之正常。
 *
 * 单行、按需横向滚动：公式换行会破坏结构，宁可让调用方横向滑动。
 */
@Composable
internal fun RaTeXMath(
    latex: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    displayMode: Boolean = true,
    onError: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // 实测（小米 diting，density 2.75）：传 px 时渲染出的字高约为期望的 2 倍，
    // 这里按半值传入贴近正文字号；如果换机型后明显偏大/偏小，调整这个系数即可。
    val fontSizePx = remember(fontSize, density) { with(density) { fontSize.toPx() } / 2f }
    // RaTeXSpan 是 ReplacementSpan（不是 CharSequence），必须挂在一个占位字符上，
    // 由 TextView 在绘制时替换成公式位图；create 又是 suspend，只能在协程里渲染。
    val span by produceState<CharSequence?>(initialValue = null, latex, fontSizePx, color, displayMode) {
        val argb = color.takeIf { it != Color.Unspecified }?.toArgb()
        value = runCatching {
            // color 跟随主题（暗色模式不会出现黑公式）；displayMode 让块公式按
            // 独立成行渲染，分式的上下结构才不会挤在一起。
            val rendered = if (argb != null) {
                RaTeXSpan.create(context, latex, fontSizePx, color = argb, displayMode = displayMode)
            } else {
                RaTeXSpan.create(context, latex, fontSizePx, displayMode = displayMode)
            }
            SpannableStringBuilder(ZERO_WIDTH).apply {
                setSpan(rendered, 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
            .onFailure { onError?.invoke(it.message.orEmpty()) }
            .getOrNull()
    }
    AndroidView(
        modifier = modifier.wrapContentWidth(),
        factory = { ctx ->
            TextView(ctx).apply {
                setHorizontallyScrolling(true)
                maxLines = 1
                includeFontPadding = false
            }
        },
        update = { view ->
            // 渲染失败时退回源码，至少不丢内容。
            view.text = span ?: latex
        },
    )
}

/** 承载 ReplacementSpan 的零宽占位字符。 */
private const val ZERO_WIDTH = "\u200B"
