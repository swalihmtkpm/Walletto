package com.walletto.mt.core.utils

import kotlin.math.abs

object CurrencyFormatter {
    const val CURRENCY_SYMBOL = "₹"

    /**
     * Formats integer paise (Long) into standard Indian Rupee formatting (e.g. ₹1,25,000.50).
     * Avoids floating-point arithmetic completely.
     */
    fun formatPaise(
        paise: Long,
        hidden: Boolean = false,
        showSign: Boolean = false,
        dropZeroDecimals: Boolean = false
    ): String {
        if (hidden) return "$CURRENCY_SYMBOL ••••••"
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100

        val formattedRupees = formatIndianInteger(rupees)
        val prefix = when {
            isNegative -> "-$CURRENCY_SYMBOL"
            showSign && paise > 0 -> "+$CURRENCY_SYMBOL"
            else -> CURRENCY_SYMBOL
        }

        return if (dropZeroDecimals && remPaise == 0L) {
            "$prefix$formattedRupees"
        } else {
            val dec = remPaise.toString().padStart(2, '0')
            "$prefix$formattedRupees.$dec"
        }
    }

    /**
     * Compact Indian numbering format for charts and dense tiles (e.g., ₹1.2L, ₹45K).
     */
    fun formatCompactPaise(paise: Long, hidden: Boolean = false): String {
        if (hidden) return "$CURRENCY_SYMBOL •••"
        val isNegative = paise < 0
        val absRupees = abs(paise) / 100.0
        val sign = if (isNegative) "-" else ""
        return when {
            absRupees >= 10_000_000.0 -> "${sign}${CURRENCY_SYMBOL}${String.format("%.1fCr", absRupees / 10_000_000.0)}"
            absRupees >= 100_000.0 -> "${sign}${CURRENCY_SYMBOL}${String.format("%.1fL", absRupees / 100_000.0)}"
            absRupees >= 1_000.0 -> "${sign}${CURRENCY_SYMBOL}${String.format("%.1fK", absRupees / 1_000.0)}"
            else -> formatPaise(paise, hidden = false, dropZeroDecimals = true)
        }
    }

    private fun formatIndianInteger(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i > 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }

    /**
     * Safely parses user-typed rupee strings (e.g. "250", "1,250.50") into integer paise (Long)
     * without floating-point precision loss. Returns null if invalid or negative.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (cleaned.startsWith("-")) return null
        val parts = cleaned.split(".")
        if (parts.size > 2) return null
        val wholePart = parts[0].ifEmpty { "0" }
        if (!wholePart.all { it.isDigit() }) return null
        val wholeRupees = wholePart.toLongOrNull() ?: return null
        if (wholeRupees > 99_999_999_999L) return null // Guard against Long overflow

        val fractionPaise = if (parts.size == 2) {
            val frac = parts[1]
            if (frac.isNotEmpty() && !frac.all { it.isDigit() }) return null
            when (frac.length) {
                0 -> 0L
                1 -> (frac.toLong() * 10L)
                else -> frac.substring(0, 2).toLong()
            }
        } else {
            0L
        }
        return wholeRupees * 100L + fractionPaise
    }

    fun paiseToEditableRupees(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val rem = absPaise % 100
        return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }
}
