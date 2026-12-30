package app.pauta.domain

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.SemesterHistorySummary
import app.pauta.domain.model.TermStatus
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import app.pauta.domain.rules.TermCodeValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

class AcademicRulesTest {

    private val now = Instant.parse("2027-03-08T10:00:00Z")
    private val today = LocalDate.of(2027, 3, 8)

    @Test
    fun nota01_validatesDecimalCommaZeroNullAndRejectsInvalid() {
        val ninePointThree = GradeValidator.parseAndValidate("9,3")
        assertTrue(ninePointThree is GradeParseResult.Valid)
        assertEquals(BigDecimal("9.3"), (ninePointThree as GradeParseResult.Valid).score)

        val zero = GradeValidator.parseAndValidate("0")
        assertTrue(zero is GradeParseResult.Valid)
        assertEquals(BigDecimal("0.0"), (zero as GradeParseResult.Valid).score)

        val empty = GradeValidator.parseAndValidate("")
        assertTrue(empty is GradeParseResult.Valid)
        assertNull((empty as GradeParseResult.Valid).score)

        assertTrue(GradeValidator.parseAndValidate("10,8") is GradeParseResult.Invalid)
        assertTrue(GradeValidator.parseAndValidate("-1") is GradeParseResult.Invalid)
        assertTrue(GradeValidator.parseAndValidate("abc") is GradeParseResult.Invalid)
        assertTrue(GradeValidator.parseAndValidate("8,75") is GradeParseResult.Invalid)
    }

    @Test
    fun nota02_checksDirectApprovalThresholdAndMinUnitRule() {
        val approvedUnits = listOf(
            unit(1, "6.0"),
            unit(2, "6.0"),
            unit(3, "6.0"),
        )
        val approvedSummary = AcademicCalculator.calculateGradeSummary(approvedUnits)
        assertEquals(BigDecimal("6.0"), approvedSummary.partialAverage)
        assertEquals(true, approvedSummary.meetsDirectApproval)

        // Média = 6,0 mas unidade 1 = 3,9 (< 4,0) não atende aprovação direta (Art. 114).
        val failsMinUnit = listOf(
            unit(1, "3.9"),
            unit(2, "7.1"),
            unit(3, "7.0"),
        )
        val failSummary = AcademicCalculator.calculateGradeSummary(failsMinUnit)
        assertEquals(BigDecimal("6.0"), failSummary.partialAverage)
        assertEquals(false, failSummary.meetsDirectApproval)
        assertEquals(true, failSummary.eligibleForMakeup)
    }

    @Test
    fun nota03_simulatesMakeupReplacingLowestUnit() {
        val units = listOf(unit(1, "3.0"), unit(2, "5.0"), unit(3, "5.0"))
        val result = AcademicCalculator.simulateMakeup(units, BigDecimal("5.0"))!!
        assertEquals("Unidade 1", result.replacedUnitLabel)
        assertEquals(BigDecimal("5.0"), result.simulatedFinalAverage)
        assertTrue(result.meetsPostMakeupApproval)
    }

    @Test
    fun nota04_nullDoesNotCountAsZero() {
        val units = listOf(
            unit(1, "8.7"),
            unit(2, null),
            unit(3, null),
        )
        val summary = AcademicCalculator.calculateGradeSummary(units)
        assertEquals(BigDecimal("8.7"), summary.partialAverage)
        assertEquals(1, summary.gradedCount)
        assertNull(summary.meetsDirectApproval)
    }

