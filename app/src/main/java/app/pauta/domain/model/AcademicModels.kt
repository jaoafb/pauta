package app.pauta.domain.model

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

enum class DataOrigin {
    MANUAL,
    IMPORTED_DOCUMENT,
    INSTITUTIONAL_CALENDAR,
    CALCULATED,
    ACCEPTED_SUGGESTION,
}

enum class TermStatus {
    ACTIVE,
    COMPLETED,
}

enum class CourseStatus {
    IN_PROGRESS,
    APPROVED,
    FAILED,
    WITHDRAWN,
    CANCELED,
    EXEMPT,
}

enum class EventType {
    ASSESSMENT_EXAM,
    ASSESSMENT_WORK,
    STUDY,
    ACADEMIC_COMMITMENT,
    INSTITUTIONAL,
}

enum class EventStatus {
    PLANNED,
    DONE,
    CANCELED,
}

enum class AcademicIndicatorType(
    val code: String,
    val officialName: String,
    val description: String,
) {
    MC(
        code = "MC",
        officialName = "Média de Conclusão",
        description = "Média ponderada pela carga horária dos componentes concluídos com êxito e nota numérica (UFRN, Anexo II).",
    ),
    MCN(
        code = "MCN",
        officialName = "Média de Conclusão Normalizada",
        description = "Depende da média e desvio-padrão dos concluintes do curso. Requer snapshot oficial importado.",
    ),
    IEA(
        code = "IEA",
        officialName = "Índice de Eficiência Acadêmica",
        description = "Depende da MC e dos fatores de eficiência de carga horária e períodos letivos. Requer snapshot oficial importado.",
    ),
    IEAN(
        code = "IEAN",
        officialName = "Índice de Eficiência Acadêmica Normalizado",
        description = "Depende da MCN e dos fatores de eficiência oficiais. Requer snapshot oficial importado.",
    ),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro"),
}

enum class UfrnCampus(val label: String) {
    NATAL("Natal (Central)"),
    CAICO("Caicó"),
    CURRAIS_NOVOS("Currais Novos"),
    MACAIBA("Macaíba"),
    SANTA_CRUZ("Santa Cruz"),
}

enum class InstitutionalEventCategory(val label: String) {
    TERM_BOUNDARY("Período letivo"),
    ENROLLMENT("Matrícula"),
    ACADEMIC_DEADLINE("Prazo acadêmico"),
    HOLIDAY("Feriado / Suspensão"),
    RECESS("Recesso"),
}

enum class InstitutionalDisplayPolicy {
    PUNCTUAL,
    DEADLINE_BOUNDARIES,
    CONTINUOUS,
}

enum class InstitutionalMilestoneKind {
    SINGLE,
    OPENING,
    CLOSING,
    CONTINUOUS,
}

enum class CalendarCategoryFilter(val label: String) {
    CLASSES("Aulas"),
    ASSESSMENTS("Avaliações"),
    STUDIES("Estudos"),
    COMMITMENTS("Compromissos"),
    INSTITUTIONAL("Institucional"),
}

enum class ClassOverrideType {
    CANCELED,
    MODIFIED,
    RESCHEDULED,
    MAKEUP,
}

enum class RecurrenceEditScope {
    SINGLE_OCCURRENCE,
    ENTIRE_SERIES,
}

enum class RequiredGradeStatus {
    ALREADY_MET,
    ACHIEVABLE,
    BLOCKED_BY_MIN_UNIT,
    IMPOSSIBLE,
}

