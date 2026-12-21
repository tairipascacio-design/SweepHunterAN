package com.example.model

enum class TradingMode { PAPER, LIVE }

enum class Regime { RANGO, IMPULSO, CAOS }

enum class AppTab(val label: String) {
    OVERVIEW("Overview"),
    POSITIONS("Positions"),
    REGIMES("Regimes"),
    JOURNAL("Journal"),
    ALERTS("Alerts")
}

data class Candle(
    val openTime: Long,
    val closeTime: Long,
    val symbol: String,
    val interval: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val trades: Int
)

data class LiquidityLevel(
    val id: String,
    val symbol: String,
    val kind: String, // "PDH" | "PDL" | "SWING_HIGH" | "SWING_LOW"
    val side: String, // "HIGH" | "LOW"
    val price: Double,
    val formedAt: Long,
    val status: String, // "ACTIVE" | "CONSUMED"
    val cooldownRemainingMs: Long,
    val cooldownUntil: Long?
)

data class ScorerRow(
    val key: String,
    val setup: String,
    val regime: Regime,
    val trades: Int,
    val status: String, // "WARMUP" | "CAPPED" | "BOOSTED"
    val weight: Double,
    val cumPnl: Double,
    val winRate: Double,
    val ev: Double,
    val profitFactor: Double,
    val tStat: Double,
    val maxDrawdown: Double
)

data class StageState(
    val status: String, // "PENDING" | "PASS" | "SKIP" | "BLOCK"
    val detail: String
)

data class PipelineEvaluation(
    val symbol: String,
    val action: String,
    val reason: String,
    val ts: Long,
    val stages: Map<String, StageState>
)

data class AgentStatus(
    val network: String,
    val mode: TradingMode,
    val masterConfigured: Boolean,
    val masterMasked: String?,
    val agentConfigured: Boolean,
    val agentMasked: String?,
    val agentValid: Boolean,
    val authorizedOnMainnet: Boolean,
    val agentName: String?,
    val validUntil: Long?,
    val agentsCount: Int,
    val checkedAt: Long,
    val reason: String?
)

data class PositionRow(
    val coin: String,
    val direction: String, // "LONG" | "SHORT"
    val qty: Double,
    val entryPrice: Double,
    val stopPrice: Double? = null,
    val takeProfitPrice: Double? = null,
    val unrealizedPnl: Double = 0.0,
    val liquidationPx: Double? = null,
    val leverage: Int? = null,
    val marginType: String? = null,
    val source: String = "PAPER",
    val phase: String = "PHASE2_PULLBACK",
    val setup: String = "sweepDown",
    val regime: Regime = Regime.RANGO,
    val openedAt: Long = 0L,
    val trailActivateBps: Double? = null,
    val trailBps: Double? = null
)

data class OpenOrderRow(
    val oid: Long? = null,
    val cloid: String? = null,
    val coin: String,
    val side: String? = null,
    val limitPx: Double? = null,
    val triggerPx: Double? = null,
    val sz: Double? = null,
    val reduceOnly: Boolean = true,
    val orderType: String? = null,
    val kind: String? = null,
    val isTrigger: Boolean = true,
    val timestamp: Long? = null
)

data class ScannerToken(
    val symbol: String,
    val assetIndex: Int,
    val szDecimals: Int,
    val maxLeverage: Int,
    val markPx: Double,
    val prevDayPx: Double,
    val changePct: Double,
    val dayNtlVlm: Long,
    val openInterestUsd: Long,
    val fundingBps: Double,
    val trend: String, // "ALCISTA" | "BAJISTA" | "LATERAL"
    val rsi: Double?,
    val score: Double
)

data class ScannerSnapshot(
    val mode: String, // "MANUAL" | "AUTO_DYNAMIC"
    val targetCount: Int,
    val totalScanned: Int,
    val lastScanAt: Long,
    val btcLock: Boolean,
    val tokens: List<ScannerToken>
)

data class TapePrint(
    val ts: Long,
    val symbol: String,
    val px: Double,
    val sz: Double,
    val side: String, // "BUY" | "SELL"
    val notionalUsd: Double,
    val isWhale: Boolean
)

