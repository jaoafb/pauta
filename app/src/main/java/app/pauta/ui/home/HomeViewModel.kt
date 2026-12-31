package app.pauta.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.model.HomeAgenda
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AgendaResolver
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
) : ViewModel() {

    private data class HomeSources(
        val terms: List<app.pauta.domain.model.AcademicTerm>,
        val courses: List<app.pauta.domain.model.CourseOffering>,
        val schedules: List<app.pauta.domain.model.ClassSchedule>,
        val events: List<app.pauta.domain.model.AcademicEvent>,
        val prefs: app.pauta.domain.model.UserPreferences,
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

    val uiState: StateFlow<HomeUiState> = combine(
        sources,
        currentDate,
        currentTime,
    ) { data, today, nowTime ->
        val activeTerm = data.terms.firstOrNull { it.id == data.prefs.activeTermId }
            ?: data.terms.firstOrNull { it.status == TermStatus.ACTIVE }
            ?: data.terms.firstOrNull()
        val activeCourses = if (activeTerm != null) {
            data.courses.filter { it.termId == activeTerm.id }
        } else {
            emptyList()
        }
        val agenda = AgendaResolver.buildHomeAgenda(
            today = today,
            currentTime = nowTime,
            activeTermCode = activeTerm?.code,
            activeTermCourses = activeCourses,
            schedules = data.schedules,
            events = data.events,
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
