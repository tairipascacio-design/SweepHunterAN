package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AlertSeverity
import com.example.data.AlertTone
import com.example.data.AppNotification
import com.example.data.NotificationPrefs
import com.example.engine.MainnetGuard
import com.example.model.EngineState
import com.example.model.Regime
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters

@Composable
fun DecoRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        ObsidianColors.Brass.copy(alpha = 0.45f),
                        ObsidianColors.BrassBright.copy(alpha = 0.72f),
                        ObsidianColors.Brass.copy(alpha = 0.45f),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
fun DecoPanel(
    modifier: Modifier = Modifier,
    brassBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor = if (brassBorder) ObsidianColors.Brass.copy(alpha = 0.4f) else ObsidianColors.Hairline
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ObsidianColors.Surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderColor),
        contentColor = ObsidianColors.Ivory
    ) {
        Column(content = content)
    }
}

@Composable
fun EditionHeroBanner(
    state: EngineState,
    prefs: NotificationPrefs,
    onTestAlert: () -> Unit,
    onTogglePause: () -> Unit
) {
    val wsLabel = when {
        state.ws.connected && state.ws.stable -> "WS estable"
        state.ws.connected -> "Estabilizando (${state.ws.consecutiveGoodPongs}/${state.ws.stablePongsRequired})"
        else -> "WS reconectando"
    }
    val toneLabel = when (prefs.tone) {
        AlertTone.SCARFACE -> "Tony Montana"
        AlertTone.EJECUTIVO -> "Ejecutivo"
        AlertTone.CUANTITATIVO -> "Cuantitativo"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianColors.HairlineStrong.copy(alpha = 0.75f))
            .background(
                Brush.linearGradient(
                    listOf(ObsidianColors.SurfaceElevated, ObsidianColors.Surface, ObsidianColors.Canvas)
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_deco_obsidian_brass),
            contentDescription = stringResource(R.string.cd_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.55f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            ObsidianColors.Canvas.copy(alpha = 0.95f),
                            ObsidianColors.Canvas.copy(alpha = 0.78f),
                            ObsidianColors.Canvas.copy(alpha = 0.50f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.edition_kicker),
                    color = ObsidianColors.Brass,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.edition_headline),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 30.sp,
                    lineHeight = 34.sp,
                    color = ObsidianColors.Ivory
                )
                Text(
                    text = "${state.params.mode.name} · Testnet bloqueado · Notificaciones tono $toneLabel · $wsLabel",
                    color = ObsidianColors.SandSoft,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Surface(
                    onClick = onTestAlert,
                    color = ObsidianColors.Canvas.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, ObsidianColors.Brass.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hero_test_alert_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = ObsidianColors.BrassBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_test_alert),
                            color = ObsidianColors.BrassBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Surface(
                    onClick = onTogglePause,
                    color = ObsidianColors.Canvas.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, ObsidianColors.HairlineStrong),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hero_pause_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            tint = if (state.paused) ObsidianColors.JadeBright else ObsidianColors.AmberBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(if (state.paused) R.string.action_resume else R.string.action_pause),
                            color = ObsidianColors.IvorySoft,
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
fun SymbolIntervalBar(
    state: EngineState,
    prefs: NotificationPrefs,
    switching: Boolean,
    onSelectSymbol: (String, String?) -> Unit,
    onOpenAlerts: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .border(1.dp, ObsidianColors.Hairline)
                    .background(ObsidianColors.Surface)
                    .padding(2.dp)
            ) {
                state.symbols.forEach { sym ->
                    val active = sym == state.activeSymbol
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(if (active) ObsidianColors.ActiveTabBg else Color.Transparent)
                            .clickable(enabled = !switching) { onSelectSymbol(sym, null) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sym,
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (active) ObsidianColors.BrassBright else ObsidianColors.Muted
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .border(1.dp, ObsidianColors.Hairline)
                    .background(ObsidianColors.Surface)
                    .padding(2.dp)
            ) {
                MainnetGuard.ALLOWED_INTERVALS.forEach { iv ->
                    val active = iv == state.params.market.interval
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(if (active) ObsidianColors.ActiveTabBg else Color.Transparent)
                            .clickable(enabled = !switching) { onSelectSymbol(state.activeSymbol, iv) }
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = iv,
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (active) ObsidianColors.BrassBright else ObsidianColors.Muted
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Alertas: ${if (prefs.enabled) "Activas" else "Pausadas"} · Audio: ${if (prefs.soundEnabled) prefs.chime.id else "Mute"}",
                color = ObsidianColors.Muted,
                fontSize = 11.sp
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onOpenAlerts() }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.action_customize),
                    color = ObsidianColors.Brass,
                    fontSize = 12.sp,
                    textDecoration = TextDecoration.Underline
                )
            }
        }
        HorizontalDivider(color = ObsidianColors.Hairline)
    }
}

