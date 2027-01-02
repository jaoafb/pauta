package app.pauta.domain.repository

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.PautaCounts
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface TransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

interface PautaRepository {
    fun observeTerms(): Flow<List<AcademicTerm>>
    fun observeCourses(): Flow<List<CourseOffering>>
    fun observeCourse(courseId: Long): Flow<CourseOffering?>
    fun observeGradeUnits(courseId: Long): Flow<List<GradeUnit>>
    fun observeAllGradeUnits(): Flow<List<GradeUnit>>
    fun observeSchedules(courseId: Long): Flow<List<ClassSchedule>>
    fun observeAllSchedules(): Flow<List<ClassSchedule>>
    fun observeAllClassOverrides(): Flow<List<ClassSessionOverride>>
    fun observeAbsences(courseId: Long): Flow<List<AbsenceRecord>>
    fun observeAllAbsences(): Flow<List<AbsenceRecord>>
    fun observeEventsForCourse(courseId: Long): Flow<List<AcademicEvent>>
    fun observeAllEvents(): Flow<List<AcademicEvent>>
    fun observeIndicatorSnapshots(): Flow<List<IndicatorSnapshot>>
    fun observeInstitutionalMeta(): Flow<InstitutionalCalendarMeta?>
    fun observeInstitutionalEvents(): Flow<List<InstitutionalCalendarEvent>>

    suspend fun getCounts(): PautaCounts
    suspend fun getTermByCode(code: String): AcademicTerm?
    suspend fun getTerm(id: Long): AcademicTerm?
    suspend fun getCourse(id: Long): CourseOffering?
    suspend fun getGradeUnit(id: Long): GradeUnit?
    suspend fun getAbsence(id: Long): AbsenceRecord?
    suspend fun getEvent(id: Long): AcademicEvent?
    suspend fun getEventsByRecurrenceGroup(groupId: String): List<AcademicEvent>
    suspend fun getCoursesInTerm(termId: Long): List<CourseOffering>
    suspend fun getSchedulesForCourse(courseId: Long): List<ClassSchedule>
    suspend fun getAllClassOverrides(): List<ClassSessionOverride>
    suspend fun getClassOverride(id: Long): ClassSessionOverride?
    suspend fun getClassOverrideForOccurrence(scheduleId: Long, originalDate: LocalDate): ClassSessionOverride?
    suspend fun getInstitutionalMeta(): InstitutionalCalendarMeta?
    suspend fun getInstitutionalEvents(): List<InstitutionalCalendarEvent>

    suspend fun insertTerm(term: AcademicTerm): Long
    suspend fun updateTerm(term: AcademicTerm)
    suspend fun insertCourse(course: CourseOffering): Long
    suspend fun updateCourse(course: CourseOffering)
    suspend fun deleteCourse(courseId: Long)
    suspend fun insertGradeUnits(units: List<GradeUnit>)
    suspend fun updateGradeUnit(unit: GradeUnit)
    suspend fun insertSchedule(schedule: ClassSchedule): Long
    suspend fun deleteSchedule(scheduleId: Long)
    suspend fun insertClassOverride(override: ClassSessionOverride): Long
    suspend fun updateClassOverride(override: ClassSessionOverride)
    suspend fun deleteClassOverride(overrideId: Long)
    suspend fun insertAbsence(absence: AbsenceRecord): Long
    suspend fun updateAbsence(absence: AbsenceRecord)
    suspend fun deleteAbsence(absenceId: Long)
    suspend fun insertEvent(event: AcademicEvent): Long
    suspend fun updateEvent(event: AcademicEvent)
    suspend fun deleteEvent(eventId: Long)
    suspend fun deleteEventsByRecurrenceGroup(groupId: String)
    suspend fun upsertOfficialIndicatorSnapshot(snapshot: IndicatorSnapshot): Long

    suspend fun replaceInstitutionalCalendar(
        meta: InstitutionalCalendarMeta,
        events: List<InstitutionalCalendarEvent>,
    )
    suspend fun updateInstitutionalCampus(campus: UfrnCampus)

    suspend fun getAllTerms(): List<AcademicTerm>
    suspend fun getAllCourses(): List<CourseOffering>
    suspend fun getAllGradeUnits(): List<GradeUnit>
    suspend fun getAllSchedules(): List<ClassSchedule>
    suspend fun getAllAbsences(): List<AbsenceRecord>
    suspend fun getAllEvents(): List<AcademicEvent>
    suspend fun getAllIndicatorSnapshots(): List<IndicatorSnapshot>

    suspend fun replaceAllData(
        terms: List<AcademicTerm>,
        courses: List<CourseOffering>,
        gradeUnits: List<GradeUnit>,
        schedules: List<ClassSchedule>,
        absences: List<AbsenceRecord>,
        events: List<AcademicEvent>,
        indicators: List<IndicatorSnapshot>,
        classOverrides: List<ClassSessionOverride> = emptyList(),
    )
}

interface PreferencesRepository {
    fun observePreferences(): Flow<UserPreferences>
    suspend fun getPreferences(): UserPreferences
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setStudySuggestionsEnabled(enabled: Boolean)
    suspend fun setActiveTermId(termId: Long?)
    suspend fun recordBackupExport(exportedAt: Instant)
    suspend fun setReminderFlags(
        beforeClass: Boolean? = null,
        beforeEvaluation: Boolean? = null,
        institutionalMilestones: Boolean? = null,
        sundayDigest: Boolean? = null,
    ) {}
    suspend fun replacePreferences(preferences: UserPreferences)
}
