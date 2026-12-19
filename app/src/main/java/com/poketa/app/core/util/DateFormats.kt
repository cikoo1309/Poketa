package com.poketa.app.core.util

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateFormats {
    val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")

    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", indonesian)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", indonesian)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", indonesian)
    private val monthShort = DateTimeFormatter.ofPattern("MMM", indonesian)
    private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", indonesian)

    fun formatDate(date: LocalDate): String = date.format(dayMonthYear)

    fun formatDayMonth(date: LocalDate): String = date.format(dayMonth)

    fun formatMonthYear(yearMonth: YearMonth): String {
        val raw = yearMonth.format(monthYear)
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(indonesian) else it.toString() }
    }

    fun formatMonthShort(yearMonth: YearMonth): String = yearMonth.format(monthShort)

    fun formatDateTime(instant: Instant, zone: ZoneId = DEFAULT_ZONE): String =
        dateTime.format(instant.atZone(zone))

    fun relativeDay(date: LocalDate, today: LocalDate): String = when {
        date == today -> "Hari ini"
        date == today.plusDays(1) -> "Besok"
        date == today.minusDays(1) -> "Kemarin"
        else -> formatDate(date)
    }

    fun daysUntil(date: LocalDate, today: LocalDate): Long =
        java.time.temporal.ChronoUnit.DAYS.between(today, date)

    fun formatNumber(value: Long): String = NumberFormat.getIntegerInstance(indonesian).format(value)
}
