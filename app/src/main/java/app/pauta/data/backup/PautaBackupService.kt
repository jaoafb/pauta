package app.pauta.data.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.pauta.domain.backup.BackupError
import app.pauta.domain.backup.BackupException
import app.pauta.domain.backup.BackupPreview
import app.pauta.domain.backup.BackupSnapshot
import app.pauta.domain.backup.PautaBackupCodec
import app.pauta.domain.backup.PautaBackupFormat
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.repository.TransactionRunner
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PreparedPautaRestore(
    val token: String,
    val preview: BackupPreview,
)

data class RestoreOutcome(
    val preview: BackupPreview,
    val safetyBackupPreserved: Boolean,
)

/**
 * Serviço de backup/restauração local do pauta 2.0 (adaptado da arquitetura transacional
 * e com journal/rollback do Miolo 1.0.0, sem compartilhamento de arquivos ou formato).
 */
class PautaBackupService(
    private val context: Context?,
    private val paths: BackupWorkPaths,
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val transactions: TransactionRunner,
    private val time: TimeProvider,
    private val appVersion: String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val journalStore = RestoreJournalStore(paths)
    private val mutex = Mutex()
    private val preparedCache = ConcurrentHashMap<String, Pair<BackupPreview, BackupSnapshot>>()

    suspend fun exportToFile(targetFile: File): BackupSnapshot = mutex.withLock {
        withContext(io) {
            recoverInternal()
            paths.ensureDirs()
            val token = UUID.randomUUID().toString()
            val tempFile = paths.exportTempFile(token)
            try {
                val snapshot = captureSnapshot()
                val encoded = PautaBackupCodec.encode(snapshot, appVersion)
                // Revalida antes de confirmar escrita.
                PautaBackupCodec.decodeAndValidate(encoded)
                tempFile.writeText(encoded, Charsets.UTF_8)
                paths.moveReplacing(tempFile, targetFile)
                preferencesRepository.recordBackupExport(snapshot.createdAt)
                snapshot
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw mapIoError(e)
            } finally {
                paths.deleteRecursively(tempFile)
            }
        }
    }

    suspend fun exportToSaf(destinationUri: Uri): BackupSnapshot = mutex.withLock {
        val ctx = checkNotNull(context) { "Context Android necessário para exportação via SAF." }
        withContext(io) {
            recoverInternal()
            paths.ensureDirs()
            val token = UUID.randomUUID().toString()
            val tempFile = paths.exportTempFile(token)
            try {
                val snapshot = captureSnapshot()
                val encoded = PautaBackupCodec.encode(snapshot, appVersion)
                PautaBackupCodec.decodeAndValidate(encoded)
                tempFile.writeText(encoded, Charsets.UTF_8)

                val out = ctx.contentResolver.openOutputStream(destinationUri, "wt")
                    ?: throw BackupException(BackupError.StorageFailed("Sem acesso de escrita ao destino."))
                out.use { stream ->
                    tempFile.inputStream().use { input ->
                        input.copyTo(stream)
                    }
                    stream.flush()
                }
                preferencesRepository.recordBackupExport(snapshot.createdAt)
                snapshot
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw mapIoError(e)
            } catch (e: SecurityException) {
                throw BackupException(BackupError.StorageFailed(e.message), e)
            } finally {
                paths.deleteRecursively(tempFile)
            }
        }
    }

    suspend fun inspectFromFile(sourceFile: File): PreparedPautaRestore = mutex.withLock {
        withContext(io) {
            try {
                if (!sourceFile.isFile) {
                    throw BackupException(BackupError.StorageFailed("Arquivo não encontrado."))
                }
                val raw = sourceFile.readText(Charsets.UTF_8)
                prepareFromRaw(raw, sourceFile.name)
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw mapIoError(e)
            }
        }
    }

    suspend fun inspectFromSaf(sourceUri: Uri): PreparedPautaRestore = mutex.withLock {
        val ctx = checkNotNull(context) { "Context Android necessário para leitura via SAF." }
        withContext(io) {
            try {
                val fileName = resolveDisplayName(ctx, sourceUri) ?: "backup.json"
                val input = ctx.contentResolver.openInputStream(sourceUri)
                    ?: throw BackupException(BackupError.StorageFailed("Não foi possível abrir o arquivo."))
                val raw = input.use { it.readBytes().toString(Charsets.UTF_8) }
                prepareFromRaw(raw, fileName)
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw mapIoError(e)
            } catch (e: SecurityException) {
                throw BackupException(BackupError.StorageFailed(e.message), e)
            }
        }
    }

    suspend fun restorePrepared(
        token: String,
        createSafetyBackupFirst: Boolean,
    ): RestoreOutcome = mutex.withLock {
        withContext(io) {
            val (preview, targetSnapshot) = preparedCache[token]
                ?: throw BackupException(BackupError.InvalidFormat)
            paths.ensureDirs()
            val safetyFile = paths.safetySnapshotFile(token)
            var safetyCreated = false

            if (createSafetyBackupFirst) {
                try {
                    val current = captureSnapshot()
                    val encoded = PautaBackupCodec.encode(current, appVersion)
                    PautaBackupCodec.decodeAndValidate(encoded)
                    safetyFile.writeText(encoded, Charsets.UTF_8)
                    safetyCreated = true
                } catch (e: Exception) {
                    paths.deleteRecursively(safetyFile)
                    throw BackupException(
                        BackupError.StorageFailed("Não foi possível criar o backup de segurança dos dados atuais."),
                        e,
                    )
                }
            }

            if (safetyCreated) {
                journalStore.write(
                    RestoreJournal(
                        token = token,
                        state = RestoreJournalState.SAFETY_READY,
                        safetySnapshotPath = safetyFile.absolutePath,
                        startedAt = time.now().toString(),
                    ),
                )
            }

            try {
                if (safetyCreated) {
                    journalStore.write(
                        RestoreJournal(
                            token = token,
                            state = RestoreJournalState.REPLACING,
                            safetySnapshotPath = safetyFile.absolutePath,
                            startedAt = time.now().toString(),
                        ),
                    )
                }
                applySnapshot(targetSnapshot)
                if (safetyCreated) {
                    journalStore.clear()
                }
                preparedCache.remove(token)
                RestoreOutcome(preview = preview, safetyBackupPreserved = safetyCreated)
            } catch (e: Exception) {
                if (safetyCreated && safetyFile.isFile) {
                    runCatching {
                        val rollback = PautaBackupCodec.decodeAndValidate(safetyFile.readText(Charsets.UTF_8))
                        applySnapshot(rollback)
                    }
                    journalStore.clear()
                }
                throw if (e is BackupException) e else BackupException(BackupError.StorageFailed(e.message), e)
            }
        }
    }

    fun discardPrepared(token: String) {
        preparedCache.remove(token)
    }

    suspend fun recoverIfNeeded(): Boolean = mutex.withLock {
        withContext(io) { recoverInternal() }
    }

    private suspend fun recoverInternal(): Boolean {
        val journal = journalStore.read() ?: return false
        val safetyFile = File(journal.safetySnapshotPath)
        if (journal.state == RestoreJournalState.REPLACING && safetyFile.isFile) {
            runCatching {
                val rollback = PautaBackupCodec.decodeAndValidate(safetyFile.readText(Charsets.UTF_8))
                applySnapshot(rollback)
            }
        }
        journalStore.clear()
        return true
    }

    private fun prepareFromRaw(raw: String, fileName: String): PreparedPautaRestore {
        val snapshot = PautaBackupCodec.decodeAndValidate(raw)
        val token = UUID.randomUUID().toString()
        val preview = BackupPreview(
            fileName = fileName,
            createdAt = snapshot.createdAt,
            schemaVersion = snapshot.schemaVersion,
            termCount = snapshot.terms.size,
            courseCount = snapshot.courses.size,
            eventCount = snapshot.events.size,
            absenceCount = snapshot.absences.size,
        )
        preparedCache[token] = preview to snapshot
        return PreparedPautaRestore(token = token, preview = preview)
    }

    private suspend fun captureSnapshot(): BackupSnapshot = transactions.runInTransaction {
        BackupSnapshot(
            terms = repository.getAllTerms(),
            courses = repository.getAllCourses(),
            gradeUnits = repository.getAllGradeUnits(),
            schedules = repository.getAllSchedules(),
            absences = repository.getAllAbsences(),
            events = repository.getAllEvents(),
            indicators = repository.getAllIndicatorSnapshots(),
            preferences = preferencesRepository.getPreferences(),
            createdAt = time.now(),
            classOverrides = repository.getAllClassOverrides(),
        )
    }

    private suspend fun applySnapshot(snapshot: BackupSnapshot) {
        repository.replaceAllData(
            terms = snapshot.terms,
            courses = snapshot.courses,
            gradeUnits = snapshot.gradeUnits,
            schedules = snapshot.schedules,
            absences = snapshot.absences,
            events = snapshot.events,
            indicators = snapshot.indicators,
            classOverrides = snapshot.classOverrides,
        )
        preferencesRepository.replacePreferences(
            snapshot.preferences.copy(lastBackupAt = preferencesRepository.getPreferences().lastBackupAt),
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun mapIoError(e: IOException): BackupException {
        val msg = e.message.orEmpty().lowercase()
        return if ("enospc" in msg || "space" in msg || "espaço" in msg) {
            BackupException(BackupError.InsufficientSpace, e)
        } else {
            BackupException(BackupError.StorageFailed(e.message), e)
        }
    }
}
