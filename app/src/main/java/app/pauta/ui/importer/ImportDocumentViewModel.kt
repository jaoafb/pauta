package app.pauta.ui.importer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.data.importer.LocalPdfTextExtractor
import app.pauta.domain.importer.AcademicImportException
import app.pauta.domain.importer.AcademicImportPlan
import app.pauta.domain.importer.AcademicImportSummary
import app.pauta.domain.importer.ImportDocumentType
import app.pauta.domain.importer.ImportFailureReason
import app.pauta.domain.importer.ImportRecordStatus
import app.pauta.domain.importer.ImportResolution
import app.pauta.domain.importer.SigaaUfrnParser
import app.pauta.domain.service.AcademicImportService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ImportUiState {
    data object SelectPdf : ImportUiState()

    data class FileSelected(
        val uri: Uri,
        val fileName: String,
    ) : ImportUiState()

    data class Reading(
        val uri: Uri,
        val fileName: String,
    ) : ImportUiState()

    data class ReviewSummary(
        val plan: AcademicImportPlan,
        val isCommitting: Boolean = false,
    ) : ImportUiState()

    data class ReviewRecords(
        val plan: AcademicImportPlan,
        val expandedTerms: Set<String>,
    ) : ImportUiState()

    data class Completed(
        val summary: AcademicImportSummary,
        val documentType: ImportDocumentType,
    ) : ImportUiState()

    data class Error(
        val fileName: String?,
        val reason: ImportFailureReason,
        val message: String,
    ) : ImportUiState()
}

class ImportDocumentViewModel(
    private val extractor: LocalPdfTextExtractor,
    private val importService: AcademicImportService,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ImportUiState>(ImportUiState.SelectPdf)
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun onFilePicked(uri: Uri) {
        activeJob?.cancel()
        val displayName = extractor.resolveDisplayName(uri)
        _uiState.value = ImportUiState.FileSelected(uri = uri, fileName = displayName)
    }

    fun startReadingSelectedFile() {
        val current = _uiState.value as? ImportUiState.FileSelected ?: return
        activeJob?.cancel()
        _uiState.value = ImportUiState.Reading(uri = current.uri, fileName = current.fileName)

        activeJob = viewModelScope.launch {
            try {
                val extracted = extractor.extractFromUri(current.uri)
                val parsed = withContext(Dispatchers.Default) {
                    SigaaUfrnParser.parse(
                        rawText = extracted.text,
                        fileName = extracted.fileName,
                        documentSha256 = extracted.sha256,
                    )
                }
                val plan = withContext(Dispatchers.IO) {
                    importService.buildPlan(parsed)
                }
                _uiState.value = ImportUiState.ReviewSummary(plan = plan)
            } catch (_: CancellationException) {
                if (_uiState.value is ImportUiState.Reading) {
                    _uiState.value = ImportUiState.FileSelected(uri = current.uri, fileName = current.fileName)
                }
            } catch (e: AcademicImportException) {
                _uiState.value = ImportUiState.Error(
                    fileName = current.fileName,
                    reason = e.reason,
                    message = e.message,
                )
            } catch (e: Throwable) {
                _uiState.value = ImportUiState.Error(
                    fileName = current.fileName,
                    reason = ImportFailureReason.CORRUPTED_OR_UNREADABLE,
                    message = ImportFailureReason.CORRUPTED_OR_UNREADABLE.defaultMessage,
                )
            }
        }
    }

    fun cancelReading() {
        activeJob?.cancel()
        activeJob = null
        val current = _uiState.value
        if (current is ImportUiState.Reading) {
            _uiState.value = ImportUiState.FileSelected(uri = current.uri, fileName = current.fileName)
        }
    }

    fun setCourseResolution(itemKey: String, resolution: ImportResolution) {
        when (val state = _uiState.value) {
            is ImportUiState.ReviewSummary -> {
                if (state.isCommitting) return
                _uiState.value = state.copy(plan = updateCourseResolution(state.plan, itemKey, resolution))
            }
            is ImportUiState.ReviewRecords -> {
                _uiState.value = state.copy(plan = updateCourseResolution(state.plan, itemKey, resolution))
            }
            else -> Unit
        }
    }

    fun openRecordsReview() {
        val state = _uiState.value as? ImportUiState.ReviewSummary ?: return
        if (state.isCommitting) return
        val firstTerm = state.plan.termCodes.firstOrNull()?.let(::setOf).orEmpty()
        _uiState.value = ImportUiState.ReviewRecords(
            plan = state.plan,
            expandedTerms = firstTerm,
        )
    }

    fun toggleTermExpanded(termCode: String) {
        val state = _uiState.value as? ImportUiState.ReviewRecords ?: return
        val updated = if (termCode in state.expandedTerms) {
            state.expandedTerms - termCode
        } else {
            state.expandedTerms + termCode
        }
        _uiState.value = state.copy(expandedTerms = updated)
    }

    fun returnToSummary() {
        val state = _uiState.value as? ImportUiState.ReviewRecords ?: return
        _uiState.value = ImportUiState.ReviewSummary(plan = state.plan)
    }

    fun commitImport() {
        val state = _uiState.value as? ImportUiState.ReviewSummary ?: return
        if (state.isCommitting) return
        _uiState.value = state.copy(isCommitting = true)

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    importService.commitPlan(state.plan)
                }
                _uiState.value = ImportUiState.Completed(
                    summary = summary,
                    documentType = state.plan.document.type,
                )
            } catch (_: CancellationException) {
                _uiState.value = state.copy(isCommitting = false)
            } catch (e: AcademicImportException) {
                _uiState.value = ImportUiState.Error(
                    fileName = state.plan.document.fileName,
                    reason = e.reason,
                    message = e.message,
                )
            } catch (_: Throwable) {
                _uiState.value = ImportUiState.Error(
                    fileName = state.plan.document.fileName,
                    reason = ImportFailureReason.WRITE_FAILED,
                    message = ImportFailureReason.WRITE_FAILED.defaultMessage,
                )
            }
        }
    }

    fun resetToSelectPdf() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = ImportUiState.SelectPdf
    }

    private fun updateCourseResolution(
        plan: AcademicImportPlan,
        itemKey: String,
        resolution: ImportResolution,
    ): AcademicImportPlan {
        val updatedItems = plan.courseItems.map { item ->
            if (item.itemKey == itemKey && item.status != ImportRecordStatus.INVALID && item.status != ImportRecordStatus.IDENTICAL) {
                item.copy(resolution = resolution)
            } else {
                item
            }
        }
        return plan.copy(courseItems = updatedItems)
    }

    override fun onCleared() {
        activeJob?.cancel()
        super.onCleared()
    }
}
