package br.com.otavio.calendario.domain

import java.time.LocalDate
import java.time.YearMonth

typealias History = Map<LocalDate, Int>

val earliestDate: LocalDate = LocalDate.of(100, 1, 1)
const val MAX_COUNT = 99

fun History.monthTotal(month: YearMonth, today: LocalDate): Int {
    if (month > YearMonth.from(today)) return 0
    val last = if (month == YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
    return (1..last).sumOf { day -> getOrDefault(month.atDay(day), 0) }
}

fun YearMonth.weekCount(): Int = (atDay(1).dayOfWeek.value % 7 + lengthOfMonth() + 6) / 7

fun YearMonth.grid(): List<LocalDate> {
    val first = atDay(1)
    val offset = first.dayOfWeek.value % 7
    return List(weekCount() * 7) { first.plusDays((it - offset).toLong()) }
}

fun History.edit(source: LocalDate, target: LocalDate, count: Int, today: LocalDate): History {
    require(target in earliestDate..today && count in 1..MAX_COUNT)
    val total = count + if (target == source) 0 else getOrDefault(target, 0)
    require(total <= MAX_COUNT)
    return this - source + (target to total)
}

enum class Palette(val label: String) {
    Coral("Coral"), Uva("Uva"), Mar("Mar"), Verde("Verde")
}

data class Preferences(
    val palette: Palette = Palette.Coral,
    val dark: Boolean = false,
    val vulgar: Boolean = false,
    val discreet: Boolean = false
)

interface Protection

data class Session(val history: History, val protection: Protection? = null)

interface HistoryRepository {
    fun preferences(): Preferences
    fun savePreferences(value: Preferences)
    fun load(password: String? = null): Session
    fun save(session: Session)
    fun protect(password: String): Protection
    fun export(): ByteArray
    fun import(bytes: ByteArray, password: String? = null): Session
    fun original(): ByteArray
}

class PasswordRequired : Exception()
