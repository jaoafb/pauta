package app.pauta.common

import app.pauta.ui.common.PautaFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class PautaFormattersTest {

    @Test
    fun noDoubleDotInAnyMonthAcrossAllDateFormatters() {
        for (month in 1..12) {
            val date = LocalDate.of(2027, month, 6)
            val instant = Instant.parse("2027-${month.toString().padStart(2, '0')}-06T14:30:00Z")

            val shortDate = PautaFormatters.formatShortDate(date)
            val dayMonth = PautaFormatters.formatDayMonth(date)
            val weekdayDate = PautaFormatters.formatWeekdayDate(date)
            val backupTs = PautaFormatters.formatBackupTimestamp(instant, ZoneOffset.UTC)
            val todayHeader = PautaFormatters.formatTodayHeader(date)
            val weekRange = PautaFormatters.formatWeekRange(date, date.plusDays(6))

            listOf(shortDate, dayMonth, weekdayDate, backupTs, todayHeader, weekRange).forEach { value ->
                assertFalse("Found double dot in '$value' (month=$month)", value.contains(".."))
            }
        }
    }

    @Test
    fun formatsJanuaryAndDecemberExactlyInPtBr() {
        assertEquals("6 jan. 2027", PautaFormatters.formatShortDate(LocalDate.of(2027, 1, 6)))
        assertEquals("06 de jan.", PautaFormatters.formatDayMonth(LocalDate.of(2027, 1, 6)))
        assertEquals("30 dez. 2026 · 23:18", PautaFormatters.formatBackupTimestamp(Instant.parse("2026-12-30T23:18:00Z"), ZoneOffset.UTC))
        assertEquals("6 jan. 2027", PautaFormatters.formatShortDate(LocalDate.of(2027, 1, 6)))
        assertEquals("Quarta-feira, 6 jan.", PautaFormatters.formatWeekdayDate(LocalDate.of(2027, 1, 6)))
    }
}
