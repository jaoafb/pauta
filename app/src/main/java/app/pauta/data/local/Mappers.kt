package app.pauta.data.local

import app.pauta.data.local.entity.AbsenceRecordEntity
import app.pauta.data.local.entity.AcademicEventEntity
import app.pauta.data.local.entity.AcademicTermEntity
import app.pauta.data.local.entity.ClassScheduleEntity
import app.pauta.data.local.entity.CourseOfferingEntity
import app.pauta.data.local.entity.GradeUnitEntity
import app.pauta.data.local.entity.IndicatorSnapshotEntity
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.IndicatorSnapshot

fun AcademicTermEntity.toDomain() = AcademicTerm(
    id = id,
    code = code,
    startDate = startDate,
    endDate = endDate,
    status = status,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun AcademicTerm.toEntity() = AcademicTermEntity(
    id = id,
    code = code,
    startDate = startDate,
    endDate = endDate,
    status = status,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CourseOfferingEntity.toDomain() = CourseOffering(
    id = id,
    termId = termId,
    name = name,
    code = code,
    classGroup = classGroup,
    workloadHours = workloadHours,
    customAbsenceLimit = customAbsenceLimit,
    professorName = professorName,
    professorEmail = professorEmail,
    perceivedDifficulty = perceivedDifficulty,
    status = status,
    finalGrade = finalGrade,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CourseOffering.toEntity() = CourseOfferingEntity(
    id = id,
    termId = termId,
    name = name,
    code = code,
    classGroup = classGroup,
    workloadHours = workloadHours,
    customAbsenceLimit = customAbsenceLimit,
    professorName = professorName,
    professorEmail = professorEmail,
    perceivedDifficulty = perceivedDifficulty,
    status = status,
    finalGrade = finalGrade,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun GradeUnitEntity.toDomain() = GradeUnit(
    id = id,
    courseId = courseId,
    unitNumber = unitNumber,
    label = label,
    weight = weight,
    score = score,
    origin = origin,
    updatedAt = updatedAt,
)

fun GradeUnit.toEntity() = GradeUnitEntity(
    id = id,
    courseId = courseId,
    unitNumber = unitNumber,
    label = label,
    weight = weight,
    score = score,
    origin = origin,
    updatedAt = updatedAt,
)

fun ClassScheduleEntity.toDomain() = ClassSchedule(
    id = id,
    courseId = courseId,
    dayOfWeek = dayOfWeek,
    startTime = startTime,
    endTime = endTime,
    location = location,
    origin = origin,
)

fun ClassSchedule.toEntity() = ClassScheduleEntity(
    id = id,
    courseId = courseId,
    dayOfWeek = dayOfWeek,
    startTime = startTime,
    endTime = endTime,
    location = location,
    origin = origin,
)

fun AbsenceRecordEntity.toDomain() = AbsenceRecord(
    id = id,
    courseId = courseId,
    date = date,
    hoursCount = hoursCount,
    unitLabel = unitLabel,
    note = note,
    origin = origin,
    createdAt = createdAt,
)

fun AbsenceRecord.toEntity() = AbsenceRecordEntity(
    id = id,
    courseId = courseId,
    date = date,
    hoursCount = hoursCount,
    unitLabel = unitLabel,
    note = note,
    origin = origin,
    createdAt = createdAt,
)

fun AcademicEventEntity.toDomain() = AcademicEvent(
    id = id,
    courseId = courseId,
    unitNumber = unitNumber,
    type = type,
    title = title,
    date = date,
    endDate = endDate,
    isAllDay = isAllDay,
    startTime = startTime,
    endTime = endTime,
    location = location,
    description = description,
    status = status,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun AcademicEvent.toEntity() = AcademicEventEntity(
    id = id,
    courseId = courseId,
    unitNumber = unitNumber,
    type = type,
    title = title,
    date = date,
    endDate = endDate,
    isAllDay = isAllDay,
    startTime = startTime,
    endTime = endTime,
    location = location,
    description = description,
    status = status,
    origin = origin,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun IndicatorSnapshotEntity.toDomain() = IndicatorSnapshot(
    id = id,
    termCode = termCode,
    referenceDate = referenceDate,
    type = type,
    value = value,
    isOfficial = isOfficial,
    origin = origin,
)

fun IndicatorSnapshot.toEntity() = IndicatorSnapshotEntity(
    id = id,
    termCode = termCode,
    referenceDate = referenceDate,
    type = type,
    value = value,
    isOfficial = isOfficial,
    origin = origin,
)
