package app.pauta.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Entity(
    tableName = "academic_terms",
    indices = [Index(value = ["code"], unique = true)],
)
data class AcademicTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String,
    @ColumnInfo(name = "start_date") val startDate: LocalDate?,
    @ColumnInfo(name = "end_date") val endDate: LocalDate?,
    val status: TermStatus,
    val origin: DataOrigin,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "course_offerings",
    foreignKeys = [
        ForeignKey(
            entity = AcademicTermEntity::class,
            parentColumns = ["id"],
            childColumns = ["term_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["term_id"])],
)
data class CourseOfferingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "term_id") val termId: Long,
    val name: String,
    val code: String?,
    @ColumnInfo(name = "class_group") val classGroup: String?,
    @ColumnInfo(name = "workload_hours") val workloadHours: Int?,
    @ColumnInfo(name = "custom_absence_limit") val customAbsenceLimit: Int?,
    @ColumnInfo(name = "professor_name") val professorName: String?,
    @ColumnInfo(name = "professor_email") val professorEmail: String?,
    @ColumnInfo(name = "perceived_difficulty") val perceivedDifficulty: Int?,
    val status: CourseStatus,
    @ColumnInfo(name = "final_grade") val finalGrade: BigDecimal?,
    val origin: DataOrigin,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "grade_units",
    foreignKeys = [
        ForeignKey(
            entity = CourseOfferingEntity::class,
            parentColumns = ["id"],
            childColumns = ["course_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["course_id"]),
        Index(value = ["course_id", "unit_number"], unique = true),
    ],
)
data class GradeUnitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "course_id") val courseId: Long,
    @ColumnInfo(name = "unit_number") val unitNumber: Int,
    val label: String,
    val weight: BigDecimal?,
    val score: BigDecimal?,
    val origin: DataOrigin,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "class_schedules",
    foreignKeys = [
        ForeignKey(
            entity = CourseOfferingEntity::class,
            parentColumns = ["id"],
            childColumns = ["course_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["course_id"])],
)
data class ClassScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "course_id") val courseId: Long,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: DayOfWeek,
    @ColumnInfo(name = "start_time") val startTime: LocalTime,
    @ColumnInfo(name = "end_time") val endTime: LocalTime,
    val location: String?,
    val origin: DataOrigin,
)

@Entity(
    tableName = "class_session_overrides",
    foreignKeys = [
        ForeignKey(
            entity = CourseOfferingEntity::class,
            parentColumns = ["id"],
            childColumns = ["course_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ClassScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["course_id"]),
        Index(value = ["schedule_id"]),
        Index(value = ["original_date"]),
        Index(value = ["new_date"]),
    ],
)
data class ClassSessionOverrideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "course_id") val courseId: Long,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long?,
    val type: ClassOverrideType,
    @ColumnInfo(name = "original_date") val originalDate: LocalDate?,
    @ColumnInfo(name = "new_date") val newDate: LocalDate?,
    @ColumnInfo(name = "start_time") val startTime: LocalTime?,
    @ColumnInfo(name = "end_time") val endTime: LocalTime?,
    val location: String?,
    val note: String?,
    val origin: DataOrigin,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "absence_records",
    foreignKeys = [
        ForeignKey(
            entity = CourseOfferingEntity::class,
            parentColumns = ["id"],
            childColumns = ["course_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["course_id"]), Index(value = ["date"])],
)
data class AbsenceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "course_id") val courseId: Long,
    val date: LocalDate,
    @ColumnInfo(name = "hours_count") val hoursCount: Int,
    @ColumnInfo(name = "unit_label") val unitLabel: String,
    val note: String?,
    val origin: DataOrigin,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)

@Entity(
    tableName = "academic_events",
    foreignKeys = [
        ForeignKey(
            entity = CourseOfferingEntity::class,
            parentColumns = ["id"],
            childColumns = ["course_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["course_id"]),
        Index(value = ["date"]),
        Index(value = ["recurrence_group_id"]),
    ],
)
data class AcademicEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "course_id") val courseId: Long?,
    @ColumnInfo(name = "unit_number") val unitNumber: Int?,
    val type: EventType,
    val title: String,
    val date: LocalDate,
    @ColumnInfo(name = "end_date") val endDate: LocalDate?,
    @ColumnInfo(name = "is_all_day") val isAllDay: Boolean,
    @ColumnInfo(name = "start_time") val startTime: LocalTime?,
    @ColumnInfo(name = "end_time") val endTime: LocalTime?,
    val location: String?,
    val description: String?,
    val status: EventStatus,
    val origin: DataOrigin,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "recurrence_group_id") val recurrenceGroupId: String? = null,
    @ColumnInfo(name = "recurrence_days_mask") val recurrenceDaysMask: String? = null,
    @ColumnInfo(name = "recurrence_until") val recurrenceUntil: LocalDate? = null,
    @ColumnInfo(name = "is_recurrence_exception", defaultValue = "0") val isRecurrenceException: Boolean = false,
)

@Entity(tableName = "institutional_calendar_meta")
data class InstitutionalCalendarMetaEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "calendar_version") val calendarVersion: String,
    @ColumnInfo(name = "source_title") val sourceTitle: String,
    @ColumnInfo(name = "source_resolution") val sourceResolution: String,
    @ColumnInfo(name = "source_publication") val sourcePublication: String,
    @ColumnInfo(name = "reference_period") val referencePeriod: String,
    val campus: UfrnCampus,
    @ColumnInfo(name = "verified_at") val verifiedAt: LocalDate,
)

@Entity(
    tableName = "institutional_events",
    indices = [
        Index(value = ["start_date"]),
        Index(value = ["term_code"]),
    ],
)
data class InstitutionalEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "calendar_version") val calendarVersion: String,
    @ColumnInfo(name = "term_code") val termCode: String?,
    val category: InstitutionalEventCategory,
    val title: String,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "end_date") val endDate: LocalDate?,
    val campus: UfrnCampus?,
    @ColumnInfo(name = "suspends_classes") val suspendsClasses: Boolean,
    val description: String?,
)

@Entity(
    tableName = "indicator_snapshots",
    indices = [Index(value = ["type", "term_code"])],
)
data class IndicatorSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "term_code") val termCode: String,
    @ColumnInfo(name = "reference_date") val referenceDate: LocalDate,
    val type: AcademicIndicatorType,
    val value: BigDecimal,
    @ColumnInfo(name = "is_official") val isOfficial: Boolean,
    val origin: DataOrigin,
)
