package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AlertCategory
import com.example.data.AlertChime
import com.example.data.AlertSeverity
import com.example.data.AlertTone
import com.example.data.AppNotification
import com.example.data.NotificationPrefs
import com.example.ui.components.DecoPanel
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianColors
import com.example.ui.util.Formatters

@Composable
fun AlertsScreen(
    prefs: NotificationPrefs,
    history: List<AppNotification>,
    hasSystemPermission: Boolean,
    onUpdatePrefs: (NotificationPrefs) -> Unit,
    onPreviewChime: (AlertChime) -> Unit,
    onSendTest: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearHistory: () -> Unit,
    onDismissOne: (String) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var permGranted by remember(hasSystemPermission) { mutableStateOf(hasSystemPermission) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permGranted = granted
        if (granted) onUpdatePrefs(prefs.copy(systemNotifEnabled = true))
    }

    val filtered = remember(history, filter) {
        history.filter { item ->
            when (filter) {
                "UNREAD" -> !item.read
                "ALL" -> true
                else -> item.category.name == filter
            }
        }
    }
    val unreadCount = remember(history) { history.count { !it.read } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Panel de configuración
        DecoPanel {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.section_alerts),
                    fontFamily = DisplayFontFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ObsidianColors.Ivory
                )
                Text(
                    text = "Ajusta el tono de los avisos, timbre acústico sintetizado y canales activos. Se guarda localmente.",
                    fontSize = 11.sp,
                    color = ObsidianColors.Sand
                )
                Surface(
                    onClick = onSendTest,
                    color = ObsidianColors.Brass,
                    modifier = Modifier.testTag("alerts_send_test_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, tint = ObsidianColors.Canvas, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.action_send_test),
                            color = ObsidianColors.Canvas,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(color = ObsidianColors.Hairline)

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Tono de mensaje
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tono de mensaje", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ObsidianColors.Brass)
                    AlertTone.entries.forEach { tone ->
                        val active = prefs.tone == tone
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(tone = tone)) },
                            color = if (active) ObsidianColors.Brass.copy(alpha = 0.12f) else ObsidianColors.SurfaceInset,
                            border = BorderStroke(1.dp, if (active) ObsidianColors.Brass else ObsidianColors.Hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                Text(tone.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (active) ObsidianColors.Ivory else ObsidianColors.Sand)
                                Text(tone.hint, fontSize = 11.sp, color = ObsidianColors.Subtle)
                            }
                        }
                    }
                }

                // Timbre de audio
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Timbre de audio", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ObsidianColors.Brass)
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onUpdatePrefs(prefs.copy(soundEnabled = !prefs.soundEnabled)) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (prefs.soundEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                contentDescription = null,
                                tint = if (prefs.soundEnabled) ObsidianColors.Brass else ObsidianColors.Subtle,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (prefs.soundEnabled) "Activo" else "Silenciado",
                                fontSize = 12.sp,
                                color = ObsidianColors.Sand
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertChime.entries.forEach { chime ->
                            val active = prefs.chime == chime
                            Surface(
                                onClick = { onPreviewChime(chime) },
                                color = if (active) ObsidianColors.Brass.copy(alpha = 0.14f) else ObsidianColors.SurfaceInset,
                                border = BorderStroke(1.dp, if (active) ObsidianColors.Brass else ObsidianColors.Hairline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = chime.label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (active) ObsidianColors.Ivory else ObsidianColors.Sand
                                    )
                                }
                            }
                        }
                    }
                }

                // Canales
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianColors.Hairline)
                        .background(ObsidianColors.SurfaceInset)
                        .clickable { onUpdatePrefs(prefs.copy(toastEnabled = !prefs.toastEnabled)) }
                        .padding(start = 12.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Avisos en pantalla (toast)", fontSize = 12.sp, color = ObsidianColors.IvorySoft)
                    Checkbox(
                        checked = prefs.toastEnabled,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(toastEnabled = it)) },
                        colors = CheckboxDefaults.colors(checkedColor = ObsidianColors.Brass, uncheckedColor = ObsidianColors.Muted, checkmarkColor = ObsidianColors.Canvas)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianColors.Hairline)
                        .background(ObsidianColors.SurfaceInset)
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = ObsidianColors.Brass, modifier = Modifier.size(16.dp))
                        Text("Notificaciones Android", fontSize = 12.sp, color = ObsidianColors.IvorySoft)
                    }
                    if (permGranted) {
                        Checkbox(
                            checked = prefs.systemNotifEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(systemNotifEnabled = it)) },
                            colors = CheckboxDefaults.colors(checkedColor = ObsidianColors.Brass, uncheckedColor = ObsidianColors.Muted, checkmarkColor = ObsidianColors.Canvas)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        permGranted = true
                                        onUpdatePrefs(prefs.copy(systemNotifEnabled = true))
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.action_allow),
                                color = ObsidianColors.BrassBright,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline
                            )
                        }
                    }
                }

                // Auto-cierre y Cooldown
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Auto-cierre toast", fontSize = 11.sp, color = ObsidianColors.Sand)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4 to "4 s", 6 to "6 s", 10 to "10 s", 0 to "Manual").forEach { (sec, label) ->
                            val active = prefs.autoDismissSec == sec
                            Surface(
                                onClick = { onUpdatePrefs(prefs.copy(autoDismissSec = sec)) },
                                color = if (active) ObsidianColors.ActiveTabBg else ObsidianColors.SurfaceInset,
                                border = BorderStroke(1.dp, if (active) ObsidianColors.Brass else ObsidianColors.Hairline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontFamily = MonoFontFamily, fontSize = 11.sp, color = if (active) ObsidianColors.BrassBright else ObsidianColors.Muted)
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Anti-spam (cooldown)", fontSize = 11.sp, color = ObsidianColors.Sand)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Sin espera", 15 to "15 s", 60 to "60 s").forEach { (sec, label) ->
                            val active = prefs.cooldownSec == sec
                            Surface(
                                onClick = { onUpdatePrefs(prefs.copy(cooldownSec = sec)) },
                                color = if (active) ObsidianColors.ActiveTabBg else ObsidianColors.SurfaceInset,
                                border = BorderStroke(1.dp, if (active) ObsidianColors.Brass else ObsidianColors.Hairline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontFamily = MonoFontFamily, fontSize = 11.sp, color = if (active) ObsidianColors.BrassBright else ObsidianColors.Muted)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = ObsidianColors.Hairline)

            // Categorías
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Eventos activos", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ObsidianColors.Brass)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onUpdatePrefs(prefs.copy(enabled = !prefs.enabled)) }
                    ) {
                        Text("Motor", fontSize = 11.sp, color = ObsidianColors.Sand)
                        Checkbox(
                            checked = prefs.enabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(enabled = it)) },
                            colors = CheckboxDefaults.colors(checkedColor = ObsidianColors.Brass, uncheckedColor = ObsidianColors.Muted, checkmarkColor = ObsidianColors.Canvas)
                        )
                    }
                }

                AlertCategory.entries.forEachIndexed { idx, cat ->
                    val checked = prefs.categories[cat] ?: true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdatePrefs(prefs.copy(categories = prefs.categories + (cat to !checked)))
                            }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(cat.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ObsidianColors.Ivory)
                            Text(cat.desc, fontSize = 10.sp, color = ObsidianColors.Subtle)
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                onUpdatePrefs(prefs.copy(categories = prefs.categories + (cat to it)))
                            },
                            colors = CheckboxDefaults.colors(checkedColor = ObsidianColors.Brass, uncheckedColor = ObsidianColors.Muted, checkmarkColor = ObsidianColors.Canvas)
                        )
                    }
                    if (idx < AlertCategory.entries.lastIndex) {
                        HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.6f))
                    }
                }
            }
        }

        // Historial
        DecoPanel {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.section_alert_history), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.Ivory)
                    Text("$unreadCount sin leer · ${history.size}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = ObsidianColors.Sand)
                }

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, ObsidianColors.Hairline)
                        .background(ObsidianColors.SurfaceInset)
                        .padding(2.dp)
                ) {
                    listOf(
                        "ALL" to "Todas",
                        "UNREAD" to "Sin leer",
                        "EXECUTION" to "Ejecución",
                        "RISK" to "Riesgo",
                        "CONNECTION" to "WS"
                    ).forEach { (id, label) ->
                        val active = filter == id
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .background(if (active) ObsidianColors.ActiveTabBg else Color.Transparent)
                                .clickable { filter = id }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 11.sp, color = if (active) ObsidianColors.Ivory else ObsidianColors.Muted)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onMarkAllRead,
                        enabled = unreadCount > 0,
                        color = ObsidianColors.SurfaceInset,
                        border = BorderStroke(1.dp, ObsidianColors.Hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = ObsidianColors.IvorySoft, modifier = Modifier.size(14.dp))
                            Text(stringResource(R.string.action_mark_read), fontSize = 11.sp, color = ObsidianColors.IvorySoft)
                        }
                    }
                    Surface(
                        onClick = onClearHistory,
                        enabled = history.isNotEmpty(),
                        color = ObsidianColors.SurfaceInset,
                        border = BorderStroke(1.dp, ObsidianColors.Hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = ObsidianColors.Sand, modifier = Modifier.size(14.dp))
                            Text(stringResource(R.string.action_clear), fontSize = 11.sp, color = ObsidianColors.Sand)
                        }
                    }
                }
            }
            HorizontalDivider(color = ObsidianColors.Hairline)

            if (filtered.isEmpty()) {
                Text(
                    text = "No hay alertas en esta vista. Usa Probar notificación para escuchar tu timbre.",
                    color = ObsidianColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                filtered.forEachIndexed { idx, item ->
                    val sevColor = when (item.severity) {
                        AlertSeverity.SUCCESS -> ObsidianColors.JadeBright
                        AlertSeverity.CRITICAL -> ObsidianColors.CrimsonBright
                        AlertSeverity.WARNING -> ObsidianColors.AmberBright
                        AlertSeverity.INFO -> ObsidianColors.Brass
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (!item.read) ObsidianColors.Brass.copy(alpha = 0.05f) else Color.Transparent)
                            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${item.category.name} · ${item.symbol} · ${Formatters.fmtDateTime(item.ts)}" + if (!item.read) " · Nueva" else "",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = sevColor
                            )
                            Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ObsidianColors.Ivory)
                            Text(item.body, fontSize = 11.sp, color = ObsidianColors.Sand, lineHeight = 15.sp)
                        }
                        IconButton(onClick = { onDismissOne(item.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.cd_delete_alert),
                                tint = ObsidianColors.Subtle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (idx < filtered.lastIndex) {
                        HorizontalDivider(color = ObsidianColors.Hairline.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}
