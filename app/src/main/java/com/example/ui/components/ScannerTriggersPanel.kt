package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EngineState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters

private val SIX_TRIGGERS = listOf(
    Triple("sweepLow", "Barrida mín", "LONG"),
    Triple("sweepHigh", "Barrida máx", "SHORT"),
    Triple("fakeoutUp", "Ruptura falsa ↑", "SHORT"),
    Triple("fakeoutDown", "Ruptura falsa ↓", "LONG"),
    Triple("supportBounce", "Rebote soporte", "LONG"),
    Triple("resistanceReject", "Rechazo resistencia", "SHORT")
)

@Composable
fun ScannerTriggersPanel(
    state: EngineState,
    scanning: Boolean,
    onSelectSymbol: (String) -> Unit,
    onToggleTrigger: (String, Boolean) -> Unit,
    onTogglePhase: (Boolean?, Boolean?) -> Unit,
    onRescan: () -> Unit
) {
    var showAll by remember { mutableStateOf(false) }
    val p1 = state.params.phase1Tape
    val p2 = state.params.phase2Pullback
    val tr = state.params.triggers
    val scanner = state.scanner
    val visibleTokens = scanner?.tokens?.let { if (showAll) it else it.take(12) }.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Fases 1 y 2 + Cinta en vivo
        DecoPanel {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_phases),
                        fontFamily = DisplayFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ObsidianColors.Ivory
                    )
                    Text(
                        text = "Isolated ${state.params.market.leverage}x · mín $${state.params.risk.minOrderNotionalUsd.toInt()}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = ObsidianColors.Sand
                    )
                }

                PhaseToggleRow(
                    title = "Fase 1 · Tape y ballenas (en vivo)",
                    subtitle = "Trailing +${p1.trailActivateBps.toInt()} / -${p1.trailBps.toInt()} bps · ballena ≥ $${(p1.whaleMinNotionalUsd / 1000).toInt()}K",
                    checked = p1.enabled,
                    onCheckedChange = { onTogglePhase(it, null) }
                )

                PhaseToggleRow(
                    title = "Fase 2 · Pullback confirmado (${state.params.market.interval})",
                    subtitle = "R:R ${p2.takeProfitRR} · parciales ≥ $10 USDC",
                    checked = p2.enabled,
                    onCheckedChange = { onTogglePhase(null, it) }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianColors.Hairline)
                        .background(ObsidianColors.Canvas)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TapeStat("Prints (60s)", state.tape.printsCount.toString(), ObsidianColors.Ivory)
                    TapeStat("Compra %", "${(state.tape.buyRatio * 100).toInt()}%", ObsidianColors.BrassBright)
                    TapeStat("Ballenas", "${state.tape.whaleCount} · ${state.tape.whaleBias}", ObsidianColors.Ivory)
                }
            }

            HorizontalDivider(color = ObsidianColors.Hairline)

            // 6 gatillos independientes
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.section_triggers),
                            fontFamily = DisplayFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ObsidianColors.Ivory
                        )
                        Text(
                            text = "Candado BTC: OFF (sin bloqueo entre pares)",
                            fontSize = 11.sp,
                            color = ObsidianColors.JadeBright
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .border(1.dp, ObsidianColors.HairlineStrong)
                            .background(ObsidianColors.SurfaceInset)
                            .clickable { onToggleTrigger("whaleFilterEnabled", !tr.whaleFilterEnabled) }
                            .padding(start = 10.dp, end = 4.dp)
                    ) {
                        Text("Ballenas", fontSize = 11.sp, color = ObsidianColors.IvorySoft)
                        Checkbox(
                            checked = tr.whaleFilterEnabled,
                            onCheckedChange = { onToggleTrigger("whaleFilterEnabled", it) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ObsidianColors.Brass,
                                uncheckedColor = ObsidianColors.Muted,
                                checkmarkColor = ObsidianColors.Canvas
                            )
                        )
                    }
                }

                SIX_TRIGGERS.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (key, label, side) ->
                            val active = when (key) {
                                "sweepLow" -> tr.sweepLow
                                "sweepHigh" -> tr.sweepHigh
                                "fakeoutUp" -> tr.fakeoutUp
                                "fakeoutDown" -> tr.fakeoutDown
                                "supportBounce" -> tr.supportBounce
                                "resistanceReject" -> tr.resistanceReject
                                else -> false
                            }
                            Surface(
                                onClick = { onToggleTrigger(key, !active) },
                                color = if (active) ObsidianColors.Brass.copy(alpha = 0.12f) else ObsidianColors.SurfaceInset,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) ObsidianColors.Brass.copy(alpha = 0.7f) else ObsidianColors.Hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trigger_$key")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (active) ObsidianColors.Ivory else ObsidianColors.Subtle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = side,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            color = ObsidianColors.Muted
                                        )
                                    }
                                    Text(
                                        text = if (active) "ON" else "OFF",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) ObsidianColors.BrassBright else ObsidianColors.Subtle
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Escáner dinámico Top 54
        DecoPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.section_scanner)} (${scanner?.totalScanned ?: 0}/${scanner?.targetCount ?: 54})",
                            fontFamily = DisplayFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ObsidianColors.Ivory
                        )
                        Text(
                            text = "metaAndAssetCtxs Mainnet · Sin candado BTC",
                            fontSize = 11.sp,
                            color = ObsidianColors.Sand
                        )
                    }
                    Surface(
                        onClick = onRescan,
                        enabled = !scanning,
                        color = ObsidianColors.Canvas,
                        border = BorderStroke(1.dp, ObsidianColors.HairlineStrong),
                        modifier = Modifier.testTag("rescan_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = ObsidianColors.IvorySoft, modifier = Modifier.size(14.dp))
                            Text(if (scanning) "…" else "Escanear", fontSize = 11.sp, color = ObsidianColors.IvorySoft)
                        }
                    }
                }
            }
            HorizontalDivider(color = ObsidianColors.Hairline)

            if (visibleTokens.isEmpty()) {
                Text(
                    text = "Escaneando perpetuos reales en Hyperliquid Mainnet…",
                    color = ObsidianColors.Subtle,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(18.dp)
                )
            } else {
                visibleTokens.forEachIndexed { idx, tok ->
                    val isSelected = tok.symbol == state.activeSymbol
                    val chgColor = when {
                        tok.changePct > 0 -> ObsidianColors.JadeBright
                        tok.changePct < 0 -> ObsidianColors.CrimsonBright
                        else -> ObsidianColors.Sand
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) ObsidianColors.Brass.copy(alpha = 0.09f) else Color.Transparent)
                            .clickable { onSelectSymbol(tok.symbol) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = ObsidianColors.Subtle
                            )
                            Column {
                                Text(
                                    text = tok.symbol,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ObsidianColors.Ivory
                                )
                                Text(
                                    text = "${tok.trend} · RSI ${tok.rsi?.let { "%.1f".format(it) } ?: "—"} · Vol ${Formatters.fmtVol(tok.dayNtlVlm)}",
                                    fontSize = 10.sp,
                                    color = ObsidianColors.Muted
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.fmtPx(tok.markPx),
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                                color = ObsidianColors.IvorySoft
                            )
                            Text(
                                text = "${if (tok.changePct > 0) "+" else ""}${"%.2f".format(tok.changePct)}% · ${"%.1f".format(tok.score)}",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = chgColor
                            )
                        }
                    }
                    if (idx < visibleTokens.lastIndex) {
                        HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.65f))
                    }
                }

                if ((scanner?.tokens?.size ?: 0) > 12) {
                    HorizontalDivider(color = ObsidianColors.Hairline)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAll = !showAll }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showAll) "Ver top 12" else "Ver todos (${scanner?.tokens?.size})",
                            color = ObsidianColors.BrassBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianColors.Hairline)
            .background(ObsidianColors.SurfaceInset)
            .clickable { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.Ivory)
            Text(subtitle, fontFamily = MonoFontFamily, fontSize = 10.sp, color = ObsidianColors.Subtle)
        }
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = ObsidianColors.Brass,
                uncheckedColor = ObsidianColors.Muted,
                checkmarkColor = ObsidianColors.Canvas
            )
        )
    }
}

@Composable
private fun TapeStat(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 10.sp, color = ObsidianColors.Subtle)
        Text(value, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