data class TapeMetrics(
    val printsCount: Int = 0,
    val totalUsd: Long = 0,
    val buyUsd: Long = 0,
    val sellUsd: Long = 0,
    val buyRatio: Double = 0.5,
    val sellRatio: Double = 0.5,
    val whaleCount: Int = 0,
    val whaleBuyUsd: Long = 0,
    val whaleSellUsd: Long = 0,
    val whaleBias: String = "NEUTRAL", // "LONG" | "SHORT" | "NEUTRAL"
    val lastPrice: Double? = null
)

data class AssetMeta(
    val name: String,
    val assetIndex: Int,
    val szDecimals: Int,
    val maxLeverage: Int,
    val onlyIsolated: Boolean = false
)

data class WsState(
    val url: String,
    val connected: Boolean,
    val stable: Boolean,
    val rttMs: Long?,
    val lastPongAt: Long?,
    val consecutiveGoodPongs: Int,
    val stablePongsRequired: Int,
    val reconnectAttempts: Int
)

data class BookQuote(
    val symbol: String,
    val bestBid: Double,
    val bestAsk: Double,
    val bidSz: Double,
    val askSz: Double,
    val serverTs: Long,
    val receivedAt: Long
)

data class LiveGuardState(
    val ok: Boolean,
    val reason: String,
    val latencyMs: Long?,
    val rttMs: Long?,
    val spreadBps: Double?,
    val mid: Double? = null,
    val bid: Double? = null,
    val ask: Double? = null
)

data class RegimeIndicators(
    val ok: Boolean,
    val reason: String? = null,
    val adx: Double = Double.NaN,
    val atr: Double = Double.NaN,
    val atrPct: Double = Double.NaN,
    val plusDi: Double = Double.NaN,
    val minusDi: Double = Double.NaN
)

data class RiskState(
    val activePositions: List<PositionRow>,
    val cooldowns: Map<String, Long>,
    val leverageApplied: Map<String, String>
)

data class ReconcileState(
    val ok: Boolean,
    val syncedFromExchange: Boolean,
    val reason: String,
    val accountValueUsd: Double?,
    val totalMarginUsedUsd: Double?,
    val withdrawableUsd: Double?,
    val positions: List<PositionRow>,
    val openOrders: List<OpenOrderRow>,
    val orphanedPositions: List<PositionRow>,
    val reconciledAt: Long
)

data class EngineEvent(
    val ts: Long,
    val type: String,
    val symbol: String,
    val message: String
)

data class Phase1TapeParams(
    val enabled: Boolean = true,
    val whaleMinNotionalUsd: Double = 15_000.0,
    val minDeltaRatio: Double = 0.65,
    val minWindowPrints: Int = 6,
    val windowMs: Long = 60_000L,
    val trailActivateBps: Double = 25.0,
    val trailBps: Double = 18.0,
    val stopBps: Double = 35.0,
    val cooldownMs: Long = 3 * 60_000L
)

data class Phase2PullbackParams(
    val enabled: Boolean = true,
    val takeProfitRR: Double = 2.0
)

data class TriggersConfig(
    val sweepLow: Boolean = true,
    val sweepHigh: Boolean = true,
    val fakeoutUp: Boolean = true,
    val fakeoutDown: Boolean = true,
    val supportBounce: Boolean = true,
    val resistanceReject: Boolean = true,
    val whaleFilterEnabled: Boolean = true,
    val btcLock: Boolean = false
)

data class RiskConfig(
    val baseRiskUsd: Double = 10.0,
    val maxDailyLossUsd: Double = 50.0,
    val minOrderNotionalUsd: Double = 10.0,
    val maxWeight: Double = 2.0,
    val minWeight: Double = 0.25,
    val minTradesForBoost: Int = 25,
    val takeProfitRR: Double = 2.0,
    val maxConcurrentPerSymbol: Int = 1,
    val stopLossCooldownMs: Long = 15 * 60_000L
)

