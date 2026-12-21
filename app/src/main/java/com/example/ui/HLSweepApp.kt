package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AppTab
import com.example.ui.components.AgentPanel
import com.example.ui.components.CandleChart
import com.example.ui.components.DecoRule
import com.example.ui.components.EditionHeroBanner
import com.example.ui.components.KpiStrip
import com.example.ui.components.PipelinePanel
import com.example.ui.components.RecentEventsPanel
import com.example.ui.components.ScannerTriggersPanel
import com.example.ui.components.SymbolIntervalBar
import com.example.ui.components.ToastStackOverlay
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.RegimesScreen
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ObsidianColors

@Composable
fun HLSweepApp(vm: TradingViewModel = viewModel()) {
    val state by vm.engineState.collectAsStateWithLifecycle()
    val trades by vm.trades.collectAsStateWithLifecycle()
    val currentTab by vm.currentTab.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val toasts by vm.toasts.collectAsStateWithLifecycle()
    val reconciling by vm.isReconciling.collectAsStateWithLifecycle()
    val switching by vm.isSwitching.collectAsStateWithLifecycle()
    val scanning by vm.isScanning.collectAsStateWithLifecycle()

    val unreadCount = remember(history) { history.count { !it.read } }

    if (currentTab != AppTab.OVERVIEW) {
        BackHandler { vm.selectTab(AppTab.OVERVIEW) }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianColors.Canvas)) {
        Scaffold(
            containerColor = ObsidianColors.Canvas,
            contentColor = ObsidianColors.Ivory,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianColors.Canvas.copy(alpha = 0.96f))
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontFamily = DisplayFontFamily,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ObsidianColors.Ivory,
                            modifier = Modifier
                                .clickable { vm.selectTab(AppTab.OVERVIEW) }
                                .padding(end = 8.dp)
                        )
                        Surface(
                            onClick = { vm.reconcile() },
                            enabled = !reconciling,
                            color = ObsidianColors.Brass,
                            modifier = Modifier.testTag("top_reconcile_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (reconciling) {
                                    CircularProgressIndicator(
                                        color = ObsidianColors.Canvas,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = ObsidianColors.Canvas,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.action_reconcile),
                                    color = ObsidianColors.Canvas,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    DecoRule()
                }
            },
            bottomBar = {
                Column(modifier = Modifier.background(ObsidianColors.Surface)) {
                    DecoRule()
                    NavigationBar(
                        containerColor = ObsidianColors.Surface,
                        contentColor = ObsidianColors.Ivory,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            val icon = when (tab) {
                                AppTab.OVERVIEW -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
                                AppTab.POSITIONS -> if (selected) Icons.Filled.ShowChart else Icons.Outlined.ShowChart
                                AppTab.REGIMES -> if (selected) Icons.Filled.Analytics else Icons.Outlined.Analytics
                                AppTab.JOURNAL -> if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
                                AppTab.ALERTS -> if (selected) Icons.Filled.Notifications else Icons.Outlined.Notifications
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab) },
                                icon = {
                                    if (tab == AppTab.ALERTS && unreadCount > 0) {
                                        BadgedBox(badge = {
                                            Badge(containerColor = ObsidianColors.Brass, contentColor = ObsidianColors.Canvas) {
                                                Text(unreadCount.coerceAtMost(99).toString(), fontSize = 9.sp)
                                            }
                                        }) {
                                            Icon(icon, contentDescription = tab.label, modifier = Modifier.size(20.dp))
                                        }
                                    } else {
                                        Icon(icon, contentDescription = tab.label, modifier = Modifier.size(20.dp))
                                    }
                                },
                                label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianColors.BrassBright,
                                    selectedTextColor = ObsidianColors.Ivory,
                                    indicatorColor = ObsidianColors.ActiveTabBg,
                                    unselectedIconColor = ObsidianColors.Muted,
                                    unselectedTextColor = ObsidianColors.Muted
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                state.error?.let { err ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.CrimsonBg.copy(alpha = 0.7f))
                            .border(1.dp, ObsidianColors.Crimson.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(err, color = ObsidianColors.CrimsonText, fontSize = 11.sp)
                    }
                }

                EditionHeroBanner(
                    state = state,
                    prefs = prefs,
                    onTestAlert = { vm.sendTestAlert() },
                    onTogglePause = { vm.togglePause() }
                )

                SymbolIntervalBar(
                    state = state,
                    prefs = prefs,
                    switching = switching,
                    onSelectSymbol = { sym, iv -> vm.selectSymbol(sym, iv) },
                    onOpenAlerts = { vm.selectTab(AppTab.ALERTS) }
                )

                KpiStrip(state = state)

                when (currentTab) {
                    AppTab.OVERVIEW -> {
                        CandleChart(
                            candles = state.candles,
                            levels = state.levels,
                            symbol = state.activeSymbol,
                            interval = state.params.market.interval,
                            lastBid = state.book?.bestBid
                        )
                        PipelinePanel(state = state)
                        AgentPanel(state = state, onRefresh = { vm.refreshAgent() })
                        ScannerTriggersPanel(
                            state = state,
                            scanning = scanning,
                            onSelectSymbol = { vm.selectSymbol(it) },
                            onToggleTrigger = { k, v -> vm.toggleTrigger(k, v) },
                            onTogglePhase = { p1, p2 -> vm.togglePhase(p1, p2) },
                            onRescan = { vm.rescan() }
                        )
                        RecentEventsPanel(state = state)
                    }
                    AppTab.POSITIONS -> PositionsScreen(state = state)
                    AppTab.REGIMES -> RegimesScreen(state = state)
                    AppTab.JOURNAL -> JournalScreen(trades = trades)
                    AppTab.ALERTS -> AlertsScreen(
                        prefs = prefs,
                        history = history,
                        hasSystemPermission = vm.hasSystemNotifPermission(),
                        onUpdatePrefs = { vm.updatePrefs(it) },
                        onPreviewChime = { vm.previewChime(it) },
                        onSendTest = { vm.sendTestAlert() },
                        onMarkAllRead = { vm.markAllRead() },
                        onClearHistory = { vm.clearHistory() },
                        onDismissOne = { vm.dismissHistoryOne(it) }
                    )
                }

                // Marca de agua en texto plano `tug777`
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.footer_label),
                        color = ObsidianColors.Subtle,
                        fontSize = 10.sp
                    )
                    Text(
                        text = stringResource(R.string.watermark),
                        color = ObsidianColors.Subtle,
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp
                    )
                }
            }
        }

        ToastStackOverlay(
            toasts = toasts,
            onDismiss = { vm.dismissToast(it) },
            onOpenAlerts = { vm.selectTab(AppTab.ALERTS) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 60.dp)
        )
    }
}
