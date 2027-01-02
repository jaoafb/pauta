package app.pauta.domain.rules

import app.pauta.domain.model.AttendanceSummary
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.GradeSummary
import java.math.BigDecimal

data class CourseClosingDraft(
    val courseId: Long,
    val courseName: String,
    val workloadHours: Int?,
    val suggestedStatus: CourseStatus,
    val suggestedFinalGrade: BigDecimal?,
    val attendanceExceeded: Boolean,
    val partialAverage: BigDecimal?,
)

data class CourseClosingDecision(
    val courseId: Long,
    val finalStatus: CourseStatus,
    val finalGrade: BigDecimal?,
)

data class SemesterClosingSummary(
    val closedTermCode: String,
    val nextTermCode: String?,
    val approvedCount: Int,
    val failedCount: Int,
    val otherCount: Int,
    val semesterAverage: BigDecimal?,
    val updatedMc: BigDecimal?,
)

/**
 * Regras puras para encerramento de semestre (sem alterar banco nem inventar notas).
 */
object SemesterClosingRules {

    /**
     * Sugere o próximo período letivo padrão no formato `AAAA.P` (ex.: `2026.2 -> 2027.1`, `2027.1 -> 2027.2`).
     */
    fun suggestNextTermCode(currentCode: String): String {
        val parts = currentCode.trim().split('.')
        if (parts.size == 2) {
            val year = parts[0].toIntOrNull()
            val period = parts[1].toIntOrNull()
            if (year != null && period != null) {
                return if (period <= 1) "$year.2" else "${year + 1}.1"
            }
        }
        return currentCode
    }

    /**
     * Gera sugestão conservadora para cada disciplina ao encerrar o semestre.
     * - Mantém `course.finalGrade` se já consolidada (ex.: importada do Histórico);
     *   caso contrário usa `gradeSummary.partialAverage` (nunca inventa `0,0`).
     * - Se `course.status != IN_PROGRESS`, preserva a situação já registrada.
     */
    fun buildDraftForCourse(
        course: CourseOffering,
        gradeSummary: GradeSummary,
        attendance: AttendanceSummary,
    ): CourseClosingDraft {
        val suggestedGrade = course.finalGrade ?: gradeSummary.partialAverage
        val suggestedStatus = when {
            course.status != CourseStatus.IN_PROGRESS -> course.status
            attendance.isExceeded -> CourseStatus.FAILED
            gradeSummary.meetsDirectApproval == true -> CourseStatus.APPROVED
            suggestedGrade != null && suggestedGrade >= BigDecimal("6.0") && gradeSummary.meetsDirectApproval != false ->
                CourseStatus.APPROVED
            suggestedGrade != null && suggestedGrade < BigDecimal("5.0") -> CourseStatus.FAILED
            else -> CourseStatus.APPROVED
        }
        return CourseClosingDraft(
            courseId = course.id,
            courseName = course.name,
            workloadHours = course.workloadHours,
            suggestedStatus = suggestedStatus,
            suggestedFinalGrade = suggestedGrade,
            attendanceExceeded = attendance.isExceeded,
            partialAverage = gradeSummary.partialAverage,
        )
    }

    fun requiresFinalGrade(status: CourseStatus): Boolean =
        status == CourseStatus.APPROVED || status == CourseStatus.FAILED
}
