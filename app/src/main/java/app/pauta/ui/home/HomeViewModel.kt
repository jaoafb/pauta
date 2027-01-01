package app.pauta.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import app.pauta.domain.rules.StudyScheduleRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalTime

data class HomeUiState(
    val isLoading: Boolean = true,
    val agenda: HomeAgenda? = null,
    val hasBackupConfigured: Boolean = false,
)

class HomeViewModel(
    repository: PautaRepository,
    preferencesRepository: PreferencesRepository,
    currentDate: StateFlow<LocalDate>,
    currentTime: StateFlow<LocalTime>,
    private val officialTermBoundsLookup: (String) -> OfficialTermBounds? = { null },
) : ViewModel() {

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
    ) { meta, events, overrides ->
        InstitutionalData(meta, events, overrides)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        sources,
        institutional,
        currentDate,
        currentTime,
    ) { data, inst, today, nowTime ->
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
        HomeUiState(
            isLoading = false,
            agenda = agenda,
            hasBackupConfigured = data.prefs.lastBackupAt != null,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = HomeUiState(),
    )
}
