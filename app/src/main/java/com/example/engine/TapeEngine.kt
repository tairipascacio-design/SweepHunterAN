package com.example.engine

import com.example.model.Phase1TapeParams
import com.example.model.PositionRow
import com.example.model.TapeMetrics
import com.example.model.TapePrint
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong

data class Phase1Hit(
    val signal: String, // "tapeImpulseLong" | "tapeImpulseShort"
    val direction: String, // "LONG" | "SHORT"
    val entryPrice: Double,
    val stopPrice: Double,
    val activateBps: Double,
    val trailBps: Double,
    val deltaRatio: Double,
    val metrics: TapeMetrics
)

/**
 * Port exacto de core/tapeEngine.js.
 * Motor Fase 1 EN VIVO sobre cinta real (`trades` WS de Hyperliquid Mainnet).
 */
class TapeEngine(@Volatile var cfg: Phase1TapeParams = Phase1TapeParams()) {
    private val printsBySymbol = ConcurrentHashMap<String, ArrayDeque<TapePrint>>()
    private val lastFireAt = ConcurrentHashMap<String, Long>()

    fun recordTrade(symbol: String, px: Double, sz: Double, rawSide: String, ts: Long = System.currentTimeMillis()): TapePrint? {
        val sym = symbol.uppercase()
        if (sym.isBlank() || !px.isFinite() || !sz.isFinite() || px <= 0.0 || sz <= 0.0) return null
        val side = if (rawSide == "B" || rawSide.equals("BUY", ignoreCase = true)) "BUY" else "SELL"
        val notionalUsd = px * sz
        val isWhale = notionalUsd >= cfg.whaleMinNotionalUsd
        val entry = TapePrint(ts, sym, px, sz, side, notionalUsd, isWhale)

        val queue = printsBySymbol.getOrPut(sym) { ArrayDeque() }
        synchronized(queue) {
            queue.addLast(entry)
            val cutoff = System.currentTimeMillis() - cfg.windowMs
            while (queue.isNotEmpty() && queue.first().ts < cutoff) {
                queue.removeFirst()
            }
            while (queue.size > 400) {
                queue.removeFirst()
            }
        }
        return entry
    }

    fun getMetrics(symbol: String, nowMs: Long = System.currentTimeMillis()): TapeMetrics {
        val queue = printsBySymbol[symbol.uppercase()] ?: return TapeMetrics()
        val cutoff = nowMs - cfg.windowMs
        val active: List<TapePrint>
        synchronized(queue) {
            active = queue.filter { it.ts >= cutoff }
        }

        var buyUsd = 0.0
        var sellUsd = 0.0
        var whaleBuyUsd = 0.0
        var whaleSellUsd = 0.0
        var whaleCount = 0

        for (p in active) {
            if (p.side == "BUY") {
                buyUsd += p.notionalUsd
                if (p.isWhale) {
                    whaleBuyUsd += p.notionalUsd
                    whaleCount++
                }
            } else {
                sellUsd += p.notionalUsd
                if (p.isWhale) {
                    whaleSellUsd += p.notionalUsd
                    whaleCount++
                }
            }
        }

        val totalUsd = buyUsd + sellUsd
        val buyRatio = if (totalUsd > 0.0) buyUsd / totalUsd else 0.5
        val sellRatio = if (totalUsd > 0.0) sellUsd / totalUsd else 0.5
        val whaleBias = when {
            whaleBuyUsd > whaleSellUsd * 1.15 -> "LONG"
            whaleSellUsd > whaleBuyUsd * 1.15 -> "SHORT"
            else -> "NEUTRAL"
        }

        return TapeMetrics(
            printsCount = active.size,
            totalUsd = totalUsd.roundToLong(),
            buyUsd = buyUsd.roundToLong(),
            sellUsd = sellUsd.roundToLong(),
            buyRatio = (buyRatio * 1000.0).roundToLong() / 1000.0,
            sellRatio = (sellRatio * 1000.0).roundToLong() / 1000.0,
            whaleCount = whaleCount,
            whaleBuyUsd = whaleBuyUsd.roundToLong(),
            whaleSellUsd = whaleSellUsd.roundToLong(),
            whaleBias = whaleBias,
            lastPrice = active.lastOrNull()?.px
        )
    }

    fun evaluatePhase1(
        symbol: String,
        whaleFilterEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Phase1Hit? {
        if (!cfg.enabled) return null
        val sym = symbol.uppercase()
        val lastTs = lastFireAt[sym] ?: 0L
        if (nowMs - lastTs < cfg.cooldownMs) return null

        val m = getMetrics(sym, nowMs)
        if (m.printsCount < cfg.minWindowPrints || m.lastPrice == null) return null

        val (direction, deltaRatio) = when {
            m.buyRatio >= cfg.minDeltaRatio -> "LONG" to m.buyRatio
            m.sellRatio >= cfg.minDeltaRatio -> "SHORT" to m.sellRatio
            else -> return null
        }

        if (whaleFilterEnabled) {
            val aligned = (direction == "LONG" && m.whaleBuyUsd >= cfg.whaleMinNotionalUsd) ||
                (direction == "SHORT" && m.whaleSellUsd >= cfg.whaleMinNotionalUsd)
            if (!aligned) return null
        }

        lastFireAt[sym] = nowMs
        val stopFactor = cfg.stopBps / 10_000.0
        val entryPx = m.lastPrice
        val stopPx = if (direction == "LONG") entryPx * (1.0 - stopFactor) else entryPx * (1.0 + stopFactor)

        return Phase1Hit(
            signal = if (direction == "LONG") "tapeImpulseLong" else "tapeImpulseShort",
            direction = direction,
            entryPrice = entryPx,
            stopPrice = stopPx,
            activateBps = cfg.trailActivateBps,
            trailBps = cfg.trailBps,
            deltaRatio = deltaRatio,
            metrics = m
        )
    }

    fun computeUpdatedTrailingStop(pos: PositionRow, currentPrice: Double): Double? {
        val actBps = pos.trailActivateBps ?: return null
        val trBps = pos.trailBps ?: return null
        val currentStop = pos.stopPrice ?: return null
        if (!currentPrice.isFinite() || currentPrice <= 0.0) return null

        val actPct = actBps / 10_000.0
        val trailPct = trBps / 10_000.0

        return if (pos.direction == "LONG") {
            val favorable = (currentPrice - pos.entryPrice) / pos.entryPrice
            if (favorable < actPct) return null
            val candidate = currentPrice * (1.0 - trailPct)
            if (candidate > currentStop) candidate else null
        } else {
            val favorable = (pos.entryPrice - currentPrice) / pos.entryPrice
            if (favorable < actPct) return null
            val candidate = currentPrice * (1.0 + trailPct)
            if (candidate < currentStop) candidate else null
        }
    }
}
