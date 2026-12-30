package app.pauta.ui.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.domain.error.DomainException
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.rules.TermCodeValidator
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddCourseUiState(
    val name: String = "",
    val termCode: String = "",
    val workloadRaw: String = "",
    val nameError: String? = null,
    val termError: String? = null,
    val workloadError: String? = null,
    val generalError: String? = null,
    val isSaving: Boolean = false,
)

class AddCourseViewModel(
    private val service: AcademicService,
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddCourseUiState(termCode = TermCodeValidator.suggestedFor(time.today())),
    )
    val uiState: StateFlow<AddCourseUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val activeId = preferencesRepository.getPreferences().activeTermId
            val term = activeId?.let { repository.getTerm(it) }
            if (term != null) {
                _uiState.update { it.copy(termCode = term.code) }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null, generalError = null) }
    }

    fun onTermCodeChange(value: String) {
        _uiState.update { it.copy(termCode = value, termError = null, generalError = null) }
    }

    fun onWorkloadChange(value: String) {
        _uiState.update { it.copy(workloadRaw = value, workloadError = null, generalError = null) }
    }

    fun save(onCreated: (Long) -> Unit) {
        val current = _uiState.value
        if (current.isSaving) return

        var nameErr: String? = null
        var termErr: String? = null
        var workloadErr: String? = null

        if (current.name.trim().isEmpty()) {
            nameErr = "Informe o nome da disciplina."
        }
        if (!TermCodeValidator.isValid(current.termCode)) {
            termErr = "Use o formato AAAA.P (ex.: 2027.1)."
        }
        val workload = current.workloadRaw.trim().takeIf { it.isNotEmpty() }?.let { raw ->
            raw.toIntOrNull()?.takeIf { it > 0 } ?: run {
                workloadErr = "Informe um número inteiro de horas maior que zero."
                null
            }
        }

        if (nameErr != null || termErr != null || workloadErr != null) {
            _uiState.update {
                it.copy(nameError = nameErr, termError = termErr, workloadError = workloadErr)
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, generalError = null) }
        viewModelScope.launch {
            try {
                val id = service.createCourse(
                    name = current.name,
                    termCode = current.termCode,
                    workloadHours = workload,
                )
                onCreated(id)
            } catch (e: DomainException) {
                _uiState.update { it.copy(isSaving = false, generalError = e.message) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, generalError = "Não foi possível salvar a disciplina.")
                }
            }
        }
    }
}
