package app.pauta.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class RestoreJournalState {
    SAFETY_READY,
    REPLACING,
    COMMITTED,
}

@Serializable
data class RestoreJournal(
    val token: String,
    val state: RestoreJournalState,
    val safetySnapshotPath: String,
    val startedAt: String,
)

/** Persistência atômica (tmp + move) do journal de restauração (adaptado do Miolo 1.0.0). */
class RestoreJournalStore(private val paths: BackupWorkPaths) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(): RestoreJournal? {
        val file = paths.journalFile
        if (!file.isFile) return null
        return runCatching {
            json.decodeFromString<RestoreJournal>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun write(journal: RestoreJournal) {
        paths.ensureDirs()
        val tmp = File(paths.workRoot, "restore_journal.json.tmp")
        tmp.writeText(json.encodeToString(journal), Charsets.UTF_8)
        paths.moveReplacing(tmp, paths.journalFile)
    }

    fun clear() {
        paths.deleteRecursively(paths.journalFile)
    }
}
