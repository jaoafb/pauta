package app.pauta.domain.backup

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.model.UserPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

object PautaBackupFormat {
    const val FORMAT_ID = "pauta-backup"
    const val APP_ID = "app.pauta"
    const val SCHEMA_VERSION = 1
}

@Serializable
data class BackupCounts(
    val terms: Int,
    val courses: Int,
    val gradeUnits: Int,
    val schedules: Int,
    val absences: Int,
    val events: Int,
    val indicators: Int,
)

@Serializable
data class BackupTermDto(
    val id: Long,
    val code: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val status: String,
    val origin: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupCourseDto(
    val id: Long,
    val termId: Long,
    val name: String,
    val code: String? = null,
    val classGroup: String? = null,
    val workloadHours: Int? = null,
    val customAbsenceLimit: Int? = null,
    val professorName: String? = null,
    val professorEmail: String? = null,
    val perceivedDifficulty: Int? = null,
    val status: String,
    val finalGrade: String? = null,
    val origin: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupGradeUnitDto(
    val id: Long,
    val courseId: Long,
    val unitNumber: Int,
    val label: String,
    val weight: String? = null,
    val score: String? = null,
    val origin: String,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupScheduleDto(
    val id: Long,
    val courseId: Long,
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String,
    val location: String? = null,
    val origin: String,
)

@Serializable
data class BackupAbsenceDto(
    val id: Long,
    val courseId: Long,
    val date: String,
    val hoursCount: Int,
    val unitLabel: String,
    val note: String? = null,
    val origin: String,
    val createdAtEpochMs: Long,
)

@Serializable
data class BackupEventDto(
    val id: Long,
    val courseId: Long? = null,
    val unitNumber: Int? = null,
    val type: String,
    val title: String,
    val date: String,
    val endDate: String? = null,
    val isAllDay: Boolean = false,
    val startTime: String? = null,
    val endTime: String? = null,
    val location: String? = null,
    val description: String? = null,
    val status: String,
    val origin: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupIndicatorDto(
    val id: Long,
    val termCode: String,
    val referenceDate: String,
    val type: String,
    val value: String,
    val isOfficial: Boolean,
    val origin: String,
)

@Serializable
data class BackupPreferencesDto(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val studySuggestionsEnabled: Boolean = true,
    val activeTermId: Long? = null,
)

@Serializable
data class PautaBackupPayload(
    val terms: List<BackupTermDto>,
    val courses: List<BackupCourseDto>,
    val gradeUnits: List<BackupGradeUnitDto>,
    val schedules: List<BackupScheduleDto>,
    val absences: List<BackupAbsenceDto>,
    val events: List<BackupEventDto>,
    val indicators: List<BackupIndicatorDto>,
    val preferences: BackupPreferencesDto,
)

@Serializable
data class PautaBackupEnvelope(
    val format: String,
    val appId: String,
    val schemaVersion: Int,
    val appVersion: String,
    val createdAtIso: String,
    val counts: BackupCounts,
    val payloadSha256: String,
    val payload: PautaBackupPayload,
)

data class BackupPreview(
    val fileName: String,
    val createdAt: Instant,
    val schemaVersion: Int,
    val termCount: Int,
    val courseCount: Int,
    val eventCount: Int,
    val absenceCount: Int,
)

data class BackupSnapshot(
    val terms: List<AcademicTerm>,
    val courses: List<CourseOffering>,
    val gradeUnits: List<GradeUnit>,
    val schedules: List<ClassSchedule>,
    val absences: List<AbsenceRecord>,
    val events: List<AcademicEvent>,
    val indicators: List<IndicatorSnapshot>,
    val preferences: UserPreferences,
    val createdAt: Instant,
)

sealed class BackupError(val userMessage: String) {
    data object InvalidFormat : BackupError("O arquivo selecionado não é um backup compatível com o pauta.")
    data object IncompatibleVersion : BackupError("A versão deste backup não é compatível com esta versão do aplicativo.")
    data object CorruptedChecksum : BackupError("A verificação de integridade falhou. O arquivo pode estar corrompido.")
    data object BrokenReferences : BackupError("O arquivo contém referências internas inválidas.")
    data object InsufficientSpace : BackupError("Espaço insuficiente para concluir a operação.")
    data class StorageFailed(val detail: String? = null) :
        BackupError("Não foi possível salvar ou ler o arquivo. Seus dados continuam intactos.")
}

class BackupException(val error: BackupError, cause: Throwable? = null) :
    RuntimeException(error.userMessage, cause)

object PautaBackupCodec {
    private val canonicalJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        prettyPrint = false
    }

    private val readableJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(snapshot: BackupSnapshot, appVersion: String): String {
        val payload = PautaBackupPayload(
            terms = snapshot.terms.map {
                BackupTermDto(
                    id = it.id,
                    code = it.code,
                    startDate = it.startDate?.toString(),
                    endDate = it.endDate?.toString(),
                    status = it.status.name,
                    origin = it.origin.name,
                    createdAtEpochMs = it.createdAt.toEpochMilli(),
                    updatedAtEpochMs = it.updatedAt.toEpochMilli(),
                )
            },
            courses = snapshot.courses.map {
                BackupCourseDto(
                    id = it.id,
                    termId = it.termId,
                    name = it.name,
                    code = it.code,
                    classGroup = it.classGroup,
                    workloadHours = it.workloadHours,
                    customAbsenceLimit = it.customAbsenceLimit,
                    professorName = it.professorName,
                    professorEmail = it.professorEmail,
                    perceivedDifficulty = it.perceivedDifficulty,
                    status = it.status.name,
                    finalGrade = it.finalGrade?.toPlainString(),
                    origin = it.origin.name,
                    createdAtEpochMs = it.createdAt.toEpochMilli(),
                    updatedAtEpochMs = it.updatedAt.toEpochMilli(),
                )
            },
            gradeUnits = snapshot.gradeUnits.map {
                BackupGradeUnitDto(
                    id = it.id,
                    courseId = it.courseId,
                    unitNumber = it.unitNumber,
                    label = it.label,
                    weight = it.weight?.toPlainString(),
                    score = it.score?.toPlainString(),
                    origin = it.origin.name,
                    updatedAtEpochMs = it.updatedAt.toEpochMilli(),
                )
            },
            schedules = snapshot.schedules.map {
                BackupScheduleDto(
                    id = it.id,
                    courseId = it.courseId,
                    dayOfWeek = it.dayOfWeek.value,
                    startTime = it.startTime.toString(),
                    endTime = it.endTime.toString(),
                    location = it.location,
                    origin = it.origin.name,
                )
            },
            absences = snapshot.absences.map {
                BackupAbsenceDto(
                    id = it.id,
                    courseId = it.courseId,
                    date = it.date.toString(),
                    hoursCount = it.hoursCount,
                    unitLabel = it.unitLabel,
                    note = it.note,
                    origin = it.origin.name,
                    createdAtEpochMs = it.createdAt.toEpochMilli(),
                )
            },
            events = snapshot.events.map {
                BackupEventDto(
                    id = it.id,
                    courseId = it.courseId,
                    unitNumber = it.unitNumber,
                    type = it.type.name,
                    title = it.title,
                    date = it.date.toString(),
                    endDate = it.endDate?.toString(),
                    isAllDay = it.isAllDay,
                    startTime = it.startTime?.toString(),
                    endTime = it.endTime?.toString(),
                    location = it.location,
                    description = it.description,
                    status = it.status.name,
                    origin = it.origin.name,
                    createdAtEpochMs = it.createdAt.toEpochMilli(),
                    updatedAtEpochMs = it.updatedAt.toEpochMilli(),
                )
            },
            indicators = snapshot.indicators.map {
                BackupIndicatorDto(
                    id = it.id,
                    termCode = it.termCode,
                    referenceDate = it.referenceDate.toString(),
                    type = it.type.name,
                    value = it.value.toPlainString(),
                    isOfficial = it.isOfficial,
                    origin = it.origin.name,
                )
            },
            preferences = BackupPreferencesDto(
                themeMode = snapshot.preferences.themeMode.name,
                studySuggestionsEnabled = snapshot.preferences.studySuggestionsEnabled,
                activeTermId = snapshot.preferences.activeTermId,
            ),
        )
        val payloadHash = Sha256.hex(canonicalJson.encodeToString(payload).toByteArray(Charsets.UTF_8))
        val envelope = PautaBackupEnvelope(
            format = PautaBackupFormat.FORMAT_ID,
            appId = PautaBackupFormat.APP_ID,
            schemaVersion = PautaBackupFormat.SCHEMA_VERSION,
            appVersion = appVersion,
            createdAtIso = snapshot.createdAt.toString(),
            counts = BackupCounts(
                terms = payload.terms.size,
                courses = payload.courses.size,
                gradeUnits = payload.gradeUnits.size,
                schedules = payload.schedules.size,
                absences = payload.absences.size,
                events = payload.events.size,
                indicators = payload.indicators.size,
            ),
            payloadSha256 = payloadHash,
            payload = payload,
        )
        return readableJson.encodeToString(envelope)
    }

    fun decodeAndValidate(rawJson: String): BackupSnapshot {
        val envelope = try {
            readableJson.decodeFromString<PautaBackupEnvelope>(rawJson)
        } catch (e: Exception) {
            throw BackupException(BackupError.InvalidFormat, e)
        }
        if (envelope.format != PautaBackupFormat.FORMAT_ID || envelope.appId != PautaBackupFormat.APP_ID) {
            throw BackupException(BackupError.InvalidFormat)
        }
        if (envelope.schemaVersion != PautaBackupFormat.SCHEMA_VERSION) {
            throw BackupException(BackupError.IncompatibleVersion)
        }
        val computedHash = Sha256.hex(
            canonicalJson.encodeToString(envelope.payload).toByteArray(Charsets.UTF_8),
        )
        if (!computedHash.equals(envelope.payloadSha256, ignoreCase = true)) {
            throw BackupException(BackupError.CorruptedChecksum)
        }
        val p = envelope.payload
        if (envelope.counts.terms != p.terms.size ||
            envelope.counts.courses != p.courses.size ||
            envelope.counts.gradeUnits != p.gradeUnits.size ||
            envelope.counts.schedules != p.schedules.size ||
            envelope.counts.absences != p.absences.size ||
            envelope.counts.events != p.events.size ||
            envelope.counts.indicators != p.indicators.size
        ) {
            throw BackupException(BackupError.CorruptedChecksum)
        }
        val termIds = p.terms.map { it.id }.toSet()
        val courseIds = p.courses.map { it.id }.toSet()
        if (p.courses.any { it.termId !in termIds } ||
            p.gradeUnits.any { it.courseId !in courseIds } ||
            p.schedules.any { it.courseId !in courseIds } ||
            p.absences.any { it.courseId !in courseIds } ||
            p.events.any { it.courseId != null && it.courseId !in courseIds }
        ) {
            throw BackupException(BackupError.BrokenReferences)
        }

        return try {
            BackupSnapshot(
                terms = p.terms.map {
                    AcademicTerm(
                        id = it.id,
                        code = it.code,
                        startDate = it.startDate?.let(LocalDate::parse),
                        endDate = it.endDate?.let(LocalDate::parse),
                        status = TermStatus.valueOf(it.status),
                        origin = DataOrigin.valueOf(it.origin),
                        createdAt = Instant.ofEpochMilli(it.createdAtEpochMs),
                        updatedAt = Instant.ofEpochMilli(it.updatedAtEpochMs),
                    )
                },
                courses = p.courses.map {
                    CourseOffering(
                        id = it.id,
                        termId = it.termId,
                        name = it.name,
                        code = it.code,
                        classGroup = it.classGroup,
                        workloadHours = it.workloadHours,
                        customAbsenceLimit = it.customAbsenceLimit,
                        professorName = it.professorName,
                        professorEmail = it.professorEmail,
                        perceivedDifficulty = it.perceivedDifficulty,
                        status = CourseStatus.valueOf(it.status),
                        finalGrade = it.finalGrade?.let(::BigDecimal),
                        origin = DataOrigin.valueOf(it.origin),
                        createdAt = Instant.ofEpochMilli(it.createdAtEpochMs),
                        updatedAt = Instant.ofEpochMilli(it.updatedAtEpochMs),
                    )
                },
                gradeUnits = p.gradeUnits.map {
                    GradeUnit(
                        id = it.id,
                        courseId = it.courseId,
                        unitNumber = it.unitNumber,
                        label = it.label,
                        weight = it.weight?.let(::BigDecimal),
                        score = it.score?.let(::BigDecimal),
                        origin = DataOrigin.valueOf(it.origin),
                        updatedAt = Instant.ofEpochMilli(it.updatedAtEpochMs),
                    )
                },
                schedules = p.schedules.map {
                    ClassSchedule(
                        id = it.id,
                        courseId = it.courseId,
                        dayOfWeek = DayOfWeek.of(it.dayOfWeek),
                        startTime = LocalTime.parse(it.startTime),
                        endTime = LocalTime.parse(it.endTime),
                        location = it.location,
                        origin = DataOrigin.valueOf(it.origin),
                    )
                },
                absences = p.absences.map {
                    AbsenceRecord(
                        id = it.id,
                        courseId = it.courseId,
                        date = LocalDate.parse(it.date),
                        hoursCount = it.hoursCount,
                        unitLabel = it.unitLabel,
                        note = it.note,
                        origin = DataOrigin.valueOf(it.origin),
                        createdAt = Instant.ofEpochMilli(it.createdAtEpochMs),
                    )
                },
                events = p.events.map {
                    AcademicEvent(
                        id = it.id,
                        courseId = it.courseId,
                        unitNumber = it.unitNumber,
                        type = EventType.valueOf(it.type),
                        title = it.title,
                        date = LocalDate.parse(it.date),
                        endDate = it.endDate?.let(LocalDate::parse),
                        isAllDay = it.isAllDay,
                        startTime = it.startTime?.let(LocalTime::parse),
                        endTime = it.endTime?.let(LocalTime::parse),
                        location = it.location,
                        description = it.description,
                        status = EventStatus.valueOf(it.status),
                        origin = DataOrigin.valueOf(it.origin),
                        createdAt = Instant.ofEpochMilli(it.createdAtEpochMs),
                        updatedAt = Instant.ofEpochMilli(it.updatedAtEpochMs),
                    )
                },
                indicators = p.indicators.map {
                    IndicatorSnapshot(
                        id = it.id,
                        termCode = it.termCode,
                        referenceDate = LocalDate.parse(it.referenceDate),
                        type = AcademicIndicatorType.valueOf(it.type),
                        value = BigDecimal(it.value),
                        isOfficial = it.isOfficial,
                        origin = DataOrigin.valueOf(it.origin),
                    )
                },
                preferences = UserPreferences(
                    themeMode = runCatching { ThemeMode.valueOf(p.preferences.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                    studySuggestionsEnabled = p.preferences.studySuggestionsEnabled,
                    activeTermId = p.preferences.activeTermId?.takeIf { it in termIds },
                    lastBackupAt = null,
                ),
                createdAt = Instant.parse(envelope.createdAtIso),
            )
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupError.InvalidFormat, e)
        }
    }
}
