package com.poketa.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class CoreUtilTest {

    @Test
    fun money_formatHandlesLongMinValue() {
        assertEquals("-Rp 9.223.372.036.854.775.807", Money.format(Long.MIN_VALUE))
    }

    @Test
    fun money_formatUsesCurrencyPrefix() {
        assertEquals("USD 1.000", Money.format(1_000, "USD"))
    }

    @Test
    fun money_formatSignedKeepsZero() {
        assertEquals("+Rp 0", Money.formatSigned(true, 0))
        assertEquals("-Rp 0", Money.formatSigned(false, 0))
    }

    @Test
    fun money_compactFormatsUnits() {
        assertEquals("Rp 999", Money.formatCompact(999))
        assertEquals("Rp 1 rb", Money.formatCompact(1_000))
        assertEquals("Rp 2 M", Money.formatCompact(2_000_000_000))
        assertEquals("Rp 1,3 T", Money.formatCompact(1_250_000_000_000))
    }

    @Test
    fun money_compactHandlesNegative() {
        assertEquals("-Rp 1,5 jt", Money.formatCompact(-1_500_000))
    }

    @Test
    fun money_parseInputAcceptsCurrencyAndSpaces() {
        assertEquals(1_500_000L, Money.parseInput("Rp1.500.000"))
        assertEquals(25_000L, Money.parseInput("rp. 25 000"))
    }

    @Test
    fun money_parseInputRejectsZeroInvalidAndTooLarge() {
        assertNull(Money.parseInput("0"))
        assertNull(Money.parseInput("Rp 0"))
        assertNull(Money.parseInput("1.000.000.000.000"))
        assertNull(Money.parseInput("Rp"))
        assertNull(Money.parseInput("1e5"))
    }

    @Test
    fun money_toDecimalPreservesValue() {
        assertEquals("1500000", Money.toDecimal(1_500_000).toPlainString())
    }

    private val date: LocalDate = LocalDate.of(2026, 12, 20)

    @Test
    fun dateFormats_formatsIndonesianDates() {
        assertEquals("20 Des 2026", DateFormats.formatDate(date))
        assertEquals("20 Des", DateFormats.formatDayMonth(date))
        assertEquals("Desember 2026", DateFormats.formatMonthYear(YearMonth.of(2026, 12)))
        assertEquals("Des", DateFormats.formatMonthShort(YearMonth.of(2026, 12)))
        assertEquals("1.234.567", DateFormats.formatNumber(1_234_567))
    }

    @Test
    fun dateFormats_formatsDateTimeInJakartaAndUtc() {
        val instant = Instant.parse("2026-12-20T03:00:00Z")
        assertEquals("20 Des 2026, 10:00", DateFormats.formatDateTime(instant))
        assertEquals("20 Des 2026, 03:00", DateFormats.formatDateTime(instant, ZoneOffset.UTC))
    }

    @Test
    fun dateFormats_relativeDayLabels() {
        assertEquals("Hari ini", DateFormats.relativeDay(date, date))
        assertEquals("Besok", DateFormats.relativeDay(date.plusDays(1), date))
        assertEquals("Kemarin", DateFormats.relativeDay(date.minusDays(1), date))
        assertEquals("22 Des 2026", DateFormats.relativeDay(date.plusDays(2), date))
    }

    @Test
    fun dateFormats_daysUntil() {
        assertEquals(0L, DateFormats.daysUntil(date, date))
        assertEquals(5L, DateFormats.daysUntil(date.plusDays(5), date))
        assertEquals(-3L, DateFormats.daysUntil(date.minusDays(3), date))
    }
}
