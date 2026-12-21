package com.example.engine

import com.example.model.Candle
import com.example.model.LiquidityLevel
import com.example.model.TapeMetrics
import com.example.model.TriggersConfig
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class TriggerHit(
    val triggerId: String,
    val label: String,
    val signal: String,
    val direction: String,
    val keyLevel: Double,
    val levelId: String,
    val levelKind: String,
    val wickRatio: Double,
    val sweepExtreme: Double,
    val score: Double,
    val whaleCheck: String
)

data class TriggerResult(
    val hit: TriggerHit?,
    val rejectedReason: String?
)

/**
 * Port exacto de core/triggers.js.
 * 6 gatillos independientes con filtro de ballenas y CERO candado de BTC.
 */
object TriggersEngine {
    private fun passesWhaleFilter(
        direction: String,
        tape: TapeMetrics?,
        enabled: Boolean
    ): Pair<Boolean, String> {
        if (!enabled) return true to "WHALE_FILTER_OFF"
        if (tape == null || tape.whaleCount == 0) return false to "NO_WHALE_PRINT"
        if (direction == "LONG" && tape.whaleBias == "SHORT") return false to "WHALE_BIAS_AGAINST_LONG"
        if (direction == "SHORT" && tape.whaleBias == "LONG") return false to "WHALE_BIAS_AGAINST_SHORT"
        return true to "WHALE_OK (${tape.whaleCount} prints)"
    }

    fun evaluateSixTriggers(
        candle: Candle,
        prevCandle: Candle?,
        activeLevels: List<LiquidityLevel>,
        triggersCfg: TriggersConfig,
        minWickRatio: Double = 0.45,
        touchToleranceBps: Double = 8.0,
        tapeMetrics: TapeMetrics? = null
    ): TriggerResult {
        if (activeLevels.isEmpty()) return TriggerResult(null, "NO_ACTIVE_LEVELS")
        val range = candle.high - candle.low
        if (range <= 0.0) return TriggerResult(null, "ZERO_RANGE_CANDLE")

        val tolFactor = touchToleranceBps / 10_000.0
        val candidates = mutableListOf<TriggerHit>()

        for (lvl in activeLevels) {
            val px = lvl.price
            if (!px.isFinite() || px <= 0.0) continue

            // 1. Barrida mín (LONG)
            if (lvl.side == "LOW" && triggersCfg.sweepLow) {
                SweepDetector.detect(candle, px, "LONG", minWickRatio)?.let { s ->
                    candidates.add(
                        TriggerHit("sweepLow", "Barrida mín", "sweepDown", "LONG", px, lvl.id, lvl.kind, s.wickRatio, s.sweepExtreme, s.wickRatio + 0.25, "")
                    )
                }
            }
            // 2. Barrida máx (SHORT)
            if (lvl.side == "HIGH" && triggersCfg.sweepHigh) {
                SweepDetector.detect(candle, px, "SHORT", minWickRatio)?.let { s ->
                    candidates.add(
                        TriggerHit("sweepHigh", "Barrida máx", "sweepUp", "SHORT", px, lvl.id, lvl.kind, s.wickRatio, s.sweepExtreme, s.wickRatio + 0.25, "")
                    )
                }
            }
            // 3. Ruptura falsa ↑ (SHORT)
            if (lvl.side == "HIGH" && triggersCfg.fakeoutUp && prevCandle != null) {
                val prevBrokeUp = prevCandle.high > px && prevCandle.close >= px
                val reclaimedDown = candle.close < px && candle.close < candle.open
                if (prevBrokeUp && reclaimedDown) {
                    val upperWick = (candle.high - max(candle.open, candle.close)) / range
                    candidates.add(
                        TriggerHit("fakeoutUp", "Ruptura falsa ↑", "fakeoutUp", "SHORT", px, lvl.id, lvl.kind, round4(upperWick), max(candle.high, prevCandle.high), 0.72 + upperWick * 0.3, "")
                    )
                }
            }
            // 4. Ruptura falsa ↓ (LONG)
            if (lvl.side == "LOW" && triggersCfg.fakeoutDown && prevCandle != null) {
                val prevBrokeDown = prevCandle.low < px && prevCandle.close <= px
                val reclaimedUp = candle.close > px && candle.close > candle.open
                if (prevBrokeDown && reclaimedUp) {
                    val lowerWick = (min(candle.open, candle.close) - candle.low) / range
                    candidates.add(
                        TriggerHit("fakeoutDown", "Ruptura falsa ↓", "fakeoutDown", "LONG", px, lvl.id, lvl.kind, round4(lowerWick), min(candle.low, prevCandle.low), 0.72 + lowerWick * 0.3, "")
                    )
                }
            }
            // 5. Rebote soporte (LONG)
            if (lvl.side == "LOW" && triggersCfg.supportBounce) {
                val touched = candle.low <= px * (1 + tolFactor) && candle.low >= px * (1 - tolFactor)
                val bullishClose = candle.close > candle.open && candle.close > px
                val lowerWick = (min(candle.open, candle.close) - candle.low) / range
                if (touched && bullishClose && lowerWick >= 0.3) {
                    candidates.add(
                        TriggerHit("supportBounce", "Rebote soporte", "supportBounce", "LONG", px, lvl.id, lvl.kind, round4(lowerWick), candle.low, 0.55 + lowerWick * 0.35, "")
                    )
                }
            }
            // 6. Rechazo resistencia (SHORT)
            if (lvl.side == "HIGH" && triggersCfg.resistanceReject) {
                val touched = candle.high >= px * (1 - tolFactor) && candle.high <= px * (1 + tolFactor)
                val bearishClose = candle.close < candle.open && candle.close < px
                val upperWick = (candle.high - max(candle.open, candle.close)) / range
                if (touched && bearishClose && upperWick >= 0.3) {
                    candidates.add(
                        TriggerHit("resistanceReject", "Rechazo resistencia", "resistanceReject", "SHORT", px, lvl.id, lvl.kind, round4(upperWick), candle.high, 0.55 + upperWick * 0.35, "")
                    )
                }
            }
        }

        if (candidates.isEmpty()) return TriggerResult(null, "NO_TRIGGER")

        for (cand in candidates.sortedByDescending { it.score }) {
            val (ok, reason) = passesWhaleFilter(cand.direction, tapeMetrics, triggersCfg.whaleFilterEnabled)
            if (ok) return TriggerResult(cand.copy(whaleCheck = reason), null)
        }

        return TriggerResult(null, "WHALE_FILTER_BLOCKED")
    }

    private fun round4(v: Double): Double = (v * 10_000.0).roundToLong() / 10_000.0
}
