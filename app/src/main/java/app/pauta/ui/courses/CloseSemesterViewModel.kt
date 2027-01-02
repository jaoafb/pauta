package app.pauta.ui.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.CourseClosingDecision
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import app.pauta.domain.rules.SemesterClosingRules
import app.pauta.domain.rules.SemesterClosingSummary
import app.pauta.domain.rules.TermCodeValidator
import app.pauta.domain.service.AcademicService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode

data class CourseClosingRowState(
    val course: CourseOffering,
    val status: CourseStatus,
    val gradeInput: String,
    val gradeError: String? = null,
    val attendanceExceeded: Boolean = false,
)

data class CloseSemesterUiState(
    val isLoading: Boolean = true,
    val term: AcademicTerm? = null,
    val rows: List<CourseClosingRowState> = emptyList(),
    val previouslyCompletedCourses: List<CourseOffering> = emptyList(),
    val openNextTerm: Boolean = true,
    val nextTermCode: String = "",
    val nextTermError: String? = null,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val completedSummary: SemesterClosingSummary? = null,
) {
    val projectedCourses: List<CourseOffering>
        get() = rows.map { row ->
            val parsedGrade = when (val res = GradeValidator.parseAndValidate(row.gradeInput, allowEmpty = true)) {
                is GradeParseResult.Valid -> res.score
                is GradeParseResult.Invalid -> null
            }
            row.course.copy(status = row.status, finalGrade = parsedGrade)
        }

    val projectedSemesterAverage: BigDecimal?
        get() = AcademicCalculator.calculateSemesterAverage(projectedCourses).average

    val projectedMc: BigDecimal?
        get() = AcademicCalculator.calculateMc(previouslyCompletedCourses + projectedCourses)
            ?.setScale(2, RoundingMode.HALF_UP)

    val approvedCount: Int get() = rows.count { it.status == CourseStatus.APPROVED }
    val failedCount: Int get() = rows.count { it.status == CourseStatus.FAILED }
    val otherCount: Int get() = rows.count { it.status != CourseStatus.APPROVED && it.status != CourseStatus.FAILED }
}

