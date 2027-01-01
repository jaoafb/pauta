package app.pauta.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.error.DomainError
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.CalendarCategoryFilter
import app.pauta.domain.model.CalendarMonthGrid
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.model.ScheduleConflict
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.model.WeeklyTimetableDay
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.domain.service.AcademicService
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
import java.time.YearMonth

enum class CalendarMode { MONTH, WEEK, TIMETABLE }

sealed class CalendarFeedback {
    data class EventsDeleted(val snapshots: List<AcademicEvent>, val message: String) : CalendarFeedback()
    data class ClassOverrideDeleted(val snapshot: ClassSessionOverride, val message: String) : CalendarFeedback()
    data class Message(val text: String) : CalendarFeedback()
}

data class CalendarWeekDayGroup(
    val date: LocalDate,
    val items: List<DayScheduleItem>,
)

data class CalendarUiState(
    val activeTerm: AcademicTerm? = null,
    val activeTermCode: String? = null,
    val officialBounds: OfficialTermBounds? = null,
    val mode: CalendarMode = CalendarMode.MONTH,
    val activeFilters: Set<CalendarCategoryFilter> = CalendarCategoryFilter.entries.toSet(),
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val displayedMonth: YearMonth = YearMonth.now(),
    val monthGrid: CalendarMonthGrid? = null,
    val selectedDayItems: List<DayScheduleItem> = emptyList(),
    val weekGroups: List<CalendarWeekDayGroup> = emptyList(),
    val weeklyTimetable: List<WeeklyTimetableDay> = emptyList(),
    val availableCourses: List<CourseOffering> = emptyList(),
    val allEvents: List<AcademicEvent> = emptyList(),
    val classSchedules: List<ClassSchedule> = emptyList(),
    val classOverrides: List<ClassSessionOverride> = emptyList(),
    val institutionalMeta: InstitutionalCalendarMeta? = null,
    val institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
)

