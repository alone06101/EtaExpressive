package io.github.mangi.eta.ui.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.systemGestureExclusion

/**
 * 消息内原生图表：折线（按住/拖动看读数）、柱状、环形。
 *
 * 数据来自 ```chart 代码块的 JSON，缺字段时静默降级成「无法解析」提示，
 * 不抛异常、不影响同一消息里其它块渲染。
 */
@Composable
internal fun ChatChartBlock(raw: String, modifier: Modifier = Modifier) {
    val spec = remember(raw) { ChartSpec.parse(raw) }
    if (spec == null) {
        ChartUnavailable(modifier)
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 图表区域排除系统侧滑返回：否则从图左侧按住往右滑会先把会话列表滑出来，
            // 游标根本轮不到。范围只限这张图，别处仍可正常侧滑返回。
            .systemGestureExclusion()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        spec.title?.let { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        when (spec) {
            is ChartSpec.Line -> LineChart(spec, primary, secondary, grid, labelColor)
            is ChartSpec.Bar -> BarChart(spec, primary, grid, labelColor)
            is ChartSpec.Donut -> DonutChart(spec, labelColor)
        }
        spec.note?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
        }
    }
}

@Composable
private fun ChartUnavailable(modifier: Modifier) {
    Text(
        text = "图表数据无法解析（需要 JSON：type/labels/values）",
        modifier = modifier.padding(8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LineChart(
    spec: ChartSpec.Line,
    primary: Color,
    secondary: Color,
    grid: Color,
    labelColor: Color,
) {
    val count = spec.labels.size
    if (count == 0) return
    val maxValue = (spec.series.flatMap { it.values }.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
    val minValue = (spec.series.flatMap { it.values }.minOrNull() ?: 0f).coerceAtMost(0f)
    val cursorState = remember(spec) { mutableStateOf<Int?>(null) }
    val cursor = cursorState.value

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .pointerInput(spec, count) {
                    val widthPx = size.width.toFloat()
                    awaitPointerEventScope {
                        // 短暂按压 120ms 即进入游标模式（系统侧滑已被排除），全程不消费事件：
                        // 普通横滑仍然交给外层（滚动 \/ 侧滑返回），不会互相抢。
                        var armed = false
                        var downAt = 0L
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            when (event.type) {
                                PointerEventType.Press -> {
                                    downAt = System.currentTimeMillis()
                                    armed = false
                                }
                                PointerEventType.Move -> {
                                    if (!armed && System.currentTimeMillis() - downAt >= 120L) armed = true
                                    if (armed) {
                                        val x = change.position.x
                                        if (x >= 0f && x <= widthPx) {
                                            cursorState.value = indexAt(x, widthPx, count)
                                        }
                                    }
                                }
                                else -> {
                                    cursorState.value = null
                                    armed = false
                                }
                            }
                        }
                    }
                },
        ) {
            val left = 6f
            val right = size.width - 6f
            val top = 10f
            val bottom = size.height - 22f
            val span = (right - left).coerceAtLeast(1f)
            val range = (maxValue - minValue).coerceAtLeast(0.0001f)

            // 三条横向基准线
            repeat(3) { index ->
                val y = top + (bottom - top) * index / 2f
                drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1f)
            }

            fun xOf(index: Int): Float =
                if (count <= 1) (left + right) / 2f else left + span * index / (count - 1).toFloat()

            fun yOf(value: Float): Float = bottom - (bottom - top) * ((value - minValue) / range)

            spec.series.forEachIndexed { seriesIndex, series ->
                val color = if (seriesIndex == 0) primary else secondary
                val path = Path()
                series.values.forEachIndexed { index, value ->
                    val point = Offset(xOf(index), yOf(value))
                    if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(path, color, style = Stroke(width = 4f))
                series.values.forEachIndexed { index, value ->
                    drawCircle(color, radius = 5f, center = Offset(xOf(index), yOf(value)))
                }
            }

            cursor?.let { index ->
                val x = xOf(index.coerceIn(0, count - 1))
                drawLine(labelColor, Offset(x, top), Offset(x, bottom), strokeWidth = 2f)
            }
        }
        val index = cursor
        if (index != null) {
            val safe = index.coerceIn(0, count - 1)
            val text = buildString {
                append(spec.labels.getOrNull(safe).orEmpty())
                spec.series.forEach { series ->
                    append("  ")
                    append(series.name)
                    append('=')
                    append(formatValue(series.values.getOrNull(safe)))
                }
                spec.unit?.let { append(' ').append(it) }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(spec.labels.firstOrNull().orEmpty(), style = MaterialTheme.typography.labelSmall, color = labelColor)
        if (spec.labels.size > 1) {
            Text(spec.labels.last(), style = MaterialTheme.typography.labelSmall, color = labelColor)
        }
    }
}

@Composable
private fun BarChart(spec: ChartSpec.Bar, primary: Color, grid: Color, labelColor: Color) {
    val count = spec.labels.size
    if (count == 0) return
    val maxValue = (spec.values.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
    ) {
        val left = 4f
        val right = size.width - 4f
        val top = 8f
        val bottom = size.height - 8f
        val span = (right - left).coerceAtLeast(1f)
        val slot = span / count
        val barWidth = min(slot * 0.62f, 42f)

        drawLine(grid, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1f)
        spec.values.forEachIndexed { index, value ->
            val height = (bottom - top) * (value / maxValue)
            val cx = left + slot * index + slot / 2f
            drawRoundRect(
                color = primary,
                topLeft = Offset(cx - barWidth / 2f, bottom - height),
                size = Size(barWidth, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(spec.labels.firstOrNull().orEmpty(), style = MaterialTheme.typography.labelSmall, color = labelColor)
        if (count > 1) Text(spec.labels.last(), style = MaterialTheme.typography.labelSmall, color = labelColor)
    }
}

@Composable
private fun DonutChart(spec: ChartSpec.Donut, labelColor: Color) {
    val total = spec.items.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.0001f)
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(120.dp)
                .padding(4.dp),
        ) {
            var startAngle = -90f
            spec.items.forEachIndexed { index, item ->
                val sweep = 360f * (item.value / total)
                drawArc(
                    color = palette[index % palette.size],
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = size.minDimension * 0.22f),
                )
                startAngle += sweep
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            spec.items.forEachIndexed { index, item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette[index % palette.size]),
                    )
                    Text(
                        text = "  " + item.label + "  " + formatValue(item.value) +
                            " (" + ((item.value / total) * 100).roundToInt() + "%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = labelColor,
                    )
                }
            }
        }
    }
}