data class GuardsConfig(
    val maxLatencyMs: Long = 400L,
    val maxSpreadBps: Double = 8.0,
    val maxSlippageBps: Double = 15.0,
    val pingIntervalMs: Long = 15_000L,
    val stablePongsRequired: Int = 2
)

data class MarketConfig(
    val interval: String = "5m",
    val candleHistoryCount: Int = 180,
    val leverage: Int = 5,
    val isCross: Boolean = false
)

data class EngineParams(
    val mode: TradingMode = TradingMode.PAPER,
    val network: String = "mainnet",
    val infoUrl: String = "https://api.hyperliquid.xyz/info",
    val exchangeUrl: String = "https://api.hyperliquid.xyz/exchange",
    val wsUrl: String = "wss://api.hyperliquid.xyz/ws",
    val scannerTopN: Int = 54,
    val scannerRefreshMs: Long = 60_000L,
    val minDayVolumeUsd: Double = 500_000.0,
    val market: MarketConfig = MarketConfig(),
    val phase1Tape: Phase1TapeParams = Phase1TapeParams(),
    val phase2Pullback: Phase2PullbackParams = Phase2PullbackParams(),
    val triggers: TriggersConfig = TriggersConfig(),
    val risk: RiskConfig = RiskConfig(),
    val guards: GuardsConfig = GuardsConfig(),
    val minWickRatio: Double = 0.45,
    val swingLookback: Int = 3,
    val maxSwingsPerSide: Int = 6,
    val consumedCooldownMs: Long = 60 * 60_000L,
    val touchToleranceBps: Double = 8.0,
    val adxPeriod: Int = 14,
    val atrPeriod: Int = 14,
    val adxTrendThreshold: Double = 25.0,
    val atrChaosPct: Double = 1.8
)

data class EngineState(
    val params: EngineParams = EngineParams(),
    val paused: Boolean = false,
    val started: Boolean = false,
    val activeSymbol: String = "BTC",
    val symbols: List<String> = listOf("BTC", "ETH", "SOL"),
    val tape: TapeMetrics = TapeMetrics(),
    val scanner: ScannerSnapshot? = null,
    val assetMeta: AssetMeta? = null,
    val ws: WsState = WsState(
        url = "wss://api.hyperliquid.xyz/ws",
        connected = false,
        stable = false,
        rttMs = null,
        lastPongAt = null,
        consecutiveGoodPongs = 0,
        stablePongsRequired = 2,
        reconnectAttempts = 0
    ),
    val book: BookQuote? = null,
    val liveGuard: LiveGuardState = LiveGuardState(
        ok = false,
        reason = "WS_DISCONNECTED",
        latencyMs = null,
        rttMs = null,
        spreadBps = null
    ),
    val indicators: RegimeIndicators = RegimeIndicators(ok = false, reason = "Esperando velas cerradas"),
    val regime: Regime = Regime.RANGO,
    val levels: List<LiquidityLevel> = emptyList(),
    val candles: List<Candle> = emptyList(),
    val lastPipeline: PipelineEvaluation? = null,
    val dailyPnl: Double = 0.0,
    val today: String = "",
    val killSwitchTriggered: Boolean = false,
    val scorer: List<ScorerRow> = emptyList(),
    val risk: RiskState = RiskState(emptyList(), emptyMap(), emptyMap()),
    val reconcile: ReconcileState? = null,
    val agentStatus: AgentStatus? = null,
    val tradesCount: Int = 0,
    val recentEvents: List<EngineEvent> = emptyList(),
    val error: String? = null
)

data class JournalTrade(
    val date: String,
    val ts: Long,
    val mode: String = "PAPER",
    val symbol: String = "BTC",
    val setup: String,
    val regime: Regime,
    val direction: String = "LONG",
    val entryPrice: Double? = null,
    val exitPrice: Double? = null,
    val qty: Double? = null,
    val pnlBruto: Double,
    val fees: Double,
    val funding: Double,
    val slippage: Double,
    val pnlNeto: Double,
    val latencyMs: Long? = null
)
