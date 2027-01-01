package app.pauta.domain.service

import app.pauta.domain.importer.AcademicImportException
import app.pauta.domain.importer.AcademicImportPlan
import app.pauta.domain.importer.AcademicImportPlanner
import app.pauta.domain.importer.AcademicImportSummary
import app.pauta.domain.importer.ImportDocumentType
import app.pauta.domain.importer.ImportFailureReason
import app.pauta.domain.importer.ImportRecordStatus
import app.pauta.domain.importer.ImportResolution
import app.pauta.domain.importer.ParsedAcademicDocument
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.TermStatus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.PreferencesRepository
import app.pauta.domain.repository.TransactionRunner
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.CancellationException

/**
 * Orquestra o planejamento (somente leitura) e a gravação atômica transacional da importação
 * local de documentos acadêmicos do SIGAA/UFRN (Histórico Acadêmico e Atestado de Matrícula).
 *
 * Garantias:
 * - Nada é persistido durante a leitura/conferência.
 * - A gravação ocorre em transação atômica única; qualquer falha reverte tudo.
 * - Nunca substitui o semestre ativo silenciosamente quando já existem períodos no banco.
 * - Preserva registros manuais, faltas, notas por unidade, eventos e alterações de aula.
 */
class AcademicImportService(
    private val repository: PautaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val transactions: TransactionRunner,
    private val time: TimeProvider,
) {
    suspend fun buildPlan(parsed: ParsedAcademicDocument): AcademicImportPlan {
        val terms = repository.getAllTerms()
        val courses = repository.getAllCourses()
        val schedules = repository.getAllSchedules()
        val indicators = repository.getAllIndicatorSnapshots()
        return AcademicImportPlanner.buildPlan(
            document = parsed,
            existingTerms = terms,
            existingCourses = courses,
            existingSchedules = schedules,
            existingIndicators = indicators,
        )
    }

    suspend fun commitPlan(plan: AcademicImportPlan): AcademicImportSummary {
        val now = time.now()
        val today = time.today()
        return try {
            transactions.runInTransaction {
                val existingTerms = repository.getAllTerms()
                val hadAnyTermsBefore = existingTerms.isNotEmpty()
                val termByCode = existingTerms.associateBy { it.code.trim() }.toMutableMap()
                val prefs = preferencesRepository.getPreferences()

                var importedCount = 0
                var updatedCount = 0
                var ignoredCount = 0
                var preservedDivergences = 0
                var indicatorsSaved = 0
                var firstCreatedActiveTermId: Long? = null

                for (item in plan.courseItems) {
                    if (item.status == ImportRecordStatus.INVALID || item.status == ImportRecordStatus.IDENTICAL) {
                        ignoredCount++
                        continue
                    }
                    if (item.status == ImportRecordStatus.DIVERGENT && item.resolution != ImportResolution.USE_PDF) {
                        preservedDivergences++
                        ignoredCount++
                        continue
                    }
                    if (item.status == ImportRecordStatus.NEW && item.resolution != ImportResolution.USE_PDF) {
                        ignoredCount++
                        continue
                    }

                    val parsed = item.parsed
                    val term = termByCode[parsed.termCode] ?: run {
                        val isAllConcludedInTerm = plan.courseItems
                            .filter { it.parsed.termCode == parsed.termCode && it.status != ImportRecordStatus.INVALID }
                            .all { it.parsed.status != CourseStatus.IN_PROGRESS }
                        val termStatus = if (plan.document.type == ImportDocumentType.HISTORICO_ACADEMICO && isAllConcludedInTerm) {
                            TermStatus.COMPLETED
                        } else {
                            TermStatus.ACTIVE
                        }
                        val termId = repository.insertTerm(
                            AcademicTerm(
                                code = parsed.termCode,
                                status = termStatus,
                                origin = DataOrigin.IMPORTED_DOCUMENT,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        val created = AcademicTerm(
                            id = termId,
                            code = parsed.termCode,
                            status = termStatus,
                            origin = DataOrigin.IMPORTED_DOCUMENT,
                            createdAt = now,
                            updatedAt = now,
                        )
                        termByCode[parsed.termCode] = created
                        if (termStatus == TermStatus.ACTIVE && firstCreatedActiveTermId == null) {
                            firstCreatedActiveTermId = termId
                        }
                        created
                    }

                    if (item.status == ImportRecordStatus.NEW) {
                        val courseId = repository.insertCourse(
                            CourseOffering(
                                termId = term.id,
                                name = parsed.name,
                                code = parsed.code,
                                classGroup = parsed.classGroup,
                                workloadHours = parsed.workloadHours,
                                status = parsed.status,
                                finalGrade = if (plan.document.type == ImportDocumentType.HISTORICO_ACADEMICO) {
                                    parsed.finalGrade
                                } else {
                                    null
                                },
                                origin = DataOrigin.IMPORTED_DOCUMENT,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        // Unidades padrão (sem inventar notas por unidade)
                        val defaultUnits = (1..3).map { num ->
                            GradeUnit(
                                courseId = courseId,
                                unitNumber = num,
                                label = "Unidade $num",
                                weight = null,
                                score = null,
                                origin = DataOrigin.IMPORTED_DOCUMENT,
                                updatedAt = now,
                            )
                        }
                        repository.insertGradeUnits(defaultUnits)

                        // Horários apenas quando vierem de Atestado de Matrícula
                        if (plan.document.type == ImportDocumentType.ATESTADO_MATRICULA) {
                            for (slot in parsed.schedules) {
                                repository.insertSchedule(
                                    ClassSchedule(
                                        courseId = courseId,
                                        dayOfWeek = slot.dayOfWeek,
                                        startTime = slot.startTime,
                                        endTime = slot.endTime,
                                        location = slot.location,
                                        origin = DataOrigin.IMPORTED_DOCUMENT,
                                    ),
                                )
                            }
                        }
                        importedCount++
                    } else if (item.status == ImportRecordStatus.DIVERGENT && item.existingCourseId != null) {
                        val current = repository.getCourse(item.existingCourseId)
                        if (current != null) {
                            if (plan.document.type == ImportDocumentType.HISTORICO_ACADEMICO) {
                                repository.updateCourse(
                                    current.copy(
                                        code = parsed.code ?: current.code,
                                        workloadHours = parsed.workloadHours ?: current.workloadHours,
                                        status = parsed.status,
                                        finalGrade = parsed.finalGrade ?: current.finalGrade,
                                        updatedAt = now,
                                    ),
                                )
                            } else {
                                // Atestado nunca sobrescreve nota final
                                repository.updateCourse(
                                    current.copy(
                                        code = parsed.code ?: current.code,
                                        classGroup = parsed.classGroup ?: current.classGroup,
                                        workloadHours = parsed.workloadHours ?: current.workloadHours,
                                        updatedAt = now,
                                    ),
                                )
                                if (parsed.schedules.isNotEmpty()) {
                                    val existingScheds = repository.getSchedulesForCourse(current.id)
                                    val existingKeys = existingScheds.map { Triple(it.dayOfWeek, it.startTime, it.endTime) }.toSet()
                                    for (slot in parsed.schedules) {
                                        val key = Triple(slot.dayOfWeek, slot.startTime, slot.endTime)
                                        if (key !in existingKeys) {
                                            repository.insertSchedule(
                                                ClassSchedule(
                                                    courseId = current.id,
                                                    dayOfWeek = slot.dayOfWeek,
                                                    startTime = slot.startTime,
                                                    endTime = slot.endTime,
                                                    location = slot.location,
                                                    origin = DataOrigin.IMPORTED_DOCUMENT,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            updatedCount++
                        } else {
                            ignoredCount++
                        }
                    }
                }

                // Indicadores oficiais (somente quando identificados no histórico)
                for (ind in plan.indicatorItems) {
                    if (ind.resolution == ImportResolution.USE_PDF) {
                        repository.upsertOfficialIndicatorSnapshot(
                            IndicatorSnapshot(
                                termCode = ind.parsed.termCode,
                                referenceDate = today,
                                type = ind.parsed.type,
                                value = ind.parsed.value,
                                isOfficial = true,
                                origin = DataOrigin.IMPORTED_DOCUMENT,
                            ),
                        )
                        indicatorsSaved++
                    }
                }

                // Nunca troca o período ativo silenciosamente se o usuário já tinha períodos cadastrados
                if (!hadAnyTermsBefore && prefs.activeTermId == null && firstCreatedActiveTermId != null) {
                    preferencesRepository.setActiveTermId(firstCreatedActiveTermId)
                }

                AcademicImportSummary(
                    importedCount = importedCount,
                    updatedCount = updatedCount,
                    ignoredCount = ignoredCount,
                    preservedDivergencesCount = preservedDivergences,
                    indicatorsSavedCount = indicatorsSaved,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AcademicImportException) {
            throw e
        } catch (e: Throwable) {
            throw AcademicImportException(ImportFailureReason.WRITE_FAILED, cause = e)
        }
    }
}