@Composable

private fun moveCursor(
    state: androidx.compose.runtime.MutableState<Int?>,
    x: Float,
    width: Float,
    count: Int,
) {
    state.value = indexAt(x, width, count)
}

private fun clearCursor(state: androidx.compose.runtime.MutableState<Int?>) {
    state.value = null
}

private fun indexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 1) return 0
    val ratio = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return (ratio * (count - 1)).roundToInt()
}

private fun formatValue(value: Float?): String {
    val v = value ?: return "-"
    return if (abs(v - v.roundToInt()) < 0.005f) v.roundToInt().toString() else String.format("%.2f", v)
}

internal sealed interface ChartSpec {
    val title: String?
    val note: String?

    data class Series(val name: String, val values: List<Float>)

    data class Line(
        override val title: String?,
        override val note: String?,
        val labels: List<String>,
        val series: List<Series>,
        val unit: String?,
    ) : ChartSpec

    data class Bar(
        override val title: String?,
        override val note: String?,
        val labels: List<String>,
        val values: List<Float>,
        val unit: String?,
    ) : ChartSpec

    data class Slice(val label: String, val value: Float)

    data class Donut(
        override val title: String?,
        override val note: String?,
        val items: List<Slice>,
    ) : ChartSpec

    companion object {
        fun parse(raw: String): ChartSpec? = runCatching {
            val json = JSONObject(raw.trim())
            val type = json.optString("type").lowercase()
            val title = json.optString("title").takeIf { it.isNotBlank() }
            val note = json.optString("note").takeIf { it.isNotBlank() }
            when (type) {
                "donut", "pie", "ring" -> {
                    val items = json.optJSONArray("items") ?: JSONArray()
                    val slices = ArrayList<Slice>()
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        slices += Slice(
                            label = item.optString("label"),
                            value = item.optDouble("value", 0.0).toFloat(),
                        )
                    }
                    if (slices.isEmpty()) null else Donut(title, note, slices)
                }
                "bar" -> {
                    val labels = json.optJSONArray("labels").toStringList()
                    val values = json.optJSONArray("values").toFloatList()
                    if (labels.isEmpty() || values.isEmpty()) null else {
                        Bar(title, note, labels, values, json.optString("unit").takeIf { it.isNotBlank() })
                    }
                }
                else -> {
                    val labels = json.optJSONArray("labels").toStringList()
                    val seriesJson = json.optJSONArray("series")
                    val series = ArrayList<Series>()
                    if (seriesJson != null) {
                        for (i in 0 until seriesJson.length()) {
                            val item = seriesJson.optJSONObject(i) ?: continue
                            series += Series(
                                name = item.optString("name", "系列" + (i + 1)),
                                values = item.optJSONArray("values").toFloatList(),
                            )
                        }
                    } else {
                        val single = json.optJSONArray("values").toFloatList()
                        if (single.isNotEmpty()) series += Series("值", single)
                    }
                    if (labels.isEmpty() || series.isEmpty()) null else {
                        Line(title, note, labels, series, json.optString("unit").takeIf { it.isNotBlank() })
                    }
                }
            }
        }.getOrNull()

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            val out = ArrayList<String>(length())
            for (i in 0 until length()) out += optString(i)
            return out
        }

        private fun JSONArray?.toFloatList(): List<Float> {
            if (this == null) return emptyList()
            val out = ArrayList<Float>(length())
            for (i in 0 until length()) out += optDouble(i, 0.0).toFloat()
            return out
        }
    }
}
