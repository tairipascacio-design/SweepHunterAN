package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.MainnetGuard
import com.example.model.EngineState
import com.example.model.StageState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters
import kotlinx.coroutines.delay

private val STAGE_ORDER = listOf(
    "latencyGuard" to "01. Guardia de latencia y spread",
    "regime" to "02. Clasificador de régimen",
    "levels" to "03. Niveles de liquidez",
    "sweepDetector" to "04. Detector de barrida",
    "scorer" to "05. Calibrador estadístico",
    "riskGuard" to "06. Control de concurrencia",
    "sizing" to "07. Sizing y kill-switch",
    "broker" to "08. Ejecución Hyperliquid L1",
    "journal" to "09. Persistencia trades.jsonl"
)

@Composable
fun PipelinePanel(state: EngineState) {
    val activeLevels = state.levels.count { it.status == "ACTIVE" }
    val consumedLevels = state.levels.count { it.status == "CONSUMED" }
    val hasPos = state.risk.activePositions.any { it.coin == state.activeSymbol }

    val fallback = mapOf(
        "latencyGuard" to StageState(
            if (state.liveGuard.ok) "PASS" else "BLOCK",
            if (state.liveGuard.ok) "RTT ${state.liveGuard.latencyMs ?: "—"}ms · Spread ${state.liveGuard.spreadBps ?: "—"}bps" else state.liveGuard.reason
        ),
        "regime" to StageState(
            if (state.indicators.ok) "PASS" else "WAIT",
            if (state.indicators.ok) "${state.regime.name} · ADX ${state.indicators.adx} · ATR% ${state.indicators.atrPct}%" else "Esperando velas cerradas"
        ),
        "levels" to StageState(if (activeLevels > 0) "PASS" else "WAIT", "$activeLevels activos · $consumedLevels consumed"),
        "sweepDetector" to StageState("WAIT", "Wick mínimo ${(state.params.minWickRatio * 100).toInt()}%"),
        "scorer" to StageState("WAIT", "Warmup < ${state.params.risk.minTradesForBoost} trades"),
        "riskGuard" to StageState(if (hasPos) "BLOCK" else "PASS", if (hasPos) "Posición abierta en ${state.activeSymbol}" else "Máx 1 por símbolo · libre"),
        "sizing" to StageState(
            if (state.killSwitchTriggered) "BLOCK" else "PASS",
            if (state.killSwitchTriggered) "Kill-switch diario activado" else "Base $${state.params.risk.baseRiskUsd.toInt()} · Mín $${state.params.risk.minOrderNotionalUsd.toInt()}"
        ),
        "broker" to StageState("WAIT", "${state.params.mode.name} · IOC + SL/TP reduceOnly"),
        "journal" to StageState("WAIT", "${state.tradesCount} trades registrados")
    )

    val last = state.lastPipeline

    DecoPanel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.section_pipeline),
                fontFamily = DisplayFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = ObsidianColors.Ivory
            )
            Text(
                text = last?.let { "${it.action} · ${Formatters.fmtTime(it.ts)}" } ?: "En espera",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = ObsidianColors.Sand
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        STAGE_ORDER.forEachIndexed { idx, (key, label) ->
            val st = last?.stages?.get(key) ?: fallback[key] ?: StageState("WAIT", "—")
            val (badgeText, badgeColor) = when (st.status) {
                "PASS" -> "PASS" to ObsidianColors.JadeBright
                "BLOCK" -> "BLOCK" to ObsidianColors.CrimsonBright
                "SKIP" -> "SKIP" to ObsidianColors.AmberBright
                else -> "WAIT" to ObsidianColors.Subtle
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ObsidianColors.IvorySoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = st.detail,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = ObsidianColors.Subtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = badgeText,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor
                )
            }
            if (idx < STAGE_ORDER.lastIndex) {
                HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun AgentPanel(
    state: EngineState,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    DecoPanel {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = stringResource(R.string.section_agent),
                        fontFamily = DisplayFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ObsidianColors.Ivory
                    )
                    Text(
                        text = "Solo lectura pública en Mainnet. Sin llaves privadas ni firmas en el dispositivo.",
                        fontSize = 11.sp,
                        color = ObsidianColors.Sand
                    )
                }
                Surface(
                    onClick = onRefresh,
                    color = ObsidianColors.Canvas,
                    border = BorderStroke(1.dp, ObsidianColors.HairlineStrong)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = ObsidianColors.IvorySoft, modifier = Modifier.size(14.dp))
                        Text("Verificar", fontSize = 11.sp, color = ObsidianColors.IvorySoft)
                    }
                }
            }
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoRow("Cuenta maestra (solo lectura)", state.agentStatus?.masterMasked ?: "No configurada (PAPER)")
            InfoRow("API Wallet (Agent)", state.agentStatus?.reason ?: "Modo PAPER activo en Mainnet")

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Arranque standalone (solo Mainnet)", fontSize = 11.sp, color = ObsidianColors.Sand)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianColors.Hairline)
                        .background(ObsidianColors.Canvas)
                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = MainnetGuard.STANDALONE_CMD,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = ObsidianColors.BrassBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("HL Sweep", MainnetGuard.STANDALONE_CMD))
                        copied = true
                    }) {
                        Icon(
                            imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_cmd),
                            tint = if (copied) ObsidianColors.JadeBright else ObsidianColors.Muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text("Testnet bloqueado por código (fail-closed)", fontSize = 10.sp, color = ObsidianColors.Subtle)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, fontSize = 11.sp, color = ObsidianColors.Sand)
        Text(text = value, fontFamily = MonoFontFamily, fontSize = 12.sp, color = ObsidianColors.Ivory)
    }
}

@Composable
fun RecentEventsPanel(state: EngineState) {
    DecoPanel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.section_events),
                fontFamily = DisplayFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = ObsidianColors.Ivory
            )
            Text(
                text = state.assetMeta?.let { "Asset #${it.assetIndex} · szDec ${it.szDecimals}" } ?: "Meta Mainnet",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = ObsidianColors.Muted
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        if (state.recentEvents.isEmpty()) {
            Text(
                text = "Sin eventos registrados todavía.",
                color = ObsidianColors.Subtle,
                fontSize = 12.sp,
                modifier = Modifier.padding(18.dp)
            )
        } else {
            state.recentEvents.take(10).forEachIndexed { idx, evt ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(Formatters.fmtTime(evt.ts), fontFamily = MonoFontFamily, fontSize = 10.sp, color = ObsidianColors.Subtle)
                        Text(evt.type, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.BrassBright)
                        Text(evt.symbol, fontFamily = MonoFontFamily, fontSize = 10.sp, color = ObsidianColors.IvorySoft)
                    }
                    Text(evt.message, fontSize = 12.sp, color = ObsidianColors.SandSoft)
                }
                if (idx < state.recentEvents.take(10).lastIndex) {
                    HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.65f))
                }
            }
        }
    }
}
