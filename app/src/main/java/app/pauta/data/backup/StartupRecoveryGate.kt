package app.pauta.data.backup

import kotlinx.coroutines.CompletableDeferred
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Barreira leve de inicialização reaproveitada do Miolo 1.0.0.
 * No caminho comum (sem `restore_journal.json`), realiza apenas `File.isFile`
 * sem abrir Room, DataStore ou BackupService.
 */
class StartupRecoveryGate(private val journalFile: File) {
    private val needsRecovery: Boolean = journalFile.isFile
    private val started = AtomicBoolean(false)
    private val completed = CompletableDeferred<Unit>().apply {
        if (!needsRecovery) complete(Unit)
    }

    val isRecoveryPending: Boolean get() = needsRecovery && !completed.isCompleted

    fun tryBeginRecovery(): Boolean = needsRecovery && started.compareAndSet(false, true)

    fun markComplete() {
        completed.complete(Unit)
    }

    suspend fun awaitReady() {
        if (!completed.isCompleted) {
            completed.await()
        }
    }
}
