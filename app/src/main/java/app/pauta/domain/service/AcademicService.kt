package app.pauta.domain.service

import app.pauta.domain.error.failDuplicate
import app.pauta.domain.error.failNotFound
import app.pauta.domain.error.failValidation
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.repository.TransactionRunner
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import app.pauta.domain.rules.TermCodeValidator
import app.pauta.domain.time.TimeProvider
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class AcademicService(
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val transactions: TransactionRunner,
    private val time: TimeProvider,
) {
    /**
     * Cadastra uma nova disciplina com o mínimo essencial (nome e semestre).
     * Carga horária, horários, professor e avaliações são opcionais e editáveis depois.
     * Cria automaticamente 3 unidades avaliativas vazias (`score = null`).
     */
    suspend fun createCourse(
        name: String,
        termCode: String,
        workloadHours: Int? = null,
        code: String? = null,
        classGroup: String? = null,
        professorName: String? = null,
        professorEmail: String? = null,
    ): Long {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) failValidation("Informe o nome da disciplina.")
        if (cleanName.length > 120) failValidation("O nome da disciplina é muito longo.")
        val cleanTerm = TermCodeValidator.normalize(termCode)
        if (!TermCodeValidator.isValid(cleanTerm)) {
            failValidation("Use o formato de semestre AAAA.P (ex.: 2027.1).")
        }
        if (workloadHours != null && workloadHours <= 0) {
            failValidation("A carga horária deve ser maior que zero.")
        }
        val cleanCode = code?.trim()?.takeIf { it.isNotEmpty() }
        val cleanGroup = classGroup?.trim()?.takeIf { it.isNotEmpty() }
        val cleanProf = professorName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanEmail = professorEmail?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()

        val createdCourseId = transactions.runInTransaction {
            val existingTerm = repository.getTermByCode(cleanTerm)
            val termId = if (existingTerm != null) {
                existingTerm.id
            } else {
                repository.insertTerm(
                    AcademicTerm(
                        code = cleanTerm,
                        status = TermStatus.ACTIVE,
                        origin = DataOrigin.MANUAL,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }

            val existingCourses = repository.getCoursesInTerm(termId)
            val duplicate = existingCourses.firstOrNull { existing ->
                val sameCodeGroup = cleanCode != null &&
                    existing.code.equals(cleanCode, ignoreCase = true) &&
                    existing.classGroup.orEmpty().equals(cleanGroup.orEmpty(), ignoreCase = true)
                val sameName = existing.name.trim().equals(cleanName, ignoreCase = true)
                sameCodeGroup || sameName
            }
            if (duplicate != null) {
                failDuplicate("Já existe uma disciplina \"${duplicate.name}\" cadastrada em $cleanTerm.")
            }

            val courseId = repository.insertCourse(
                CourseOffering(
                    termId = termId,
                    name = cleanName,
                    code = cleanCode,
                    classGroup = cleanGroup,
                    workloadHours = workloadHours,
                    professorName = cleanProf,
                    professorEmail = cleanEmail,
                    status = CourseStatus.IN_PROGRESS,
                    origin = DataOrigin.MANUAL,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val units = (1..3).map { number ->
                GradeUnit(
                    courseId = courseId,
                    unitNumber = number,
                    label = "Unidade $number",
                    weight = null,
                    score = null,
                    origin = DataOrigin.MANUAL,
                    updatedAt = now,
                )
            }
            repository.insertGradeUnits(units)
            courseId
        }

        val term = repository.getTermByCode(cleanTerm)
        if (term != null && preferencesRepository.getPreferences().activeTermId == null) {
            preferencesRepository.setActiveTermId(term.id)
        }
        return createdCourseId
    }

    suspend fun updateCourseMetadata(
        courseId: Long,
        name: String,
        workloadHours: Int?,
        customAbsenceLimit: Int?,
        professorName: String?,
        professorEmail: String?,
        code: String? = null,
        classGroup: String? = null,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) failValidation("Informe o nome da disciplina.")
        if (workloadHours != null && workloadHours <= 0) {
            failValidation("A carga horária deve ser maior que zero.")
        }
        if (customAbsenceLimit != null && customAbsenceLimit < 0) {
            failValidation("O limite de faltas não pode ser negativo.")
        }
        transactions.runInTransaction {
            val current = repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            repository.updateCourse(
                current.copy(
                    name = cleanName,
                    workloadHours = workloadHours,
                    customAbsenceLimit = customAbsenceLimit,
                    professorName = professorName?.trim()?.takeIf { it.isNotEmpty() },
                    professorEmail = professorEmail?.trim()?.takeIf { it.isNotEmpty() },
                    code = code?.trim()?.takeIf { it.isNotEmpty() } ?: current.code,
                    classGroup = classGroup?.trim()?.takeIf { it.isNotEmpty() } ?: current.classGroup,
                    updatedAt = time.now(),
                ),
            )
        }
    }

    suspend fun deleteCourse(courseId: Long) {
        repository.deleteCourse(courseId)
    }

    suspend fun addClassSchedules(
        courseId: Long,
        daysOfWeek: Set<DayOfWeek>,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
    ): List<Long> {
        if (daysOfWeek.isEmpty()) {
            failValidation("Selecione pelo menos um dia da semana.")
        }
        val weekdays = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        )
        if (daysOfWeek.any { it !in weekdays }) {
            failValidation("Aulas regulares devem ser cadastradas entre segunda e sexta-feira.")
        }
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val orderedDays = daysOfWeek.sortedBy { it.value }
        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }

        return transactions.runInTransaction {
            repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            val existing = repository.getSchedulesForCourse(courseId)
            for (day in orderedDays) {
                val conflict = existing.firstOrNull { current ->
                    current.dayOfWeek == day &&
                        startTime < current.endTime &&
                        endTime > current.startTime
                }
                if (conflict != null) {
                    val label = when (day) {
                        DayOfWeek.MONDAY -> "segunda"
                        DayOfWeek.TUESDAY -> "terça"
                        DayOfWeek.WEDNESDAY -> "quarta"
                        DayOfWeek.THURSDAY -> "quinta"
                        DayOfWeek.FRIDAY -> "sexta"
                        else -> day.name
                    }
                    failDuplicate("Já existe aula cadastrada em $label nesse horário.")
                }
            }
            orderedDays.map { day ->
                repository.insertSchedule(
                    ClassSchedule(
                        courseId = courseId,
                        dayOfWeek = day,
                        startTime = startTime,
                        endTime = endTime,
                        location = cleanLocation,
                        origin = DataOrigin.MANUAL,
                    ),
                )
            }
        }
    }

    suspend fun addClassSchedule(
        courseId: Long,
        dayOfWeek: DayOfWeek,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
    ): Long = addClassSchedules(
        courseId = courseId,
        daysOfWeek = setOf(dayOfWeek),
        startTime = startTime,
        endTime = endTime,
        location = location,
    ).first()

    suspend fun deleteClassSchedule(scheduleId: Long) {
        repository.deleteSchedule(scheduleId)
    }

    /**
     * Atualiza uma unidade avaliativa usando entrada textual com vírgula ou ponto.
     * Vazio limpa a nota (`null`), distinto de zero (`0.0`).
     */
    suspend fun updateGradeUnit(unitId: Long, rawScore: String) {
        val parsed = when (val result = GradeValidator.parseAndValidate(rawScore, allowEmpty = true)) {
            is GradeParseResult.Valid -> result.score
            is GradeParseResult.Invalid -> failValidation(result.message)
        }
        transactions.runInTransaction {
            val current = repository.getGradeUnit(unitId) ?: failNotFound("Unidade não encontrada.")
            repository.updateGradeUnit(
                current.copy(
                    score = parsed,
                    origin = DataOrigin.MANUAL,
                    updatedAt = time.now(),
                ),
            )
        }
    }

    suspend fun clearGradeUnit(unitId: Long) {
        updateGradeUnit(unitId, "")
    }

    /**
     * Registra uma falta e retorna seu ID para permitir Desfazer exato (por ID).
     * Não impede faltas acima do limite real: registra a realidade.
     */
    suspend fun registerAbsence(
        courseId: Long,
        date: LocalDate,
        hoursCount: Int,
        note: String? = null,
    ): Long {
        if (hoursCount < 1) {
            failValidation("Informe pelo menos 1 hora-aula.")
        }
        return transactions.runInTransaction {
            repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            repository.insertAbsence(
                AbsenceRecord(
                    courseId = courseId,
                    date = date,
                    hoursCount = hoursCount,
                    unitLabel = "hora-aula",
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    origin = DataOrigin.MANUAL,
                    createdAt = time.now(),
                ),
            )
        }
    }

    suspend fun deleteAbsenceById(absenceId: Long) {
        repository.deleteAbsence(absenceId)
    }

    suspend fun createEvent(
        type: EventType,
        title: String,
        date: LocalDate,
        endDate: LocalDate? = null,
        isAllDay: Boolean = false,
        startTime: LocalTime? = null,
        endTime: LocalTime? = null,
        location: String? = null,
        description: String? = null,
        courseId: Long? = null,
        unitNumber: Int? = null,
    ): Long {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) failValidation("Informe o título do compromisso.")
        if (endDate != null && endDate.isBefore(date)) {
            failValidation("A data final não pode ser anterior à data inicial.")
        }
        if (!isAllDay && startTime != null && endTime != null && !endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        if (courseId != null && repository.getCourse(courseId) == null) {
            failNotFound("Disciplina selecionada não encontrada.")
        }
        val now = time.now()
        return repository.insertEvent(
            AcademicEvent(
                courseId = courseId,
                unitNumber = unitNumber,
                type = type,
                title = cleanTitle,
                date = date,
                endDate = endDate,
                isAllDay = isAllDay,
                startTime = if (isAllDay) null else startTime,
                endTime = if (isAllDay) null else endTime,
                location = location?.trim()?.takeIf { it.isNotEmpty() },
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                status = EventStatus.PLANNED,
                origin = DataOrigin.MANUAL,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun deleteEvent(eventId: Long) {
        repository.deleteEvent(eventId)
    }
}
