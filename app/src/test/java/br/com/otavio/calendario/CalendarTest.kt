package br.com.otavio.calendario

import br.com.otavio.calendario.data.Backup
import br.com.otavio.calendario.domain.*
import java.time.LocalDate
import java.time.YearMonth
import javax.crypto.AEADBadTagException
import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
    private val today = LocalDate.of(2024, 2, 29)
    private val yesterday = today.minusDays(1)

    @Test fun gridStartsOnSundayAndIncludesAdjacentMonths() {
        assertEquals(28, YearMonth.of(2026, 2).grid().size)
        assertEquals(35, YearMonth.from(today).grid().size)
        val dates = YearMonth.of(2024, 3).grid()
        assertEquals(42, dates.size)
        assertEquals(LocalDate.of(2024, 2, 25), dates.first())
        assertEquals(LocalDate.of(2024, 4, 6), dates.last())
    }

    @Test fun movingAddsToDestinationAndRejectsOverflow() {
        val history = mapOf(today to 2, yesterday to 97)
        assertEquals(mapOf(yesterday to 99), history.edit(today, yesterday, 2, today))
        assertThrows(IllegalArgumentException::class.java) { history.edit(today, yesterday, 3, today) }
        assertThrows(IllegalArgumentException::class.java) { history.edit(today, today.plusDays(1), 1, today) }
        assertEquals(2, history[today])
    }

    @Test fun monthlySummaryExcludesAdjacentMonthsAndFutureRecords() {
        val month = YearMonth.from(today)
        val history = mapOf(
            month.atDay(1) to 4,
            yesterday to 3,
            today to 2,
            today.plusDays(1) to 7,
            month.minusMonths(1).atEndOfMonth() to 12
        )
        assertEquals(7, history.monthTotal(month, yesterday))
        assertEquals(9, history.monthTotal(month, today))
        assertEquals(0, history.monthTotal(month.plusMonths(1), today))
        assertEquals(12, history.monthTotal(month.minusMonths(1), today))
    }

    @Test fun olderEntriesCountTowardsAveragesButNotRecentBars() {
        val history = mapOf(
            LocalDate.of(2000, 1, 1) to 4,
            LocalDate.of(2023, 9, 1) to 1,
            LocalDate.of(2023, 12, 31) to 3,
            today to 2
        )
        val stats = Statistics(history, today)
        assertEquals(10, stats.total)
        assertEquals(25L, stats.periods(Period.Year))
        assertEquals(listOf(1, 0, 0, 3, 0, 2), stats.trend(Period.Month).map { it.count })
        assertEquals(listOf(0, 0, 0, 0, 4, 2), stats.trend(Period.Year).map { it.count })
        assertEquals(2, stats.trend(Period.Week).sumOf { it.count })
    }

    @Test fun statisticsIncludeEmptyPeriodsAndSkipFutureDates() {
        val first = LocalDate.of(2023, 12, 31)
        val stats = Statistics(mapOf(first to 2, today to 3, today.plusDays(1) to 1), today)
        assertEquals(5, stats.total)
        assertEquals(61L, stats.days)
        assertEquals(3L, stats.periods(Period.Month))
        assertEquals(9L, stats.periods(Period.Week))
        assertEquals(2L, stats.periods(Period.Year))
        assertEquals(listOf(2, 0, 3), stats.trend(Period.Month).map { it.count })
        assertEquals(listOf(2, 0, 0, 0, 3, 0, 0), stats.weekdays)
        assertFalse(stats.canCompare(Period.Month))
        assertTrue(stats.canCompare(Period.Week))
        assertEquals(6, stats.trend(Period.Week).size)
        assertTrue(Statistics(mapOf(first.minusDays(30) to 1), today).canCompare(Period.Month))
        assertTrue(Statistics(mapOf(today.plusDays(1) to 1), today).trend(Period.Month).isEmpty())
    }

    @Test fun plainBackupChecksVersionDatesAndCounts() {
        val bytes = """{"version":1,"history":{"2024-02-29":3}}""".encodeToByteArray()
        val session = Backup.decode(bytes, null, today)
        assertEquals(mapOf(today to 3), session.history)
        assertArrayEquals(bytes, Backup.encode(session))
        assertThrows(IllegalArgumentException::class.java) { Backup.decode(bytes, null, yesterday) }
        listOf("0", "100", "1.2", "\"2\"", "true", "null").forEach { count ->
            val invalid = """{"version":1,"history":{"2024-02-29":$count}}"""
            assertThrows(IllegalArgumentException::class.java) { Backup.decode(invalid.encodeToByteArray(), null) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.decode("""{"version":2,"history":{}}""".encodeToByteArray(), null)
        }
    }

    @Test fun encryptedBackupUsesUtf8AndAuthenticatesData() {
        val bytes = """{"version":1,"history":{"encrypted":true,"salt":"AAECAwQFBgcICQoLDA0ODw==","iv":"AAECAwQFBgcICQoL","data":"NRTCW1IsWV9ihFIBfe1IjX0zQ8CsOJu/fFJFZq7GDUg="}}""".encodeToByteArray()
        val password = "café 🔒"
        assertThrows(PasswordRequired::class.java) { Backup.decode(bytes, null) }
        assertThrows(AEADBadTagException::class.java) { Backup.decode(bytes, "errada") }
        val session = Backup.decode(bytes, password)
        assertEquals(mapOf(today to 3), session.history)
        val exported = Backup.encode(session)
        assertFalse(exported.decodeToString().contains("2024-02-29"))
        assertEquals(session.history, Backup.decode(exported, password).history)
    }
}
