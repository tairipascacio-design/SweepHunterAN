package com.example.engine

import android.content.Context
import com.example.data.HyperliquidClient
import com.example.data.JournalStorage
import com.example.model.AgentStatus
import com.example.model.AssetMeta
import com.example.model.BookQuote
import com.example.model.Candle
import com.example.model.EngineEvent
import com.example.model.EngineParams
import com.example.model.EngineState
import com.example.model.JournalTrade
import com.example.model.OpenOrderRow
import com.example.model.PipelineEvaluation
import com.example.model.PositionRow
import com.example.model.ReconcileState
import com.example.model.Regime
import com.example.model.RegimeIndicators
import com.example.model.ScannerSnapshot
import com.example.model.StageState
import com.example.model.TradingMode
import com.example.model.WsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Orquestador determinista y fail-closed HL Sweep para Android.
 * Opera exclusivamente en modo PAPER sobre datos reales públicos de Hyperliquid L1 Mainnet.
 * No almacena llaves privadas ni ejecuta firmas EIP-712 en el dispositivo.
 */
class TradingEngine(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val client = HyperliquidClient()
    val journal = JournalStorage(context)

    private var params = EngineParams()
    private val scorer = StrategyScorer(
        minTrades = params.risk.minTradesForBoost,
        maxWeight = params.risk.maxWeight,
        minWeight = params.risk.minWeight
    )
    private val levelsMgr = LiquidityLevelsManager(
        swingLookback = params.swingLookback,
        maxSwingsPerSide = params.maxSwingsPerSide,
        consumedCooldownMs = params.consumedCooldownMs
    )
    private val riskGuard = RiskGuard(
        maxConcurrentPerSymbol = params.risk.maxConcurrentPerSymbol,
        stopLossCooldownMs = params.risk.stopLossCooldownMs
    )
    private val tapeEngine = TapeEngine(params.phase1Tape)

    private val books = ConcurrentHashMap<String, BookQuote>()
    private val candlesBySym = ConcurrentHashMap<String, List<Candle>>()
    private val dailyCandlesBySym = ConcurrentHashMap<String, List<Candle>>()
    private val metaBySym = ConcurrentHashMap<String, AssetMeta>()
    private val rsiBySym = ConcurrentHashMap<String, Double>()
    private val pipelineBySym = ConcurrentHashMap<String, PipelineEvaluation>()
    private val recentEvents = CopyOnWriteArrayList<EngineEvent>()

    @Volatile private var paused = false
    @Volatile private var started = false
    @Volatile private var activeSymbol = "BTC"
    @Volatile private var watchedSymbols = listOf("BTC", "ETH", "SOL")
    @Volatile private var scannerSnapshot: ScannerSnapshot? = null
    @Volatile private var lastReconcile: ReconcileState? = null
    @Volatile private var lastAgentStatus: AgentStatus? = null
    @Volatile private var tradesCache: List<JournalTrade> = emptyList()
    @Volatile private var today = journal.todayStr()
    @Volatile private var dailyPnl = 0.0
    @Volatile private var errorMsg: String? = null

    @Volatile private var wsState = WsState(
        url = MainnetGuard.WS_URL,
        connected = false,
        stable = false,
        rttMs = null,
        lastPongAt = null,
        consecutiveGoodPongs = 0,
        stablePongsRequired = params.guards.stablePongsRequired,
        reconnectAttempts = 0
    )

    private var loopJob: Job? = null
    private var scanJob: Job? = null
    private var wsReconnectJob: Job? = null

    private val _state = MutableStateFlow(EngineState(today = today))
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _trades = MutableStateFlow<List<JournalTrade>>(emptyList())
    val trades: StateFlow<List<JournalTrade>> = _trades.asStateFlow()

    init {
        tradesCache = journal.loadTrades()
        _trades.value = tradesCache
        scorer.rebuild(tradesCache)
        dailyPnl = journal.computeDailyPnl(tradesCache, today)
        lastAgentStatus = buildReadOnlyAgentStatus()
        pushEvent("BOOT", "BTC", "Motor HL Sweep inicializado (PAPER · solo lectura Mainnet).")
        emitState()
    }

    fun start() {
        if (started) return
        started = true
        connectWs()
        startLoops()
        scope.launch {
            runScanner()
            loadSymbolData(activeSymbol, params.market.interval)
            reconcile()
            emitState()
        }
    }

    fun stop() {
        started = false
        loopJob?.cancel()
        scanJob?.cancel()
        wsReconnectJob?.cancel()
        client.disconnectWebSocket()
    }

    private fun startLoops() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(2_000L)
                ticks++
                if (ticks % 7 == 0 && wsState.connected) {
                    runCatching { client.sendPing() }
                }
                refreshDailyReset()
                updatePaperPositionsMtm()
                emitState()
            }
        }

        scanJob?.cancel()
        scanJob = scope.launch {
            while (isActive) {
                delay(params.scannerRefreshMs)
                runCatching { runScanner() }
            }
        }
    }

    private fun connectWs() {
        val sym = activeSymbol
        client.connectWebSocket(
            symbol = sym,
            onOpen = {
                wsState = wsState.copy(connected = true, stable = false, consecutiveGoodPongs = 0)
                pushEvent("WS_RECONNECTED", sym, "WebSocket conectado a Hyperliquid L1 Mainnet.")
                emitState()
            },
            onBook = { quote ->
                books[quote.symbol] = quote
            },
            onTrade = { coin, px, sz, side, ts ->
                handleLiveTradePrint(coin, px, sz, side, ts)
            },
            onPong = { rttMs ->
                val wasStable = wsState.stable
                val good = if (rttMs <= params.guards.maxLatencyMs) wsState.consecutiveGoodPongs + 1 else 0
                val nowStable = good >= params.guards.stablePongsRequired
                wsState = wsState.copy(
                    connected = true,
                    rttMs = rttMs,
                    lastPongAt = System.currentTimeMillis(),
                    consecutiveGoodPongs = good,
                    stable = nowStable
                )
                if (!wasStable && nowStable) {
                    pushEvent("WS_STABLE", activeSymbol, "RTT estable (${rttMs}ms · $good/${params.guards.stablePongsRequired} pongs).")
                }
                emitState()
            },
            onClosed = { reason ->
                val attempts = wsState.reconnectAttempts + 1
                wsState = wsState.copy(connected = false, stable = false, consecutiveGoodPongs = 0, reconnectAttempts = attempts)
                pushEvent("WS_DISCONNECTED", activeSymbol, "WS cerrado: $reason. Reconectando…")
                emitState()
                scheduleReconnect(attempts)
            }
        )
    }

    private fun scheduleReconnect(attempts: Int) {
        if (!started) return
        wsReconnectJob?.cancel()
        val backoff = (1_500L * attempts.coerceAtMost(8)).coerceAtMost(20_000L)
        wsReconnectJob = scope.launch {
            delay(backoff)
            if (started) connectWs()
        }
    }

    suspend fun runScanner(): ScannerSnapshot? {
        return try {
            val res = client.fetchMetaAndScan(
                topN = params.scannerTopN,
                minDayVolumeUsd = params.minDayVolumeUsd,
                rsiBySymbol = rsiBySym.toMap()
            )
            metaBySym.putAll(res.metaMap)
            val snap = ScannerSnapshot(
                mode = "AUTO_DYNAMIC",
                targetCount = params.scannerTopN,
                totalScanned = res.tokens.size,
                lastScanAt = System.currentTimeMillis(),
                btcLock = false,
                tokens = res.tokens
            )
            scannerSnapshot = snap
            if (res.tokens.isNotEmpty()) {
                val quick = res.tokens.take(6).map { it.symbol }
                watchedSymbols = (listOf(activeSymbol) + quick).distinct().take(6)
            }
            errorMsg = null
            emitState()
            snap
        } catch (e: Exception) {
            errorMsg = "Error escaneando Mainnet: ${e.message}"
            emitState()
            scannerSnapshot
        }
    }

    suspend fun setSymbolAndInterval(symbol: String?, interval: String?) {
        val nextSym = symbol?.uppercase()?.takeIf { it.isNotBlank() } ?: activeSymbol
        val nextIv = interval?.takeIf { it in MainnetGuard.ALLOWED_INTERVALS } ?: params.market.interval
        val changedSym = nextSym != activeSymbol
        activeSymbol = nextSym
        params = params.copy(market = params.market.copy(interval = nextIv))
        if (nextSym !in watchedSymbols) {
            watchedSymbols = (listOf(nextSym) + watchedSymbols).distinct().take(6)
        }
        if (changedSym) {
            client.switchSymbolSubscription(nextSym)
        }
        emitState()
        loadSymbolData(nextSym, nextIv)
        emitState()
    }

    private suspend fun loadSymbolData(symbol: String, interval: String) {
        try {
            val candles = client.fetchCandles(symbol, interval, params.market.candleHistoryCount)
            val daily = client.fetchCandles(symbol, "1d", 10)
            candlesBySym[symbol] = candles
            dailyCandlesBySym[symbol] = daily

            val closes = candles.map { it.close }
            RegimeClassifier.computeRsi(closes, 14)?.let { rsi ->
                rsiBySym[symbol] = rsi
                scannerSnapshot = scannerSnapshot?.let { snap ->
                    snap.copy(tokens = snap.tokens.map { if (it.symbol == symbol) it.copy(rsi = rsi) else it })
                }
            }

            levelsMgr.update(symbol, daily, candles)
            evaluatePhase2Pipeline(symbol)
            errorMsg = null
        } catch (e: Exception) {
            errorMsg = "Error cargando velas $symbol ($interval): ${e.message}"
        }
    }

    private fun handleLiveTradePrint(symbol: String, px: Double, sz: Double, side: String, ts: Long) {
        tapeEngine.recordTrade(symbol, px, sz, side, ts)

        val activePos = riskGuard.activePositions[symbol]
        if (activePos != null && activePos.phase == "PHASE1_TAPE") {
            val nextStop = tapeEngine.computeUpdatedTrailingStop(activePos, px)
            if (nextStop != null) {
                riskGuard.registerPosition(symbol, activePos.copy(stopPrice = nextStop))
            }
            checkPaperExit(activePos, px)
            return
        } else if (activePos != null) {
            checkPaperExit(activePos, px)
            return
        }

        if (paused || !params.phase1Tape.enabled) return
        val book = books[symbol] ?: return
        val hit = tapeEngine.evaluatePhase1(symbol, params.triggers.whaleFilterEnabled) ?: return

        executeValidatedPaperSignal(
            symbol = symbol,
            phase = "PHASE1_TAPE",
            setup = if (hit.direction == "LONG") "sweepDown" else "sweepUp",
            label = "Fase 1 Tape (${hit.direction})",
            direction = hit.direction,
            entryPrice = hit.entryPrice,
            stopPrice = hit.stopPrice,
            takeProfitPrice = null,
            levelId = null,
            trailActivateBps = hit.activateBps,
            trailBps = hit.trailBps,
            book = book
        )
    }

    private fun evaluatePhase2Pipeline(symbol: String) {
        val candles = candlesBySym[symbol].orEmpty()
        if (candles.size < 3) return
        val closedCandle = candles[candles.size - 2]
        val prevCandle = candles[candles.size - 3]
        val book = books[symbol]

        val stages = linkedMapOf<String, StageState>()
        val guard = LatencyGuard.check(
            serverTs = book?.serverTs,
            rttMs = wsState.rttMs,
            wsConnected = wsState.connected,
            wsStable = wsState.stable,
            bestBid = book?.bestBid,
            bestAsk = book?.bestAsk,
            maxLatencyMs = params.guards.maxLatencyMs,
            maxSpreadBps = params.guards.maxSpreadBps
        )
        stages["latencyGuard"] = StageState(
            status = if (guard.ok) "PASS" else "BLOCK",
            detail = if (guard.ok) "RTT ${guard.latencyMs ?: "—"}ms · Spread ${guard.spreadBps ?: "—"}bps" else guard.reason
        )

        val ind = RegimeClassifier.computeIndicators(candles.dropLast(1), params.adxPeriod, params.atrPeriod)
        val regime = RegimeClassifier.classify(ind.adx, ind.atrPct, params.adxTrendThreshold, params.atrChaosPct)
        stages["regime"] = StageState(
            status = if (ind.ok) "PASS" else "SKIP",
            detail = if (ind.ok) "${regime.name} · ADX ${ind.adx} · ATR% ${ind.atrPct}%" else (ind.reason ?: "Sin datos")
        )

        val activeLevels = levelsMgr.getActiveLevels(symbol)
        val consumedCount = levelsMgr.getLevels(symbol).count { it.status == "CONSUMED" }
        stages["levels"] = StageState(
            status = if (activeLevels.isNotEmpty()) "PASS" else "SKIP",
            detail = "${activeLevels.size} activos · $consumedCount consumed"
        )

        if (!params.phase2Pullback.enabled) {
            stages["sweepDetector"] = StageState("SKIP", "Fase 2 desactivada")
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "SKIP", "PHASE2_DISABLED", System.currentTimeMillis(), stages)
            return
        }

        val tape = tapeEngine.getMetrics(symbol)
        val trig = TriggersEngine.evaluateSixTriggers(
            candle = closedCandle,
            prevCandle = prevCandle,
            activeLevels = activeLevels,
            triggersCfg = params.triggers,
            minWickRatio = params.minWickRatio,
            touchToleranceBps = params.touchToleranceBps,
            tapeMetrics = tape
        )

        val hit = trig.hit
        if (hit == null) {
            stages["sweepDetector"] = StageState("SKIP", trig.rejectedReason ?: "NO_TRIGGER")
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "HOLD", trig.rejectedReason ?: "NO_TRIGGER", System.currentTimeMillis(), stages)
            return
        }

        stages["sweepDetector"] = StageState("PASS", "${hit.label} (${hit.levelKind}) · wick ${(hit.wickRatio * 100).toInt()}%")

        if (paused || !guard.ok || book == null) {
            stages["broker"] = StageState("BLOCK", if (paused) "PAUSED" else guard.reason)
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "BLOCK", if (paused) "PAUSED" else guard.reason, System.currentTimeMillis(), stages)
            return
        }

        val stopDist = abs(closedCandle.close - hit.sweepExtreme).coerceAtLeast(closedCandle.close * 0.0015)
        val stopPrice = if (hit.direction == "LONG") closedCandle.close - stopDist else closedCandle.close + stopDist
        val tpDist = stopDist * params.phase2Pullback.takeProfitRR
        val tpPrice = if (hit.direction == "LONG") closedCandle.close + tpDist else closedCandle.close - tpDist

        executeValidatedPaperSignal(
            symbol = symbol,
            phase = "PHASE2_PULLBACK",
            setup = if (hit.direction == "LONG") "sweepDown" else "sweepUp",
            label = hit.label,
            direction = hit.direction,
            entryPrice = closedCandle.close,
            stopPrice = stopPrice,
            takeProfitPrice = tpPrice,
            levelId = hit.levelId,
            trailActivateBps = null,
            trailBps = null,
            book = book
        )
    }

    private fun executeValidatedPaperSignal(
        symbol: String,
        phase: String,
        setup: String,
        label: String,
        direction: String,
        entryPrice: Double,
        stopPrice: Double,
        takeProfitPrice: Double?,
        levelId: String?,
        trailActivateBps: Double?,
        trailBps: Double?,
        book: BookQuote
    ) {
        val stages = linkedMapOf<String, StageState>()
        val guard = LatencyGuard.check(
            serverTs = book.serverTs,
            rttMs = wsState.rttMs,
            wsConnected = wsState.connected,
            wsStable = wsState.stable,
            bestBid = book.bestBid,
            bestAsk = book.bestAsk,
            maxLatencyMs = params.guards.maxLatencyMs,
            maxSpreadBps = params.guards.maxSpreadBps
        )
        stages["latencyGuard"] = StageState(
            if (guard.ok) "PASS" else "BLOCK",
            if (guard.ok) "RTT ${guard.latencyMs}ms · Spread ${guard.spreadBps}bps" else guard.reason
        )
        if (!guard.ok) {
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "BLOCK", guard.reason, System.currentTimeMillis(), stages)
            return
        }

        val candles = candlesBySym[symbol].orEmpty()
        val ind = RegimeClassifier.computeIndicators(candles.dropLast(1), params.adxPeriod, params.atrPeriod)
        val regime = if (ind.ok) RegimeClassifier.classify(ind.adx, ind.atrPct, params.adxTrendThreshold, params.atrChaosPct) else Regime.RANGO
        stages["regime"] = StageState("PASS", "${regime.name} · ADX ${if (ind.ok) ind.adx else "—"}")
        stages["levels"] = StageState("PASS", "${levelsMgr.getActiveLevels(symbol).size} activos")
        stages["sweepDetector"] = StageState("PASS", "$label · $direction")

        val scoreRow = scorer.evaluate(setup, regime)
        stages["scorer"] = StageState("PASS", "${scoreRow.status} · peso ${scoreRow.weight}x")

        val (canOpen, riskReason) = riskGuard.canOpenPosition(symbol)
        stages["riskGuard"] = StageState(if (canOpen) "PASS" else "BLOCK", riskReason)
        if (!canOpen) {
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "BLOCK", riskReason, System.currentTimeMillis(), stages)
            return
        }

        val szDecimals = metaBySym[symbol]?.szDecimals ?: 4
        val sizeRes = OrderSizer.computeOrderSize(
            entryPrice = entryPrice,
            stopPrice = stopPrice,
            weight = scoreRow.weight,
            dailyPnl = dailyPnl,
            riskCfg = params.risk,
            szDecimals = szDecimals,
            leverage = params.market.leverage,
            isCross = params.market.isCross
        )
        stages["sizing"] = StageState(
            if (sizeRes.ok) "PASS" else "BLOCK",
            if (sizeRes.ok) "Qty ${sizeRes.qty} · $${sizeRes.notionalUsd} · Margen $${sizeRes.requiredMarginUsd}" else (sizeRes.reason ?: "BLOCK")
        )
        if (!sizeRes.ok) {
            pipelineBySym[symbol] = PipelineEvaluation(symbol, "BLOCK", sizeRes.reason ?: "SIZING_BLOCK", System.currentTimeMillis(), stages)
            return
        }

        val pos = PositionRow(
            coin = symbol,
            direction = direction,
            qty = sizeRes.qty,
            entryPrice = entryPrice,
            stopPrice = stopPrice,
            takeProfitPrice = takeProfitPrice,
            leverage = params.market.leverage,
            marginType = sizeRes.marginMode,
            source = "PAPER",
            phase = phase,
            setup = setup,
            regime = regime,
            openedAt = System.currentTimeMillis(),
            trailActivateBps = trailActivateBps,
            trailBps = trailBps
        )
        riskGuard.registerPosition(symbol, pos)
        riskGuard.markLeverageApplied(symbol, params.market.leverage, params.market.isCross)
        if (levelId != null) levelsMgr.markConsumed(symbol, levelId)

        stages["broker"] = StageState("PASS", "PAPER IOC · SL/TP reduceOnly")
        stages["journal"] = StageState("PASS", "${tradesCache.size} trades en disco")
        pipelineBySym[symbol] = PipelineEvaluation(symbol, "PAPER_EXECUTED", label, System.currentTimeMillis(), stages)

        pushEvent(
            "PAPER_EXECUTED",
            symbol,
            "$direction ${sizeRes.qty} @ ${"%.4f".format(entryPrice)} · SL ${"%.4f".format(stopPrice)} ($label)"
        )
        reconcileLocalPaper()
        emitState()
    }

    private fun checkPaperExit(pos: PositionRow, currentPx: Double) {
        val sl = pos.stopPrice
        val tp = pos.takeProfitPrice
        val hitSl = sl != null && ((pos.direction == "LONG" && currentPx <= sl) || (pos.direction == "SHORT" && currentPx >= sl))
        val hitTp = tp != null && ((pos.direction == "LONG" && currentPx >= tp) || (pos.direction == "SHORT" && currentPx <= tp))
        if (!hitSl && !hitTp) return

        val exitPx = if (hitSl) sl!! else tp!!
        val sign = if (pos.direction == "LONG") 1.0 else -1.0
        val pnlBruto = (exitPx - pos.entryPrice) * pos.qty * sign
        val notional = pos.qty * pos.entryPrice
        val fees = notional * 0.0007 // taker round-trip approx
        val slippage = notional * 0.0002
        val funding = 0.0
        val pnlNeto = pnlBruto - fees - funding - slippage

        val trade = JournalTrade(
            date = journal.todayStr(),
            ts = System.currentTimeMillis(),
            mode = "PAPER",
            symbol = pos.coin,
            setup = pos.setup,
            regime = pos.regime,
            direction = pos.direction,
            entryPrice = pos.entryPrice,
            exitPrice = exitPx,
            qty = pos.qty,
            pnlBruto = (pnlBruto * 100.0).roundToLong() / 100.0,
            fees = (fees * 100.0).roundToLong() / 100.0,
            funding = funding,
            slippage = (slippage * 100.0).roundToLong() / 100.0,
            pnlNeto = (pnlNeto * 100.0).roundToLong() / 100.0,
            latencyMs = wsState.rttMs
        )
        journal.appendTrade(trade)
        tradesCache = listOf(trade) + tradesCache
        _trades.value = tradesCache
        scorer.recordTrade(trade)
        dailyPnl = journal.computeDailyPnl(tradesCache, today)
        riskGuard.clearPosition(pos.coin, wasStopLoss = hitSl)
        pushEvent(
            "TRADE_CLOSED",
            pos.coin,
            "${if (hitSl) "SL" else "TP"} ${pos.direction} · PnL neto ${if (trade.pnlNeto >= 0) "+" else ""}$${"%.2f".format(trade.pnlNeto)}"
        )
        reconcileLocalPaper()
        emitState()
    }

    private fun updatePaperPositionsMtm() {
        for ((sym, pos) in riskGuard.activePositions.entries) {
            val book = books[sym] ?: continue
            val mid = (book.bestBid + book.bestAsk) / 2.0
            val sign = if (pos.direction == "LONG") 1.0 else -1.0
            val uPnl = (mid - pos.entryPrice) * pos.qty * sign
            riskGuard.activePositions[sym] = pos.copy(unrealizedPnl = (uPnl * 100.0).roundToLong() / 100.0)
        }
        lastReconcile?.let {
            if (!it.syncedFromExchange) reconcileLocalPaper()
        }
    }

    fun reconcile(): ReconcileState {
        val state = reconcileLocalPaper()
        pushEvent("RECONCILE", activeSymbol, state.reason)
        emitState()
        return state
    }

    private fun reconcileLocalPaper(): ReconcileState {
        val positions = riskGuard.activePositions.values.toList()
        val orders = mutableListOf<OpenOrderRow>()
        for (p in positions) {
            p.stopPrice?.let { sl ->
                orders.add(OpenOrderRow(coin = p.coin, kind = "SL reduceOnly", triggerPx = sl, sz = p.qty, reduceOnly = true, cloid = "paper-sl-${p.coin.lowercase()}"))
            }
            p.takeProfitPrice?.let { tp ->
                orders.add(OpenOrderRow(coin = p.coin, kind = "TP reduceOnly", triggerPx = tp, sz = p.qty, reduceOnly = true, cloid = "paper-tp-${p.coin.lowercase()}"))
            }
        }
        val rec = ReconcileState(
            ok = true,
            syncedFromExchange = false,
            reason = "Modo PAPER local (${positions.size} posiciones simuladas · feed público Mainnet)",
            accountValueUsd = null,
            totalMarginUsedUsd = null,
            withdrawableUsd = null,
            positions = positions,
            openOrders = orders,
            orphanedPositions = emptyList(),
            reconciledAt = System.currentTimeMillis()
        )
        lastReconcile = rec
        return rec
    }

    fun refreshAgentStatus(): AgentStatus {
        val st = buildReadOnlyAgentStatus()
        lastAgentStatus = st
        emitState()
        return st
    }

    private fun buildReadOnlyAgentStatus(): AgentStatus = AgentStatus(
        network = "mainnet",
        mode = TradingMode.PAPER,
        masterConfigured = false,
        masterMasked = null,
        agentConfigured = false,
        agentMasked = null,
        agentValid = false,
        authorizedOnMainnet = false,
        agentName = null,
        validUntil = null,
        agentsCount = 0,
        checkedAt = System.currentTimeMillis(),
        reason = "Modo PAPER (solo lectura pública en Mainnet, sin llaves privadas en el dispositivo)"
    )

    fun setPaused(next: Boolean) {
        paused = next
        pushEvent(if (next) "PAUSED" else "RESUMED", activeSymbol, if (next) "Evaluación pausada manualmente." else "Evaluación reanudada.")
        emitState()
    }

    fun toggleTrigger(key: String, value: Boolean) {
        val t = params.triggers
        val updated = when (key) {
            "sweepLow" -> t.copy(sweepLow = value)
            "sweepHigh" -> t.copy(sweepHigh = value)
            "fakeoutUp" -> t.copy(fakeoutUp = value)
            "fakeoutDown" -> t.copy(fakeoutDown = value)
            "supportBounce" -> t.copy(supportBounce = value)
            "resistanceReject" -> t.copy(resistanceReject = value)
            "whaleFilterEnabled" -> t.copy(whaleFilterEnabled = value)
            else -> t
        }
        params = params.copy(triggers = updated)
        emitState()
    }

    fun togglePhase(phase1Enabled: Boolean? = null, phase2Enabled: Boolean? = null) {
        val nextP1 = phase1Enabled?.let { params.phase1Tape.copy(enabled = it) } ?: params.phase1Tape
        val nextP2 = phase2Enabled?.let { params.phase2Pullback.copy(enabled = it) } ?: params.phase2Pullback
        tapeEngine.cfg = nextP1
        params = params.copy(phase1Tape = nextP1, phase2Pullback = nextP2)
        emitState()
    }

    private fun refreshDailyReset() {
        val nowDay = journal.todayStr()
        if (nowDay != today) {
            today = nowDay
            dailyPnl = journal.computeDailyPnl(tradesCache, today)
        }
    }

    private fun pushEvent(type: String, symbol: String, message: String) {
        recentEvents.add(0, EngineEvent(System.currentTimeMillis(), type, symbol, message))
        while (recentEvents.size > 40) {
            recentEvents.removeAt(recentEvents.lastIndex)
        }
    }

    private fun emitState() {
        val sym = activeSymbol
        val book = books[sym]
        val candles = candlesBySym[sym].orEmpty()
        val ind = if (candles.size >= 30) {
            RegimeClassifier.computeIndicators(candles.dropLast(1), params.adxPeriod, params.atrPeriod)
        } else {
            RegimeIndicators(ok = false, reason = "Esperando velas cerradas")
        }
        val regime = if (ind.ok) {
            RegimeClassifier.classify(ind.adx, ind.atrPct, params.adxTrendThreshold, params.atrChaosPct)
        } else {
            Regime.RANGO
        }
        val guard = LatencyGuard.check(
            serverTs = book?.serverTs,
            rttMs = wsState.rttMs,
            wsConnected = wsState.connected,
            wsStable = wsState.stable,
            bestBid = book?.bestBid,
            bestAsk = book?.bestAsk,
            maxLatencyMs = params.guards.maxLatencyMs,
            maxSpreadBps = params.guards.maxSpreadBps
        )

        _state.value = EngineState(
            params = params,
            paused = paused,
            started = started,
            activeSymbol = sym,
            symbols = watchedSymbols,
            tape = tapeEngine.getMetrics(sym),
            scanner = scannerSnapshot,
            assetMeta = metaBySym[sym],
            ws = wsState,
            book = book,
            liveGuard = guard,
            indicators = ind,
            regime = regime,
            levels = levelsMgr.getLevels(sym),
            candles = candles,
            lastPipeline = pipelineBySym[sym],
            dailyPnl = dailyPnl,
            today = today,
            killSwitchTriggered = dailyPnl <= -params.risk.maxDailyLossUsd,
            scorer = scorer.getSnapshot(),
            risk = riskGuard.getState(),
            reconcile = lastReconcile,
            agentStatus = lastAgentStatus,
            tradesCount = tradesCache.size,
            recentEvents = recentEvents.take(25),
            error = errorMsg
        )
    }
}
