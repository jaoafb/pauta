package app.pauta.ui.courses

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.CourseDetails
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

sealed class CourseDetailFeedback {
    data class AbsenceRegistered(val absenceId: Long, val hoursCount: Int) : CourseDetailFeedback()
    data class AbsenceDeleted(val snapshot: AbsenceRecord) : CourseDetailFeedback()
    data class AbsenceUpdated(val previous: AbsenceRecord) : CourseDetailFeedback()
    data class EventDeleted(val snapshot: AcademicEvent) : CourseDetailFeedback()
    data class Message(val text: String) : CourseDetailFeedback()
    data object CourseDeleted : CourseDetailFeedback()
}

data class CourseDetailUiState(
    val isLoading: Boolean = true,
    val details: CourseDetails? = null,
    val today: LocalDate = LocalDate.now(),
)

class CourseDetailViewModel(
    savedStateHandle: SavedStateHandle,
    repository: PautaRepository,
    private val service: AcademicService,
    private val time: TimeProvider,
) : ViewModel() {

    private val courseId: Long = savedStateHandle.get<Long>("courseId") ?: 0L

    private val _feedback = MutableSharedFlow<CourseDetailFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<CourseDetailFeedback> = _feedback.asSharedFlow()

    private val _gradeError = MutableStateFlow<String?>(null)
    val gradeError: StateFlow<String?> = _gradeError

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val part1 = combine(
        repository.observeCourse(courseId),
        repository.observeTerms(),
        repository.observeGradeUnits(courseId),
    ) { course, terms, units -> Triple(course, terms, units) }

    private val part2 = combine(
        repository.observeSchedules(courseId),
        repository.observeAbsences(courseId),
        repository.observeEventsForCourse(courseId),
    ) { schedules, absences, events -> Triple(schedules, absences, events) }

    val uiState: StateFlow<CourseDetailUiState> = combine(part1, part2) { a, b ->
        val course = a.first
        val term = course?.let { c -> a.second.firstOrNull { it.id == c.termId } }
        val details = if (course != null && term != null) {
            CourseDetails(
                course = course,
                term = term,
                units = a.third,
                schedules = b.first,
                absences = b.second,
                events = b.third,
                attendance = AcademicCalculator.calculateAttendance(
                    workloadHours = course.workloadHours,
                    customLimit = course.customAbsenceLimit,
                    absences = b.second,
                ),
                gradeSummary = AcademicCalculator.calculateGradeSummary(a.third),
            )
        } else {
            null
        }
        CourseDetailUiState(
            isLoading = false,
            details = details,
            today = time.today(),
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = CourseDetailUiState(today = time.today()),
    )

    fun clearGradeError() {
        _gradeError.value = null
    }

    fun saveGrade(
        unitId: Long,
        rawScore: String,
        rawWeight: String? = null,
        onSuccess: () -> Unit,
    ) {
        if (_isSaving.value) return
        val scoreValidation = GradeValidator.parseAndValidate(rawScore, allowEmpty = true)
        if (scoreValidation is GradeParseResult.Invalid) {
            _gradeError.value = scoreValidation.message
            return
        }
        if (rawWeight != null) {
            val weightValidation = GradeValidator.parseWeight(rawWeight)
            if (weightValidation is GradeParseResult.Invalid) {
                _gradeError.value = weightValidation.message
                return
            }
        }
        _isSaving.value = true
        _gradeError.value = null
        viewModelScope.launch {
            try {
                service.updateGradeUnit(unitId, rawScore, rawWeight)
                _feedback.emit(CourseDetailFeedback.Message("Nota salva"))
                onSuccess()
            } catch (e: DomainException) {
                _gradeError.value = e.message
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun clearGrade(unitId: Long, onSuccess: () -> Unit) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                service.clearGradeUnit(unitId)
                _feedback.emit(CourseDetailFeedback.Message("Nota removida"))
                onSuccess()
            } catch (e: DomainException) {
                _gradeError.value = e.message
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun registerAbsence(date: LocalDate, hoursCount: Int, note: String? = null, onSuccess: () -> Unit) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val id = service.registerAbsence(
                    courseId = courseId,
                    date = date,
                    hoursCount = hoursCount,
                    note = note,
                )
                onSuccess()
                _feedback.emit(CourseDetailFeedback.AbsenceRegistered(absenceId = id, hoursCount = hoursCount))
            } catch (e: DomainException) {
                _feedback.emit(CourseDetailFeedback.Message(e.message ?: "Erro ao registrar falta."))
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateAbsence(
        absenceId: Long,
        date: LocalDate,
        hoursCount: Int,
        note: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val previous = service.updateAbsence(
                    absenceId = absenceId,
                    date = date,
                    hoursCount = hoursCount,
                    note = note,
                )
                onSuccess()
                _feedback.emit(CourseDetailFeedback.AbsenceUpdated(previous))
            } catch (e: DomainException) {
                onError(e.message ?: "Erro ao atualizar falta.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun undoAbsenceUpdate(previous: AbsenceRecord) {
        viewModelScope.launch {
            runCatching {
                service.updateAbsence(
                    absenceId = previous.id,
                    date = previous.date,
                    hoursCount = previous.hoursCount,
                    note = previous.note,
                )
            }
            _feedback.emit(CourseDetailFeedback.Message("Alteração desfeita"))
        }
    }

    fun undoAbsence(absenceId: Long) {
        viewModelScope.launch {
            service.deleteAbsenceById(absenceId)
            _feedback.emit(CourseDetailFeedback.Message("Registro de falta desfeito"))
        }
    }

    fun deleteAbsence(absenceId: Long) {
        viewModelScope.launch {
            val snapshot = service.deleteAbsenceReturningSnapshot(absenceId)
            if (snapshot != null) {
                _feedback.emit(CourseDetailFeedback.AbsenceDeleted(snapshot))
            }
        }
    }

    fun restoreAbsence(snapshot: AbsenceRecord) {
        viewModelScope.launch {
            runCatching { service.restoreAbsence(snapshot) }
            _feedback.emit(CourseDetailFeedback.Message("Falta restaurada"))
        }
    }

    fun addAssessment(
        type: EventType,
        title: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime? = null,
        location: String? = null,
        unitNumber: Int? = null,
        description: String?,
        onSuccess: (createdEventId: Long) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val createdId = service.createEvent(
                    type = type,
                    title = title,
                    date = date,
                    isAllDay = startTime == null,
                    startTime = startTime,
                    endTime = endTime ?: startTime?.plusMinutes(100),
                    location = location,
                    description = description,
                    courseId = courseId,
                    unitNumber = unitNumber,
                )
                onSuccess(createdId)
                _feedback.emit(CourseDetailFeedback.Message("Avaliação adicionada"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateAssessment(
        eventId: Long,
        type: EventType,
        title: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        unitNumber: Int?,
        description: String?,
        status: EventStatus? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                service.updateEvent(
                    eventId = eventId,
                    type = type,
                    title = title,
                    date = date,
                    isAllDay = startTime == null,
                    startTime = startTime,
                    endTime = if (startTime != null) endTime ?: startTime.plusMinutes(100) else null,
                    location = location,
                    description = description,
                    courseId = courseId,
                    unitNumber = unitNumber,
                    status = status,
                )
                onSuccess()
                _feedback.emit(CourseDetailFeedback.Message("Avaliação atualizada"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deleteEvent(eventId: Long) {
        viewModelScope.launch {
            val snapshot = service.deleteEventReturningSnapshot(eventId)
            if (snapshot != null) {
                _feedback.emit(CourseDetailFeedback.EventDeleted(snapshot))
            }
        }
    }

    fun restoreEvent(snapshot: AcademicEvent) {
        viewModelScope.launch {
            runCatching { service.restoreEvent(snapshot) }
            _feedback.emit(CourseDetailFeedback.Message("Avaliação restaurada"))
        }
    }

    fun addSchedules(
        daysOfWeek: Set<DayOfWeek>,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val created = service.addClassSchedules(
                    courseId = courseId,
                    daysOfWeek = daysOfWeek,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                )
                onSuccess()
                val msg = if (created.size == 1) "Horário adicionado" else "${created.size} horários adicionados"
                _feedback.emit(CourseDetailFeedback.Message(msg))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique o horário informado.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun addSchedule(
        dayOfWeek: DayOfWeek,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) = addSchedules(
        daysOfWeek = setOf(dayOfWeek),
        startTime = startTime,
        endTime = endTime,
        location = location,
        onSuccess = onSuccess,
        onError = onError,
    )

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            service.deleteClassSchedule(scheduleId)
            _feedback.emit(CourseDetailFeedback.Message("Horário removido"))
        }
    }

    fun updateMetadata(
        name: String,
        workloadHours: Int?,
        customLimit: Int?,
        professorName: String?,
        professorEmail: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                service.updateCourseMetadata(
                    courseId = courseId,
                    name = name,
                    workloadHours = workloadHours,
                    customAbsenceLimit = customLimit,
                    professorName = professorName,
                    professorEmail = professorEmail,
                )
                onSuccess()
                _feedback.emit(CourseDetailFeedback.Message("Dados atualizados"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os campos informados.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deleteCourse() {
        viewModelScope.launch {
            service.deleteCourse(courseId)
            _feedback.emit(CourseDetailFeedback.CourseDeleted)
        }
    }
}
