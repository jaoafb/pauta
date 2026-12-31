package app.pauta.ui.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.model.AttendanceSummary
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.GradeSummary
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.TermCodeValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class CourseCardUiModel(
    val course: CourseOffering,
    val schedules: List<ClassSchedule>,
    val gradeSummary: GradeSummary,
    val attendance: AttendanceSummary,
)

data class CoursesUiState(
    val isLoading: Boolean = true,
    val activeTermCode: String = "",
    val courses: List<CourseCardUiModel> = emptyList(),
)

class CoursesViewModel(
    repository: PautaRepository,
    preferencesRepository: PreferencesRepository,
    currentDate: StateFlow<LocalDate>,
) : ViewModel() {

    private val baseData = combine(
        repository.observeTerms(),
        repository.observeCourses(),
        repository.observeAllGradeUnits(),
        repository.observeAllSchedules(),
        repository.observeAllAbsences(),
    ) { terms, courses, units, schedules, absences ->
        CourseBaseData(terms, courses, units, schedules, absences)
    }

    private data class CourseBaseData(
        val terms: List<app.pauta.domain.model.AcademicTerm>,
        val courses: List<CourseOffering>,
        val units: List<app.pauta.domain.model.GradeUnit>,
        val schedules: List<ClassSchedule>,
        val absences: List<app.pauta.domain.model.AbsenceRecord>,
    )

    val uiState: StateFlow<CoursesUiState> = combine(
        baseData,
        preferencesRepository.observePreferences(),
        currentDate,
    ) { data, prefs, today ->
        val activeTerm = data.terms.firstOrNull { it.id == prefs.activeTermId }
            ?: data.terms.firstOrNull { it.status == TermStatus.ACTIVE }
            ?: data.terms.firstOrNull()
        val termCode = activeTerm?.code ?: TermCodeValidator.suggestedFor(today)
        val filteredCourses = if (activeTerm != null) {
            data.courses.filter { it.termId == activeTerm.id }
        } else {
            emptyList()
        }
        val cards = filteredCourses.map { course ->
            val courseUnits = data.units.filter { it.courseId == course.id }
            val courseSchedules = data.schedules.filter { it.courseId == course.id }
            val courseAbsences = data.absences.filter { it.courseId == course.id }
            CourseCardUiModel(
                course = course,
                schedules = courseSchedules,
                gradeSummary = AcademicCalculator.calculateGradeSummary(courseUnits),
                attendance = AcademicCalculator.calculateAttendance(
                    workloadHours = course.workloadHours,
                    customLimit = course.customAbsenceLimit,
                    absences = courseAbsences,
                ),
            )
        }
        CoursesUiState(
            isLoading = false,
            activeTermCode = termCode,
            courses = cards,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000L),
        initialValue = CoursesUiState(),
    )
}