class CloseSemesterViewModel(
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val service: AcademicService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CloseSemesterUiState())
    val uiState: StateFlow<CloseSemesterUiState> = _uiState.asStateFlow()

    init {
        loadActiveTerm()
    }

    fun loadActiveTerm() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, formError = null) }
            val loaded = withContext(Dispatchers.IO) {
                val terms = repository.getAllTerms()
                val prefs = preferencesRepository.getPreferences()
                val activeTerm = terms.firstOrNull { it.id == prefs.activeTermId }
                    ?: terms.firstOrNull { it.status == TermStatus.ACTIVE }
                    ?: terms.firstOrNull()
                if (activeTerm == null) {
                    return@withContext CloseSemesterUiState(isLoading = false, term = null)
                }
                val allCourses = repository.getAllCourses()
                val termCourses = allCourses.filter { it.termId == activeTerm.id }
                val completedTermIds = terms
                    .filter { it.status == TermStatus.COMPLETED && it.id != activeTerm.id }
                    .map { it.id }
                    .toSet()
                val priorCompleted = allCourses.filter { it.termId in completedTermIds }

                val allUnits = repository.getAllGradeUnits()
                val allAbsences = repository.getAllAbsences()

                val rows = termCourses.map { course ->
                    val units = allUnits.filter { it.courseId == course.id }
                    val absences = allAbsences.filter { it.courseId == course.id }
                    val gradeSummary = AcademicCalculator.calculateGradeSummary(units)
                    val attendance = AcademicCalculator.calculateAttendance(
                        workloadHours = course.workloadHours,
                        customLimit = course.customAbsenceLimit,
                        absences = absences,
                    )
                    val draft = SemesterClosingRules.buildDraftForCourse(course, gradeSummary, attendance)
                    val initialGradeText = draft.suggestedFinalGrade
                        ?.setScale(1, RoundingMode.HALF_UP)
                        ?.toPlainString()
                        ?.replace('.', ',')
                        .orEmpty()
                    CourseClosingRowState(
                        course = course,
                        status = draft.suggestedStatus,
                        gradeInput = initialGradeText,
                        attendanceExceeded = draft.attendanceExceeded,
                    )
                }

                CloseSemesterUiState(
                    isLoading = false,
                    term = activeTerm,
                    rows = rows,
                    previouslyCompletedCourses = priorCompleted,
                    openNextTerm = true,
                    nextTermCode = SemesterClosingRules.suggestNextTermCode(activeTerm.code),
                )
            }
            _uiState.value = loaded
        }
    }

    fun updateCourseStatus(courseId: Long, status: CourseStatus) {
        _uiState.update { state ->
            state.copy(
                formError = null,
                rows = state.rows.map { row ->
                    if (row.course.id == courseId) {
                        val clearGrade = status == CourseStatus.WITHDRAWN || status == CourseStatus.CANCELED
                        row.copy(
                            status = status,
                            gradeInput = if (clearGrade) "" else row.gradeInput,
                            gradeError = null,
                        )
                    } else {
                        row
                    }
                },
            )
        }
    }

    fun updateCourseGrade(courseId: Long, raw: String) {
        val error = when (val res = GradeValidator.parseAndValidate(raw, allowEmpty = true)) {
            is GradeParseResult.Valid -> null
            is GradeParseResult.Invalid -> res.message
        }
        _uiState.update { state ->
            state.copy(
                formError = null,
                rows = state.rows.map { row ->
                    if (row.course.id == courseId) {
                        row.copy(gradeInput = raw, gradeError = error)
                    } else {
                        row
                    }
                },
            )
        }
    }

    fun setOpenNextTerm(enabled: Boolean) {
        _uiState.update { it.copy(openNextTerm = enabled, nextTermError = null, formError = null) }
    }

    fun updateNextTermCode(code: String) {
        val clean = code.trim()
        val err = if (clean.isNotEmpty() && !TermCodeValidator.isValid(clean)) {
            "Use o formato AAAA.P (ex.: 2027.1)."
        } else {
            null
        }
        _uiState.update { it.copy(nextTermCode = code, nextTermError = err, formError = null) }
    }

    fun confirmCloseSemester() {
        val state = _uiState.value
        val term = state.term ?: return
        if (state.isSaving) return

        val decisions = mutableListOf<CourseClosingDecision>()
        var hasRowError = false
        val validatedRows = state.rows.map { row ->
            when (val parsed = GradeValidator.parseAndValidate(row.gradeInput, allowEmpty = true)) {
                is GradeParseResult.Invalid -> {
                    hasRowError = true
                    row.copy(gradeError = parsed.message)
                }
                is GradeParseResult.Valid -> {
                    decisions.add(
                        CourseClosingDecision(
                            courseId = row.course.id,
                            finalStatus = row.status,
                            finalGrade = parsed.score,
                        ),
                    )
                    row.copy(gradeError = null)
                }
            }
        }
        if (hasRowError) {
            _uiState.update { it.copy(rows = validatedRows, formError = "Corrija as notas destacadas antes de encerrar.") }
            return
        }
        if (state.openNextTerm) {
            val cleanNext = state.nextTermCode.trim()
            if (!TermCodeValidator.isValid(cleanNext)) {
                _uiState.update { it.copy(nextTermError = "Informe o próximo semestre no formato AAAA.P (ex.: 2027.1).") }
                return
            }
            if (cleanNext == term.code) {
                _uiState.update { it.copy(nextTermError = "O próximo semestre deve ser diferente de ${term.code}.") }
                return
            }
        }

        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    service.closeSemester(
                        termId = term.id,
                        decisions = decisions,
                        openNextTerm = state.openNextTerm,
                        nextTermCode = state.nextTermCode.trim().takeIf { state.openNextTerm },
                    )
                }
                _uiState.update { it.copy(isSaving = false, completedSummary = summary) }
            } catch (e: DomainException) {
                _uiState.update { it.copy(isSaving = false, formError = e.message ?: "Não foi possível encerrar o semestre.") }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isSaving = false, formError = "Erro ao encerrar o semestre. Nenhum dado foi alterado.") }
            }
        }
    }
}
