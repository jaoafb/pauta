package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.backup.BackupWorkPaths
import app.pauta.data.backup.PautaBackupService
import app.pauta.data.importer.PdfBoxAndroidTextExtractor
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.importer.AcademicImportException
import app.pauta.domain.importer.ImportFailureReason
import app.pauta.domain.importer.ImportRecordStatus
import app.pauta.domain.importer.ImportResolution
import app.pauta.domain.importer.SigaaUfrnParser
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.TransactionRunner
import app.pauta.domain.service.AcademicImportService
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class AcademicImportIntegrationTest {

    private lateinit var context: Context
    private lateinit var tempRoot: File
    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var prefs: DataStorePreferencesRepository
    private lateinit var tx: RoomTransactionRunner
    private lateinit var academicService: AcademicService
    private lateinit var importService: AcademicImportService
    private lateinit var backupService: PautaBackupService
    private lateinit var extractor: PdfBoxAndroidTextExtractor

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-01-01T12:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 1, 1)
        override fun currentTime(): LocalTime = LocalTime.of(10, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        runCatching { PDFBoxResourceLoader.init(context) }
        tempRoot = Files.createTempDirectory("pauta_import_test").toFile()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        val ds = PreferenceDataStoreFactory.create { File(tempRoot, "prefs.preferences_pb") }
        prefs = DataStorePreferencesRepository(ds)
        tx = RoomTransactionRunner(db)
        academicService = AcademicService(repository, prefs, tx, fakeTime)
        importService = AcademicImportService(repository, prefs, tx, fakeTime)
        backupService = PautaBackupService(
            context = null,
            paths = BackupWorkPaths(tempRoot),
            repository = repository,
            preferencesRepository = prefs,
            transactions = tx,
            time = fakeTime,
            appVersion = "2.0.0",
        )
        extractor = PdfBoxAndroidTextExtractor(context)
    }

    @After
    fun tearDown() {
        db.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun pdfExtractorHandlesValidEncryptedScannedCorruptAndOversizedPdfs() = runTest {
        // 1. PDF pesquisável real gerado em memória
        val validPdf = createSyntheticPdfBytes(
            listOf(
                "UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE",
                "SIGAA - ATESTADO DE MATRICULA",
                "Periodo Letivo: 2027.1",
                "DIR0201 - DIREITO CIVIL II | Turma 01 | 60h | 24M12",
            ),
        )
        val extracted = extractor.extractFromBytes(validPdf, "atestado.pdf")
        assertTrue(extracted.text.contains("DIR0201"))
        assertEquals(1, extracted.pageCount)

        // 2. PDF protegido por senha
        val encryptedPdf = createSyntheticPdfBytes(listOf("Texto secreto"), password = "segredo")
        try {
            extractor.extractFromBytes(encryptedPdf, "protegido.pdf")
            fail("Deveria rejeitar PDF protegido por senha")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.PASSWORD_PROTECTED, e.reason)
        }

        // 3. PDF escaneado / página em branco sem texto pesquisável
        val scannedPdf = createSyntheticPdfBytes(emptyList())
        try {
            extractor.extractFromBytes(scannedPdf, "escaneado.pdf")
            fail("Deveria rejeitar PDF sem texto pesquisável")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.NO_SEARCHABLE_TEXT, e.reason)
        }

        // 4. Bytes vazios e corrompidos
        try {
            extractor.extractFromBytes(ByteArray(0), "vazio.pdf")
            fail("Deveria rejeitar arquivo vazio")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.EMPTY_DOCUMENT, e.reason)
        }

        try {
            extractor.extractFromBytes("nao sou um pdf".toByteArray(), "corrompido.pdf")
            fail("Deveria rejeitar arquivo corrompido")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.CORRUPTED_OR_UNREADABLE, e.reason)
        }

        // 5. Arquivo acima do limite de 12 MB
        val huge = ByteArray(12 * 1024 * 1024 + 64)
        try {
            extractor.extractFromBytes(huge, "enorme.pdf")
            fail("Deveria rejeitar arquivo > 12 MB")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.FILE_TOO_LARGE, e.reason)
        }
    }

    @Test
    fun historicalImportPreservesManualDataHandlesDivergencesIsIdempotentAndRoundTripsBackup() = runTest {
        // Cria semestre ativo manual 2027.1 + semestre concluído 2026.2 com disciplina manual
        val activeTermId = repository.insertTerm(
            AcademicTerm(code = "2027.1", status = TermStatus.ACTIVE, createdAt = fakeTime.now(), updatedAt = fakeTime.now()),
        )
        prefs.setActiveTermId(activeTermId)
        val pastTermId = repository.insertTerm(
            AcademicTerm(code = "2026.2", status = TermStatus.COMPLETED, createdAt = fakeTime.now(), updatedAt = fakeTime.now()),
        )
        val existingCourseId = repository.insertCourse(
            CourseOffering(
                termId = pastTermId,
                name = "DIREITO CIVIL I",
                code = "DIR0101",
                workloadHours = 60,
                professorName = "Docente Manual",
                status = CourseStatus.APPROVED,
                finalGrade = BigDecimal("9.2"),
                origin = DataOrigin.MANUAL,
                createdAt = fakeTime.now(),
                updatedAt = fakeTime.now(),
            ),
        )
        academicService.registerAbsence(existingCourseId, LocalDate.of(2026, 9, 10), 2)

        val historicoText = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SIGAA - HISTÓRICO ESCOLAR
            MC: 8,95   MCN: 510,20
            2026.2
            DIR0101 DIREITO CIVIL I 60h 9,3 APR
            DIR0102 DIREITO CONSTITUCIONAL I 60h 9,1 APR
            DIR0199 INVALIDA 60h 15,0 APR
        """.trimIndent()
        val parsed = SigaaUfrnParser.parse(historicoText, "historico.pdf", "hash1")

        // 1. Plano inicial: DIR0101 divergente com padrão conservador KEEP_EXISTING
        val plan1 = importService.buildPlan(parsed)
        assertEquals(1, plan1.newCount)
        assertEquals(1, plan1.divergentCount)
        assertEquals(1, plan1.invalidCount)
        val divItem = plan1.courseItems.single { it.status == ImportRecordStatus.DIVERGENT }
        assertEquals(ImportResolution.KEEP_EXISTING, divItem.resolution)

        val summary1 = importService.commitPlan(plan1)
        assertEquals(1, summary1.importedCount)
        assertEquals(0, summary1.updatedCount)
        assertEquals(1, summary1.preservedDivergencesCount)
        assertEquals(2, summary1.indicatorsSavedCount)
        // Nota manual preservada (9.2), semestre ativo 2027.1 preservado!
        assertEquals(BigDecimal("9.2"), repository.getCourse(existingCourseId)!!.finalGrade)
        assertEquals(activeTermId, prefs.getPreferences().activeTermId)

        // 2. Reimporta escolhendo USE_PDF para divergência: atualiza nota para 9.3 preservando docente e faltas
        val plan2 = importService.buildPlan(parsed)
        val div2 = plan2.courseItems.single { it.status == ImportRecordStatus.DIVERGENT }
        val resolvedPlan = plan2.copy(
            courseItems = plan2.courseItems.map {
                if (it.itemKey == div2.itemKey) it.copy(resolution = ImportResolution.USE_PDF) else it
            },
        )
        val summary2 = importService.commitPlan(resolvedPlan)
        assertEquals(0, summary2.importedCount)
        assertEquals(1, summary2.updatedCount)
        val updatedCourse = repository.getCourse(existingCourseId)!!
        assertEquals(BigDecimal("9.3"), updatedCourse.finalGrade)
        assertEquals("Docente Manual", updatedCourse.professorName)
        assertEquals(1, repository.getAllAbsences().size)

        // 3. Reimportação idempotente: todos os válidos são IDENTICAL
        val plan3 = importService.buildPlan(parsed)
        assertEquals(0, plan3.newCount)
        assertEquals(0, plan3.divergentCount)
        assertEquals(2, plan3.identicalCount)

        // 4. Backup v3 round-trip preserva cursos importados e indicadores oficiais
        val backupFile = File(tempRoot, "post-import-v3.json")
        backupService.exportToFile(backupFile)
        val prep = backupService.inspectFromFile(backupFile)
        assertEquals(3, prep.preview.schemaVersion)
        backupService.restorePrepared(prep.token, createSafetyBackupFirst = false)
        assertEquals(2, repository.getAllCourses().size)
        assertEquals(2, repository.getAllIndicatorSnapshots().size)
    }

    @Test
    fun atestadoImportSupportsDifferentTurmaDoesNotInventGradesAndFailsAtomically() = runTest {
        val atestadoText = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SIGAA - ATESTADO DE MATRÍCULA
            Período Letivo: 2027.1
            DIR0201 - DIREITO CIVIL II | Turma 01 | 60h | 24M12
            DIR0201 - DIREITO CIVIL II | Turma 02 | 60h | 35T34
        """.trimIndent()
        val parsed = SigaaUfrnParser.parse(atestadoText, "atestado.pdf", "hash2")
        val plan = importService.buildPlan(parsed)
        assertEquals(2, plan.newCount)

        // Simula falha atômica na transação: nada deve ser persistido
        val failingTx = object : TransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T {
                throw IllegalStateException("Falha simulada de disco")
            }
        }
        val failingService = AcademicImportService(repository, prefs, failingTx, fakeTime)
        try {
            failingService.commitPlan(plan)
            fail("Deveria lançar AcademicImportException(WRITE_FAILED)")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.WRITE_FAILED, e.reason)
        }
        assertEquals(0, repository.getAllCourses().size)

        // Agora executa normalmente
        val summary = importService.commitPlan(plan)
        assertEquals(2, summary.importedCount)
        val courses = repository.getAllCourses()
        assertEquals(2, courses.size)
        assertTrue(courses.all { it.finalGrade == null })
        assertEquals(4, repository.getAllSchedules().size)
    }

    private fun createSyntheticPdfBytes(lines: List<String>, password: String? = null): ByteArray {
        val doc = PDDocument()
        try {
            val page = PDPage()
            doc.addPage(page)
            if (lines.isNotEmpty()) {
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 11f)
                    cs.newLineAtOffset(40f, 740f)
                    for (line in lines) {
                        cs.showText(line)
                        cs.newLineAtOffset(0f, -16f)
                    }
                    cs.endText()
                }
            }
            if (password != null) {
                val policy = StandardProtectionPolicy(password, password, AccessPermission())
                policy.encryptionKeyLength = 128
                doc.protect(policy)
            }
            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }
}
