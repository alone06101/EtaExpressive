package io.github.mangi.eta.ui.markdown

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.ratex.RaTeXSpan

/**
 * 行内公式专用渲染。
 *
 * 为什么不用 Compose 的 inlineContent：它的 InlineTextContent 要求占位符给**固定宽高**，
 * 而公式尺寸要渲染后才知道，硬填尺寸只会裁切或溢出。
 * 因此整段交给 Android TextView，把 RaTeXSpan（ReplacementSpan）插进去，尺寸由 span 自己报。
 *
 * 代价：这一小类段落不再走 Compose Text 的排版（不再有 reveal 动画）。
 * 只有「含行内公式且无链接」的段落会进这里，其余段落维持原样。
 */
@Composable
internal fun InlineMathText(
    text: String,
    ranges: List<IntRange>,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sp = style.fontSize.takeIf { it.isSp } ?: 16.sp
    // 与块级一致：实测 RaTeXSpan 渲染色高约为传入 px 的 2 倍，这里按半值传。
    val sizePx = with(density) { sp.toPx() } / 2f
    val argb = style.color.takeIf { it != Color.Unspecified }?.toArgb()

    val rendered by produceState<CharSequence?>(null, text, sizePx, argb) {
        val builder = SpannableStringBuilder(text)
        // 从后往前替换：这样前面公式的区间坐标不受后面替换影响。
        for (range in ranges.sortedByDescending { it.first }) {
            val latex = text.substring(range.first, range.last + 1)
                .trim()
                .removePrefix("$")
                .removeSuffix("$")
                .trim()
            if (latex.isEmpty()) continue
            val span = runCatching {
                if (argb != null) {
                    RaTeXSpan.create(context, latex, sizePx, color = argb, displayMode = false)
                } else {
                    RaTeXSpan.create(context, latex, sizePx, displayMode = false)
                }
            }.getOrNull() ?: continue
            val start = range.first
            builder.replace(start, range.last + 1, ZERO_WIDTH)
            builder.setSpan(span, start, start + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        value = builder
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextView(ctx).apply {
                setTextIsSelectable(true)
                includeFontPadding = false
                setLineSpacing(0f, 1.15f)
            }
        },
        update = { view ->
            view.text = rendered ?: text
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.value)
            if (argb != null) view.setTextColor(argb)
        },
    )
}

/**
 * 找出段落里成对的行内公式区间（含定界符）。
 *
 * 用字符类 [$] 而不是 \$：Kotlin 字符串里后者容易与模板语法纠缠；
 * 前后加否定断言，避免把块定界符 `$$` 误判成两个空的行内公式。
 */
private val InlineMathPattern =
    Regex("(?<![$])[$](?![$])([^$\\n]{1,300}?)(?<![$])[$](?![$])")

internal fun inlineMathRanges(text: String): List<IntRange> =
    InlineMathPattern.findAll(text)
        .map { it.range }
        .filter { range -> range.last > range.first + 1 }
        .toList()

/** 承载 ReplacementSpan 的零宽占位字符。 */
private const val ZERO_WIDTH = "\u200B"
