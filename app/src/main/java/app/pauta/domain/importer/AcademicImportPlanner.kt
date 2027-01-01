package app.pauta.domain.importer

import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.IndicatorSnapshot
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Compara o documento parseado com os registros locais existentes e produz um plano revisável:
 * - Classifica cada registro em `NEW`, `IDENTICAL`, `DIVERGENT` ou `INVALID`.
 * - Nunca sobrescreve dados manuais por padrão (`DIVERGENT` inicia em `KEEP_EXISTING`).
 * - Identifica correspondências por chaves estáveis (`termCode + code [+ classGroup]`);
 *   correspondências sem código exigem revisão explícita.
 */
object AcademicImportPlanner {

    fun buildPlan(
        document: ParsedAcademicDocument,
        existingTerms: List<AcademicTerm>,
        existingCourses: List<CourseOffering>,
        existingSchedules: List<ClassSchedule>,
        existingIndicators: List<IndicatorSnapshot>,
    ): AcademicImportPlan {
        val termByCode = existingTerms.associateBy { it.code.trim() }
        val schedulesByCourse = existingSchedules.groupBy { it.courseId }

        val plannedCourses = document.courses.mapIndexed { idx, parsed ->
            val key = "${parsed.termCode}_${parsed.code ?: idx}_${SigaaUfrnParser.normalizeAsciiUpper(parsed.name)}"
            if (parsed.invalidReason != null) {
                return@mapIndexed PlannedCourseImport(
                    itemKey = key,
                    parsed = parsed,
                    status = ImportRecordStatus.INVALID,
                    divergenceLabel = parsed.invalidReason,
                    resolution = ImportResolution.SKIP,
                )
            }

            val existingTerm = termByCode[parsed.termCode]
            val termCourses = if (existingTerm != null) {
                existingCourses.filter { it.termId == existingTerm.id }
            } else {
                emptyList()
            }

            val match = findMatchingCourse(parsed, termCourses)
            if (match == null) {
                PlannedCourseImport(
                    itemKey = key,
                    parsed = parsed,
                    status = ImportRecordStatus.NEW,
                    existingTermId = existingTerm?.id,
                    pdfSummary = summarizeParsed(document.type, parsed),
                    resolution = ImportResolution.USE_PDF,
                )
            } else {
                val (existing, matchedByNameWithoutCode) = match
                val existingCourseSchedules = schedulesByCourse[existing.id].orEmpty()
                val diff = compareCourse(document.type, parsed, existing, existingCourseSchedules, matchedByNameWithoutCode)
                if (diff == null) {
                    PlannedCourseImport(
                        itemKey = key,
                        parsed = parsed,
                        status = ImportRecordStatus.IDENTICAL,
                        existingCourseId = existing.id,
                        existingTermId = existingTerm?.id,
                        existingSummary = summarizeExisting(document.type, existing, existingCourseSchedules),
                        pdfSummary = summarizeParsed(document.type, parsed),
                        resolution = ImportResolution.SKIP,
                    )
                } else {
                    PlannedCourseImport(
                        itemKey = key,
                        parsed = parsed,
                        status = ImportRecordStatus.DIVERGENT,
                        existingCourseId = existing.id,
                        existingTermId = existingTerm?.id,
                        existingSummary = diff.existingSummary,
                        pdfSummary = diff.pdfSummary,
                        divergenceLabel = diff.label,
                        resolution = ImportResolution.KEEP_EXISTING, // Padrão conservador não destrutivo
                    )
                }
            }
        }

        val plannedIndicators = document.indicators.map { parsed ->
            val existing = existingIndicators.firstOrNull {
                it.type == parsed.type && it.termCode == parsed.termCode && it.isOfficial
            }
            when {
                existing == null -> PlannedIndicatorImport(
                    parsed = parsed,
                    status = ImportRecordStatus.NEW,
                    existingValue = null,
                    resolution = ImportResolution.USE_PDF,
                )
                existing.value.compareTo(parsed.value) == 0 -> PlannedIndicatorImport(
                    parsed = parsed,
                    status = ImportRecordStatus.IDENTICAL,
                    existingValue = existing.value,
                    resolution = ImportResolution.SKIP,
                )
                else -> PlannedIndicatorImport(
                    parsed = parsed,
                    status = ImportRecordStatus.DIVERGENT,
                    existingValue = existing.value,
                    resolution = ImportResolution.KEEP_EXISTING,
                )
            }
        }

        return AcademicImportPlan(
            document = document,
            courseItems = plannedCourses,
            indicatorItems = plannedIndicators,
        )
    }

