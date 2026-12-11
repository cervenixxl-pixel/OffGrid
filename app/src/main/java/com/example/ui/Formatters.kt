package com.example.ui

import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun ron(value: Double, decimals: Int = 2, signed: Boolean = false): String {
        val prefix = when {
            value < 0 -> "-"
            signed -> "+"
            else -> ""
        }
        val pattern = when (decimals) {
            0 -> "%,.0f"
            1 -> "%,.1f"
            3 -> "%,.3f"
            else -> "%,.2f"
        }
        return "$prefix${String.format(Locale.US, pattern, abs(value))} RON"
    }

    fun number(value: Double, decimals: Int = 2, signed: Boolean = false): String {
        val prefix = when {
            value < 0 -> "-"
            signed -> "+"
            else -> ""
        }
        val pattern = when (decimals) {
            0 -> "%,.0f"
            1 -> "%,.1f"
            3 -> "%,.3f"
            4 -> "%,.4f"
            else -> "%,.2f"
        }
        return "$prefix${String.format(Locale.US, pattern, abs(value))}"
    }

    fun stockPrice(price: Double, currency: String): String {
        val decimals = if (price < 5.0) 4 else 2
        return "${number(price, decimals)} $currency"
    }

    fun percent(value: Double, decimals: Int = 2, signed: Boolean = true): String {
        return "${number(value, decimals, signed)}%"
    }
}
