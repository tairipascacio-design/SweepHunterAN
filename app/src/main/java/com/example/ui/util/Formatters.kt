package com.example.ui.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val esLocale = Locale("es", "ES")

    fun fmtUsd(value: Double?, signed: Boolean = false): String {
        if (value == null || !value.isFinite()) return "—"
        val sign = when {
            signed && value > 0 -> "+"
            value < 0 -> "-"
            else -> ""
        }
        return "$sign$${String.format(Locale.US, "%.2f", abs(value))}"
    }

    fun fmtPx(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        val nf = NumberFormat.getNumberInstance(Locale.US)
        return when {
            value >= 10_000 -> {
                nf.minimumFractionDigits = 1
                nf.maximumFractionDigits = 1
                nf.format(value)
            }
            value >= 100 -> {
                nf.minimumFractionDigits = 2
                nf.maximumFractionDigits = 2
                nf.format(value)
            }
            value >= 1 -> {
                nf.minimumFractionDigits = 3
                nf.maximumFractionDigits = 4
                nf.format(value)
            }
            else -> {
                nf.minimumFractionDigits = 5
                nf.maximumFractionDigits = 5
                nf.format(value)
            }
        }
    }

    fun fmtVol(usd: Long): String = when {
        usd >= 1_000_000_000L -> "$${String.format(Locale.US, "%.2fB", usd / 1_000_000_000.0)}"
        usd >= 1_000_000L -> "$${String.format(Locale.US, "%.1fM", usd / 1_000_000.0)}"
        usd >= 1_000L -> "$${usd / 1_000L}K"
        else -> "$$usd"
    }

    fun fmtTime(ts: Long): String =
        SimpleDateFormat("HH:mm:ss", esLocale).format(Date(ts))

    fun fmtDateTime(ts: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", esLocale).format(Date(ts))
}
