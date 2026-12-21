package com.example.engine

import com.example.model.Candle
import com.example.model.LiquidityLevel
import java.util.concurrent.ConcurrentHashMap

/**
 * Port exacto de core/levels.js.
 * PDH/PDL y swings confirmados de N velas con estado CONSUMED y cooldown.
 */
class LiquidityLevelsManager(
    private val swingLookback: Int = 3,
    private val maxSwingsPerSide: Int = 6,
    private val consumedCooldownMs: Long = 60 * 60_000L
) {
    private val consumed = ConcurrentHashMap<String, Long>() // "${symbol}:${levelId}" -> cooldownUntil
    private val levelsBySymbol = ConcurrentHashMap<String, List<LiquidityLevel>>()

    fun update(
        symbol: String,
        dailyCandles: List<Candle>,
        candles: List<Candle>,
        nowMs: Long = System.currentTimeMillis()
    ): List<LiquidityLevel> {
        val out = mutableListOf<LiquidityLevel>()

        if (dailyCandles.size >= 2) {
            val prevDay = dailyCandles[dailyCandles.size - 2]
            if (prevDay.high.isFinite() && prevDay.high > 0.0) {
                out.add(buildLevel(symbol, "PDH", "HIGH", prevDay.high, prevDay.openTime, nowMs))
            }
            if (prevDay.low.isFinite() && prevDay.low > 0.0) {
                out.add(buildLevel(symbol, "PDL", "LOW", prevDay.low, prevDay.openTime, nowMs))
            }
        }

        val n = swingLookback
        val swingHighs = mutableListOf<LiquidityLevel>()
        val swingLows = mutableListOf<LiquidityLevel>()

        if (candles.size > n * 2 + 1) {
            for (i in n until candles.size - n) {
                val pivot = candles[i]
                var isHigh = true
                var isLow = true
                for (k in i - n..i + n) {
                    if (k == i) continue
                    if (candles[k].high >= pivot.high) isHigh = false
                    if (candles[k].low <= pivot.low) isLow = false
                    if (!isHigh && !isLow) break
                }
                if (isHigh) {
                    swingHighs.add(
                        buildLevel(symbol, "SWING_H_${pivot.openTime}", "HIGH", pivot.high, pivot.openTime, nowMs)
                    )
                }
                if (isLow) {
                    swingLows.add(
                        buildLevel(symbol, "SWING_L_${pivot.openTime}", "LOW", pivot.low, pivot.openTime, nowMs)
                    )
                }
            }
        }

        val all = (out + swingHighs.takeLast(maxSwingsPerSide) + swingLows.takeLast(maxSwingsPerSide))
            .sortedByDescending { it.price }
        levelsBySymbol[symbol] = all
        return all
    }

    private fun buildLevel(
        symbol: String,
        id: String,
        side: String,
        price: Double,
        formedAt: Long,
        nowMs: Long
    ): LiquidityLevel {
        val key = "$symbol:$id"
        val until = consumed[key]
        val isConsumed = if (until != null) {
            if (nowMs < until) true else {
                consumed.remove(key)
                false
            }
        } else false

        val kind = when {
            id.startsWith("PD") -> id
            side == "HIGH" -> "SWING_HIGH"
            else -> "SWING_LOW"
        }

        return LiquidityLevel(
            id = id,
            symbol = symbol,
            kind = kind,
            side = side,
            price = price,
            formedAt = formedAt,
            status = if (isConsumed) "CONSUMED" else "ACTIVE",
            cooldownRemainingMs = if (isConsumed && until != null) until - nowMs else 0L,
            cooldownUntil = if (isConsumed) until else null
        )
    }

    fun getLevels(symbol: String): List<LiquidityLevel> = levelsBySymbol[symbol].orEmpty()

    fun getActiveLevels(symbol: String, nowMs: Long = System.currentTimeMillis()): List<LiquidityLevel> {
        return getLevels(symbol).filter { lvl ->
            val key = "$symbol:${lvl.id}"
            val until = consumed[key]
            if (until != null && nowMs < until) {
                false
            } else {
                if (until != null && nowMs >= until) consumed.remove(key)
                true
            }
        }
    }

    fun markConsumed(symbol: String, levelId: String, nowMs: Long = System.currentTimeMillis()) {
        val until = nowMs + consumedCooldownMs
        consumed["$symbol:$levelId"] = until
        levelsBySymbol[symbol] = levelsBySymbol[symbol].orEmpty().map { lvl ->
            if (lvl.id == levelId) {
                lvl.copy(status = "CONSUMED", cooldownUntil = until, cooldownRemainingMs = consumedCooldownMs)
            } else lvl
        }
    }
}
