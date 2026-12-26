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
    private val counts = IntArray(7)
    private val recent = Period.entries.associateWith { unit ->
        (5L downTo 0L).map { unit.ago(today, it) }.associateWith { 0 }.toMutableMap()
    }
    val first: LocalDate?
    val total: Int
    val days: Long
    val weekdays: List<Int> get() = counts.toList()

    init {
        var earliest: LocalDate? = null
        var sum = 0
        for ((date, count) in history) {
            if (date > today) continue
            if (earliest == null || date < earliest) earliest = date
            sum += count
            counts[date.dayOfWeek.value % 7] += count
            for ((unit, values) in recent) {
                if (date < values.keys.first()) continue
                val start = unit.start(date)
                values[start] = values.getValue(start) + count
            }
        }
        first = earliest
        total = sum
        days = first?.let { ChronoUnit.DAYS.between(it, today) + 1 } ?: 0
    }

    fun periods(unit: Period): Long = first?.let { unit.distance(it, today) + 1 } ?: 0

    fun trend(unit: Period): List<Bar> = recent.getValue(unit).entries
        .map { Bar(it.key, it.value) }.takeLast(periods(unit).coerceAtMost(6).toInt())

    fun canCompare(unit: Period): Boolean {
        val start = first ?: return false
        val incomplete = if (start == unit.start(start)) 0 else 1
        return periods(unit) - incomplete >= 3
    }
}
