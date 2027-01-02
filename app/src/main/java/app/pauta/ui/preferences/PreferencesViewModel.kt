package app.pauta.ui.preferences

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pauta.data.backup.PautaBackupService
import app.pauta.data.backup.PreparedPautaRestore
import app.pauta.domain.backup.BackupException
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.model.UserPreferences
import app.pauta.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class BackupOperationState {
    data object Idle : BackupOperationState()
    data object Working : BackupOperationState()
    data class ExportSuccess(val message: String) : BackupOperationState()
    data class ReadyToRestore(val prepared: PreparedPautaRestore) : BackupOperationState()
    data class RestoreSuccess(val message: String) : BackupOperationState()
    data class Failure(val message: String) : BackupOperationState()
}

data class PreferencesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val backupState: BackupOperationState = BackupOperationState.Idle,
)

class PreferencesViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val backupService: PautaBackupService,
) : ViewModel() {

    private val backupState = MutableStateFlow<BackupOperationState>(BackupOperationState.Idle)

    val uiState: StateFlow<PreferencesUiState> = combine(
        preferencesRepository.observePreferences(),
        backupState,
    ) { prefs, backup ->
        PreferencesUiState(preferences = prefs, backupState = backup)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PreferencesUiState(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setStudySuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStudySuggestionsEnabled(enabled) }
    }

    fun setReminderFlags(
        beforeClass: Boolean? = null,
        beforeEvaluation: Boolean? = null,
        institutionalMilestones: Boolean? = null,
        sundayDigest: Boolean? = null,
    ) {
        viewModelScope.launch {
            preferencesRepository.setReminderFlags(
                beforeClass = beforeClass,
                beforeEvaluation = beforeEvaluation,
                institutionalMilestones = institutionalMilestones,
                sundayDigest = sundayDigest,
            )
        }
    }

    fun exportBackup(uri: Uri) {
        backupState.value = BackupOperationState.Working
        viewModelScope.launch {
            try {
                val snapshot = backupService.exportToSaf(uri)
                backupState.value = BackupOperationState.ExportSuccess(
                    "Backup criado com ${snapshot.terms.size} semestre(s) e ${snapshot.courses.size} disciplina(s).",
                )
            } catch (e: BackupException) {
                backupState.value = BackupOperationState.Failure(e.message ?: "Falha ao criar backup.")
            } catch (e: Exception) {
                backupState.value = BackupOperationState.Failure("Não foi possível salvar o backup. Seus dados continuam intactos.")
            }
        }
    }

    fun inspectBackup(uri: Uri) {
        backupState.value = BackupOperationState.Working
        viewModelScope.launch {
            try {
                val prepared = backupService.inspectFromSaf(uri)
                backupState.value = BackupOperationState.ReadyToRestore(prepared)
            } catch (e: BackupException) {
                backupState.value = BackupOperationState.Failure(e.message ?: "Backup inválido ou incompatível.")
            } catch (e: Exception) {
                backupState.value = BackupOperationState.Failure("Não foi possível ler o arquivo selecionado.")
            }
        }
    }

    fun confirmRestore(token: String, createSafetyBackupFirst: Boolean) {
        backupState.value = BackupOperationState.Working
        viewModelScope.launch {
            try {
                val outcome = backupService.restorePrepared(token, createSafetyBackupFirst)
                val suffix = if (outcome.safetyBackupPreserved) {
                    " Backup anterior preservado."
                } else {
                    ""
                }
                backupState.value = BackupOperationState.RestoreSuccess(
                    "${outcome.preview.termCount} semestre(s) · ${outcome.preview.courseCount} disciplina(s).$suffix",
                )
            } catch (e: BackupException) {
                backupState.value = BackupOperationState.Failure(e.message ?: "Falha ao restaurar dados.")
            } catch (e: Exception) {
                backupState.value = BackupOperationState.Failure("Não foi possível restaurar o backup. Seus dados atuais foram mantidos.")
            }
        }
    }

    fun cancelPendingRestore(token: String) {
        backupService.discardPrepared(token)
        backupState.value = BackupOperationState.Idle
    }

    fun clearBackupMessage() {
        backupState.value = BackupOperationState.Idle
    }
}
