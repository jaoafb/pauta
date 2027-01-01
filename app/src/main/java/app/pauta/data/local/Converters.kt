package app.pauta.data.local

import androidx.room.TypeConverter
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter fun fromLocalDate(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter fun fromLocalTime(value: LocalTime?): String? = value?.toString()
    @TypeConverter fun toLocalTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @TypeConverter fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()
    @TypeConverter fun toBigDecimal(value: String?): BigDecimal? = value?.let(::BigDecimal)

    @TypeConverter fun fromDayOfWeek(value: DayOfWeek?): Int? = value?.value
    @TypeConverter fun toDayOfWeek(value: Int?): DayOfWeek? = value?.let(DayOfWeek::of)

    @TypeConverter fun fromDataOrigin(value: DataOrigin?): String? = value?.name
    @TypeConverter fun toDataOrigin(value: String?): DataOrigin? = value?.let(DataOrigin::valueOf)

    @TypeConverter fun fromTermStatus(value: TermStatus?): String? = value?.name
    @TypeConverter fun toTermStatus(value: String?): TermStatus? = value?.let(TermStatus::valueOf)

    @TypeConverter fun fromCourseStatus(value: CourseStatus?): String? = value?.name
    @TypeConverter fun toCourseStatus(value: String?): CourseStatus? = value?.let(CourseStatus::valueOf)

    @TypeConverter fun fromEventType(value: EventType?): String? = value?.name
    @TypeConverter fun toEventType(value: String?): EventType? = value?.let(EventType::valueOf)

    @TypeConverter fun fromEventStatus(value: EventStatus?): String? = value?.name
    @TypeConverter fun toEventStatus(value: String?): EventStatus? = value?.let(EventStatus::valueOf)

    @TypeConverter fun fromIndicatorType(value: AcademicIndicatorType?): String? = value?.name
    @TypeConverter fun toIndicatorType(value: String?): AcademicIndicatorType? =
        value?.let(AcademicIndicatorType::valueOf)

    @TypeConverter fun fromUfrnCampus(value: UfrnCampus?): String? = value?.name
    @TypeConverter fun toUfrnCampus(value: String?): UfrnCampus? =
        value?.let(UfrnCampus::valueOf)

    @TypeConverter fun fromInstitutionalEventCategory(value: InstitutionalEventCategory?): String? = value?.name
    @TypeConverter fun toInstitutionalEventCategory(value: String?): InstitutionalEventCategory? =
        value?.let(InstitutionalEventCategory::valueOf)

    @TypeConverter fun fromClassOverrideType(value: ClassOverrideType?): String? = value?.name
    @TypeConverter fun toClassOverrideType(value: String?): ClassOverrideType? =
        value?.let(ClassOverrideType::valueOf)
}
