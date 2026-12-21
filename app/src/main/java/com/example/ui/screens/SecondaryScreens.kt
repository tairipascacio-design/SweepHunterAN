package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EngineState
import com.example.model.JournalTrade
import com.example.ui.components.DecoPanel
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters

@Composable
fun PositionsScreen(state: EngineState) {
    val rec = state.reconcile
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DecoPanel {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.section_positions),
                    fontFamily = DisplayFontFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ObsidianColors.Ivory
                )
                Text(
                    text = rec?.reason ?: "Pendiente de reconciliación",
                    fontSize = 11.sp,
                    color = ObsidianColors.Sand
                )
                Text(
                    text = "Equity: ${Formatters.fmtUsd(rec?.accountValueUsd)} · Margen: ${Formatters.fmtUsd(rec?.totalMarginUsedUsd)} · Retirable: ${Formatters.fmtUsd(rec?.withdrawableUsd)}",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = ObsidianColors.Muted
                )
            }
            HorizontalDivider(color = ObsidianColors.Hairline)

            if (rec?.positions.isNullOrEmpty()) {
                Text(
                    text = "No hay posiciones activas en ${state.params.mode.name}. Concurrencia máxima: 1 por símbolo.",
                    color = ObsidianColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                rec?.positions?.forEachIndexed { idx, pos ->
                    val sideColor = if (pos.direction == "LONG") ObsidianColors.JadeBright else ObsidianColors.CrimsonBright
                    val pnlColor = if (pos.unrealizedPnl >= 0) ObsidianColors.JadeBright else ObsidianColors.CrimsonBright
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${pos.coin} · ${pos.direction}",
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = sideColor
                            )
                            Text(
                                text = Formatters.fmtUsd(pos.unrealizedPnl, signed = true),
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pnlColor
                            )
                        }
                        Text(
                            text = "Qty ${pos.qty} · Entry ${Formatters.fmtPx(pos.entryPrice)} · SL ${Formatters.fmtPx(pos.stopPrice)} / TP ${Formatters.fmtPx(pos.takeProfitPrice)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = ObsidianColors.SandSoft
                        )
                    }
                    if (idx < rec.positions.lastIndex) {
                        HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.7f))
                    }
                }
            }
        }

        DecoPanel {
            Text(
                text = stringResource(R.string.section_open_orders),
                fontFamily = DisplayFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = ObsidianColors.Ivory,
                modifier = Modifier.padding(16.dp)
            )
            HorizontalDivider(color = ObsidianColors.Hairline)
            if (rec?.openOrders.isNullOrEmpty()) {
                Text(
                    text = "Sin órdenes abiertas pendientes de reconciliar.",
                    color = ObsidianColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                rec?.openOrders?.forEachIndexed { idx, o ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${o.coin} · ${o.kind ?: o.orderType ?: "Trigger"}", fontFamily = MonoFontFamily, fontSize = 12.sp, color = ObsidianColors.Ivory)
                            Text("ReduceOnly: ${if (o.reduceOnly) "Sí" else "No"} · ${o.cloid?.take(14) ?: "—"}", fontSize = 10.sp, color = ObsidianColors.Subtle)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Formatters.fmtPx(o.triggerPx ?: o.limitPx), fontFamily = MonoFontFamily, fontSize = 12.sp, color = ObsidianColors.BrassBright)
                            Text("Qty ${o.sz ?: "—"}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = ObsidianColors.Sand)
                        }
                    }
                    if (idx < rec.openOrders.lastIndex) {
                        HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}

@Composable
fun RegimesScreen(state: EngineState) {
    DecoPanel {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.section_regimes),
                fontFamily = DisplayFontFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = ObsidianColors.Ivory
            )
            Text(
                text = "PnL neto real (pnlBruto - fees - funding - slippage). Warmup < ${state.params.risk.minTradesForBoost} trades · Peso [${state.params.risk.minWeight}x – ${state.params.risk.maxWeight}x].",
                fontSize = 11.sp,
                color = ObsidianColors.Sand
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        state.scorer.forEachIndexed { idx, row ->
            val stColor = when (row.status) {
                "BOOSTED" -> ObsidianColors.JadeBright
                "CAPPED" -> ObsidianColors.AmberBright
                else -> ObsidianColors.Sand
            }
            val pnlColor = when {
                row.cumPnl > 0 -> ObsidianColors.JadeBright
                row.cumPnl < 0 -> ObsidianColors.CrimsonBright
                else -> ObsidianColors.IvorySoft
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(row.key, fontFamily = MonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.Ivory)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(row.status, fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = stColor)
                        Text("${"%.2f".format(row.weight)}x", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.BrassBright)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("T: ${row.trades} · WR: ${"%.1f".format(row.winRate * 100)}% · PF: ${"%.2f".format(row.profitFactor)}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = ObsidianColors.SandSoft)
                    Text(Formatters.fmtUsd(row.cumPnl, signed = true), fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = pnlColor)
                }
                Text(
                    text = "EV: ${Formatters.fmtUsd(row.ev, signed = true)} · t-stat: ${"%.2f".format(row.tStat)} · Max DD: ${Formatters.fmtUsd(row.maxDrawdown)}",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = ObsidianColors.Subtle
                )
            }
            if (idx < state.scorer.lastIndex) {
                HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun JournalScreen(trades: List<JournalTrade>) {
    var regimeFilter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }

    val filtered = remember(trades, regimeFilter, query) {
        trades.filter { t ->
            if (regimeFilter != "ALL" && t.regime.name != regimeFilter) return@filter false
            if (query.isNotBlank()) {
                val q = query.trim().lowercase()
                val hay = "${t.symbol} ${t.setup} ${t.regime.name} ${t.date}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }
    }

    DecoPanel {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.section_journal),
                    fontFamily = DisplayFontFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ObsidianColors.Ivory
                )
                Text(
                    text = "${filtered.size} de ${trades.size} trades cerrados",
                    fontSize = 11.sp,
                    color = ObsidianColors.Sand
                )
            }

            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, ObsidianColors.Hairline)
                    .background(ObsidianColors.SurfaceInset)
                    .padding(2.dp)
            ) {
                listOf("ALL" to "Todos", "RANGO" to "RANGO", "IMPULSO" to "IMPULSO", "CAOS" to "CAOS").forEach { (id, label) ->
                    val active = regimeFilter == id
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(if (active) ObsidianColors.ActiveTabBg else Color.Transparent)
                            .clickable { regimeFilter = id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (active) ObsidianColors.BrassBright else ObsidianColors.Muted
                        )
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_journal_placeholder), fontSize = 12.sp, color = ObsidianColors.Subtle) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ObsidianColors.Brass,
                    unfocusedBorderColor = ObsidianColors.Hairline,
                    focusedTextColor = ObsidianColors.Ivory,
                    unfocusedTextColor = ObsidianColors.Ivory,
                    cursorColor = ObsidianColors.Brass,
                    focusedContainerColor = ObsidianColors.SurfaceInset,
                    unfocusedContainerColor = ObsidianColors.SurfaceInset
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_search_input")
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)

        if (filtered.isEmpty()) {
            Text(
                text = "Sin trades cerrados en trades.jsonl todavía. Cada cierre reconstruye el calibrador al instante.",
                color = ObsidianColors.Muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(20.dp)
            )
        } else {
            filtered.forEachIndexed { idx, t ->
                val pnlColor = if (t.pnlNeto >= 0) ObsidianColors.JadeBright else ObsidianColors.CrimsonBright
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${t.symbol} · ${t.setup}:${t.regime.name}", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ObsidianColors.Ivory)
                        Text(Formatters.fmtUsd(t.pnlNeto, signed = true), fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pnlColor)
                    }
                    Text(
                        text = "${t.date} · Bruto ${Formatters.fmtUsd(t.pnlBruto, true)} · Fees ${Formatters.fmtUsd(t.fees)} · Slip ${Formatters.fmtUsd(t.slippage)} · ${t.latencyMs?.let { "${it}ms" } ?: "—"}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = ObsidianColors.Subtle
                    )
                }
                if (idx < filtered.lastIndex) {
                    HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.65f))
                }
            }
        }
    }
}
