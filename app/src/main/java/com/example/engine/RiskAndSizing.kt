package com.example.engine

import com.example.model.PositionRow
import com.example.model.RiskConfig
import com.example.model.RiskState
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong

data class SizeResult(
    val ok: Boolean,
    val reason: String? = null,
    val qty: Double = 0.0,
    val notionalUsd: Double = 0.0,
    val requiredMarginUsd: Double = 0.0,
    val adjustedRiskUsd: Double = 0.0,
    val marginMode: String = "ISOLATED"
)

/**
 * Port exacto de core/riskGuard.js + execution/sizing.js.
 */
class RiskGuard(
    private val maxConcurrentPerSymbol: Int = 1,
    private val stopLossCooldownMs: Long = 15 * 60_000L
) {
    val activePositions = ConcurrentHashMap<String, PositionRow>()
    private val slCooldownUntil = ConcurrentHashMap<String, Long>()
    private val leverageApplied = ConcurrentHashMap<String, String>()

    fun canOpenPosition(symbol: String, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String> {
        val key = symbol.uppercase()
        val until = slCooldownUntil[key]
        if (until != null) {
            if (nowMs < until) {
                val remSec = ceil((until - nowMs) / 1000.0).toInt()
                return false to "SL_COOLDOWN (${remSec}s)"
            } else {
                slCooldownUntil.remove(key)
            }
        }
        val active = activePositions[key]
        if (active != null && maxConcurrentPerSymbol <= 1) {
            return false to "POSITION_ALREADY_OPEN ($key ${active.direction})"
        }
        return true to "OK"
    }

    fun registerPosition(symbol: String, pos: PositionRow) {
        activePositions[symbol.uppercase()] = pos
    }

    fun clearPosition(symbol: String, wasStopLoss: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val key = symbol.uppercase()
        activePositions.remove(key)
        if (wasStopLoss) slCooldownUntil[key] = nowMs + stopLossCooldownMs
    }

    fun markLeverageApplied(symbol: String, leverage: Int, isCross: Boolean) {
        leverageApplied[symbol.uppercase()] = "${if (isCross) "Cross" else "Isolated"} ${leverage}x"
    }

    fun getState(nowMs: Long = System.currentTimeMillis()): RiskState {
        val activeCd = slCooldownUntil.entries
            .filter { nowMs < it.value }
            .associate { it.key to (it.value - nowMs) }
        return RiskState(
            activePositions = activePositions.values.toList(),
            cooldowns = activeCd,
            leverageApplied = leverageApplied.toMap()
        )
    }
}

object OrderSizer {
    fun roundSizeToSzDecimals(rawQty: Double, szDecimals: Int): Double {
        if (!rawQty.isFinite() || rawQty <= 0.0) return 0.0
        val dec = szDecimals.coerceIn(0, 8)
        val factor = 10.0.pow(dec)
        return floor(rawQty * factor + 1e-12) / factor
    }

    fun computeOrderSize(
        entryPrice: Double,
        stopPrice: Double,
        weight: Double,
        dailyPnl: Double,
        riskCfg: RiskConfig,
        szDecimals: Int = 4,
        leverage: Int = 5,
        isCross: Boolean = false
    ): SizeResult {
        if (!dailyPnl.isFinite()) return SizeResult(false, "INVALID_DAILY_PNL")
        if (dailyPnl <= -riskCfg.maxDailyLossUsd) {
            return SizeResult(false, "DAILY_LOSS_LIMIT (${"%.2f".format(dailyPnl)} <= -${riskCfg.maxDailyLossUsd})")
        }
        if (!entryPrice.isFinite() || entryPrice <= 0.0 || !stopPrice.isFinite() || stopPrice <= 0.0) {
            return SizeResult(false, "INVALID_PRICE")
        }
        val stopDist = abs(entryPrice - stopPrice)
        if (stopDist <= 0.0) return SizeResult(false, "INVALID_STOP")

        val safeWeight = if (weight.isFinite()) weight.coerceIn(riskCfg.minWeight, riskCfg.maxWeight) else riskCfg.minWeight
        val adjustedRisk = riskCfg.baseRiskUsd * safeWeight
        val qty = roundSizeToSzDecimals(adjustedRisk / stopDist, szDecimals)
        if (qty <= 0.0) return SizeResult(false, "QTY_ROUNDED_TO_ZERO (szDecimals=$szDecimals)")

        val notional = qty * entryPrice
        val safeLev = leverage.coerceAtLeast(1)
        val margin = notional / safeLev

        if (notional < riskCfg.minOrderNotionalUsd) {
            return SizeResult(
                ok = false,
                reason = "BELOW_MIN_NOTIONAL ($${"%.2f".format(notional)} < $${riskCfg.minOrderNotionalUsd})",
                notionalUsd = (notional * 100.0).roundToLong() / 100.0,
                requiredMarginUsd = (margin * 100.0).roundToLong() / 100.0
            )
        }

        return SizeResult(
            ok = true,
            qty = qty,
            notionalUsd = (notional * 100.0).roundToLong() / 100.0,
            requiredMarginUsd = (margin * 100.0).roundToLong() / 100.0,
            adjustedRiskUsd = (adjustedRisk * 100.0).roundToLong() / 100.0,
            marginMode = if (isCross) "CROSS" else "ISOLATED"
        )
    }
}