    private fun findMatchingCourse(
        parsed: ParsedCourseRecord,
        termCourses: List<CourseOffering>,
    ): Pair<CourseOffering, Boolean>? {
        val parsedCode = parsed.code?.trim()?.uppercase()
        if (!parsedCode.isNullOrEmpty()) {
            val codeMatches = termCourses.filter { it.code?.trim()?.uppercase() == parsedCode }
            if (codeMatches.isNotEmpty()) {
                val parsedGroup = parsed.classGroup?.trim()?.uppercase()
                if (!parsedGroup.isNullOrEmpty()) {
                    val exactGroup = codeMatches.firstOrNull { it.classGroup?.trim()?.uppercase() == parsedGroup }
                    if (exactGroup != null) return exactGroup to false
                    // Se existe outra turma com código igual mas turma explícita diferente, é oferta distinta!
                    val withoutGroup = codeMatches.firstOrNull { it.classGroup.isNullOrBlank() }
                    return withoutGroup?.let { it to false }
                }
                return codeMatches.first() to false
            }
        }

        val normName = SigaaUfrnParser.normalizeAsciiUpper(parsed.name)
        val nameMatch = termCourses.firstOrNull {
            SigaaUfrnParser.normalizeAsciiUpper(it.name) == normName
        } ?: return null

        val parsedGroup = parsed.classGroup?.trim()?.uppercase()
        val existingGroup = nameMatch.classGroup?.trim()?.uppercase()
        if (!parsedGroup.isNullOrEmpty() && !existingGroup.isNullOrEmpty() && parsedGroup != existingGroup) {
            return null
        }

        val lackedSharedCode = parsedCode.isNullOrEmpty() || nameMatch.code.isNullOrBlank()
        return nameMatch to lackedSharedCode
    }

    private data class DivergenceDetail(
        val label: String,
        val existingSummary: String,
        val pdfSummary: String,
    )

    private fun compareCourse(
        docType: ImportDocumentType,
        parsed: ParsedCourseRecord,
        existing: CourseOffering,
        existingSchedules: List<ClassSchedule>,
        matchedByNameWithoutCode: Boolean,
    ): DivergenceDetail? {
        if (docType == ImportDocumentType.HISTORICO_ACADEMICO) {
            val gradeChanged = parsed.finalGrade != null &&
                (existing.finalGrade == null || existing.finalGrade.compareTo(parsed.finalGrade) != 0)
            if (gradeChanged) {
                return DivergenceDetail(
                    label = "Média final",
                    existingSummary = existing.finalGrade?.let { "Manter registro atual · ${formatGrade(it)}" }
                        ?: "Manter registro atual · sem nota",
                    pdfSummary = "Usar nota do PDF · ${formatGrade(parsed.finalGrade!!)}",
                )
            }
            if (parsed.status != existing.status) {
                return DivergenceDetail(
                    label = "Situação",
                    existingSummary = "Manter registro atual · ${existing.status.name}",
                    pdfSummary = "Usar dado do PDF · ${parsed.status.name}",
                )
            }
            if (parsed.workloadHours != null && existing.workloadHours != null && parsed.workloadHours != existing.workloadHours) {
                return DivergenceDetail(
                    label = "Carga horária",
                    existingSummary = "Manter registro atual · ${existing.workloadHours}h",
                    pdfSummary = "Usar dado do PDF · ${parsed.workloadHours}h",
                )
            }
            if (matchedByNameWithoutCode && parsed.code != null && existing.code == null) {
                return DivergenceDetail(
                    label = "Correspondência sem código",
                    existingSummary = "Manter registro atual (sem código)",
                    pdfSummary = "Usar dado do PDF (${parsed.code})",
                )
            }
            return null
        } else {
            // ATESTADO_MATRICULA: compara horários e carga horária; nunca compara notas
            val existingSet = existingSchedules.map { Triple(it.dayOfWeek, it.startTime, it.endTime) }.toSet()
            val parsedSet = parsed.schedules.map { Triple(it.dayOfWeek, it.startTime, it.endTime) }.toSet()
            if (parsedSet.isNotEmpty() && existingSet != parsedSet) {
                return DivergenceDetail(
                    label = "Horários da turma",
                    existingSummary = if (existingSet.isEmpty()) "Manter registro atual (sem horários)" else "Manter horários atuais (${existingSet.size})",
                    pdfSummary = "Usar horários do PDF (${parsedSet.size})",
                )
            }
            if (parsed.workloadHours != null && existing.workloadHours != null && parsed.workloadHours != existing.workloadHours) {
                return DivergenceDetail(
                    label = "Carga horária",
                    existingSummary = "Manter registro atual · ${existing.workloadHours}h",
                    pdfSummary = "Usar dado do PDF · ${parsed.workloadHours}h",
                )
            }
            if (matchedByNameWithoutCode && parsed.code != null && existing.code == null) {
                return DivergenceDetail(
                    label = "Correspondência sem código",
                    existingSummary = "Manter registro atual (sem código)",
                    pdfSummary = "Usar dado do PDF (${parsed.code})",
                )
            }
            return null
        }
    }

    private fun summarizeParsed(docType: ImportDocumentType, parsed: ParsedCourseRecord): String =
        if (docType == ImportDocumentType.HISTORICO_ACADEMICO) {
            listOfNotNull(
                parsed.finalGrade?.let { formatGrade(it) },
                parsed.workloadHours?.let { "${it}h" },
            ).joinToString(" · ")
        } else {
            if (parsed.schedules.isNotEmpty()) {
                "${parsed.schedules.size} horário(s)"
            } else {
                parsed.workloadHours?.let { "${it}h" } ?: "Sem horários no PDF"
            }
        }

    private fun summarizeExisting(
        docType: ImportDocumentType,
        existing: CourseOffering,
        schedules: List<ClassSchedule>,
    ): String = if (docType == ImportDocumentType.HISTORICO_ACADEMICO) {
        existing.finalGrade?.let { formatGrade(it) } ?: "Sem nota"
    } else {
        if (schedules.isNotEmpty()) "${schedules.size} horário(s)" else "Sem horários"
    }

    private fun formatGrade(value: BigDecimal): String =
        value.setScale(1, RoundingMode.HALF_UP).toPlainString().replace('.', ',')
}