@Composable
fun KpiStrip(state: EngineState) {
    val midPx = state.book?.let { (it.bestBid + it.bestAsk) / 2.0 }
        ?: state.candles.lastOrNull()?.close

    val rttColor = if (state.ws.rttMs != null && state.ws.rttMs <= state.params.guards.maxLatencyMs) {
        ObsidianColors.JadeBright
    } else ObsidianColors.AmberBright

    val pnlColor = if (state.dailyPnl < 0) ObsidianColors.CrimsonBright else ObsidianColors.Ivory
    val regimeColor = when (state.regime) {
        Regime.RANGO -> ObsidianColors.JadeBright
        Regime.IMPULSO -> ObsidianColors.BrassBright
        Regime.CAOS -> ObsidianColors.CrimsonBright
    }

    DecoPanel {
        Row(modifier = Modifier.fillMaxWidth()) {
            KpiCell(
                title = "${state.activeSymbol}-PERP · Spread",
                value = Formatters.fmtPx(midPx),
                subtitle = state.liveGuard.spreadBps?.let {
                    "${String.format(java.util.Locale.US, "%.2f", it)} bps / máx ${state.params.guards.maxSpreadBps.toInt()}"
                } ?: "Esperando libro L2",
                valueColor = ObsidianColors.Ivory,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(92.dp)
                    .background(ObsidianColors.Hairline)
            )
            KpiCell(
                title = "Latencia RTT",
                value = state.ws.rttMs?.let { "$it ms" } ?: "—",
                subtitle = "Tope ${state.params.guards.maxLatencyMs} ms",
                valueColor = rttColor,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = ObsidianColors.Hairline)
        Row(modifier = Modifier.fillMaxWidth()) {
            KpiCell(
                title = "PnL diario neto",
                value = Formatters.fmtUsd(state.dailyPnl, signed = true),
                subtitle = "Kill: -${Formatters.fmtUsd(state.params.risk.maxDailyLossUsd)}" +
                    if (state.killSwitchTriggered) " · BLOQ" else "",
                valueColor = pnlColor,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(92.dp)
                    .background(ObsidianColors.Hairline)
            )
            KpiCell(
                title = "Régimen clasificado",
                value = state.regime.name,
                subtitle = "ADX ${if (state.indicators.ok) state.indicators.adx else "—"} · ATR ${if (state.indicators.ok) "${state.indicators.atrPct}%" else "—"}",
                valueColor = regimeColor,
                isDisplay = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun KpiCell(
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    isDisplay: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            color = ObsidianColors.Sand,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            color = valueColor,
            fontFamily = if (isDisplay) DisplayFontFamily else MonoFontFamily,
            fontSize = if (isDisplay) 26.sp else 21.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = ObsidianColors.Subtle,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ToastStackOverlay(
    toasts: List<AppNotification>,
    onDismiss: (String) -> Unit,
    onOpenAlerts: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = toasts.isNotEmpty(),
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            toasts.forEach { item ->
                val (sevLabel, sevColor) = when (item.severity) {
                    AlertSeverity.SUCCESS -> "EJECUCIÓN" to ObsidianColors.JadeBright
                    AlertSeverity.WARNING -> "AVISO" to ObsidianColors.AmberBright
                    AlertSeverity.CRITICAL -> "RIESGO" to ObsidianColors.CrimsonBright
                    AlertSeverity.INFO -> "SISTEMA" to ObsidianColors.BrassBright
                }
                Surface(
                    color = ObsidianColors.SurfaceElevated.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, ObsidianColors.Brass.copy(alpha = 0.45f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlerts() }
                            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$sevLabel · ${item.symbol} · ${Formatters.fmtTime(item.ts)}",
                                color = sevColor,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = item.title,
                                color = ObsidianColors.Ivory,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = item.body,
                                color = ObsidianColors.SandSoft,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                        IconButton(onClick = { onDismiss(item.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_dismiss_alert),
                                tint = ObsidianColors.Subtle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
