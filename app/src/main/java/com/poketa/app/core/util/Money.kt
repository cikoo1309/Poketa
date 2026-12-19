package com.poketa.app.core.util

import com.poketa.app.core.finance.AmountValidation
import com.poketa.app.core.finance.MoneyRules
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

object Money {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")

    fun format(amount: Long, currency: String = MoneyRules.CURRENCY): String {
        val prefix = if (currency == "IDR") "Rp " else "$currency "
        return if (amount < 0L) {
            val abs = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else -amount
            "-$prefix${group(abs)}"
        } else {
            "$prefix${group(amount)}"
        }
    }

    fun formatSigned(isInflow: Boolean, amount: Long): String {
        val base = format(amount)
        return if (isInflow) "+$base" else "-$base"
    }

    fun formatCompact(amount: Long): String {
        val negative = amount < 0L
        val abs = BigDecimal.valueOf(if (amount == Long.MIN_VALUE) Long.MAX_VALUE else if (negative) -amount else amount)
        val sign = if (negative) "-" else ""
        return when {
            abs >= BigDecimal("1000000000000") -> "$sign" + "Rp " + trimDecimal(abs.divide(BigDecimal("1000000000000"), 1, RoundingMode.HALF_UP)) + " T"
            abs >= BigDecimal("1000000000") -> "$sign" + "Rp " + trimDecimal(abs.divide(BigDecimal("1000000000"), 1, RoundingMode.HALF_UP)) + " M"
            abs >= BigDecimal("1000000") -> "$sign" + "Rp " + trimDecimal(abs.divide(BigDecimal("1000000"), 1, RoundingMode.HALF_UP)) + " jt"
            abs >= BigDecimal("1000") -> "$sign" + "Rp " + trimDecimal(abs.divide(BigDecimal("1000"), 0, RoundingMode.HALF_UP)) + " rb"
            else -> "$sign" + "Rp " + group(abs.toLong())
        }
    }

    fun parseInput(text: String): Long? {
        var cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.startsWith("-")) return null
        cleaned = cleaned.replace(Regex("(?i)^rp\\.?\\s*"), "")
        cleaned = cleaned.replace(" ", "")
        if (cleaned.any { it == ',' }) return null
        cleaned = cleaned.replace(".", "")
        if (cleaned.isEmpty() || cleaned.any { !it.isDigit() }) return null
        if (cleaned.length > 15) return null
        val value = cleaned.toLongOrNull() ?: return null
        return if (MoneyRules.validateAmount(value) == AmountValidation.VALID) value else null
    }

    fun toDecimal(amount: Long): BigDecimal = BigDecimal.valueOf(amount)

    private fun group(amount: Long): String {
        val format = NumberFormat.getIntegerInstance(indonesian)
        format.isGroupingUsed = true
        return format.format(amount)
    }

    private fun trimDecimal(value: BigDecimal): String {
        val plain = value.stripTrailingZeros().toPlainString()
        return plain.replace('.', ',')
    }
}
