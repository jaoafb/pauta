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
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", PtBrLocale)
    private val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", PtBrLocale)
    private val monthFullFormatter = DateTimeFormatter.ofPattern("MMMM", PtBrLocale)

    fun formatGrade(value: BigDecimal?): String =
        if (value == null) "—" else oneDecimal.format(value.setScale(1, RoundingMode.HALF_UP))

    fun formatIndicator(value: BigDecimal?): String =
        if (value == null) "Sem dado" else twoDecimals.format(value.setScale(2, RoundingMode.HALF_UP))

    fun formatTime(time: LocalTime): String = time.format(timeFormatter)

    fun formatTodayHeader(date: LocalDate): String =
        date.format(fullDateFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }

    /** Ex.: `"6 jan. 2027"` — tabela própria evita `".."` do ICU pt-BR em `"MMM."`. */
    fun formatShortDate(date: LocalDate): String =
        "${date.dayOfMonth} ${formatShortMonthLower(date.monthValue)} ${date.year}"

    /** Ex.: `"06 de jan."` */
    fun formatDayMonth(date: LocalDate): String =
        "${date.dayOfMonth.toString().padStart(2, '0')} de ${formatShortMonthLower(date.monthValue)}"

    fun formatMonthYear(month: YearMonth): String =
        month.atDay(1).format(monthYearFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }

    /** Ex.: `"Terça-feira, 6 jan."` — sem ponto duplicado na abreviação do mês. */
    fun formatWeekdayDate(date: LocalDate): String {
        val weekday = date.format(weekdayFormatter).replaceFirstChar { it.titlecase(PtBrLocale) }
        return "$weekday, ${date.dayOfMonth} ${formatShortMonthLower(date.monthValue)}"
    }

    fun formatWeekRange(start: LocalDate, end: LocalDate): String =
        if (start.month == end.month) {
            "${start.dayOfMonth}–${end.dayOfMonth} de ${start.format(monthFullFormatter)}"
        } else {
            "${start.dayOfMonth} ${start.format(monthFullFormatter)} – ${end.dayOfMonth} ${end.format(monthFullFormatter)}"
        }

    /** Ex.: `"11–18 jan."`, `"23 fev. – 2 mar."` ou `"27 dez. 2027 – 11 fev. 2028"`. */
    fun formatCompactDateRange(start: LocalDate, end: LocalDate?): String {
        if (end == null || end == start) {
            return "${start.dayOfMonth} ${formatShortMonthLower(start.monthValue)}"
        }
        return when {
            start.year != end.year ->
                "${start.dayOfMonth} ${formatShortMonthLower(start.monthValue)} ${start.year} – ${end.dayOfMonth} ${formatShortMonthLower(end.monthValue)} ${end.year}"
            start.month == end.month ->
                "${start.dayOfMonth}–${end.dayOfMonth} ${formatShortMonthLower(start.monthValue)}"
            else ->
                "${start.dayOfMonth} ${formatShortMonthLower(start.monthValue)} – ${end.dayOfMonth} ${formatShortMonthLower(end.monthValue)}"
        }
    }

    /** Ex.: `"11 a 18 de janeiro de 2027"` ou `"27 de dezembro de 2027 a 11 de fevereiro de 2028"`. */
    fun formatFullDateRange(start: LocalDate, end: LocalDate?): String {
        val startMonth = start.format(monthFullFormatter)
        if (end == null || end == start) {
            return "${start.dayOfMonth} de $startMonth de ${start.year}"
        }
        val endMonth = end.format(monthFullFormatter)
        return when {
            start.year != end.year ->
                "${start.dayOfMonth} de $startMonth de ${start.year} a ${end.dayOfMonth} de $endMonth de ${end.year}"
            start.month == end.month ->
                "${start.dayOfMonth} a ${end.dayOfMonth} de $startMonth de ${start.year}"
            else ->
                "${start.dayOfMonth} de $startMonth a ${end.dayOfMonth} de $endMonth de ${start.year}"
        }
    }

    /** Ex.: `"30 dez. 2026 · 23:18"` */
    fun formatBackupTimestamp(instant: Instant, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = instant.atZone(zoneId)
        val day = zdt.dayOfMonth.toString().padStart(2, '0')
        return "$day ${formatShortMonthLower(zdt.monthValue)} ${zdt.year} · ${zdt.toLocalTime().format(timeFormatter)}"
    }

    fun formatShortMonthLower(monthValue: Int): String = when (monthValue) {
        1 -> "jan."; 2 -> "fev."; 3 -> "mar."; 4 -> "abr."
        5 -> "mai."; 6 -> "jun."; 7 -> "jul."; 8 -> "ago."
        9 -> "set."; 10 -> "out."; 11 -> "nov."; else -> "dez."
    }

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