data class AcademicTerm(
    val id: Long = 0L,
    val code: String,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val status: TermStatus = TermStatus.ACTIVE,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class CourseOffering(
    val id: Long = 0L,
    val termId: Long,
    val name: String,
    val code: String? = null,
    val classGroup: String? = null,
    val workloadHours: Int? = null,
    val customAbsenceLimit: Int? = null,
    val professorName: String? = null,
    val professorEmail: String? = null,
    val perceivedDifficulty: Int? = null,
    val status: CourseStatus = CourseStatus.IN_PROGRESS,
    val finalGrade: BigDecimal? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class GradeUnit(
    val id: Long = 0L,
    val courseId: Long,
    val unitNumber: Int,
    val label: String,
    val weight: BigDecimal? = null,
    val score: BigDecimal? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val updatedAt: Instant,
)

data class ClassSchedule(
    val id: Long = 0L,
    val courseId: Long,
    val dayOfWeek: DayOfWeek,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val location: String? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
)

data class ClassSessionOverride(
    val id: Long = 0L,
    val courseId: Long,
    val scheduleId: Long? = null,
    val type: ClassOverrideType,
    val originalDate: LocalDate? = null,
    val newDate: LocalDate? = null,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val location: String? = null,
    val note: String? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class AbsenceRecord(
    val id: Long = 0L,
    val courseId: Long,
    val date: LocalDate,
    val hoursCount: Int,
    val unitLabel: String = "hora-aula",
    val note: String? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val createdAt: Instant,
)

data class AcademicEvent(
    val id: Long = 0L,
    val courseId: Long? = null,
    val unitNumber: Int? = null,
    val type: EventType,
    val title: String,
    val date: LocalDate,
    val endDate: LocalDate? = null,
    val isAllDay: Boolean = false,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val location: String? = null,
    val description: String? = null,
    val status: EventStatus = EventStatus.PLANNED,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val createdAt: Instant,
    val updatedAt: Instant,
    val recurrenceGroupId: String? = null,
    val recurrenceDaysMask: String? = null,
    val recurrenceUntil: LocalDate? = null,
    val isRecurrenceException: Boolean = false,
)

data class InstitutionalCalendarMeta(
    val calendarVersion: String,
    val sourceTitle: String,
    val sourceResolution: String,
    val sourcePublication: String,
    val referencePeriod: String,
    val campus: UfrnCampus,
    val verifiedAt: LocalDate,
)

data class InstitutionalCalendarEvent(
    val id: String,
    val calendarVersion: String,
    val termCode: String?,
    val category: InstitutionalEventCategory,
    val title: String,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val campus: UfrnCampus? = null,
    val suspendsClasses: Boolean = false,
    val description: String? = null,
)

data class OfficialTermBounds(
    val termCode: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val finalConsolidationDate: LocalDate,
    val recessStartDate: LocalDate,
    val recessEndDate: LocalDate,
)

data class ScheduleConflict(
    val date: LocalDate,
    val kind: AgendaItemKind,
    val title: String,
    val startTime: LocalTime,
    val endTime: LocalTime?,
)

data class IndicatorSnapshot(
    val id: Long = 0L,
    val termCode: String,
    val referenceDate: LocalDate,
    val type: AcademicIndicatorType,
    val value: BigDecimal,
    val isOfficial: Boolean,
    val origin: DataOrigin,
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val studySuggestionsEnabled: Boolean = true,
    val activeTermId: Long? = null,
    val lastBackupAt: Instant? = null,
    val remindBeforeClass: Boolean = false,
    val remindBeforeEvaluation: Boolean = false,
    val remindInstitutionalMilestones: Boolean = false,
    val remindSundayDigest: Boolean = false,
) {
    val anyReminderEnabled: Boolean
        get() = remindBeforeClass ||
            remindBeforeEvaluation ||
            remindInstitutionalMilestones ||
            remindSundayDigest
}

// ---- Estruturas derivadas (nunca duplicadas no banco) ----------------------------------

data class AttendanceSummary(
    val registeredHours: Int,
    val limitHours: Int?,
    val remainingHours: Int?,
    val exceededHours: Int,
    val isLimitKnown: Boolean,
    val isExceeded: Boolean,
)

data class GradeSummary(
    val partialAverage: BigDecimal?,
    val usesEqualWeightEstimate: Boolean,
    val gradedCount: Int,
    val totalUnits: Int,
    val meetsDirectApproval: Boolean?,
    val eligibleForMakeup: Boolean?,
)

data class MakeupSimulationResult(
    val replacedUnitLabel: String,
    val simulatedFinalAverage: BigDecimal,
    val meetsPostMakeupApproval: Boolean,
)

data class SimulatedUnitInput(
    val unitNumber: Int,
    val label: String,
    val realScore: BigDecimal?,
    val simulatedScore: BigDecimal?,
    val weight: BigDecimal?,
)

data class RequiredGradeGuidance(
    val desiredAverage: BigDecimal,
    val status: RequiredGradeStatus,
    val requiredPerUnit: BigDecimal?,
    val minUnitConstraintApplied: Boolean,
    val blockingUnitLabel: String?,
    val blockingUnitScore: BigDecimal?,
    val remainingUnitsCount: Int,
)

data class GradeSimulationResult(
    val projectedAverage: BigDecimal?,
    val usesEqualWeights: Boolean,
    val filledUnitsCount: Int,
    val totalUnitsCount: Int,
    val meetsDirectApproval: Boolean?,
    val eligibleForMakeup: Boolean?,
    val blockedByAttendance: Boolean,
    val guidance: RequiredGradeGuidance?,
    val makeupRequiredScore: BigDecimal?,
    val makeupPossible: Boolean,
    val makeupSimulation: MakeupSimulationResult?,
)

data class CourseDetails(
    val course: CourseOffering,
    val term: AcademicTerm,
    val units: List<GradeUnit>,
    val schedules: List<ClassSchedule>,
    val absences: List<AbsenceRecord>,
    val events: List<AcademicEvent>,
    val attendance: AttendanceSummary,
    val gradeSummary: GradeSummary,
)

enum class AgendaItemKind {
    CLASS,
    STUDY,
    ASSESSMENT_EXAM,
    ASSESSMENT_WORK,
    ACADEMIC_COMMITMENT,
    INSTITUTIONAL,
}

data class DayScheduleItem(
    val key: String,
    val kind: AgendaItemKind,
    val title: String,
    val subtitle: String?,
    val date: LocalDate,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val isAllDay: Boolean,
    val location: String?,
    val courseId: Long?,
    val eventId: Long?,
    val recurrenceGroupId: String? = null,
    val institutionalCategory: InstitutionalEventCategory? = null,
    val isRecurrenceException: Boolean = false,
    val scheduleId: Long? = null,
    val classOverrideId: Long? = null,
    val classOverrideType: ClassOverrideType? = null,
    val institutionalEventId: String? = null,
    val institutionalStartDate: LocalDate? = null,
    val institutionalEndDate: LocalDate? = null,
    val institutionalMilestone: InstitutionalMilestoneKind? = null,
)

sealed class WeeklyTimetableEntry {
    data class ClassSlot(
        val key: String,
        val courseId: Long,
        val courseName: String,
        val scheduleId: Long?,
        val overrideId: Long?,
        val overrideType: ClassOverrideType?,
        val date: LocalDate,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val location: String?,
        val note: String?,
    ) : WeeklyTimetableEntry()

    data class FreeGap(
        val key: String,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val durationMinutes: Long,
    ) : WeeklyTimetableEntry()
}

data class CanceledClassSlot(
    val overrideId: Long,
    val courseId: Long,
    val courseName: String,
    val scheduleId: Long?,
    val date: LocalDate,
    val originalStartTime: LocalTime?,
    val originalEndTime: LocalTime?,
    val note: String?,
)

data class WeeklyTimetableDay(
    val date: LocalDate,
    val holidayLabel: String?,
    val entries: List<WeeklyTimetableEntry>,
    val canceledClasses: List<CanceledClassSlot>,
)

data class HomeAgenda(
    val date: LocalDate,
    val activeTermCode: String?,
    val hasAnyCourses: Boolean,
    val nextClass: DayScheduleItem?,
    val laterToday: List<DayScheduleItem>,
    val upcomingAssessments: List<DayScheduleItem>,
)

data class CalendarMonthGrid(
    val month: YearMonth,
    val weeks: List<List<LocalDate>>,
    val markersByDate: Map<LocalDate, Set<AgendaItemKind>>,
)

data class SemesterAverageResult(
    val average: BigDecimal?,
    val isWeightedByWorkload: Boolean,
    val includedCount: Int,
)

data class SemesterHistorySummary(
    val term: AcademicTerm,
    val courses: List<CourseOffering>,
    val courseCount: Int,
    val average: SemesterAverageResult,
)

data class IndicatorPoint(
    val termCode: String,
    val value: BigDecimal,
    val isOfficial: Boolean,
)

data class IndicatorOverview(
    val type: AcademicIndicatorType,
    val currentValue: BigDecimal?,
    val referenceLabel: String?,
    val isOfficial: Boolean,
    val points: List<IndicatorPoint>,
    val unavailableReason: String?,
)

data class PautaCounts(
    val terms: Int,
    val courses: Int,
    val gradeUnits: Int,
    val schedules: Int,
    val absences: Int,
    val events: Int,
    val indicators: Int,
)
