package app.pauta.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.CalendarMonthGrid
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventType
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.service.AcademicService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

enum class CalendarMode { MONTH, WEEK }

data class CalendarWeekDayGroup(
    val date: LocalDate,
    val items: List<DayScheduleItem>,
)

data class CalendarUiState(
    val activeTermCode: String? = null,
    val mode: CalendarMode = CalendarMode.MONTH,
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val displayedMonth: YearMonth = YearMonth.now(),
    val monthGrid: CalendarMonthGrid? = null,
    val selectedDayItems: List<DayScheduleItem> = emptyList(),
    val weekGroups: List<CalendarWeekDayGroup> = emptyList(),
    val availableCourses: List<CourseOffering> = emptyList(),
)

class CalendarViewModel(
    repository: PautaRepository,
    preferencesRepository: PreferencesRepository,
    private val service: AcademicService,
    currentDateFlow: StateFlow<LocalDate>,
) : ViewModel() {

    private val mode = MutableStateFlow(CalendarMode.MONTH)
    private val selectedDate = MutableStateFlow(currentDateFlow.value)
    private val displayedMonth = MutableStateFlow(YearMonth.from(currentDateFlow.value))

    private data class CalendarData(
        val terms: List<app.pauta.domain.model.AcademicTerm>,
        val courses: List<CourseOffering>,
        val schedules: List<app.pauta.domain.model.ClassSchedule>,
        val events: List<app.pauta.domain.model.AcademicEvent>,
        val prefs: app.pauta.domain.model.UserPreferences,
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

    private val viewControls = combine(mode, selectedDate, displayedMonth, currentDateFlow) { m, s, ym, today ->
        Controls(m, s, ym, today)
    }

    private data class Controls(
        val mode: CalendarMode,
        val selectedDate: LocalDate,
        val displayedMonth: YearMonth,
        val today: LocalDate,
    )

    val uiState: StateFlow<CalendarUiState> = combine(dataFlow, viewControls) { data, ctrl ->
        val activeTerm = data.terms.firstOrNull { it.id == data.prefs.activeTermId }
            ?: data.terms.firstOrNull { it.status == TermStatus.ACTIVE }
            ?: data.terms.firstOrNull()
        val activeCourses = if (activeTerm != null) {
            data.courses.filter { it.termId == activeTerm.id }
        } else {
            emptyList()
        }
        val monthGrid = AgendaResolver.buildMonthGrid(
            month = ctrl.displayedMonth,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
        )
        val dayItems = AgendaResolver.buildDayItems(
            date = ctrl.selectedDate,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
        )
        val weekGroups = AgendaResolver.weekDatesFor(ctrl.selectedDate).map { date ->
            CalendarWeekDayGroup(
                date = date,
                items = AgendaResolver.buildDayItems(
                    date = date,
                    activeTermCourses = activeCourses,
                    schedules = data.schedules,
                    events = data.events,
                ),
            )
        }
        CalendarUiState(
            activeTermCode = activeTerm?.code,
            mode = ctrl.mode,
            today = ctrl.today,
            selectedDate = ctrl.selectedDate,
            displayedMonth = ctrl.displayedMonth,
            monthGrid = monthGrid,
            selectedDayItems = dayItems,
            weekGroups = weekGroups,
            availableCourses = activeCourses,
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

    fun createEvent(
        type: EventType,
        title: String,
        date: LocalDate,
        isAllDay: Boolean,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        courseId: Long?,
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
                    courseId = courseId,
                )
                onSuccess(createdId)
            } catch (e: DomainException) {
                onError(e.message ?: "Verifique os dados informados.")
            }
        }
    }
}
