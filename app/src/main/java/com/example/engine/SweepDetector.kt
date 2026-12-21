package com.example.engine

import com.example.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class SweepHit(
    val signal: String, // "sweepDown" | "sweepUp"
    val direction: String, // "LONG" | "SHORT"
    val keyLevel: Double,
    val wickRatio: Double,
    val sweepDepth: Double,
    val sweepExtreme: Double
)

/**
 * Port exacto de core/sweepDetector.js.
 */
object SweepDetector {
    fun detect(
        candle: Candle,
        keyLevel: Double,
        direction: String,
        minWickRatio: Double = 0.45
    ): SweepHit? {
        if (!keyLevel.isFinite() || keyLevel <= 0.0) return null
        val range = candle.high - candle.low
        if (!range.isFinite() || range <= 0.0) return null

        return if (direction == "LONG") {
            val broke = candle.low < keyLevel
            val reclaimed = candle.close > keyLevel
            val lowerWick = min(candle.open, candle.close) - candle.low
            val wickRatio = lowerWick / range
            if (broke && reclaimed && wickRatio >= minWickRatio) {
                SweepHit(
                    signal = "sweepDown",
                    direction = "LONG",
                    keyLevel = keyLevel,
                    wickRatio = (wickRatio * 10_000.0).roundToLong() / 10_000.0,
                    sweepDepth = ((keyLevel - candle.low) * 1_000_000.0).roundToLong() / 1_000_000.0,
                    sweepExtreme = candle.low
                )
            } else null
        } else {
            val broke = candle.high > keyLevel
            val reclaimed = candle.close < keyLevel
            val upperWick = candle.high - max(candle.open, candle.close)
            val wickRatio = upperWick / range
            if (broke && reclaimed && wickRatio >= minWickRatio) {
                SweepHit(
                    signal = "sweepUp",
                    direction = "SHORT",
                    keyLevel = keyLevel,
                    wickRatio = (wickRatio * 10_000.0).roundToLong() / 10_000.0,
                    sweepDepth = ((candle.high - keyLevel) * 1_000_000.0).roundToLong() / 1_000_000.0,
                    sweepExtreme = candle.high
                )
            } else null
        }
    }
}
