package com.example.engine

import com.example.model.JournalTrade
import com.example.model.Regime
import com.example.model.ScorerRow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Port exacto de core/scorer.js.
 * Calibrador estadístico sobre PnL neto real: WARMUP / CAPPED / BOOSTED.
 */
class StrategyScorer(
    private val minTrades: Int = 25,
    private val maxWeight: Double = 2.0,
    private val minWeight: Double = 0.25
) {
    private val buckets = mutableMapOf<String, MutableList<Double>>()

    private fun key(setup: String, regime: Regime): String = "$setup:${regime.name}"

    @Synchronized
    fun recordTrade(trade: JournalTrade) {
        if (!trade.pnlNeto.isFinite()) return
        buckets.getOrPut(key(trade.setup, trade.regime)) { mutableListOf() }.add(trade.pnlNeto)
    }

    @Synchronized
    fun rebuild(trades: List<JournalTrade>) {
        buckets.clear()
        trades.forEach { recordTrade(it) }
    }

    @Synchronized
    fun evaluate(setup: String, regime: Regime): ScorerRow {
        val k = key(setup, regime)
        val pnls = buckets[k].orEmpty()
        val n = pnls.size
        if (n == 0) {
            return ScorerRow(k, setup, regime, 0, "WARMUP", 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }

        var cumPnl = 0.0
        var peak = 0.0
        var maxDd = 0.0
        var wins = 0
        var grossProfit = 0.0
        var grossLoss = 0.0

        for (p in pnls) {
            cumPnl += p
            if (cumPnl > peak) peak = cumPnl
            val dd = peak - cumPnl
            if (dd > maxDd) maxDd = dd
            if (p > 0) {
                wins++
                grossProfit += p
            } else if (p < 0) {
                grossLoss += -p
            }
        }

        val ev = cumPnl / n
        val winRate = wins.toDouble() / n
        val profitFactor = when {
            grossLoss > 0 -> grossProfit / grossLoss
            grossProfit > 0 -> 99.99
            else -> 0.0
        }

        var tStat = 0.0
        if (n >= 2) {
            val varSum = pnls.sumOf { (it - ev).pow(2) }
            val stdDev = sqrt(varSum / (n - 1))
            tStat = if (stdDev > 0) ev / (stdDev / sqrt(n.toDouble())) else if (ev > 0) 10.0 else -10.0
        }

        val status: String
        val weight: Double
        when {
            n < minTrades -> {
                status = "WARMUP"
                weight = if (cumPnl < 0) 0.85 else 1.0
            }
            cumPnl <= 0.0 || ev <= 0.0 -> {
                status = "CAPPED"
                val clampedPf = profitFactor.coerceIn(0.0, 1.0)
                val raw = minWeight + (1.0 - minWeight) * clampedPf
                weight = raw.coerceIn(minWeight, 1.0).round2()
            }
            cumPnl > 0.0 && tStat >= 1.5 && profitFactor >= 1.3 -> {
                status = "BOOSTED"
                val tFactor = min(1.0, (tStat - 1.5) / 1.5)
                val pfFactor = min(1.0, (profitFactor - 1.3) / 1.0)
                val raw = 1.0 + ((tFactor + pfFactor) / 2.0) * (maxWeight - 1.0)
                weight = max(1.1, raw).coerceIn(1.0, maxWeight).round2()
            }
            else -> {
                status = "CAPPED"
                weight = 1.0
            }
        }

        return ScorerRow(
            key = k,
            setup = setup,
            regime = regime,
            trades = n,
            status = status,
            weight = weight,
            cumPnl = cumPnl.round4(),
            winRate = winRate.round4(),
            ev = ev.round4(),
            profitFactor = min(profitFactor, 99.99).round3(),
            tStat = tStat.round3(),
            maxDrawdown = maxDd.round4()
        )
    }

    @Synchronized
    fun getSnapshot(): List<ScorerRow> {
        val setups = listOf("sweepDown", "sweepUp")
        return setups.flatMap { s -> Regime.entries.map { r -> evaluate(s, r) } }
    }

    private fun Double.round2(): Double = (this * 100.0).roundToLong() / 100.0
    private fun Double.round3(): Double = (this * 1000.0).roundToLong() / 1000.0
    private fun Double.round4(): Double = (this * 10_000.0).roundToLong() / 10_000.0
}
