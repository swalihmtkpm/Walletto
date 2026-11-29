package com.walletto.mt.core.utils

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class DateFilterPeriod(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    THIS_YEAR("This Year"),
    CUSTOM("Custom"),
    ALL("All Time")
}

data class DateRange(
    val startMillis: Long,
    val endMillis: Long
) {
    fun contains(timestampMillis: Long): Boolean =
        timestampMillis in startMillis..endMillis
}

object DateUtils {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val fullDateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val shortDateFmt = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val monthYearFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
    private val isoDateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH)

    fun todayStartMillis(): Long =
        LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun todayEndMillis(): Long =
        LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

    fun localDateToStartMillis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun localDateToEndMillis(date: LocalDate): Long =
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

    fun millisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun formatDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(fullDateFmt)

    fun formatShortDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(shortDateFmt)

    fun formatMonthYear(yearMonth: YearMonth): String =
        yearMonth.format(monthYearFmt)

    fun formatMonthYear(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(monthYearFmt)

    fun formatTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(timeFmt)

    fun formatIsoDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(isoDateFmt)

    fun isOverdue(dueDateMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (dueDateMillis == null || dueDateMillis <= 0L) return false
        return millisToLocalDate(dueDateMillis).isBefore(millisToLocalDate(nowMillis))
    }

    fun isSameDay(aMillis: Long, bMillis: Long): Boolean =
        millisToLocalDate(aMillis) == millisToLocalDate(bMillis)

    fun rangeForPeriod(
        period: DateFilterPeriod,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        now: LocalDate = LocalDate.now(zone)
    ): DateRange {
        return when (period) {
            DateFilterPeriod.TODAY -> DateRange(
                startMillis = localDateToStartMillis(now),
                endMillis = localDateToEndMillis(now)
            )
            DateFilterPeriod.THIS_WEEK -> {
                val startOfWeek = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val endOfWeek = startOfWeek.plusDays(6)
                DateRange(localDateToStartMillis(startOfWeek), localDateToEndMillis(endOfWeek))
            }
            DateFilterPeriod.THIS_MONTH -> {
                val start = now.withDayOfMonth(1)
                val end = now.withDayOfMonth(now.lengthOfMonth())
                DateRange(localDateToStartMillis(start), localDateToEndMillis(end))
            }
            DateFilterPeriod.THIS_YEAR -> {
                val start = now.withDayOfYear(1)
                val end = now.withDayOfYear(now.lengthOfYear())
                DateRange(localDateToStartMillis(start), localDateToEndMillis(end))
            }
            DateFilterPeriod.CUSTOM -> {
                val s = customStartMillis ?: localDateToStartMillis(now.withDayOfMonth(1))
                val e = customEndMillis ?: localDateToEndMillis(now)
                DateRange(minOf(s, e), maxOf(s, e))
            }
            DateFilterPeriod.ALL -> DateRange(0L, Long.MAX_VALUE)
        }
    }
}
