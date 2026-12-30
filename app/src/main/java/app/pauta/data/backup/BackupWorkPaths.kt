package app.pauta.data.backup

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Organização de diretórios internos para backup/restauração (adaptado do Miolo 1.0.0,
 * sem pasta de capas).
 */
class BackupWorkPaths(
    private val filesDir: File,
) {
    val workRoot: File get() = File(filesDir, "backup_work")
    val journalFile: File get() = File(workRoot, "restore_journal.json")

    fun ensureDirs() {
        workRoot.mkdirs()
    }

    fun exportTempFile(token: String): File = File(workRoot, "export_$token.json.tmp")
    fun safetySnapshotFile(token: String): File = File(workRoot, "safety_$token.json")
    fun stagingFile(token: String): File = File(workRoot, "staging_$token.json")

    fun moveReplacing(source: File, target: File) {
        if (target.exists()) {
            deleteRecursively(target)
        }
        target.parentFile?.mkdirs()
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            try {
                Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: IOException) {
                copyAndDelete(source, target)
            }
        } catch (_: IOException) {
            if (!source.renameTo(target)) {
                copyAndDelete(source, target)
            }
        }
    }

    private fun copyAndDelete(source: File, target: File) {
        source.copyTo(target, overwrite = true)
        deleteRecursively(source)
    }

    fun deleteRecursively(file: File?) {
        if (file == null || !file.exists()) return
        runCatching { file.deleteRecursively() }
    }
}
