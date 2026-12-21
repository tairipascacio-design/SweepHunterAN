package com.example.data

import com.example.engine.MainnetGuard
import com.example.model.AssetMeta
import com.example.model.BookQuote
import com.example.model.Candle
import com.example.model.ScannerToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToLong

data class ScanResult(
    val tokens: List<ScannerToken>,
    val metaMap: Map<String, AssetMeta>
)

/**
 * Cliente SOLO LECTURA para Hyperliquid L1 Mainnet.
 * Consume endpoints públicos: metaAndAssetCtxs, candleSnapshot, WS l2Book, WS trades y ping/pong RTT.
 * Prohibido testnet o cualquier host distinto de api.hyperliquid.xyz.
 */
class HyperliquidClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var currentWsSymbol: String? = null
    private var pendingPingSentAt: Long? = null

    suspend fun fetchMetaAndScan(
        topN: Int = 54,
        minDayVolumeUsd: Double = 500_000.0,
        rsiBySymbol: Map<String, Double> = emptyMap()
    ): ScanResult = withContext(Dispatchers.IO) {
        val url = MainnetGuard.assertMainnetUrl(MainnetGuard.INFO_URL)
        val body = JSONObject().put("type", "metaAndAssetCtxs").toString()
        val req = Request.Builder().url(url).post(body.toRequestBody(jsonMedia)).build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Hyperliquid metaAndAssetCtxs HTTP ${resp.code}")
            val raw = resp.body?.string().orEmpty()
            val arr = JSONArray(raw)
            if (arr.length() < 2) error("Respuesta inválida de metaAndAssetCtxs")

            val universe = arr.getJSONObject(0).optJSONArray("universe") ?: JSONArray()
            val ctxs = arr.getJSONArray(1)
            val metaMap = mutableMapOf<String, AssetMeta>()
            val rows = mutableListOf<ScannerToken>()

            val count = min(universe.length(), ctxs.length())
            for (i in 0 until count) {
                val asset = universe.optJSONObject(i) ?: continue
                val ctx = ctxs.optJSONObject(i) ?: continue
                if (asset.optBoolean("isDelisted", false)) continue
                val coin = asset.optString("name", "").uppercase()
                if (coin.isBlank()) continue

                val szDec = asset.optInt("szDecimals", 4)
                val maxLev = asset.optInt("maxLeverage", 20)
                val onlyIso = asset.optBoolean("onlyIsolated", false)
                metaMap[coin] = AssetMeta(coin, i, szDec, maxLev, onlyIso)

                val markPx = ctx.optString("markPx", "").toDoubleOrNull()
                    ?: ctx.optString("midPx", "").toDoubleOrNull() ?: 0.0
                if (!markPx.isFinite() || markPx <= 0.0) continue

                val prevDayPx = ctx.optString("prevDayPx", "").toDoubleOrNull() ?: markPx
                val dayVlm = ctx.optString("dayNtlVlm", "0").toDoubleOrNull() ?: 0.0
                if (dayVlm < minDayVolumeUsd) continue

                val oi = ctx.optString("openInterest", "0").toDoubleOrNull() ?: 0.0
                val funding = ctx.optString("funding", "0").toDoubleOrNull() ?: 0.0
                val changePct = if (prevDayPx > 0.0) ((markPx - prevDayPx) / prevDayPx) * 100.0 else 0.0

                val trend = when {
                    changePct >= 1.5 -> "ALCISTA"
                    changePct <= -1.5 -> "BAJISTA"
                    else -> "LATERAL"
                }
                val rsi = rsiBySymbol[coin]
                val volScore = if (dayVlm > 0) log10(dayVlm) * 12.0 else 0.0
                val moveScore = min(25.0, abs(changePct) * 2.2)
                val rsiBoost = if (rsi != null) min(12.0, abs(rsi - 50.0) * 0.35) else 0.0
                val score = ((volScore + moveScore + rsiBoost) * 100.0).roundToLong() / 100.0

                rows.add(
                    ScannerToken(
                        symbol = coin,
                        assetIndex = i,
                        szDecimals = szDec,
                        maxLeverage = maxLev,
                        markPx = markPx,
                        prevDayPx = prevDayPx,
                        changePct = (changePct * 100.0).roundToLong() / 100.0,
                        dayNtlVlm = dayVlm.roundToLong(),
                        openInterestUsd = (oi * markPx).roundToLong(),
                        fundingBps = (funding * 10_000.0 * 1000.0).roundToLong() / 1000.0,
                        trend = trend,
                        rsi = rsi,
                        score = score
                    )
                )
            }

            rows.sortWith(compareByDescending<ScannerToken> { it.score }.thenByDescending { it.dayNtlVlm })
            ScanResult(tokens = rows.take(topN), metaMap = metaMap)
        }
    }

    suspend fun fetchCandles(
        symbol: String,
        interval: String,
        count: Int = 180
    ): List<Candle> = withContext(Dispatchers.IO) {
        val url = MainnetGuard.assertMainnetUrl(MainnetGuard.INFO_URL)
        val intervalMs = when (interval) {
            "1m" -> 60_000L
            "3m" -> 3 * 60_000L
            "5m" -> 5 * 60_000L
            "15m" -> 15 * 60_000L
            "30m" -> 30 * 60_000L
            "1h" -> 60 * 60_000L
            "4h" -> 4 * 60 * 60_000L
            "1d" -> 24 * 60 * 60_000L
            else -> 5 * 60_000L
        }
        val endMs = System.currentTimeMillis()
        val startMs = endMs - intervalMs * (count + 5)

        val payload = JSONObject().apply {
            put("type", "candleSnapshot")
            put("req", JSONObject().apply {
                put("coin", symbol.uppercase())
                put("interval", interval)
                put("startTime", startMs)
                put("endTime", endMs)
            })
        }

        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonMedia)).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Hyperliquid candleSnapshot HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string().orEmpty())
            val out = ArrayList<Candle>(arr.length())
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val o = c.optString("o").toDoubleOrNull() ?: continue
                val h = c.optString("h").toDoubleOrNull() ?: continue
                val l = c.optString("l").toDoubleOrNull() ?: continue
                val cl = c.optString("c").toDoubleOrNull() ?: continue
                val v = c.optString("v", "0").toDoubleOrNull() ?: 0.0
                out.add(
                    Candle(
                        openTime = c.optLong("t", 0L),
                        closeTime = c.optLong("T", 0L),
                        symbol = symbol.uppercase(),
                        interval = interval,
                        open = o,
                        high = h,
                        low = l,
                        close = cl,
                        volume = v,
                        trades = c.optInt("n", 0)
                    )
                )
            }
            out.sortBy { it.openTime }
            out
        }
    }

    fun connectWebSocket(
        symbol: String,
        onOpen: () -> Unit,
        onBook: (BookQuote) -> Unit,
        onTrade: (symbol: String, px: Double, sz: Double, side: String, ts: Long) -> Unit,
        onPong: (rttMs: Long) -> Unit,
        onClosed: (String) -> Unit
    ) {
        disconnectWebSocket()
        val url = MainnetGuard.assertMainnetUrl(MainnetGuard.WS_URL)
        currentWsSymbol = symbol.uppercase()

        val req = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onOpen()
                subscribeSymbol(webSocket, symbol.uppercase())
                sendPing()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val obj = JSONObject(text)
                    val channel = obj.optString("channel", "")
                    when (channel) {
                        "pong" -> {
                            val sent = pendingPingSentAt
                            if (sent != null) {
                                pendingPingSentAt = null
                                val rtt = (System.currentTimeMillis() - sent).coerceAtLeast(1L)
                                onPong(rtt)
                            }
                        }
                        "l2Book" -> {
                            val data = obj.optJSONObject("data") ?: return
                            val coin = data.optString("coin", "").uppercase()
                            val ts = data.optLong("time", System.currentTimeMillis())
                            val levels = data.optJSONArray("levels") ?: return
                            if (levels.length() < 2) return
                            val bids = levels.optJSONArray(0) ?: return
                            val asks = levels.optJSONArray(1) ?: return
                            if (bids.length() == 0 || asks.length() == 0) return
                            val b0 = bids.getJSONObject(0)
                            val a0 = asks.getJSONObject(0)
                            val bidPx = b0.optString("px").toDoubleOrNull() ?: return
                            val askPx = a0.optString("px").toDoubleOrNull() ?: return
                            val bidSz = b0.optString("sz", "0").toDoubleOrNull() ?: 0.0
                            val askSz = a0.optString("sz", "0").toDoubleOrNull() ?: 0.0
                            onBook(BookQuote(coin, bidPx, askPx, bidSz, askSz, ts, System.currentTimeMillis()))
                        }
                        "trades" -> {
                            val arr = obj.optJSONArray("data") ?: return
                            for (i in 0 until arr.length()) {
                                val t = arr.optJSONObject(i) ?: continue
                                val coin = t.optString("coin", "").uppercase()
                                val px = t.optString("px").toDoubleOrNull() ?: continue
                                val sz = t.optString("sz").toDoubleOrNull() ?: continue
                                val side = t.optString("side", "B")
                                val ts = t.optLong("time", System.currentTimeMillis())
                                onTrade(coin, px, sz, side, ts)
                            }
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onClosed(t.message ?: "WS failure")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onClosed(reason.ifBlank { "WS closed ($code)" })
            }
        })
    }

    fun switchSymbolSubscription(newSymbol: String) {
        val ws = webSocket ?: return
        val prev = currentWsSymbol
        val next = newSymbol.uppercase()
        if (prev == next) return
        if (prev != null) {
            unsubscribeSymbol(ws, prev)
        }
        currentWsSymbol = next
        subscribeSymbol(ws, next)
    }

    fun sendPing() {
        val ws = webSocket ?: return
        pendingPingSentAt = System.currentTimeMillis()
        ws.send(JSONObject().put("method", "ping").toString())
    }

    private fun subscribeSymbol(ws: WebSocket, symbol: String) {
        val l2 = JSONObject().put("method", "subscribe")
            .put("subscription", JSONObject().put("type", "l2Book").put("coin", symbol))
        val tr = JSONObject().put("method", "subscribe")
            .put("subscription", JSONObject().put("type", "trades").put("coin", symbol))
        ws.send(l2.toString())
        ws.send(tr.toString())
    }

    private fun unsubscribeSymbol(ws: WebSocket, symbol: String) {
        val l2 = JSONObject().put("method", "unsubscribe")
            .put("subscription", JSONObject().put("type", "l2Book").put("coin", symbol))
        val tr = JSONObject().put("method", "unsubscribe")
            .put("subscription", JSONObject().put("type", "trades").put("coin", symbol))
        ws.send(l2.toString())
        ws.send(tr.toString())
    }

    fun disconnectWebSocket() {
        runCatching { webSocket?.close(1000, "client shutdown") }
        webSocket = null
        currentWsSymbol = null
        pendingPingSentAt = null
    }
}
