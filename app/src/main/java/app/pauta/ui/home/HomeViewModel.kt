package app.pauta.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.HomeAgenda
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.rules.RoutineGuardianAlert
import app.pauta.domain.rules.RoutineGuardianRules
import app.pauta.domain.rules.StudyScheduleRules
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

data class HomeUiState(
    val isLoading: Boolean = true,
    val agenda: HomeAgenda? = null,
    val guardianAlert: RoutineGuardianAlert? = null,
    val hasBackupConfigured: Boolean = false,
)

class HomeViewModel(
    repository: PautaRepository,
    preferencesRepository: PreferencesRepository,
    currentDate: StateFlow<LocalDate>,
    currentTime: StateFlow<LocalTime>,
    private val service: AcademicService? = null,
    private val officialTermBoundsLookup: (String) -> OfficialTermBounds? = { null },
) : ViewModel() {

    private val dismissedAlertKeys = MutableStateFlow<Set<String>>(emptySet())

    private data class HomeSources(
        val terms: List<app.pauta.domain.model.AcademicTerm>,
        val courses: List<app.pauta.domain.model.CourseOffering>,
        val schedules: List<app.pauta.domain.model.ClassSchedule>,
        val events: List<app.pauta.domain.model.AcademicEvent>,
        val prefs: app.pauta.domain.model.UserPreferences,
    )

    private data class InstitutionalData(
        val meta: InstitutionalCalendarMeta?,
        val events: List<InstitutionalCalendarEvent>,
        val overrides: List<ClassSessionOverride>,
        val absences: List<AbsenceRecord>,
        val dismissedKeys: Set<String>,
    )

    private val sources = combine(
        repository.observeTerms(),
        repository.observeCourses(),
        repository.observeAllSchedules(),
        repository.observeAllEvents(),
        preferencesRepository.observePreferences(),
    ) { terms, courses, schedules, events, prefs ->
        HomeSources(terms, courses, schedules, events, prefs)
    }

    private val institutional = combine(
        repository.observeInstitutionalMeta(),
        repository.observeInstitutionalEvents(),
        repository.observeAllClassOverrides(),
        repository.observeAllAbsences(),
        dismissedAlertKeys,
    ) { meta, events, overrides, absences, dismissed ->
        InstitutionalData(meta, events, overrides, absences, dismissed)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        sources,
        institutional,
        currentDate,
        currentTime,
    ) { data, inst, today, nowTime ->
        val activeTerm = data.terms.firstOrNull { it.id == data.prefs.activeTermId && it.status == TermStatus.ACTIVE }
            ?: data.terms.firstOrNull { it.status == TermStatus.ACTIVE }
        val activeCourses = if (activeTerm != null) {
            data.courses.filter { it.termId == activeTerm.id }
        } else {
            emptyList()
        }
        val campus = inst.meta?.campus ?: UfrnCampus.NATAL
        val campusEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(inst.events, campus)
        val officialBounds = activeTerm?.let { officialTermBoundsLookup(it.code) }

        val agenda = AgendaResolver.buildHomeAgenda(
            today = today,
            currentTime = nowTime,
            activeTermCode = activeTerm?.code,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
            activeTerm = activeTerm,
            officialTermBounds = officialBounds,
            institutionalEvents = campusEvents,
            classOverrides = inst.overrides,
        )
        val rawAlert = RoutineGuardianRules.evaluateTopAlert(
            enabled = data.prefs.studySuggestionsEnabled,
            today = today,
            currentTime = nowTime,
            activeTerm = activeTerm,
            activeCourses = activeCourses,
            schedules = data.schedules,
            classOverrides = inst.overrides,
            absences = inst.absences,
            events = data.events,
            institutionalEvents = campusEvents,
            officialBounds = officialBounds,
        )
        val visibleAlert = rawAlert?.takeUnless { it.key in inst.dismissedKeys }

        HomeUiState(
            isLoading = false,
            agenda = agenda,
            guardianAlert = visibleAlert,
            hasBackupConfigured = data.prefs.lastBackupAt != null,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = HomeUiState(),
    )

    fun dismissGuardianAlert(key: String) {
        dismissedAlertKeys.value = dismissedAlertKeys.value + key
    }

    fun scheduleSuggestedStudy(alert: RoutineGuardianAlert.StudyWindowForAssessment) {
        val svc = service ?: return
        viewModelScope.launch {
            runCatching {
                svc.createStudySchedule(
                    title = "Revisão · ${alert.assessmentTitle}",
                    courseId = alert.courseId,
                    startDate = alert.suggestedDate,
                    startTime = alert.startTime,
                    endTime = alert.endTime,
                    location = null,
                    repeatWeekly = false,
                    daysOfWeek = emptySet(),
                    untilDate = null,
                )
            }
            dismissGuardianAlert(alert.key)
        }
    }
}