    @Test
    fun falta01_02_03_calculatesLimitBalanceFloorAndExceededWithoutTruncating() {
        val a2 = AbsenceRecord(id = 1, courseId = 1, date = today, hoursCount = 2, createdAt = now)
        val s1 = AcademicCalculator.calculateAttendance(60, null, listOf(a2))
        assertEquals(15, s1.limitHours)
        assertEquals(13, s1.remainingHours)
        assertFalse(s1.isExceeded)

        val a1 = AbsenceRecord(id = 2, courseId = 1, date = today, hoursCount = 1, createdAt = now)
        val s2 = AcademicCalculator.calculateAttendance(60, null, listOf(a2, a1))
        assertEquals(12, s2.remainingHours)

        // 59h -> piso(25%) = 14
        val s59 = AcademicCalculator.calculateAttendance(59, null, emptyList())
        assertEquals(14, s59.limitHours)
        assertEquals(14, s59.remainingHours)

        // Sem carga horária nem limite customizado
        val unknown = AcademicCalculator.calculateAttendance(null, null, listOf(a2))
        assertFalse(unknown.isLimitKnown)
        assertNull(unknown.limitHours)
        assertEquals(2, unknown.registeredHours)

        // Excedido
        val a18 = AbsenceRecord(id = 3, courseId = 1, date = today, hoursCount = 18, createdAt = now)
        val exceeded = AcademicCalculator.calculateAttendance(60, null, listOf(a18))
        assertTrue(exceeded.isExceeded)
        assertEquals(0, exceeded.remainingHours)
        assertEquals(3, exceeded.exceededHours)
        assertEquals(18, exceeded.registeredHours)
    }

    @Test
    fun hist01_02_calculatesWeightedMcAndMarksMcnIeaIeanUnavailable() {
        val c1 = course(1, 1, "Direito I", 60, CourseStatus.APPROVED, "9.0")
        val c2 = course(2, 1, "Direito II", 30, CourseStatus.APPROVED, "8.0")
        val cWithdrawn = course(3, 1, "Optativa", 60, CourseStatus.WITHDRAWN, "10.0")
        val cFailed = course(4, 1, "Penal I", 60, CourseStatus.FAILED, "2.0")

        val mc = AcademicCalculator.calculateMc(listOf(c1, c2, cWithdrawn, cFailed))!!
        // (60*9 + 30*8) / 90 = 780 / 90 = 8.6667
        assertEquals(BigDecimal("8.6667"), mc)

        val term = AcademicTerm(id = 1, code = "2026.2", status = TermStatus.COMPLETED, createdAt = now, updatedAt = now)
        val summary = SemesterHistorySummary(
            term = term,
            courses = listOf(c1, c2, cWithdrawn, cFailed),
            courseCount = 4,
            average = AcademicCalculator.calculateSemesterAverage(listOf(c1, c2, cWithdrawn, cFailed)),
        )

        val mcn = AcademicCalculator.buildIndicatorOverview(AcademicIndicatorType.MCN, listOf(summary), emptyList())
        assertNull(mcn.currentValue)
        assertTrue(mcn.unavailableReason!!.contains("MCN"))
    }

    @Test
    fun validatesTermCodes() {
        assertTrue(TermCodeValidator.isValid("2027.1"))
        assertTrue(TermCodeValidator.isValid("2026.2"))
        assertFalse(TermCodeValidator.isValid("2027.3"))
        assertFalse(TermCodeValidator.isValid("27.1"))
        assertEquals("2027.1", TermCodeValidator.suggestedFor(LocalDate.of(2027, 3, 8)))
        assertEquals("2027.2", TermCodeValidator.suggestedFor(LocalDate.of(2027, 9, 1)))
    }

    private fun unit(number: Int, score: String?) = GradeUnit(
        id = number.toLong(),
        courseId = 1L,
        unitNumber = number,
        label = "Unidade $number",
        score = score?.let(::BigDecimal),
        updatedAt = now,
    )

    private fun course(
        id: Long,
        termId: Long,
        name: String,
        workload: Int?,
        status: CourseStatus,
        grade: String?,
    ) = CourseOffering(
        id = id,
        termId = termId,
        name = name,
        workloadHours = workload,
        status = status,
        finalGrade = grade?.let(::BigDecimal),
        createdAt = now,
        updatedAt = now,
    )
}
