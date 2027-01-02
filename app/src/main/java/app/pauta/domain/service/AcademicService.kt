package app.pauta.domain.service

import app.pauta.domain.error.failConflict
import app.pauta.domain.error.failDuplicate
import app.pauta.domain.error.failNotFound
import app.pauta.domain.error.failValidation
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.repository.TransactionRunner
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.CourseClosingDecision
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import app.pauta.domain.rules.SemesterClosingSummary
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.domain.rules.TermCodeValidator
import app.pauta.domain.time.TimeProvider
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

class AcademicService(
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val transactions: TransactionRunner,
    private val time: TimeProvider,
    private val officialTermBoundsLookup: (String) -> OfficialTermBounds? = { null },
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
                val bounds = officialTermBoundsLookup(cleanTerm)
                repository.insertTerm(
                    AcademicTerm(
                        code = cleanTerm,
                        startDate = bounds?.startDate,
                        endDate = bounds?.endDate,
                        status = TermStatus.ACTIVE,
                        origin = if (bounds != null) DataOrigin.INSTITUTIONAL_CALENDAR else DataOrigin.MANUAL,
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

    suspend fun cancelClassOccurrence(
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        note: String? = null,
    ): Long {
        val now = time.now()
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        return transactions.runInTransaction {
            repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            val existing = repository.getClassOverrideForOccurrence(scheduleId, originalDate)
            if (existing != null) {
                repository.updateClassOverride(
                    existing.copy(
                        type = ClassOverrideType.CANCELED,
                        newDate = null,
                        startTime = null,
                        endTime = null,
                        location = null,
                        note = cleanNote,
                        updatedAt = now,
                    ),
                )
                existing.id
            } else {
                repository.insertClassOverride(
                    ClassSessionOverride(
                        courseId = courseId,
                        scheduleId = scheduleId,
                        type = ClassOverrideType.CANCELED,
                        originalDate = originalDate,
                        note = cleanNote,
                        origin = DataOrigin.MANUAL,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    suspend fun modifyClassOccurrence(
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String? = null,
    ): Long {
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val overrideType = if (newDate == originalDate) ClassOverrideType.MODIFIED else ClassOverrideType.RESCHEDULED
        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()
        return transactions.runInTransaction {
            repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            val existing = repository.getClassOverrideForOccurrence(scheduleId, originalDate)
            if (existing != null) {
                repository.updateClassOverride(
                    existing.copy(
                        type = overrideType,
                        newDate = newDate,
                        startTime = startTime,
                        endTime = endTime,
                        location = cleanLocation,
                        note = cleanNote,
                        updatedAt = now,
                    ),
                )
                existing.id
            } else {
                repository.insertClassOverride(
                    ClassSessionOverride(
                        courseId = courseId,
                        scheduleId = scheduleId,
                        type = overrideType,
                        originalDate = originalDate,
                        newDate = newDate,
                        startTime = startTime,
                        endTime = endTime,
                        location = cleanLocation,
                        note = cleanNote,
                        origin = DataOrigin.MANUAL,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    suspend fun createMakeupClass(
        courseId: Long,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String? = null,
    ): Long {
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()
        return transactions.runInTransaction {
            repository.getCourse(courseId) ?: failNotFound("Disciplina não encontrada.")
            repository.insertClassOverride(
                ClassSessionOverride(
                    courseId = courseId,
                    scheduleId = null,
                    type = ClassOverrideType.MAKEUP,
                    originalDate = null,
                    newDate = date,
                    startTime = startTime,
                    endTime = endTime,
                    location = cleanLocation,
                    note = cleanNote,
                    origin = DataOrigin.MANUAL,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun updateClassOverride(
        overrideId: Long,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String? = null,
    ) {
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()
        transactions.runInTransaction {
            val current = repository.getClassOverride(overrideId) ?: failNotFound("Alteração de aula não encontrada.")
            val newType = if (current.type == ClassOverrideType.MAKEUP || current.scheduleId == null) {
                ClassOverrideType.MAKEUP
            } else if (newDate == current.originalDate) {
                ClassOverrideType.MODIFIED
            } else {
                ClassOverrideType.RESCHEDULED
            }
            repository.updateClassOverride(
                current.copy(
                    type = newType,
                    newDate = newDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = cleanLocation,
                    note = cleanNote,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun deleteClassOverrideReturningSnapshot(overrideId: Long): ClassSessionOverride? =
        transactions.runInTransaction {
            val current = repository.getClassOverride(overrideId) ?: return@runInTransaction null
            repository.deleteClassOverride(overrideId)
            current
        }

    suspend fun restoreClassOverride(snapshot: ClassSessionOverride): Long =
        repository.insertClassOverride(snapshot)

    /**
     * Atualiza uma unidade avaliativa usando entrada textual com vírgula ou ponto.
     * Vazio limpa a nota (`null`), distinto de zero (`0.0`).
     * Quando `rawWeight` é informado (não nulo), valida e atualiza também o peso opcional.
     */
    suspend fun updateGradeUnit(unitId: Long, rawScore: String, rawWeight: String? = null) {
        val parsedScore = when (val result = GradeValidator.parseAndValidate(rawScore, allowEmpty = true)) {
            is GradeParseResult.Valid -> result.score
            is GradeParseResult.Invalid -> failValidation(result.message)
        }
        val shouldUpdateWeight = rawWeight != null
        val parsedWeight = if (shouldUpdateWeight) {
            when (val result = GradeValidator.parseWeight(rawWeight!!)) {
                is GradeParseResult.Valid -> result.score
                is GradeParseResult.Invalid -> failValidation(result.message)
            }
        } else {
            null
        }
        transactions.runInTransaction {
            val current = repository.getGradeUnit(unitId) ?: failNotFound("Unidade não encontrada.")
            repository.updateGradeUnit(
                current.copy(
                    score = parsedScore,
                    weight = if (shouldUpdateWeight) parsedWeight else current.weight,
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

    /**
     * Atualiza uma falta registrada (data, horas-aula e observação).
     * Retorna o registro anterior para permitir Desfazer se necessário.
     */
    suspend fun updateAbsence(
        absenceId: Long,
        date: LocalDate,
        hoursCount: Int,
        note: String? = null,
    ): AbsenceRecord {
        if (hoursCount < 1) {
            failValidation("Informe pelo menos 1 hora-aula.")
        }
        return transactions.runInTransaction {
            val current = repository.getAbsence(absenceId) ?: failNotFound("Falta não encontrada.")
            repository.updateAbsence(
                current.copy(
                    date = date,
                    hoursCount = hoursCount,
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )
            current
        }
    }

    suspend fun deleteAbsenceById(absenceId: Long) {
        repository.deleteAbsence(absenceId)
    }

    suspend fun deleteAbsenceReturningSnapshot(absenceId: Long): AbsenceRecord? =
        transactions.runInTransaction {
            val current = repository.getAbsence(absenceId) ?: return@runInTransaction null
            repository.deleteAbsence(absenceId)
            current
        }

    suspend fun restoreAbsence(record: AbsenceRecord): Long =
        transactions.runInTransaction {
            repository.getCourse(record.courseId) ?: failNotFound("Disciplina não encontrada.")
            repository.insertAbsence(record)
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

    suspend fun updateEvent(
        eventId: Long,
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
        status: EventStatus? = null,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) failValidation("Informe o título do compromisso.")
        if (endDate != null && endDate.isBefore(date)) {
            failValidation("A data final não pode ser anterior à data inicial.")
        }
        if (!isAllDay && startTime != null && endTime != null && !endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        transactions.runInTransaction {
            val current = repository.getEvent(eventId) ?: failNotFound("Compromisso não encontrado.")
            if (courseId != null && repository.getCourse(courseId) == null) {
                failNotFound("Disciplina selecionada não encontrada.")
            }
            repository.updateEvent(
                current.copy(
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
                    status = status ?: current.status,
                    updatedAt = time.now(),
                ),
            )
        }
    }

    suspend fun deleteEvent(eventId: Long) {
        repository.deleteEvent(eventId)
    }

    suspend fun deleteEventReturningSnapshot(eventId: Long): AcademicEvent? =
        transactions.runInTransaction {
            val current = repository.getEvent(eventId) ?: return@runInTransaction null
            repository.deleteEvent(eventId)
            current
        }

    suspend fun restoreEvent(event: AcademicEvent): Long =
        repository.insertEvent(event)

    suspend fun restoreEvents(events: List<AcademicEvent>) {
        if (events.isEmpty()) return
        transactions.runInTransaction {
            for (event in events) {
                repository.insertEvent(event)
            }
        }
    }

    /**
     * Cadastra horário de estudo pontual ou recorrente semanalmente (inclui sáb/dom).
     * Verifica conflitos contra aulas (nos limites letivos e dias sem suspensão), avaliações
     * e compromissos/estudos existentes sem reorganizar automaticamente a agenda.
     */
    suspend fun createStudySchedule(
        title: String?,
        courseId: Long?,
        startDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        skipConflictingDates: Boolean = false,
    ): List<Long> {
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val effectiveDays = if (repeatWeekly) daysOfWeek else setOf(startDate.dayOfWeek)
        if (repeatWeekly) {
            if (effectiveDays.isEmpty()) {
                failValidation("Selecione pelo menos um dia da semana.")
            }
            if (untilDate == null || untilDate.isBefore(startDate)) {
                failValidation("Informe uma data final igual ou posterior à data inicial.")
            }
        }
        val targetDates = if (repeatWeekly) {
            try {
                StudyScheduleRules.expandWeeklyDates(startDate, untilDate!!, effectiveDays)
            } catch (e: IllegalArgumentException) {
                failValidation(e.message ?: "Período de recorrência inválido.")
            }
        } else {
            listOf(startDate)
        }
        if (targetDates.isEmpty()) {
            failValidation("Nenhuma ocorrência encontrada nos dias e período selecionados.")
        }

        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()

        return transactions.runInTransaction {
            val course = courseId?.let {
                repository.getCourse(it) ?: failNotFound("Disciplina selecionada não encontrada.")
            }
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                ?: course?.let { "Estudo · ${it.name}" }
                ?: "Estudo"

            val ctx = loadConflictContext()
            val conflicts = StudyScheduleRules.detectConflicts(
                dates = targetDates,
                startTime = startTime,
                endTime = endTime,
                activeTerm = ctx.activeTerm,
                activeTermCourses = ctx.activeCourses,
                classSchedules = ctx.schedules,
                events = ctx.events,
                institutionalEvents = ctx.institutionalEvents,
                officialBounds = ctx.officialBounds,
                classOverrides = ctx.classOverrides,
            )

            val datesToSave = if (conflicts.isEmpty()) {
                targetDates
            } else if (repeatWeekly && skipConflictingDates) {
                val conflictedDates = conflicts.map { it.date }.toSet()
                val freeDates = targetDates.filterNot { it in conflictedDates }
                if (freeDates.isEmpty()) {
                    failConflict("Todas as datas selecionadas têm conflito de horário.", conflicts)
                }
                freeDates
            } else {
                failConflict("Há conflito com compromissos já agendados.", conflicts)
            }

            val groupId = if (repeatWeekly) UUID.randomUUID().toString() else null
            val daysMask = if (repeatWeekly) StudyScheduleRules.encodeDaysMask(effectiveDays) else null
            val recUntil = if (repeatWeekly) untilDate else null

            datesToSave.map { date ->
                repository.insertEvent(
                    AcademicEvent(
                        courseId = course?.id,
                        type = EventType.STUDY,
                        title = cleanTitle,
                        date = date,
                        isAllDay = false,
                        startTime = startTime,
                        endTime = endTime,
                        location = cleanLocation,
                        status = EventStatus.PLANNED,
                        origin = DataOrigin.MANUAL,
                        createdAt = now,
                        updatedAt = now,
                        recurrenceGroupId = groupId,
                        recurrenceDaysMask = daysMask,
                        recurrenceUntil = recUntil,
                        isRecurrenceException = false,
                    ),
                )
            }
        }
    }

    /**
     * Edita uma ocorrência isolada (marcando como exceção se pertencer a uma série)
     * ou toda a série recorrente de forma transacional.
     */
    suspend fun updateStudyEvent(
        eventId: Long,
        scope: RecurrenceEditScope,
        title: String?,
        courseId: Long?,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        status: EventStatus,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        skipConflictingDates: Boolean = false,
    ) {
        if (!endTime.isAfter(startTime)) {
            failValidation("O horário de término deve ser depois do início.")
        }
        val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() }
        val now = time.now()

        transactions.runInTransaction {
            val current = repository.getEvent(eventId) ?: failNotFound("Horário de estudo não encontrado.")
            val course = courseId?.let {
                repository.getCourse(it) ?: failNotFound("Disciplina selecionada não encontrada.")
            }
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                ?: course?.let { "Estudo · ${it.name}" }
                ?: "Estudo"
            val ctx = loadConflictContext()

            val groupId = current.recurrenceGroupId
            if (scope == RecurrenceEditScope.SINGLE_OCCURRENCE || groupId == null) {
                val conflicts = StudyScheduleRules.detectConflicts(
                    dates = listOf(date),
                    startTime = startTime,
                    endTime = endTime,
                    activeTerm = ctx.activeTerm,
                    activeTermCourses = ctx.activeCourses,
                    classSchedules = ctx.schedules,
                    events = ctx.events,
                    institutionalEvents = ctx.institutionalEvents,
                    officialBounds = ctx.officialBounds,
                    ignoreEventIds = setOf(current.id),
                    classOverrides = ctx.classOverrides,
                )
                if (conflicts.isNotEmpty()) {
                    failConflict("Há conflito com compromissos já agendados.", conflicts)
                }
                repository.updateEvent(
                    current.copy(
                        courseId = course?.id,
                        title = cleanTitle,
                        date = date,
                        startTime = startTime,
                        endTime = endTime,
                        location = cleanLocation,
                        status = status,
                        updatedAt = now,
                        isRecurrenceException = groupId != null,
                    ),
                )
            } else {
                val series = repository.getEventsByRecurrenceGroup(groupId)
                val seriesIds = series.map { it.id }.toSet()
                val effectiveDays = if (repeatWeekly) daysOfWeek else setOf(date.dayOfWeek)
                val effectiveUntil = if (repeatWeekly) {
                    untilDate ?: current.recurrenceUntil ?: series.maxOfOrNull { it.date } ?: date
                } else {
                    date
                }
                if (effectiveDays.isEmpty()) {
                    failValidation("Selecione pelo menos um dia da semana.")
                }
                if (effectiveUntil.isBefore(date)) {
                    failValidation("A data final deve ser igual ou posterior à data inicial.")
                }
                val expandedDates = if (repeatWeekly) {
                    try {
                        StudyScheduleRules.expandWeeklyDates(date, effectiveUntil, effectiveDays)
                    } catch (e: IllegalArgumentException) {
                        failValidation(e.message ?: "Período de recorrência inválido.")
                    }
                } else {
                    listOf(date)
                }
                val conflicts = StudyScheduleRules.detectConflicts(
                    dates = expandedDates,
                    startTime = startTime,
                    endTime = endTime,
                    activeTerm = ctx.activeTerm,
                    activeTermCourses = ctx.activeCourses,
                    classSchedules = ctx.schedules,
                    events = ctx.events,
                    institutionalEvents = ctx.institutionalEvents,
                    officialBounds = ctx.officialBounds,
                    ignoreEventIds = seriesIds,
                    classOverrides = ctx.classOverrides,
                )
                val datesToSave = if (conflicts.isEmpty()) {
                    expandedDates
                } else if (repeatWeekly && skipConflictingDates) {
                    val conflictedDates = conflicts.map { it.date }.toSet()
                    val freeDates = expandedDates.filterNot { it in conflictedDates }
                    if (freeDates.isEmpty()) {
                        failConflict("Todas as datas selecionadas têm conflito de horário.", conflicts)
                    }
                    freeDates
                } else {
                    failConflict("Há conflito com compromissos já agendados.", conflicts)
                }

                val existingByDate = series.associateBy { it.date }
                val targetSet = datesToSave.toSet()
                val daysMask = if (repeatWeekly) StudyScheduleRules.encodeDaysMask(effectiveDays) else null
                val newGroupId = if (repeatWeekly) groupId else null
                val newUntil = if (repeatWeekly) effectiveUntil else null

                for (oldEvent in series) {
                    if (oldEvent.date !in targetSet) {
                        repository.deleteEvent(oldEvent.id)
                    }
                }
                for (d in datesToSave) {
                    val match = existingByDate[d]
                    if (match != null) {
                        repository.updateEvent(
                            match.copy(
                                courseId = course?.id,
                                title = cleanTitle,
                                startTime = startTime,
                                endTime = endTime,
                                location = cleanLocation,
                                status = if (match.status == EventStatus.DONE) EventStatus.DONE else status,
                                updatedAt = now,
                                recurrenceGroupId = newGroupId,
                                recurrenceDaysMask = daysMask,
                                recurrenceUntil = newUntil,
                                isRecurrenceException = false,
                            ),
                        )
                    } else {
                        repository.insertEvent(
                            AcademicEvent(
                                courseId = course?.id,
                                type = EventType.STUDY,
                                title = cleanTitle,
                                date = d,
                                isAllDay = false,
                                startTime = startTime,
                                endTime = endTime,
                                location = cleanLocation,
                                status = status,
                                origin = DataOrigin.MANUAL,
                                createdAt = now,
                                updatedAt = now,
                                recurrenceGroupId = newGroupId,
                                recurrenceDaysMask = daysMask,
                                recurrenceUntil = newUntil,
                                isRecurrenceException = false,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun deleteStudyEvent(eventId: Long, scope: RecurrenceEditScope): List<AcademicEvent> =
        transactions.runInTransaction {
            val current = repository.getEvent(eventId) ?: return@runInTransaction emptyList()
            val groupId = current.recurrenceGroupId
            if (scope == RecurrenceEditScope.ENTIRE_SERIES && groupId != null) {
                val all = repository.getEventsByRecurrenceGroup(groupId)
                repository.deleteEventsByRecurrenceGroup(groupId)
                all
            } else {
                repository.deleteEvent(current.id)
                listOf(current)
            }
        }

    suspend fun updateInstitutionalCampus(campus: UfrnCampus) {
        repository.updateInstitutionalCampus(campus)
    }

    /**
     * Encerra atomicamente um semestre letivo:
     * - Consolida situação e nota final de cada disciplina informada (preservando unidades, faltas, horários e eventos).
     * - Marca o semestre como `COMPLETED` (passando a compor o Histórico e o cálculo local da MC).
     * - Opcionalmente abre ou ativa o próximo semestre (`AAAA.P`) e atualiza `activeTermId`.
     */
    suspend fun closeSemester(
        termId: Long,
        decisions: List<CourseClosingDecision>,
        openNextTerm: Boolean,
        nextTermCode: String?,
    ): SemesterClosingSummary {
        val cleanNextCode = nextTermCode?.trim()?.takeIf { it.isNotEmpty() }
        if (openNextTerm) {
            if (cleanNextCode == null || !TermCodeValidator.isValid(cleanNextCode)) {
                failValidation("Informe o próximo semestre no formato AAAA.P (ex.: 2027.1).")
            }
        }
        for (decision in decisions) {
            if (decision.finalStatus == CourseStatus.IN_PROGRESS) {
                failValidation("Defina a situação final de todas as disciplinas antes de encerrar.")
            }
            val grade = decision.finalGrade
            if (grade != null && (grade < java.math.BigDecimal.ZERO || grade > java.math.BigDecimal("10.0"))) {
                failValidation("A nota final deve estar entre 0,0 e 10,0.")
            }
        }

        val now = time.now()
        val today = time.today()
        return transactions.runInTransaction {
            val term = repository.getTerm(termId) ?: failNotFound("Semestre não encontrado.")
            if (openNextTerm && cleanNextCode == term.code) {
                failValidation("O próximo semestre deve ser diferente de ${term.code}.")
            }
            val termCourses = repository.getCoursesInTerm(termId)
            val decisionByCourseId = decisions.associateBy { it.courseId }

            val updatedCourses = mutableListOf<CourseOffering>()
            for (course in termCourses) {
                val decision = decisionByCourseId[course.id]
                val updated = if (decision != null) {
                    course.copy(
                        status = decision.finalStatus,
                        finalGrade = decision.finalGrade,
                        updatedAt = now,
                    )
                } else {
                    course
                }
                repository.updateCourse(updated)
                updatedCourses.add(updated)
            }

            val officialClosedBounds = officialTermBoundsLookup(term.code)
            repository.updateTerm(
                term.copy(
                    status = TermStatus.COMPLETED,
                    startDate = term.startDate ?: officialClosedBounds?.startDate,
                    endDate = term.endDate ?: officialClosedBounds?.endDate ?: today,
                    updatedAt = now,
                ),
            )

            var openedNextCode: String? = null
            if (openNextTerm && cleanNextCode != null) {
                val existingNext = repository.getTermByCode(cleanNextCode)
                val officialNextBounds = officialTermBoundsLookup(cleanNextCode)
                val nextId = if (existingNext != null) {
                    if (existingNext.status != TermStatus.ACTIVE) {
                        repository.updateTerm(
                            existingNext.copy(
                                status = TermStatus.ACTIVE,
                                startDate = existingNext.startDate ?: officialNextBounds?.startDate,
                                endDate = existingNext.endDate ?: officialNextBounds?.endDate,
                                updatedAt = now,
                            ),
                        )
                    }
                    existingNext.id
                } else {
                    repository.insertTerm(
                        AcademicTerm(
                            code = cleanNextCode,
                            startDate = officialNextBounds?.startDate,
                            endDate = officialNextBounds?.endDate,
                            status = TermStatus.ACTIVE,
                            origin = DataOrigin.MANUAL,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
                preferencesRepository.setActiveTermId(nextId)
                openedNextCode = cleanNextCode
            } else {
                val remainingActive = repository.getAllTerms()
                    .firstOrNull { it.id != termId && it.status == TermStatus.ACTIVE }
                preferencesRepository.setActiveTermId(remainingActive?.id)
            }

            val allCompletedTermIds = repository.getAllTerms()
                .filter { it.status == TermStatus.COMPLETED }
                .map { it.id }
                .toSet()
            val allCompletedCourses = repository.getAllCourses().filter { it.termId in allCompletedTermIds }

            val semesterAvg = AcademicCalculator.calculateSemesterAverage(updatedCourses).average
            val updatedMc = AcademicCalculator.calculateMc(allCompletedCourses)

            SemesterClosingSummary(
                closedTermCode = term.code,
                nextTermCode = openedNextCode,
                approvedCount = updatedCourses.count { it.status == CourseStatus.APPROVED },
                failedCount = updatedCourses.count { it.status == CourseStatus.FAILED },
                otherCount = updatedCourses.count { it.status != CourseStatus.APPROVED && it.status != CourseStatus.FAILED },
                semesterAverage = semesterAvg,
                updatedMc = updatedMc,
            )
        }
    }

    /**
     * Reabre um semestre concluído como semestre ativo sem apagar notas finais nem dados.
     */
    suspend fun reopenSemester(termId: Long) {
        val now = time.now()
        transactions.runInTransaction {
            val term = repository.getTerm(termId) ?: failNotFound("Semestre não encontrado.")
            repository.updateTerm(
                term.copy(
                    status = TermStatus.ACTIVE,
                    updatedAt = now,
                ),
            )
            preferencesRepository.setActiveTermId(term.id)
        }
    }

    private data class ConflictContext(
        val activeTerm: AcademicTerm?,
        val activeCourses: List<CourseOffering>,
        val schedules: List<ClassSchedule>,
        val classOverrides: List<ClassSessionOverride>,
        val events: List<AcademicEvent>,
        val institutionalEvents: List<app.pauta.domain.model.InstitutionalCalendarEvent>,
        val officialBounds: OfficialTermBounds?,
    )

    private suspend fun loadConflictContext(): ConflictContext {
        val terms = repository.getAllTerms()
        val prefs = preferencesRepository.getPreferences()
        val activeTerm = terms.firstOrNull { it.id == prefs.activeTermId }
            ?: terms.firstOrNull { it.status == TermStatus.ACTIVE }
            ?: terms.firstOrNull()
        val courses = repository.getAllCourses()
        val activeCourses = if (activeTerm != null) {
            courses.filter { it.termId == activeTerm.id }
        } else {
            courses
        }
        val meta = repository.getInstitutionalMeta()
        val rawInst = repository.getInstitutionalEvents()
        val campus = meta?.campus ?: UfrnCampus.NATAL
        val instEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(rawInst, campus)
        return ConflictContext(
            activeTerm = activeTerm,
            activeCourses = activeCourses,
            schedules = repository.getAllSchedules(),
            classOverrides = repository.getAllClassOverrides(),
            events = repository.getAllEvents(),
            institutionalEvents = instEvents,
            officialBounds = activeTerm?.let { officialTermBoundsLookup(it.code) },
        )
    }
}
