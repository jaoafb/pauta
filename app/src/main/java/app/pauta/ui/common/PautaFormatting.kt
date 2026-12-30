package app.pauta.ui.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PtBrLocale = Locale("pt", "BR")
private val DecimalSymbolsPtBr = DecimalFormatSymbols(PtBrLocale).apply {
    decimalSeparator = ','
    groupingSeparator = '.'
}

object PautaFormatters {
    private val oneDecimal = DecimalFormat("0.0", DecimalSymbolsPtBr)
    private val twoDecimals = DecimalFormat("0.00", DecimalSymbolsPtBr)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", PtBrLocale)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PtBrLocale)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM. yyyy", PtBrLocale)
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd 'de' MMM.", PtBrLocale)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", PtBrLocale)
    private val shortWeekdayDateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM.", PtBrLocale)
    private val backupTimestampFormatter = DateTimeFormatter.ofPattern("dd MMM. yyyy · HH:mm", PtBrLocale)

    fun formatGrade(value: BigDecimal?): String =
        if (value == null) "—" else oneDecimal.format(value.setScale(1, RoundingMode.HALF_UP))

    fun formatIndicator(value: BigDecimal?): String =
        if (value == null) "Sem dado" else twoDecimals.format(value.setScale(2, RoundingMode.HALF_UP))

    fun formatTime(time: LocalTime): String = time.format(timeFormatter)

    fun formatTodayHeader(date: LocalDate): String =
        date.format(fullDateFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatDayMonth(date: LocalDate): String = date.format(dayMonthFormatter)

    fun formatMonthYear(month: YearMonth): String =
        month.atDay(1).format(monthYearFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }

    fun formatWeekdayDate(date: LocalDate): String =
        date.format(shortWeekdayDateFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }

    fun formatWeekRange(start: LocalDate, end: LocalDate): String {
        val monthFmt = DateTimeFormatter.ofPattern("MMMM", PtBrLocale)
        return if (start.month == end.month) {
            "${start.dayOfMonth}–${end.dayOfMonth} de ${start.format(monthFmt)}"
        } else {
            "${start.dayOfMonth} ${start.format(monthFmt)} – ${end.dayOfMonth} ${end.format(monthFmt)}"
        }
    }

    fun formatBackupTimestamp(instant: Instant): String =
        instant.atZone(ZoneId.systemDefault()).format(backupTimestampFormatter)

    fun formatShortDayOfWeek(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Seg"
        DayOfWeek.TUESDAY -> "Ter"
        DayOfWeek.WEDNESDAY -> "Qua"
        DayOfWeek.THURSDAY -> "Qui"
        DayOfWeek.FRIDAY -> "Sex"
        DayOfWeek.SATURDAY -> "Sáb"
        DayOfWeek.SUNDAY -> "Dom"
    }

    fun formatHeaderDayOfWeek(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "SEG"
        DayOfWeek.TUESDAY -> "TER"
        DayOfWeek.WEDNESDAY -> "QUA"
        DayOfWeek.THURSDAY -> "QUI"
        DayOfWeek.FRIDAY -> "SEX"
        DayOfWeek.SATURDAY -> "SÁB"
        DayOfWeek.SUNDAY -> "DOM"
    }

    fun formatMonthAbbrev(date: LocalDate): String = when (date.monthValue) {
        1 -> "JAN"; 2 -> "FEV"; 3 -> "MAR"; 4 -> "ABR"
        5 -> "MAI"; 6 -> "JUN"; 7 -> "JUL"; 8 -> "AGO"
        9 -> "SET"; 10 -> "OUT"; 11 -> "NOV"; else -> "DEZ"
    }
}
