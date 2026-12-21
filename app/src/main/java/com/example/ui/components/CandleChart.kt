package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Candle
import com.example.model.LiquidityLevel
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters
import kotlin.math.max
import kotlin.math.min

/**
 * Port nativo Jetpack Compose Canvas de src/components/CandleChart.tsx.
 * Dibuja velas reales de Hyperliquid Mainnet, niveles PDH/PDL continuos, swings punteados,
 * niveles CONSUMED atenuados y etiqueta de precio bid/último.
 */
@Composable
fun CandleChart(
    candles: List<Candle>,
    levels: List<LiquidityLevel>,
    symbol: String,
    interval: String,
    lastBid: Double?
) {
    val textMeasurer = rememberTextMeasurer()

    DecoPanel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$symbol-PERP · $interval · ${candles.takeLast(64).size} velas",
                color = ObsidianColors.Ivory,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "PDH/PDL · Swings",
                color = ObsidianColors.Muted,
                fontSize = 10.sp
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        if (candles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Cargando velas reales de Hyperliquid Mainnet…",
                        color = ObsidianColors.Ivory,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "$symbol · $interval",
                        color = ObsidianColors.Subtle,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp
                    )
                }
            }
            return@DecoPanel
        }

        val visible = candles.takeLast(60)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            val padLeft = 6.dp.toPx()
            val padRight = 72.dp.toPx()
            val padTop = 14.dp.toPx()
            val padBottom = 14.dp.toPx()
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            var minPx = visible.minOf { it.low }
            var maxPx = visible.maxOf { it.high }
            val span = (maxPx - minPx).takeIf { it > 0 } ?: (maxPx * 0.01).coerceAtLeast(1.0)

            val nearby = levels.filter { it.price >= minPx - span * 0.35 && it.price <= maxPx + span * 0.35 }
            nearby.forEach {
                if (it.price < minPx) minPx = it.price
                if (it.price > maxPx) maxPx = it.price
            }

            val finalSpan = (maxPx - minPx).takeIf { it > 0 } ?: 1.0
            val pMin = minPx - finalSpan * 0.06
            val pMax = maxPx + finalSpan * 0.06
            val pRange = pMax - pMin

            fun yOf(p: Double): Float = (padTop + ((pMax - p) / pRange) * plotH).toFloat()

            val axisStyle = TextStyle(
                color = ObsidianColors.Subtle,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp
            )

            // Rejilla horizontal + etiquetas de precio
            listOf(0.0, 0.25, 0.5, 0.75, 1.0).forEach { t ->
                val tick = pMax - t * pRange
                val y = yOf(tick)
                drawLine(
                    color = ObsidianColors.GridLine,
                    start = Offset(padLeft, y),
                    end = Offset(size.width - padRight, y),
                    strokeWidth = 1.dp.toPx()
                )
                val layout = textMeasurer.measure(Formatters.fmtPx(tick), axisStyle)
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(size.width - padRight + 6.dp.toPx(), y - layout.size.height / 2f)
                )
            }

            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            nearby.forEach { lvl ->
                val y = yOf(lvl.price)
                val isPd = lvl.kind == "PDH" || lvl.kind == "PDL"
                val consumed = lvl.status == "CONSUMED"
                val color = when {
                    consumed -> ObsidianColors.ConsumedLine
                    lvl.side == "HIGH" -> ObsidianColors.Brass
                    else -> ObsidianColors.TealLevel
                }
                drawLine(
                    color = color.copy(alpha = if (consumed) 0.45f else 0.85f),
                    start = Offset(padLeft, y),
                    end = Offset(size.width - padRight, y),
                    strokeWidth = if (isPd) 1.3.dp.toPx() else 1.dp.toPx(),
                    pathEffect = if (isPd) null else dash
                )
                val tag = when (lvl.kind) {
                    "SWING_HIGH" -> "SH"
                    "SWING_LOW" -> "SL"
                    else -> lvl.kind
                }
                val lbl = textMeasurer.measure(
                    "$tag · ${Formatters.fmtPx(lvl.price)}",
                    TextStyle(color = color, fontFamily = MonoFontFamily, fontSize = 8.sp)
                )
                drawText(lbl, topLeft = Offset(padLeft + 4.dp.toPx(), y - lbl.size.height - 2f))
            }

            // Velas
            val stepX = plotW / max(visible.size, 1)
            val candleW = (stepX * 0.62f).coerceIn(2.5f, 12f)
            visible.forEachIndexed { idx, c ->
                val cx = padLeft + idx * stepX + stepX / 2f
                val bull = c.close >= c.open
                val col = if (bull) ObsidianColors.Jade else ObsidianColors.Crimson
                val highY = yOf(c.high)
                val lowY = yOf(c.low)
                val bodyTop = yOf(max(c.open, c.close))
                val bodyBot = yOf(min(c.open, c.close))
                val bodyH = max(1.8f, bodyBot - bodyTop)

                drawLine(col, Offset(cx, highY), Offset(cx, lowY), strokeWidth = 1.1.dp.toPx())
                drawRect(
                    color = col.copy(alpha = if (bull) 0.92f else 0.88f),
                    topLeft = Offset(cx - candleW / 2f, bodyTop),
                    size = Size(candleW, bodyH)
                )
            }

            // Línea de precio actual
            val currentPx = lastBid?.takeIf { it > 0 } ?: visible.last().close
            if (currentPx in pMin..pMax) {
                val y = yOf(currentPx)
                drawLine(
                    color = ObsidianColors.BrassBright.copy(alpha = 0.78f),
                    start = Offset(padLeft, y),
                    end = Offset(size.width - padRight, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val boxTopLeft = Offset(size.width - padRight + 2.dp.toPx(), y - 9.dp.toPx())
                val boxSize = Size(padRight - 4.dp.toPx(), 18.dp.toPx())
                drawRect(ObsidianColors.ActiveTabBg, boxTopLeft, boxSize)
                drawRect(ObsidianColors.Brass, boxTopLeft, boxSize, style = Stroke(0.7.dp.toPx()))
                val pxText = textMeasurer.measure(
                    Formatters.fmtPx(currentPx),
                    TextStyle(
                        color = ObsidianColors.Ivory,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                drawText(
                    pxText,
                    topLeft = Offset(
                        boxTopLeft.x + 5.dp.toPx(),
                        boxTopLeft.y + (boxSize.height - pxText.size.height) / 2f
                    )
                )
            }
        }
    }
}
