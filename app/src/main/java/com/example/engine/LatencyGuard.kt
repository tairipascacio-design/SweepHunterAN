package com.example.engine

import com.example.model.LiveGuardState
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Port exacto de core/latencyGuard.js.
 * Guardia Fail-Closed de latencia (RTT ping/pong + delta serverTs) y spread en bps.
 */
object LatencyGuard {
    fun check(
        serverTs: Long?,
        rttMs: Long?,
        wsConnected: Boolean,
        wsStable: Boolean,
        bestBid: Double?,
        bestAsk: Double?,
        maxLatencyMs: Long,
        maxSpreadBps: Double,
        nowMs: Long = System.currentTimeMillis()
    ): LiveGuardState {
        if (!wsConnected) {
            return LiveGuardState(false, "WS_DISCONNECTED", null, null, null)
        }
        if (!wsStable) {
            return LiveGuardState(false, "WS_RECONNECT_STABILIZING", null, rttMs, null)
        }

        val hasServerTs = serverTs != null && serverTs > 0L
        val hasRtt = rttMs != null && rttMs >= 0L
        if (!hasServerTs && !hasRtt) {
            return LiveGuardState(false, "MISSING_LATENCY_SAMPLE", null, null, null)
        }

        val clockDeltaMs = if (hasServerTs) max(0L, nowMs - serverTs!!) else null

        if (hasRtt && rttMs!! > maxLatencyMs) {
            return LiveGuardState(
                ok = false,
                reason = "RTT_EXCEEDED (${rttMs}ms > ${maxLatencyMs}ms)",
                latencyMs = rttMs,
                rttMs = rttMs,
                spreadBps = null
            )
        }

        if (hasServerTs && !hasRtt && clockDeltaMs != null && clockDeltaMs > maxLatencyMs) {
            return LiveGuardState(
                ok = false,
                reason = "LATENCY_EXCEEDED (${clockDeltaMs}ms > ${maxLatencyMs}ms)",
                latencyMs = clockDeltaMs,
                rttMs = null,
                spreadBps = null
            )
        }

        val staleLimitMs = max(maxLatencyMs * 3, 2000L)
        if (hasServerTs && clockDeltaMs != null && clockDeltaMs > staleLimitMs) {
            return LiveGuardState(
                ok = false,
                reason = "STALE_BOOK (${clockDeltaMs}ms)",
                latencyMs = rttMs ?: clockDeltaMs,
                rttMs = rttMs,
                spreadBps = null
            )
        }

        val bid = bestBid ?: Double.NaN
        val ask = bestAsk ?: Double.NaN
        if (!bid.isFinite() || !ask.isFinite() || bid <= 0.0 || ask <= 0.0 || ask < bid) {
            return LiveGuardState(
                ok = false,
                reason = "INVALID_BOOK_QUOTE",
                latencyMs = rttMs ?: clockDeltaMs,
                rttMs = rttMs,
                spreadBps = null
            )
        }

        val mid = (bid + ask) / 2.0
        val spreadBps = ((ask - bid) / mid) * 10_000.0
        val roundedSpread = (spreadBps * 100.0).roundToLong() / 100.0

        if (!spreadBps.isFinite() || spreadBps > maxSpreadBps) {
            return LiveGuardState(
                ok = false,
                reason = "SPREAD_EXCEEDED (${String.format(java.util.Locale.US, "%.2f", spreadBps)}bps > ${maxSpreadBps}bps)",
                latencyMs = rttMs ?: clockDeltaMs,
                rttMs = rttMs,
                spreadBps = roundedSpread
            )
        }

        return LiveGuardState(
            ok = true,
            reason = "OK",
            latencyMs = rttMs ?: clockDeltaMs,
            rttMs = rttMs,
            spreadBps = roundedSpread,
            mid = mid,
            bid = bid,
            ask = ask
        )
    }
}
