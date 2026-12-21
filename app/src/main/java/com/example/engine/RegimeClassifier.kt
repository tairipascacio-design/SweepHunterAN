package com.example.engine

import com.example.model.Candle
import com.example.model.Regime
import com.example.model.RegimeIndicators
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Port exacto de core/regime.js.
 * Wilder ATR% y ADX + clasificación fail-closed: CAOS / IMPULSO / RANGO.
 */
object RegimeClassifier {
    fun classify(adx: Double, atrPct: Double, adxTrendThreshold: Double, atrChaosPct: Double): Regime {
        if (!adx.isFinite() || !atrPct.isFinite()) return Regime.CAOS
        if (atrPct >= atrChaosPct) return Regime.CAOS
        if (adx >= adxTrendThreshold) return Regime.IMPULSO
        return Regime.RANGO
    }

    fun computeIndicators(
        candles: List<Candle>,
        adxPeriod: Int = 14,
        atrPeriod: Int = 14
    ): RegimeIndicators {
        val minBars = max(adxPeriod * 2 + 1, atrPeriod + 2)
        if (candles.size < minBars) {
            return RegimeIndicators(
                ok = false,
                reason = "INSUFFICIENT_CANDLES (${candles.size} < $minBars)"
            )
        }

        val trs = ArrayList<Double>(candles.size)
        val plusDMs = ArrayList<Double>(candles.size)
        val minusDMs = ArrayList<Double>(candles.size)

        for (i in 1 until candles.size) {
            val curr = candles[i]
            val prev = candles[i - 1]
            val upMove = curr.high - prev.high
            val downMove = prev.low - curr.low

            val plusDM = if (upMove > downMove && upMove > 0.0) upMove else 0.0
            val minusDM = if (downMove > upMove && downMove > 0.0) downMove else 0.0

            val tr = max(
                curr.high - curr.low,
                max(abs(curr.high - prev.close), abs(curr.low - prev.close))
            )

            trs.add(tr)
            plusDMs.add(plusDM)
            minusDMs.add(minusDM)
        }

        var atr = 0.0
        for (i in 0 until atrPeriod) atr += trs[i]
        atr /= atrPeriod
        for (i in atrPeriod until trs.size) {
            atr = (atr * (atrPeriod - 1) + trs[i]) / atrPeriod
        }

        var trSmooth = 0.0
        var plusSmooth = 0.0
        var minusSmooth = 0.0
        for (i in 0 until adxPeriod) {
            trSmooth += trs[i]
            plusSmooth += plusDMs[i]
            minusSmooth += minusDMs[i]
        }

        val dxs = ArrayList<Double>()
        var lastPlusDi = 0.0
        var lastMinusDi = 0.0

        for (i in adxPeriod until trs.size) {
            trSmooth = trSmooth - trSmooth / adxPeriod + trs[i]
            plusSmooth = plusSmooth - plusSmooth / adxPeriod + plusDMs[i]
            minusSmooth = minusSmooth - minusSmooth / adxPeriod + minusDMs[i]

            val plusDi = if (trSmooth > 0.0) (100.0 * plusSmooth) / trSmooth else 0.0
            val minusDi = if (trSmooth > 0.0) (100.0 * minusSmooth) / trSmooth else 0.0
            val diSum = plusDi + minusDi
            val dx = if (diSum > 0.0) (100.0 * abs(plusDi - minusDi)) / diSum else 0.0

            lastPlusDi = plusDi
            lastMinusDi = minusDi
            dxs.add(dx)
        }

        if (dxs.size < adxPeriod) {
            return RegimeIndicators(ok = false, reason = "INSUFFICIENT_DX_SERIES")
        }

        var adx = 0.0
        for (i in 0 until adxPeriod) adx += dxs[i]
        adx /= adxPeriod
        for (i in adxPeriod until dxs.size) {
            adx = (adx * (adxPeriod - 1) + dxs[i]) / adxPeriod
        }

        val lastClose = candles.last().close
        val atrPct = if (lastClose > 0.0) (atr / lastClose) * 100.0 else Double.NaN

        return RegimeIndicators(
            ok = adx.isFinite() && atrPct.isFinite(),
            adx = (adx * 100.0).roundToLong() / 100.0,
            atr = (atr * 1_000_000.0).roundToLong() / 1_000_000.0,
            atrPct = (atrPct * 10_000.0).roundToLong() / 10_000.0,
            plusDi = (lastPlusDi * 100.0).roundToLong() / 100.0,
            minusDi = (lastMinusDi * 100.0).roundToLong() / 100.0
        )
    }

    fun computeRsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size < period + 1) return null
        var gains = 0.0
        var losses = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gains += diff else losses += abs(diff)
        }
        var avgGain = gains / period
        var avgLoss = losses / period
        for (i in period + 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val g = if (diff > 0) diff else 0.0
            val l = if (diff < 0) abs(diff) else 0.0
            avgGain = (avgGain * (period - 1) + g) / period
            avgLoss = (avgLoss * (period - 1) + l) / period
        }
        if (avgLoss == 0.0) return if (avgGain == 0.0) 50.0 else 100.0
        val rs = avgGain / avgLoss
        val rsi = 100.0 - 100.0 / (1.0 + rs)
        return (rsi * 10.0).roundToLong() / 10.0
    }
}
