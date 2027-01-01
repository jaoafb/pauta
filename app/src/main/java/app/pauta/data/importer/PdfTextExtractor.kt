package app.pauta.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.pauta.domain.backup.Sha256
import app.pauta.domain.importer.AcademicImportException
import app.pauta.domain.importer.ImportFailureReason
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.coroutines.coroutineContext

data class ExtractedPdfContent(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val text: String,
    val pageCount: Int,
)

interface LocalPdfTextExtractor {
    suspend fun extractFromUri(uri: Uri): ExtractedPdfContent
    suspend fun extractFromBytes(bytes: ByteArray, fileName: String): ExtractedPdfContent
    fun resolveDisplayName(uri: Uri): String
}

/**
 * Extrator 100% local e offline de texto em PDF pesquisável usando `pdfbox-android`.
 * - Executa sempre fora da thread principal (`Dispatchers.IO`).
 * - Aplica limites defensivos de tamanho (12 MB) e páginas (60).
 * - Respeita cancelamento cooperativo de coroutines.
 * - Não realiza OCR, não envia dados à internet e não retém o PDF bruto em disco.
 */
class PdfBoxAndroidTextExtractor(
    private val context: Context?,
) : LocalPdfTextExtractor {

    companion object {
        const val MAX_FILE_SIZE_BYTES = 12L * 1024L * 1024L
        const val MAX_PAGES = 60
        private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // "%PDF-"
    }

    @Volatile
    private var initialized = false

    private fun ensurePdfBoxInitialized() {
        val ctx = context ?: return
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    runCatching { PDFBoxResourceLoader.init(ctx.applicationContext) }
                    initialized = true
                }
            }
        }
    }

    override fun resolveDisplayName(uri: Uri): String {
        val ctx = context ?: return uri.lastPathSegment ?: "documento.pdf"
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "documento.pdf"
    }

    override suspend fun extractFromUri(uri: Uri): ExtractedPdfContent = withContext(Dispatchers.IO) {
        val ctx = context ?: throw AcademicImportException(ImportFailureReason.CORRUPTED_OR_UNREADABLE)
        val fileName = resolveDisplayName(uri)
        val inputStream = ctx.contentResolver.openInputStream(uri)
            ?: throw AcademicImportException(ImportFailureReason.CORRUPTED_OR_UNREADABLE)
        val bytes = inputStream.use { readBoundedBytes(it) }
        extractFromBytes(bytes, fileName)
    }

    override suspend fun extractFromBytes(
        bytes: ByteArray,
        fileName: String,
    ): ExtractedPdfContent = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        if (bytes.isEmpty()) {
            throw AcademicImportException(ImportFailureReason.EMPTY_DOCUMENT)
        }
        if (bytes.size.toLong() > MAX_FILE_SIZE_BYTES) {
            throw AcademicImportException(ImportFailureReason.FILE_TOO_LARGE)
        }
        if (!startsWithPdfHeader(bytes)) {
            throw AcademicImportException(ImportFailureReason.CORRUPTED_OR_UNREADABLE)
        }

        ensurePdfBoxInitialized()
        val digest = Sha256.hex(bytes)

        val document = try {
            PDDocument.load(bytes)
        } catch (e: InvalidPasswordException) {
            throw AcademicImportException(ImportFailureReason.PASSWORD_PROTECTED, cause = e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw AcademicImportException(ImportFailureReason.CORRUPTED_OR_UNREADABLE, cause = e)
        }

        document.use { doc ->
            coroutineContext.ensureActive()
            if (doc.isEncrypted) {
                throw AcademicImportException(ImportFailureReason.PASSWORD_PROTECTED)
            }
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw AcademicImportException(ImportFailureReason.EMPTY_DOCUMENT)
            }
            if (totalPages > MAX_PAGES) {
                throw AcademicImportException(
                    ImportFailureReason.FILE_TOO_LARGE,
                    "O PDF excede o limite de $MAX_PAGES páginas suportado para leitura local.",
                )
            }

            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            val sb = StringBuilder()
            for (page in 1..totalPages) {
                coroutineContext.ensureActive()
                stripper.startPage = page
                stripper.endPage = page
                val pageText = try {
                    stripper.getText(doc)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw AcademicImportException(ImportFailureReason.CORRUPTED_OR_UNREADABLE, cause = e)
                }
                sb.append(pageText).append('\n')
            }

            val extracted = sb.toString().trim()
            if (extracted.isBlank() || extracted.count { it.isLetterOrDigit() } < 15) {
                throw AcademicImportException(ImportFailureReason.NO_SEARCHABLE_TEXT)
            }

            ExtractedPdfContent(
                fileName = fileName,
                sizeBytes = bytes.size.toLong(),
                sha256 = digest,
                text = extracted,
                pageCount = totalPages,
            )
        }
    }

    private suspend fun readBoundedBytes(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            coroutineContext.ensureActive()
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > MAX_FILE_SIZE_BYTES) {
                throw AcademicImportException(ImportFailureReason.FILE_TOO_LARGE)
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun startsWithPdfHeader(bytes: ByteArray): Boolean {
        val scanLimit = minOf(bytes.size - PDF_MAGIC.size, 1024)
        if (scanLimit < 0) return false
        for (offset in 0..scanLimit) {
            var match = true
            for (i in PDF_MAGIC.indices) {
                if (bytes[offset + i] != PDF_MAGIC[i]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}
