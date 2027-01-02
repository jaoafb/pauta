package app.pauta.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.IndicatorOverview
import app.pauta.domain.model.SemesterHistorySummary
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.service.AcademicService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val selectedIndicator: AcademicIndicatorType = AcademicIndicatorType.MC,
    val overview: IndicatorOverview? = null,
    val completedTerms: List<SemesterHistorySummary> = emptyList(),
)

class HistoryViewModel(
    repository: PautaRepository,
    private val service: AcademicService? = null,
) : ViewModel() {

    private val selectedIndicator = MutableStateFlow(AcademicIndicatorType.MC)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeTerms(),
        repository.observeCourses(),
        repository.observeIndicatorSnapshots(),
        selectedIndicator,
    ) { terms, courses, snapshots, type ->
        val completed = terms
            .filter { it.status == TermStatus.COMPLETED }
            .sortedByDescending { it.code }
            .map { term ->
                val termCourses = courses.filter { it.termId == term.id }
                SemesterHistorySummary(
                    term = term,
                    courses = termCourses,
                    courseCount = termCourses.size,
                    average = AcademicCalculator.calculateSemesterAverage(termCourses),
                )
            }
        val overview = AcademicCalculator.buildIndicatorOverview(
            type = type,
            completedSummaries = completed,
            snapshots = snapshots,
        )
        HistoryUiState(
            selectedIndicator = type,
            overview = overview,
            completedTerms = completed,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = HistoryUiState(),
    )

    fun selectIndicator(type: AcademicIndicatorType) {
        selectedIndicator.value = type
    }

    fun reopenSemester(termId: Long, onDone: () -> Unit) {
        val svc = service ?: return
        viewModelScope.launch {
            runCatching { svc.reopenSemester(termId) }
            onDone()
        }
    }
}
