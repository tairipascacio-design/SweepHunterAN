package com.example.data

import android.content.Context
import com.example.model.JournalTrade
import com.example.model.Regime
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Persistencia determinista en disco (`trades.jsonl`) en filesDir.
 * Port exacto de storage/journal.js.
 */
class JournalStorage(context: Context) {
    private val file = File(context.filesDir, "trades.jsonl")

    private val isoDay = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun todayStr(): String = synchronized(isoDay) { isoDay.format(Date()) }

    @Synchronized
    fun appendTrade(trade: JournalTrade): JournalTrade {
        val obj = JSONObject().apply {
            put("date", trade.date)
            put("ts", trade.ts)
            put("mode", trade.mode)
            put("symbol", trade.symbol)
            put("setup", trade.setup)
            put("regime", trade.regime.name)
            put("direction", trade.direction)
            trade.entryPrice?.let { put("entryPrice", it) }
            trade.exitPrice?.let { put("exitPrice", it) }
            trade.qty?.let { put("qty", it) }
            put("pnlBruto", trade.pnlBruto)
            put("fees", trade.fees)
            put("funding", trade.funding)
            put("slippage", trade.slippage)
            put("pnlNeto", trade.pnlNeto)
            trade.latencyMs?.let { put("latencyMs", it) }
        }
        file.appendText(obj.toString() + "\n", Charsets.UTF_8)
        return trade
    }

    @Synchronized
    fun loadTrades(): List<JournalTrade> {
        if (!file.exists()) return emptyList()
        val out = mutableListOf<JournalTrade>()
        file.forEachLine(Charsets.UTF_8) { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachLine
            runCatching {
                val o = JSONObject(line)
                val regime = runCatching { Regime.valueOf(o.optString("regime", "RANGO")) }
                    .getOrDefault(Regime.RANGO)
                out.add(
                    JournalTrade(
                        date = o.optString("date", todayStr()),
                        ts = o.optLong("ts", 0L),
                        mode = o.optString("mode", "PAPER"),
                        symbol = o.optString("symbol", "BTC"),
                        setup = o.optString("setup", "sweepDown"),
                        regime = regime,
                        direction = o.optString("direction", "LONG"),
                        entryPrice = if (o.has("entryPrice") && !o.isNull("entryPrice")) o.getDouble("entryPrice") else null,
                        exitPrice = if (o.has("exitPrice") && !o.isNull("exitPrice")) o.getDouble("exitPrice") else null,
                        qty = if (o.has("qty") && !o.isNull("qty")) o.getDouble("qty") else null,
                        pnlBruto = o.optDouble("pnlBruto", 0.0),
                        fees = o.optDouble("fees", 0.0),
                        funding = o.optDouble("funding", 0.0),
                        slippage = o.optDouble("slippage", 0.0),
                        pnlNeto = o.optDouble("pnlNeto", 0.0),
                        latencyMs = if (o.has("latencyMs") && !o.isNull("latencyMs")) o.getLong("latencyMs") else null
                    )
                )
            }
        }
        return out.sortedByDescending { it.ts }
    }

    fun computeDailyPnl(trades: List<JournalTrade>, dateStr: String = todayStr()): Double {
        val sum = trades.filter { it.date == dateStr && it.pnlNeto.isFinite() }.sumOf { it.pnlNeto }
        return (sum * 10_000.0).roundToLong() / 10_000.0
    }
}
