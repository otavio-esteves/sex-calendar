package br.com.otavio.calendario.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Period {
    Week, Month, Year;

    fun start(date: LocalDate): LocalDate = when (this) {
        Week -> date.minusDays((date.dayOfWeek.value % 7).toLong())
        Month -> date.withDayOfMonth(1)
        Year -> date.withDayOfYear(1)
    }

    fun distance(from: LocalDate, to: LocalDate): Long {
        val unit = when (this) {
            Week -> ChronoUnit.WEEKS
            Month -> ChronoUnit.MONTHS
            Year -> ChronoUnit.YEARS
        }
        return unit.between(start(from), start(to))
    }

    fun ago(date: LocalDate, steps: Long): LocalDate = when (this) {
        Week -> start(date).minusWeeks(steps)
        Month -> start(date).minusMonths(steps)
        Year -> start(date).minusYears(steps)
    }
}

data class Bar(val start: LocalDate, val count: Int)

class Statistics(history: History, private val today: LocalDate) {
    private val entries = history.filterKeys { it <= today }
    val first = entries.keys.minOrNull()
    val total = entries.values.sum()
    val days = first?.let { ChronoUnit.DAYS.between(it, today) + 1 } ?: 0
    val weekdays = List(7) { day ->
        entries.entries.sumOf { (date, count) -> if (date.dayOfWeek.value % 7 == day) count else 0 }
    }

    fun periods(unit: Period): Long = first?.let { unit.distance(it, today) + 1 } ?: 0

    fun trend(unit: Period): List<Bar> {
        val counts = entries.entries.groupingBy { unit.start(it.key) }
            .fold(0) { sum, entry -> sum + entry.value }
        return (minOf(6L, periods(unit)) - 1 downTo 0L).map { steps ->
            val start = unit.ago(today, steps)
            Bar(start, counts.getOrDefault(start, 0))
        }
    }

    fun canCompare(unit: Period): Boolean {
        val start = first ?: return false
        val incomplete = if (start == unit.start(start)) 0 else 1
        return periods(unit) - incomplete >= 3
    }
}
