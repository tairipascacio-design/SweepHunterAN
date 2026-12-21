package com.example.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class AlertCategory(val label: String, val desc: String) {
    EXECUTION("Ejecuciones", "Entradas IOC en PAPER con SL/TP puestos"),
    TRADE("Cierres y PnL neto", "Resultados registrados en trades.jsonl"),
    RISK("Riesgo y kill-switch", "Errores de orden, pausa o límite diario tocado"),
    CONNECTION("WebSocket y latencia", "Desconexiones, reconexión y RTT estable"),
    RECONCILE("Reconciliación Mainnet", "Sincronización de cuenta y alertas de huérfanas")
}

enum class AlertSeverity { SUCCESS, INFO, WARNING, CRITICAL }

enum class AlertTone(val id: String, val label: String, val hint: String) {
    SCARFACE("scarface", "Tony Montana", "Directo, filoso, sin rodeos"),
    EJECUTIVO("ejecutivo", "Ejecutivo", "Claro y profesional"),
    CUANTITATIVO("cuantitativo", "Cuantitativo", "Evento puro y métrica exacta")
}

enum class AlertChime(val id: String, val label: String) {
    BRASS("brass", "Brass Chime"),
    DECO("deco", "Deco Ping"),
    VAULT("vault", "Vault Bell")
}

data class NotificationPrefs(
    val enabled: Boolean = true,
    val tone: AlertTone = AlertTone.SCARFACE,
    val soundEnabled: Boolean = true,
    val chime: AlertChime = AlertChime.BRASS,
    val systemNotifEnabled: Boolean = false,
    val toastEnabled: Boolean = true,
    val autoDismissSec: Int = 6,
    val cooldownSec: Int = 15,
    val categories: Map<AlertCategory, Boolean> = AlertCategory.entries.associateWith { true }
)

data class AppNotification(
    val id: String,
    val ts: Long,
    val category: AlertCategory,
    val severity: AlertSeverity,
    val symbol: String,
    val eventType: String,
    val title: String,
    val body: String,
    val read: Boolean = false
)

/**
 * Port completo de src/utils/notifications.ts:
 * - Preferencias e historial persistentes en SharedPreferences
 * - 3 tonos (Tony Montana, Ejecutivo, Cuantitativo)
 * - 3 timbres sintetizados vía AudioTrack (Brass Chime, Deco Ping, Vault Bell)
 * - Notificaciones del sistema Android opcionales (POST_NOTIFICATIONS)
 */
class AlertPreferencesStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("hl_sweep_alerts", Context.MODE_PRIVATE)
    private val channelId = "hl_sweep_alerts_channel"
    private val ioScope = CoroutineScope(Dispatchers.Default)

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setSound(null, null) // Usamos nuestro timbre sintetizado
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    fun loadPrefs(): NotificationPrefs {
        val raw = prefs.getString("prefs_json", null) ?: return NotificationPrefs()
        return runCatching {
            val o = JSONObject(raw)
            val tone = AlertTone.entries.find { it.id == o.optString("tone") } ?: AlertTone.SCARFACE
            val chime = AlertChime.entries.find { it.id == o.optString("chime") } ?: AlertChime.BRASS
            val catsObj = o.optJSONObject("categories")
            val cats = AlertCategory.entries.associateWith { cat ->
                catsObj?.optBoolean(cat.name, true) ?: true
            }
            NotificationPrefs(
                enabled = o.optBoolean("enabled", true),
                tone = tone,
                soundEnabled = o.optBoolean("soundEnabled", true),
                chime = chime,
                systemNotifEnabled = o.optBoolean("systemNotifEnabled", false),
                toastEnabled = o.optBoolean("toastEnabled", true),
                autoDismissSec = o.optInt("autoDismissSec", 6),
                cooldownSec = o.optInt("cooldownSec", 15),
                categories = cats
            )
        }.getOrDefault(NotificationPrefs())
    }

    fun savePrefs(p: NotificationPrefs) {
        val catsObj = JSONObject()
        p.categories.forEach { (k, v) -> catsObj.put(k.name, v) }
        val o = JSONObject().apply {
            put("enabled", p.enabled)
            put("tone", p.tone.id)
            put("soundEnabled", p.soundEnabled)
            put("chime", p.chime.id)
            put("systemNotifEnabled", p.systemNotifEnabled)
            put("toastEnabled", p.toastEnabled)
            put("autoDismissSec", p.autoDismissSec)
            put("cooldownSec", p.cooldownSec)
            put("categories", catsObj)
        }
        prefs.edit().putString("prefs_json", o.toString()).apply()
    }

    fun loadHistory(): List<AppNotification> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length().coerceAtMost(80)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cat = runCatching { AlertCategory.valueOf(o.optString("category", "RECONCILE")) }
                        .getOrDefault(AlertCategory.RECONCILE)
                    val sev = runCatching { AlertSeverity.valueOf(o.optString("severity", "INFO")) }
                        .getOrDefault(AlertSeverity.INFO)
                    add(
                        AppNotification(
                            id = o.optString("id"),
                            ts = o.optLong("ts"),
                            category = cat,
                            severity = sev,
                            symbol = o.optString("symbol", "BTC"),
                            eventType = o.optString("eventType", "INFO"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            read = o.optBoolean("read", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(items: List<AppNotification>) {
        val arr = JSONArray()
        items.take(80).forEach { it ->
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("ts", it.ts)
                put("category", it.category.name)
                put("severity", it.severity.name)
                put("symbol", it.symbol)
                put("eventType", it.eventType)
                put("title", it.title)
                put("body", it.body)
                put("read", it.read)
            })
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }

    fun hasSystemNotifPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun showSystemNotification(title: String, body: String, idHash: Int) {
        if (!hasSystemNotifPermission()) return
        runCatching {
            val n = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(true)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(idHash, n)
        }
    }

    fun playChime(chime: AlertChime, severity: AlertSeverity = AlertSeverity.INFO) {
        ioScope.launch {
            runCatching {
                val sampleRate = 22_050
                val isCritical = severity == AlertSeverity.CRITICAL
                val totalSec = if (chime == AlertChime.VAULT) 0.72 else 0.55
                val totalSamples = (sampleRate * totalSec).toInt()
                val buf = DoubleArray(totalSamples)

                fun addTone(freq: Double, startSec: Double, durSec: Double, peak: Double, triangle: Boolean) {
                    val startIdx = (startSec * sampleRate).toInt()
                    val len = (durSec * sampleRate).toInt()
                    for (i in 0 until len) {
                        val idx = startIdx + i
                        if (idx >= totalSamples) break
                        val t = i.toDouble() / sampleRate
                        val env = if (t < 0.015) t / 0.015 else exp(-4.8 * (t - 0.015) / durSec)
                        val phase = 2.0 * PI * freq * t
                        val wave = if (triangle) {
                            (2.0 / PI) * kotlin.math.asin(sin(phase))
                        } else {
                            sin(phase)
                        }
                        buf[idx] += wave * env * peak
                    }
                }

                when (chime) {
                    AlertChime.BRASS -> {
                        val base = if (isCritical) 293.66 else 440.0
                        addTone(base, 0.0, 0.28, 0.35, true)
                        addTone(base * 1.5, 0.11, 0.36, 0.28, false)
                        if (isCritical) addTone(base * 1.25, 0.24, 0.30, 0.32, true)
                    }
                    AlertChime.DECO -> {
                        val base = if (isCritical) 392.0 else 659.25
                        addTone(base, 0.0, 0.14, 0.32, false)
                        addTone(base * 1.25, 0.09, 0.24, 0.28, false)
                    }
                    AlertChime.VAULT -> {
                        val base = if (isCritical) 246.94 else 523.25
                        addTone(base, 0.0, 0.55, 0.32, false)
                        addTone(base * 2.0, 0.0, 0.30, 0.14, true)
                        addTone(base * 1.498, 0.18, 0.45, 0.20, false)
                    }
                }

                val pcm = ShortArray(totalSamples) { i ->
                    (buf[i].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((totalSec * 1000).toLong() + 120L)
                track.release()
            }
        }
    }

    companion object {
        fun categorize(eventType: String): Pair<AlertCategory, AlertSeverity> = when (eventType) {
            "LIVE_EXECUTED", "PAPER_EXECUTED" -> AlertCategory.EXECUTION to AlertSeverity.SUCCESS
            "TRADE_CLOSED" -> AlertCategory.TRADE to AlertSeverity.SUCCESS
            "ORDER_ERROR", "KILL_SWITCH", "LEVERAGE_WARN" -> AlertCategory.RISK to AlertSeverity.CRITICAL
            "WS_DISCONNECTED" -> AlertCategory.CONNECTION to AlertSeverity.WARNING
            "WS_RECONNECTED", "WS_STABLE", "BOOT" -> AlertCategory.CONNECTION to AlertSeverity.INFO
            "RECONCILE" -> AlertCategory.RECONCILE to AlertSeverity.INFO
            "RECONCILE_ERROR", "ORPHAN_POSITION" -> AlertCategory.RECONCILE to AlertSeverity.WARNING
            "PAUSED", "RESUMED" -> AlertCategory.RISK to AlertSeverity.WARNING
            else -> AlertCategory.RECONCILE to AlertSeverity.INFO
        }

        fun formatCopy(
            eventType: String,
            symbol: String,
            rawMessage: String,
            tone: AlertTone
        ): Pair<String, String> {
            if (tone == AlertTone.CUANTITATIVO) {
                return "$eventType · $symbol" to rawMessage
            }
            if (tone == AlertTone.EJECUTIVO) {
                return when (eventType) {
                    "LIVE_EXECUTED" -> "Orden real ejecutada ($symbol)" to rawMessage
                    "PAPER_EXECUTED" -> "Orden PAPER registrada ($symbol)" to rawMessage
                    "TRADE_CLOSED" -> "Operación cerrada ($symbol)" to rawMessage
                    "ORDER_ERROR" -> "Rechazo o error en orden ($symbol)" to rawMessage
                    "KILL_SWITCH" -> "Límite diario alcanzado" to rawMessage
                    "WS_DISCONNECTED" -> "WebSocket desconectado" to "Nuevas entradas pausadas hasta estabilizar latencia."
                    "WS_RECONNECTED" -> "WebSocket reconectado" to "Validando pongs estables antes de reanudar."
                    "WS_STABLE" -> "Conexión estable" to rawMessage
                    "ORPHAN_POSITION" -> "Posición sin protección ($symbol)" to rawMessage
                    "TEST_ALERT" -> "Notificación de prueba" to "Canal de alertas configurado y operativo."
                    else -> "$symbol · $eventType" to rawMessage
                }
            }
            // Tone: SCARFACE (Tony Montana)
            return when (eventType) {
                "LIVE_EXECUTED" -> "Dentro en Mainnet, chico ($symbol)" to "$rawMessage — Con SL y TP puestos, sin regalar un dólar."
                "PAPER_EXECUTED" -> "Tiro en PAPER ($symbol)" to "$rawMessage — Mismo calibre, puro ensayo en Mainnet."
                "TRADE_CLOSED" -> "Caja cerrada en $symbol" to "$rawMessage — El scorer ya tomó nota, chico."
                "ORDER_ERROR" -> "Frenazo en seco ($symbol)" to "$rawMessage — Fail-closed hizo su trabajo."
                "KILL_SWITCH" -> "¡Alto ahí! Tope diario tocado" to "$rawMessage — Hoy se guarda la mercancía y se respira."
                "WS_DISCONNECTED" -> "Se cayó la línea con Mainnet" to "Todo congelado. No se dispara a ciegas ni loco."
                "WS_RECONNECTED" -> "Volvió la señal de Mainnet" to "Esperando latencia fina antes de abrir la puerta."
                "WS_STABLE" -> "Línea limpia y firme" to "$rawMessage — Ya estamos de vuelta en el negocio."
                "ORPHAN_POSITION" -> "Ojo: posición suelta en $symbol" to "$rawMessage — Reconcilia y protégela ya."
                "PAUSED" -> "Freno puesto a mano" to "Las entradas quedan en espera hasta que digas."
                "RESUMED" -> "De vuelta al ruedo" to "Guardias armadas y vigilando cada barrida."
                "TEST_ALERT" -> "Oye chico, el sistema suena limpio" to "Edición Obsidian & Brass lista para avisarte en caliente sobre Hyperliquid Mainnet."
                else -> "$symbol · $eventType" to rawMessage
            }
        }
    }
}