class CalendarViewModel(
    repository: PautaRepository,
    preferencesRepository: PreferencesRepository,
    private val service: AcademicService,
    currentDateFlow: StateFlow<LocalDate>,
    private val officialTermBoundsLookup: (String) -> OfficialTermBounds? = { null },
) : ViewModel() {

    private val mode = MutableStateFlow(CalendarMode.MONTH)
    private val selectedDate = MutableStateFlow(currentDateFlow.value)
    private val displayedMonth = MutableStateFlow(YearMonth.from(currentDateFlow.value))
    private val activeFilters = MutableStateFlow(CalendarCategoryFilter.entries.toSet())

    private val _feedback = MutableSharedFlow<CalendarFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<CalendarFeedback> = _feedback.asSharedFlow()

    private data class CalendarData(
        val terms: List<AcademicTerm>,
        val courses: List<CourseOffering>,
        val schedules: List<ClassSchedule>,
        val events: List<AcademicEvent>,
        val prefs: app.pauta.domain.model.UserPreferences,
    )

    private data class InstitutionalData(
        val meta: InstitutionalCalendarMeta?,
        val events: List<InstitutionalCalendarEvent>,
        val overrides: List<ClassSessionOverride>,
    )

    private val dataFlow = combine(
        repository.observeTerms(),
        repository.observeCourses(),
        repository.observeAllSchedules(),
        repository.observeAllEvents(),
        preferencesRepository.observePreferences(),
    ) { terms, courses, schedules, events, prefs ->
        CalendarData(terms, courses, schedules, events, prefs)
    }

    private val institutionalFlow = combine(
        repository.observeInstitutionalMeta(),
        repository.observeInstitutionalEvents(),
        repository.observeAllClassOverrides(),
    ) { meta, events, overrides ->
        InstitutionalData(meta, events, overrides)
    }

    private val viewControls = combine(
        mode,
        selectedDate,
        displayedMonth,
        currentDateFlow,
        activeFilters,
    ) { m, s, ym, today, filters ->
        Controls(m, s, ym, today, filters)
    }

    private data class Controls(
        val mode: CalendarMode,
        val selectedDate: LocalDate,
        val displayedMonth: YearMonth,
        val today: LocalDate,
        val filters: Set<CalendarCategoryFilter>,
    )

    val uiState: StateFlow<CalendarUiState> = combine(
        dataFlow,
        institutionalFlow,
        viewControls,
    ) { data, inst, ctrl ->
        val activeTerm = data.terms.firstOrNull { it.id == data.prefs.activeTermId }
            ?: data.terms.firstOrNull { it.status == TermStatus.ACTIVE }
            ?: data.terms.firstOrNull()
        val activeCourses = if (activeTerm != null) {
            data.courses.filter { it.termId == activeTerm.id }
        } else {
            emptyList()
        }
        val campus = inst.meta?.campus ?: UfrnCampus.NATAL
        val campusEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(inst.events, campus)
        val officialBounds = activeTerm?.let { officialTermBoundsLookup(it.code) }

        val rawMonthGrid = AgendaResolver.buildMonthGrid(
            month = ctrl.displayedMonth,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
            activeTerm = activeTerm,
            officialTermBounds = officialBounds,
            institutionalEvents = campusEvents,
            classOverrides = inst.overrides,
        )
        val monthGrid = rawMonthGrid.copy(
            markersByDate = AgendaResolver.filterMonthMarkers(rawMonthGrid.markersByDate, ctrl.filters),
        )
        val rawDayItems = AgendaResolver.buildDayItems(
            date = ctrl.selectedDate,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
            activeTerm = activeTerm,
            officialTermBounds = officialBounds,
            institutionalEvents = campusEvents,
            classOverrides = inst.overrides,
        )
        val dayItems = AgendaResolver.filterDayItems(rawDayItems, ctrl.filters)
        val weekGroups = AgendaResolver.weekDatesFor(ctrl.selectedDate).map { date ->
            val items = AgendaResolver.buildDayItems(
                date = date,
                activeTermCourses = activeCourses,
                schedules = data.schedules,
                events = data.events,
                activeTerm = activeTerm,
                officialTermBounds = officialBounds,
                institutionalEvents = campusEvents,
                classOverrides = inst.overrides,
            )
            CalendarWeekDayGroup(
                date = date,
                items = AgendaResolver.filterDayItems(items, ctrl.filters),
            )
        }
        val weeklyTimetable = AgendaResolver.buildWeeklyClassGrid(
            weekAnchor = ctrl.selectedDate,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            classOverrides = inst.overrides,
            activeTerm = activeTerm,
            officialTermBounds = officialBounds,
            institutionalEvents = campusEvents,
        )
        CalendarUiState(
            activeTerm = activeTerm,
            activeTermCode = activeTerm?.code,
            officialBounds = officialBounds,
            mode = ctrl.mode,
            activeFilters = ctrl.filters,
            today = ctrl.today,
            selectedDate = ctrl.selectedDate,
            displayedMonth = ctrl.displayedMonth,
            monthGrid = monthGrid,
            selectedDayItems = dayItems,
            weekGroups = weekGroups,
            weeklyTimetable = weeklyTimetable,
            availableCourses = activeCourses,
            allEvents = data.events,
            classSchedules = data.schedules,
            classOverrides = inst.overrides,
            institutionalMeta = inst.meta,
            institutionalEvents = campusEvents,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = CalendarUiState(),
    )

    fun setMode(newMode: CalendarMode) {
        mode.value = newMode
        displayedMonth.value = YearMonth.from(selectedDate.value)
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
        displayedMonth.value = YearMonth.from(date)
    }

    /**
     * Quando todos os filtros estão ativos e o usuário toca um, isola apenas aquele filtro.
     * Toques seguintes adicionam/removem; se esvaziar, volta automaticamente para todos.
     */
    fun toggleFilter(filter: CalendarCategoryFilter) {
        val all = CalendarCategoryFilter.entries.toSet()
        val current = activeFilters.value
        activeFilters.value = when {
            current.size == all.size -> setOf(filter)
            filter in current -> (current - filter).ifEmpty { all }
            else -> current + filter
        }
    }

    fun selectAllFilters() {
        activeFilters.value = CalendarCategoryFilter.entries.toSet()
    }

    fun navigatePrevious() {
        if (mode.value == CalendarMode.MONTH) {
            val prev = displayedMonth.value.minusMonths(1)
            displayedMonth.value = prev
            selectedDate.value = prev.atDay(selectedDate.value.dayOfMonth.coerceAtMost(prev.lengthOfMonth()))
        } else {
            val prev = selectedDate.value.minusWeeks(1)
            selectedDate.value = prev
            displayedMonth.value = YearMonth.from(prev)
        }
    }

    fun navigateNext() {
        if (mode.value == CalendarMode.MONTH) {
            val next = displayedMonth.value.plusMonths(1)
            displayedMonth.value = next
            selectedDate.value = next.atDay(selectedDate.value.dayOfMonth.coerceAtMost(next.lengthOfMonth()))
        } else {
            val next = selectedDate.value.plusWeeks(1)
            selectedDate.value = next
            displayedMonth.value = YearMonth.from(next)
        }
    }

    fun updateInstitutionalCampus(campus: UfrnCampus) {
        viewModelScope.launch {
            service.updateInstitutionalCampus(campus)
            _feedback.emit(CalendarFeedback.Message("Campus: ${campus.label}"))
        }
    }

    fun officialBoundsFor(termCode: String): OfficialTermBounds? =
        officialTermBoundsLookup(termCode)

    fun previewStudyConflicts(
        startDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        ignoreEventIds: Set<Long> = emptySet(),
    ): List<ScheduleConflict> {
        val state = uiState.value
        val dates = if (repeatWeekly && untilDate != null && !untilDate.isBefore(startDate) && daysOfWeek.isNotEmpty()) {
            runCatching { StudyScheduleRules.expandWeeklyDates(startDate, untilDate, daysOfWeek) }
                .getOrDefault(emptyList())
        } else {
            listOf(startDate)
        }
        return StudyScheduleRules.detectConflicts(
            dates = dates,
            startTime = startTime,
            endTime = endTime,
            activeTerm = state.activeTerm,
            activeTermCourses = state.availableCourses,
            classSchedules = state.classSchedules,
            events = state.allEvents,
            institutionalEvents = state.institutionalEvents,
            officialBounds = state.officialBounds,
            ignoreEventIds = ignoreEventIds,
            classOverrides = state.classOverrides,
        )
    }

    fun cancelClassOccurrence(
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        note: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.cancelClassOccurrence(courseId, scheduleId, originalDate, note)
                onSuccess()
                _feedback.emit(CalendarFeedback.Message("Aula cancelada só nesta data"))
            } catch (e: DomainException) {
                onError(e.message ?: "Não foi possível cancelar a aula.")
            }
        }
    }

    fun modifyClassOccurrence(
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.modifyClassOccurrence(
                    courseId = courseId,
                    scheduleId = scheduleId,
                    originalDate = originalDate,
                    newDate = newDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    note = note,
                )
                onSuccess()
                val msg = if (newDate == originalDate) "Aula alterada só nesta data" else "Aula remarcada"
                _feedback.emit(CalendarFeedback.Message(msg))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }

    fun createMakeupClass(
        courseId: Long,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.createMakeupClass(courseId, date, startTime, endTime, location, note)
                selectDate(date)
                onSuccess()
                _feedback.emit(CalendarFeedback.Message("Aula de reposição adicionada"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }

    fun updateClassOverride(
        overrideId: Long,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.updateClassOverride(overrideId, newDate, startTime, endTime, location, note)
                onSuccess()
                _feedback.emit(CalendarFeedback.Message("Alteração atualizada"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }

    fun deleteClassOverride(overrideId: Long, message: String) {
        viewModelScope.launch {
            val snapshot = service.deleteClassOverrideReturningSnapshot(overrideId)
            if (snapshot != null) {
                _feedback.emit(CalendarFeedback.ClassOverrideDeleted(snapshot, message))
            }
        }
    }

    fun restoreClassOverride(snapshot: ClassSessionOverride) {
        viewModelScope.launch {
            runCatching { service.restoreClassOverride(snapshot) }
            _feedback.emit(CalendarFeedback.Message("Alteração restaurada"))
        }
    }

    fun createEvent(
        type: EventType,
        title: String,
        date: LocalDate,
        isAllDay: Boolean,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        courseId: Long?,
        description: String? = null,
        unitNumber: Int? = null,
        onSuccess: (createdEventId: Long) -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val createdId = service.createEvent(
                    type = type,
                    title = title,
                    date = date,
                    isAllDay = isAllDay,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    description = description,
                    courseId = courseId,
                    unitNumber = unitNumber,
                )
                onSuccess(createdId)
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }

    fun updateEvent(
        eventId: Long,
        type: EventType,
        title: String,
        date: LocalDate,
        isAllDay: Boolean,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        courseId: Long?,
        description: String? = null,
        unitNumber: Int? = null,
        status: EventStatus? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.updateEvent(
                    eventId = eventId,
                    type = type,
                    title = title,
                    date = date,
                    isAllDay = isAllDay,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    description = description,
                    courseId = courseId,
                    unitNumber = unitNumber,
                    status = status,
                )
                onSuccess()
                _feedback.emit(CalendarFeedback.Message("Compromisso atualizado"))
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }

    fun deleteEvent(eventId: Long) {
        viewModelScope.launch {
            val snapshot = service.deleteEventReturningSnapshot(eventId)
            if (snapshot != null) {
                _feedback.emit(CalendarFeedback.EventsDeleted(listOf(snapshot), "Compromisso removido"))
            }
        }
    }

    fun createStudySchedule(
        title: String?,
        courseId: Long?,
        startDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        skipConflictingDates: Boolean,
        onSuccess: (createdIds: List<Long>) -> Unit,
        onError: (message: String, conflicts: List<ScheduleConflict>) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val created = service.createStudySchedule(
                    title = title,
                    courseId = courseId,
                    startDate = startDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    repeatWeekly = repeatWeekly,
                    daysOfWeek = daysOfWeek,
                    untilDate = untilDate,
                    skipConflictingDates = skipConflictingDates,
                )
                onSuccess(created)
                val msg = if (created.size == 1) "Horário de estudo adicionado" else "${created.size} horários de estudo adicionados"
                _feedback.emit(CalendarFeedback.Message(msg))
            } catch (e: DomainException) {
                val conflicts = (e.error as? DomainError.Conflict)?.conflicts.orEmpty()
                onError(e.message ?: "Verifique os dados informados.", conflicts)
            }
        }
    }

    fun updateStudyEvent(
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
        skipConflictingDates: Boolean,
        onSuccess: () -> Unit,
        onError: (message: String, conflicts: List<ScheduleConflict>) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                service.updateStudyEvent(
                    eventId = eventId,
                    scope = scope,
                    title = title,
                    courseId = courseId,
                    date = date,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    status = status,
                    repeatWeekly = repeatWeekly,
                    daysOfWeek = daysOfWeek,
                    untilDate = untilDate,
                    skipConflictingDates = skipConflictingDates,
                )
                onSuccess()
                val msg = if (scope == RecurrenceEditScope.ENTIRE_SERIES) "Série atualizada" else "Horário atualizado"
                _feedback.emit(CalendarFeedback.Message(msg))
            } catch (e: DomainException) {
                val conflicts = (e.error as? DomainError.Conflict)?.conflicts.orEmpty()
                onError(e.message ?: "Verifique os dados informados.", conflicts)
            }
        }
    }

    fun deleteStudyEvent(eventId: Long, scope: RecurrenceEditScope) {
        viewModelScope.launch {
            val snapshots = service.deleteStudyEvent(eventId, scope)
            if (snapshots.isNotEmpty()) {
                val msg = if (snapshots.size == 1) "Horário de estudo removido" else "${snapshots.size} horários removidos"
                _feedback.emit(CalendarFeedback.EventsDeleted(snapshots, msg))
            }
        }
    }

    fun restoreEvents(snapshots: List<AcademicEvent>) {
        viewModelScope.launch {
            runCatching { service.restoreEvents(snapshots) }
            _feedback.emit(CalendarFeedback.Message("Registro restaurado"))
        }
    }
}
