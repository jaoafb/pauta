package app.pauta

import android.app.Application
import app.pauta.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PautaApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Fast-path no cold start: só abre Room/BackupService se houver journal pendente.
        val gate = container.recoveryGate
        if (gate.tryBeginRecovery()) {
            appScope.launch {
                try {
                    container.backupService.recoverIfNeeded()
                } finally {
                    gate.markComplete()
                }
            }
        }
    }
}
