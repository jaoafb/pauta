package app.pauta.di

import android.content.Context
import app.pauta.BuildConfig
import app.pauta.data.backup.BackupWorkPaths
import app.pauta.data.backup.PautaBackupService
import app.pauta.data.backup.StartupRecoveryGate
import app.pauta.data.importer.LocalPdfTextExtractor
import app.pauta.data.importer.PdfBoxAndroidTextExtractor
import app.pauta.data.institutional.InstitutionalCalendarSync
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.preferences.pautaPreferences
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.service.AcademicImportService
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.SystemTimeProvider
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/**
 * Injeção de dependências manual (padrão reaproveitado do Miolo 1.0.0).
 * Estritamente local/offline: zero clientes HTTP, zero câmera, zero serviços externos.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val time: TimeProvider = SystemTimeProvider()

    private val _currentDate = MutableStateFlow(time.today())
    val currentDate: StateFlow<LocalDate> = _currentDate.asStateFlow()

    private val _currentTime = MutableStateFlow(time.currentTime())
    val currentTime: StateFlow<LocalTime> = _currentTime.asStateFlow()

    /** Escopo compartilhado fora da main thread para manter fluxos Room vivos entre trocas de aba. */
    private val sharingScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    fun refreshClock() {
        _currentDate.value = time.today()
        _currentTime.value = time.currentTime()
    }

    private val backupPaths by lazy { BackupWorkPaths(filesDir = appContext.filesDir) }
    val recoveryGate = StartupRecoveryGate(File(appContext.filesDir, "backup_work/restore_journal.json"))

    private val database by lazy { PautaDatabase.build(appContext) }
    private val transactions by lazy { RoomTransactionRunner(database) }

    val repository: PautaRepository by lazy {
        RoomPautaRepository(
            db = database,
            recoveryGate = recoveryGate,
            sharingScope = sharingScope,
        )
    }

    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(appContext.pautaPreferences)
    }

    val institutionalCalendarSync by lazy {
        InstitutionalCalendarSync(
            repository = repository,
            time = time,
        )
    }

    init {
        sharingScope.launch(Dispatchers.IO) {
            runCatching { institutionalCalendarSync.ensureSynced() }
        }
    }

    val academicService by lazy {
        AcademicService(
            repository = repository,
            preferencesRepository = preferencesRepository,
            transactions = transactions,
            time = time,
            officialTermBoundsLookup = { code -> institutionalCalendarSync.officialBounds(code) },
        )
    }

    val pdfTextExtractor: LocalPdfTextExtractor by lazy {
        PdfBoxAndroidTextExtractor(appContext)
    }

    val academicImportService by lazy {
        AcademicImportService(
            repository = repository,
            preferencesRepository = preferencesRepository,
            transactions = transactions,
            time = time,
        )
    }

    val backupService by lazy {
        PautaBackupService(
            context = appContext,
            paths = backupPaths,
            repository = repository,
            preferencesRepository = preferencesRepository,
            transactions = transactions,
            time = time,
            appVersion = BuildConfig.VERSION_NAME,
        )
    }
}
