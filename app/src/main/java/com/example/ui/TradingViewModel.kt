package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertChime
import com.example.data.AlertPreferencesStore
import com.example.data.AlertSeverity
import com.example.data.AppNotification
import com.example.data.NotificationPrefs
import com.example.engine.TradingEngine
import com.example.model.AppTab
import com.example.model.EngineState
import com.example.model.JournalTrade
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class TradingViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = TradingEngine(application)
    private val alertStore = AlertPreferencesStore(application)

    val engineState: StateFlow<EngineState> = engine.state
    val trades: StateFlow<List<JournalTrade>> = engine.trades

    private val _currentTab = MutableStateFlow(AppTab.OVERVIEW)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _prefs = MutableStateFlow(alertStore.loadPrefs())
    val prefs: StateFlow<NotificationPrefs> = _prefs.asStateFlow()

    private val _history = MutableStateFlow(alertStore.loadHistory())
    val history: StateFlow<List<AppNotification>> = _history.asStateFlow()

    private val _toasts = MutableStateFlow<List<AppNotification>>(emptyList())
    val toasts: StateFlow<List<AppNotification>> = _toasts.asStateFlow()

    private val _isReconciling = MutableStateFlow(false)
    val isReconciling: StateFlow<Boolean> = _isReconciling.asStateFlow()

    private val _isSwitching = MutableStateFlow(false)
    val isSwitching: StateFlow<Boolean> = _isSwitching.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val seenEventKeys = mutableSetOf<String>()
    private var initializedEvents = false
    private val lastAlertByType = mutableMapOf<String, Long>()
    private var prevKillSwitch = false

    init {
        engine.start()
        viewModelScope.launch {
            engine.state.collect { st ->
                handleEngineEvents(st)
            }
        }
    }

    private fun handleEngineEvents(st: EngineState) {
        val events = st.recentEvents
        if (!initializedEvents) {
            events.forEach { seenEventKeys.add("${it.ts}:${it.type}:${it.symbol}:${it.message}") }
            initializedEvents = true
            prevKillSwitch = st.killSwitchTriggered
            return
        }

        for (e in events.reversed()) {
            val key = "${e.ts}:${e.type}:${e.symbol}:${e.message}"
            if (!seenEventKeys.add(key)) continue
            if (e.type != "RECONCILE") {
                dispatchNotification(e.type, e.symbol, e.message)
            }
        }

        if (st.killSwitchTriggered && !prevKillSwitch) {
            dispatchNotification(
                "KILL_SWITCH",
                st.activeSymbol,
                "PnL diario ${"%.2f".format(st.dailyPnl)} alcanzó tope -${"%.2f".format(st.params.risk.maxDailyLossUsd)}"
            )
        }
        prevKillSwitch = st.killSwitchTriggered
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun reconcile() {
        viewModelScope.launch {
            _isReconciling.value = true
            try {
                engine.reconcile()
                delay(350)
            } finally {
                _isReconciling.value = false
            }
        }
    }

    fun togglePause() {
        engine.setPaused(!engineState.value.paused)
    }

    fun selectSymbol(symbol: String, interval: String? = null) {
        viewModelScope.launch {
            _isSwitching.value = true
            try {
                engine.setSymbolAndInterval(symbol, interval)
            } finally {
                _isSwitching.value = false
            }
        }
    }

    fun toggleTrigger(key: String, value: Boolean) {
        engine.toggleTrigger(key, value)
    }

    fun togglePhase(phase1: Boolean? = null, phase2: Boolean? = null) {
        engine.togglePhase(phase1, phase2)
    }

    fun rescan() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                engine.runScanner()
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun refreshAgent() {
        engine.refreshAgentStatus()
    }

    fun updatePrefs(next: NotificationPrefs) {
        _prefs.value = next
        alertStore.savePrefs(next)
    }

    fun previewChime(chime: AlertChime) {
        updatePrefs(_prefs.value.copy(chime = chime, soundEnabled = true))
        alertStore.playChime(chime, AlertSeverity.INFO)
    }

    fun sendTestAlert() {
        dispatchNotification(
            eventType = "TEST_ALERT",
            symbol = engineState.value.activeSymbol,
            rawMessage = "Prueba de alerta en vivo",
            bypassCooldown = true,
            bypassEnabled = true
        )
    }

    fun dismissToast(id: String) {
        _toasts.value = _toasts.value.filterNot { it.id == id }
    }

    fun markAllRead() {
        val next = _history.value.map { it.copy(read = true) }
        _history.value = next
        alertStore.saveHistory(next)
    }

    fun clearHistory() {
        _history.value = emptyList()
        alertStore.saveHistory(emptyList())
    }

    fun dismissHistoryOne(id: String) {
        val next = _history.value.filterNot { it.id == id }
        _history.value = next
        alertStore.saveHistory(next)
    }

    fun hasSystemNotifPermission(): Boolean = alertStore.hasSystemNotifPermission()

    private fun dispatchNotification(
        eventType: String,
        symbol: String,
        rawMessage: String,
        bypassCooldown: Boolean = false,
        bypassEnabled: Boolean = false
    ) {
        val p = _prefs.value
        if (!bypassEnabled && !p.enabled) return

        val (category, severity) = AlertPreferencesStore.categorize(eventType)
        if (!bypassEnabled && p.categories[category] == false) return

        val now = System.currentTimeMillis()
        if (!bypassCooldown && p.cooldownSec > 0) {
            val lastTs = lastAlertByType["$eventType:$symbol"] ?: 0L
            if (now - lastTs < p.cooldownSec * 1000L) return
        }
        lastAlertByType["$eventType:$symbol"] = now

        val (title, body) = AlertPreferencesStore.formatCopy(eventType, symbol, rawMessage, p.tone)
        val item = AppNotification(
            id = "${now}-${UUID.randomUUID().toString().take(6)}",
            ts = now,
            category = category,
            severity = severity,
            symbol = symbol,
            eventType = eventType,
            title = title,
            body = body,
            read = false
        )

        val nextHistory = (listOf(item) + _history.value).take(80)
        _history.value = nextHistory
        alertStore.saveHistory(nextHistory)

        if (p.toastEnabled || bypassEnabled) {
            _toasts.value = (listOf(item) + _toasts.value).take(3)
            if (p.autoDismissSec > 0) {
                viewModelScope.launch {
                    delay(p.autoDismissSec * 1000L)
                    dismissToast(item.id)
                }
            }
        }

        if (p.soundEnabled) {
            alertStore.playChime(p.chime, severity)
        }

        if (p.systemNotifEnabled) {
            alertStore.showSystemNotification(title, body, item.id.hashCode())
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.stop()
    }
}
