package app.pauta.domain.importer

import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.rules.TermCodeValidator
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

/**
 * Parser determinístico local (sem rede, sem OCR, sem IA) para documentos PDF pesquisáveis
 * emitidos pelo SIGAA/UFRN:
 * - Histórico Acadêmico (semestres, disciplinas, carga horária, nota final, situação e índices oficiais)
 * - Atestado de Matrícula (semestre, disciplinas, código, turma, carga horária e horários SIGAA)
 *
 * Regras estritas de honestidade:
 * - Atestado de matrícula NUNCA inventa notas.
 * - Histórico acadêmico NUNCA inventa horários, notas por unidade ou indicadores ausentes.
 */
object SigaaUfrnParser {

    private val termCodeRegex = Regex("""\b(20\d{2}\.[1-4])\b""")
    private val courseCodeRegex = Regex("""\b([A-Z]{2,5}\d{3,5})\b""")
    private val sigaaScheduleTokenRegex = Regex("""\b([2-7]+)([MTN])([1-6]+)\b""")
    private val workloadRegex = Regex("""\b(\d{2,3})\s*h?\b""", RegexOption.IGNORE_CASE)
    private val gluedDecimalRegex = Regex("""(\d{1,3}[.,]\d)(?=\d{1,2}[.,]\d)""")
    private val anyNumericColumnRegex = Regex("""^(\d{1,3}[.,]\d{1,2}%?|\d{1,3}%|\d{2,3}h?|T?\d{1,2}|--|-|—)$""", RegexOption.IGNORE_CASE)
    private val atestadoExcludedStatusRegex = Regex(
        """\b(INDEFERID[OA]|EXCLUID[OA]|DESISTENCIA|CANCELAD[OA]|TRANCAD[OA]|EM\s+ESPERA|NAO\s+MATRICULAD[OA])\b""",
        RegexOption.IGNORE_CASE,
    )
    private val legendStartSiglas = setOf(
        "APR", "APRN", "REP", "REPN", "REPF", "REPMF", "REPNF",
        "CANC", "DISP", "MATR", "TRANC", "INCORP", "INCORPORADO", "EQUIV", "CUMPRIDO",
    )
    private val indicatorLineRegex = Regex(
        """\b(IEAN|MCN|IEA|MC)\b\s*[:=\-]?\s*(\d{1,4}[.,]\d{1,4})""",
        RegexOption.IGNORE_CASE,
    )

    private val morningSlots = mapOf(
        1 to (LocalTime.of(7, 0) to LocalTime.of(7, 50)),
        2 to (LocalTime.of(7, 50) to LocalTime.of(8, 40)),
        3 to (LocalTime.of(8, 55) to LocalTime.of(9, 45)),
        4 to (LocalTime.of(9, 45) to LocalTime.of(10, 35)),
        5 to (LocalTime.of(10, 50) to LocalTime.of(11, 40)),
        6 to (LocalTime.of(11, 40) to LocalTime.of(12, 30)),
    )

    private val afternoonSlots = mapOf(
        1 to (LocalTime.of(13, 0) to LocalTime.of(13, 50)),
        2 to (LocalTime.of(13, 50) to LocalTime.of(14, 40)),
        3 to (LocalTime.of(14, 55) to LocalTime.of(15, 45)),
        4 to (LocalTime.of(15, 45) to LocalTime.of(16, 35)),
        5 to (LocalTime.of(16, 50) to LocalTime.of(17, 40)),
        6 to (LocalTime.of(17, 40) to LocalTime.of(18, 30)),
    )

    private val nightSlots = mapOf(
        1 to (LocalTime.of(18, 45) to LocalTime.of(19, 35)),
        2 to (LocalTime.of(19, 35) to LocalTime.of(20, 25)),
        3 to (LocalTime.of(20, 35) to LocalTime.of(21, 25)),
        4 to (LocalTime.of(21, 25) to LocalTime.of(22, 15)),
    )

    fun detectDocumentType(rawText: String): ImportDocumentType? {
        val norm = normalizeAsciiUpper(rawText)
        if (norm.length < 30) return null

        val hasUfrnOrSigaa = norm.contains("UFRN") ||
            norm.contains("UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE") ||
            norm.contains("SIGAA")

        val isAtestado = norm.contains("ATESTADO DE MATRICULA") ||
            (norm.contains("ATESTADO") && norm.contains("MATRICULA") && norm.contains("TURMA"))

        val isHistorico = norm.contains("HISTORICO ESCOLAR") ||
            norm.contains("HISTORICO ACADEMICO") ||
            (norm.contains("HISTORICO") && (
                norm.contains("COMPONENTES CURRICULARES") ||
                    norm.contains("INDICES ACADEMICOS") ||
                    norm.contains("MEDIA DE CONCLUSAO") ||
                    hasUfrnOrSigaa
                ))

        return when {
            isAtestado && (hasUfrnOrSigaa || norm.contains("COMPONENTES CURRICULARES") || sigaaScheduleTokenRegex.containsMatchIn(norm)) ->
                ImportDocumentType.ATESTADO_MATRICULA
            isHistorico ->
                ImportDocumentType.HISTORICO_ACADEMICO
            else -> null
        }
    }

    fun parse(
        rawText: String,
        fileName: String,
        documentSha256: String,
    ): ParsedAcademicDocument {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            throw AcademicImportException(ImportFailureReason.NO_SEARCHABLE_TEXT)
        }
        val docType = detectDocumentType(trimmed)
            ?: throw AcademicImportException(ImportFailureReason.UNSUPPORTED_FORMAT)

        return when (docType) {
            ImportDocumentType.ATESTADO_MATRICULA -> parseAtestado(trimmed, fileName, documentSha256)
            ImportDocumentType.HISTORICO_ACADEMICO -> parseHistorico(trimmed, fileName, documentSha256)
        }
    }

    /**
     * Converte expressões de horário do SIGAA/UFRN (ex.: `24M12`, `35T34`, `6N12`, `24M12 6M34`)
     * em blocos ordenados por dia e horário, agrupando horários contíguos do mesmo turno.
     */
    fun parseSigaaSchedule(raw: String, location: String? = null): List<ParsedScheduleSlot> {
        val upper = raw.uppercase(Locale.ROOT)
        val slots = mutableListOf<ParsedScheduleSlot>()
        for (match in sigaaScheduleTokenRegex.findAll(upper)) {
            val daysPart = match.groupValues[1]
            val shift = match.groupValues[2].first()
            val periodsPart = match.groupValues[3]

            val table = when (shift) {
                'M' -> morningSlots
                'T' -> afternoonSlots
                'N' -> nightSlots
                else -> continue
            }
            val periodNums = periodsPart.mapNotNull { it.digitToIntOrNull() }.filter { it in table }.distinct().sorted()
            if (periodNums.isEmpty()) continue

            // Agrupa períodos contíguos (ex.: 1,2 -> 07:00–08:40; 1,2,5 -> dois blocos separados)
            val ranges = mutableListOf<Pair<LocalTime, LocalTime>>()
            var blockStart = periodNums.first()
            var blockEnd = blockStart
            for (i in 1 until periodNums.size) {
                val next = periodNums[i]
                if (next == blockEnd + 1) {
                    blockEnd = next
                } else {
                    ranges.add(table.getValue(blockStart).first to table.getValue(blockEnd).second)
                    blockStart = next
                    blockEnd = next
                }
            }
            ranges.add(table.getValue(blockStart).first to table.getValue(blockEnd).second)

            for (dayChar in daysPart) {
                val day = sigaaDigitToDayOfWeek(dayChar) ?: continue
                for ((start, end) in ranges) {
                    slots.add(ParsedScheduleSlot(day, start, end, location))
                }
            }
        }
        return slots
            .distinctBy { Triple(it.dayOfWeek, it.startTime, it.endTime) }
            .sortedWith(compareBy({ it.dayOfWeek.value }, { it.startTime }))
    }

    private fun parseAtestado(
        rawText: String,
        fileName: String,
        documentSha256: String,
    ): ParsedAcademicDocument {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val termCode = extractReferenceTermCode(lines)
            ?: throw AcademicImportException(
                ImportFailureReason.UNSUPPORTED_FORMAT,
                "Atestado sem período letivo (AAAA.P) identificável.",
            )

        val courses = mutableListOf<ParsedCourseRecord>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val codeMatch = courseCodeRegex.find(line)
            if (codeMatch != null && !isHeaderOrMetadataLine(line)) {
                val code = codeMatch.groupValues[1]
                // Combina com a próxima linha se o horário/local estiver na linha de continuação
                val combined = buildString {
                    append(line)
                    if (i + 1 < lines.size && !courseCodeRegex.containsMatchIn(lines[i + 1]) &&
                        (sigaaScheduleTokenRegex.containsMatchIn(lines[i + 1].uppercase(Locale.ROOT)) ||
                            lines[i + 1].contains("Setor", ignoreCase = true) ||
                            lines[i + 1].contains("Sala", ignoreCase = true) ||
                            lines[i + 1].contains("Turma", ignoreCase = true))
                    ) {
                        append(" | ")
                        append(lines[i + 1])
                        i++
                    }
                }
                if (!atestadoExcludedStatusRegex.containsMatchIn(normalizeAsciiUpper(combined))) {
                    val parsed = parseAtestadoLine(termCode, code, combined)
                    if (parsed != null) {
                        courses.add(parsed)
                    }
                }
            }
            i++
        }

        if (courses.isEmpty()) {
            throw AcademicImportException(
                ImportFailureReason.UNSUPPORTED_FORMAT,
                "Nenhuma disciplina matriculada foi identificada no Atestado de Matrícula.",
            )
        }

        return ParsedAcademicDocument(
            type = ImportDocumentType.ATESTADO_MATRICULA,
            fileName = fileName,
            documentSha256 = documentSha256,
            referenceTermCode = termCode,
            courses = courses,
            indicators = emptyList(),
        )
    }

    private fun parseAtestadoLine(
        termCode: String,
        code: String,
        line: String,
    ): ParsedCourseRecord? {
        val afterCode = line.substringAfter(code).trim().trimStart('-', '–', '|', ':').trim()
        if (afterCode.isEmpty()) return null

        val location = extractLocation(afterCode)
        val schedules = parseSigaaSchedule(afterCode, location)

        val turmaMatch = Regex("""\b(?:Turma\s*[:.]?\s*|T)(\d{1,2})\b""", RegexOption.IGNORE_CASE).find(afterCode)
            ?: Regex("""\|\s*(\d{2})\s*\|""").find(afterCode)
        val classGroup = turmaMatch?.groupValues?.get(1)?.padStart(2, '0')

        val workloadMatch = Regex("""\b(\d{2,3})\s*h\b""", RegexOption.IGNORE_CASE).find(afterCode)
        val workload = workloadMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 15..600 }

        var nameRaw = afterCode
            .replace(sigaaScheduleTokenRegex, " ")
            .replace(Regex("""\bTurma\s*[:.]?\s*\d{1,2}\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bT\d{1,2}\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b\d{2,3}\s*h\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bMATRICULADO\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bLOCAL\s*[:.]?.*$""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bSetor\b.*$""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\bSala\b.*$""", RegexOption.IGNORE_CASE), " ")
            .split('|')
            .firstOrNull()
            .orEmpty()
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', '–', ',', ';', '|')

        if (nameRaw.length < 2) {
            nameRaw = code
        }

        return ParsedCourseRecord(
            termCode = termCode,
            code = code,
            name = nameRaw,
            classGroup = classGroup,
            workloadHours = workload,
            finalGrade = null, // Atestado NUNCA inventa notas
            status = CourseStatus.IN_PROGRESS,
            schedules = schedules,
            invalidReason = if (!TermCodeValidator.isValid(termCode)) "Período letivo inválido ($termCode)." else null,
        )
    }

    private fun parseHistorico(
        rawText: String,
        fileName: String,
        documentSha256: String,
    ): ParsedAcademicDocument {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val courses = mutableListOf<ParsedCourseRecord>()
        val indicators = mutableListOf<ParsedIndicatorRecord>()

        var currentTerm: String? = null
        val seenTerms = linkedSetOf<String>()
        var reachedTrailingSection = false

        for (line in lines) {
            val upper = normalizeAsciiUpper(line)

            // 1. Indicadores oficiais explícitos (MC, MCN, IEA, IEAN) podem aparecer no topo ou rodapé
            for (match in indicatorLineRegex.findAll(line)) {
                val type = when (match.groupValues[1].uppercase(Locale.ROOT)) {
                    "MC" -> AcademicIndicatorType.MC
                    "MCN" -> AcademicIndicatorType.MCN
                    "IEA" -> AcademicIndicatorType.IEA
                    "IEAN" -> AcademicIndicatorType.IEAN
                    else -> null
                } ?: continue
                val value = parseDecimal(match.groupValues[2]) ?: continue
                if (value >= BigDecimal.ZERO) {
                    val refTerm = currentTerm ?: seenTerms.maxOrNull() ?: extractReferenceTermCode(lines) ?: continue
                    indicators.add(ParsedIndicatorRecord(refTerm, type, value))
                }
            }

            if (isHistoricoTrailingSectionHeader(upper)) {
                reachedTrailingSection = true
                continue
            }
            if (reachedTrailingSection || isHeaderOrMetadataLine(line) || isLegendExplanationLine(upper)) {
                continue
            }

            // 2. Cabeçalho isolado de semestre (ex.: "2026.2" ou "Período: 2026.2")
            val lineTerms = termCodeRegex.findAll(line).map { it.groupValues[1] }.toList()
            val statusHit = findStatusToken(line)
            if (lineTerms.size == 1 && statusHit == null && !courseCodeRegex.containsMatchIn(line)) {
                currentTerm = lineTerms.first()
                seenTerms.add(currentTerm)
                continue
            }

            // 3. Linha de componente curricular cursado
            if (statusHit != null) {
                val rowTerm = lineTerms.firstOrNull() ?: currentTerm
                if (rowTerm != null) {
                    val record = parseHistoricoRow(rowTerm, line, statusHit)
                    if (record != null) {
                        seenTerms.add(rowTerm)
                        courses.add(record)
                    }
                }
            }
        }

        val latestTerm = seenTerms.maxOrNull() ?: extractReferenceTermCode(lines)
        val dedupIndicators = indicators
            .map { if (latestTerm != null && it.termCode < latestTerm && seenTerms.size > 1) it.copy(termCode = latestTerm) else it }
            .distinctBy { it.type to it.termCode }

        if (courses.isEmpty() && dedupIndicators.isEmpty()) {
            throw AcademicImportException(
                ImportFailureReason.UNSUPPORTED_FORMAT,
                "Nenhum registro acadêmico reconhecível foi encontrado no Histórico.",
            )
        }

        return ParsedAcademicDocument(
            type = ImportDocumentType.HISTORICO_ACADEMICO,
            fileName = fileName,
            documentSha256 = documentSha256,
            referenceTermCode = latestTerm,
            courses = courses,
            indicators = dedupIndicators,
        )
    }

    private fun parseHistoricoRow(
        termCode: String,
        line: String,
        statusHit: Pair<String, CourseStatus>,
    ): ParsedCourseRecord? {
        val (statusToken, status) = statusHit
        // Separa colunas decimais coladas pelo PDFBox (ex.: "88.010.0" -> "88.0 10.0")
        var working = gluedDecimalRegex.replace(line, "$1 ")
            .replaceFirst(termCode, " ")
            .replace(Regex("""\b${Regex.escape(statusToken)}\b""", RegexOption.IGNORE_CASE), " ")
            .trim()

        val code = courseCodeRegex.find(working)?.groupValues?.get(1)
        if (code != null) {
            working = working.replaceFirst(code, " ").trim()
        }

        val tokens = working
            .replace('|', ' ')
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }

        var grade: BigDecimal? = null
        var gradeExplicitlyAbsent = false
        var invalidReason: String? = null
        var workload: Int? = null
        val consumedIndices = mutableSetOf<Int>()

        // Percorre de trás para frente: a coluna decimal mais à direita é a média final do aluno;
        // colunas decimais anteriores (ex.: Frequência 100.0 / 97.0 / 88.0 ou média da turma) são descartadas do título.
        val decimalTokenRegex = Regex("""^\d{1,3}[.,]\d{1,2}$""")
        for (idx in tokens.indices.reversed()) {
            val tok = tokens[idx].trim(',', ';')
            if (tok == "--" || tok == "-" || tok == "—") {
                if (grade == null && invalidReason == null) {
                    gradeExplicitlyAbsent = true
                }
                consumedIndices.add(idx)
                continue
            }
            if (decimalTokenRegex.matches(tok)) {
                val parsed = parseDecimal(tok)
                if (parsed != null && grade == null && !gradeExplicitlyAbsent && invalidReason == null) {
                    if (parsed < BigDecimal.ZERO) {
                        invalidReason = "Nota fora do intervalo 0,0–10,0 ($tok)."
                    } else if (parsed <= BigDecimal("10.0")) {
                        grade = parsed.setScale(1, RoundingMode.HALF_UP)
                    } else if (parsed <= BigDecimal("20.0")) {
                        // Nota claramente inválida (ex.: 12,5 ou 15,0), distinta de frequência (ex.: 88.0 / 100.0)
                        invalidReason = "Nota fora do intervalo 0,0–10,0 ($tok)."
                    }
                }
                consumedIndices.add(idx)
                continue
            }
            if (workload == null) {
                val chMatch = Regex("""^(\d{2,3})h?$""", RegexOption.IGNORE_CASE).matchEntire(tok)
                val chVal = chMatch?.groupValues?.get(1)?.toIntOrNull()
                if (chVal != null && chVal in 15..600) {
                    workload = chVal
                    consumedIndices.add(idx)
                    continue
                }
            }
        }

        // Coleta apenas o nome da disciplina, parando ao atingir a região de colunas numéricas
        val nameTokens = mutableListOf<String>()
        var hitNumericColumns = false
        for (idx in tokens.indices) {
            val rawTok = tokens[idx]
            val cleanTok = rawTok.trim(',', ';')
            if (idx in consumedIndices || anyNumericColumnRegex.matches(cleanTok)) {
                if (nameTokens.isNotEmpty()) {
                    hitNumericColumns = true
                }
                continue
            }
            if (hitNumericColumns) continue
            val stripped = rawTok.trimStart('•', '*', '·', '▪', '–', '-')
            if (stripped.isNotBlank()) {
                nameTokens.add(stripped)
            }
        }

        val cleanName = nameTokens.joinToString(" ").trim(' ', '-', '–', ',', ';', '•', '*')
        if (cleanName.length < 2 && code == null) return null

        // Rejeita linhas descritivas de legenda sem código de disciplina nem colunas numéricas
        if (code == null && workload == null && grade == null && !gradeExplicitlyAbsent && invalidReason == null) {
            return null
        }

        if (!TermCodeValidator.isValid(termCode)) {
            invalidReason = invalidReason ?: "Período letivo inválido ($termCode)."
        }

        return ParsedCourseRecord(
            termCode = termCode,
            code = code,
            name = cleanName.ifBlank { code ?: "Disciplina" },
            classGroup = null,
            workloadHours = workload,
            finalGrade = grade,
            status = status,
            schedules = emptyList(), // Histórico NUNCA inventa horários
            invalidReason = invalidReason,
        )
    }

    private fun isHistoricoTrailingSectionHeader(upper: String): Boolean =
        upper == "LEGENDA" ||
            upper.startsWith("LEGENDA ") ||
            upper.startsWith("LEGENDA:") ||
            upper.startsWith("SIGLA ") ||
            upper.contains("COMPONENTES CURRICULARES OBRIGATORIOS PENDENTES") ||
            upper.contains("COMPONENTES OBRIGATORIOS PENDENTES") ||
            upper.contains("OBSERVACOES") ||
            upper.startsWith("ATENCAO:") ||
            upper.startsWith("PARA VERIFICAR A AUTENTICIDADE")

    private fun isLegendExplanationLine(upper: String): Boolean {
        val firstToken = upper.split(Regex("""\s+""")).firstOrNull()?.trim(':', '-', '.', ',') ?: return false
        if (firstToken in legendStartSiglas) return true
        return upper.contains("ALUNO COM MEDIA") ||
            upper.contains("MATRICULA EM TURMA") ||
            upper.contains("APROVEITOU O COMPONENTE") ||
            upper.contains("CRITERIOS DE ASSIDUIDADE") ||
            upper.contains("MOBILIDADE ESTUDANTIL")
    }

    private fun extractReferenceTermCode(lines: List<String>): String? {
        for (line in lines.take(25)) {
            val upper = normalizeAsciiUpper(line)
            if (upper.contains("PERIODO") || upper.contains("SEMESTRE") || upper.contains("ANO")) {
                termCodeRegex.find(line)?.let { return it.groupValues[1] }
            }
        }
        return lines.firstNotNullOfOrNull { termCodeRegex.find(it)?.groupValues?.get(1) }
    }

    private fun extractLocation(text: String): String? {
        val locRegex = Regex("""((?:Setor|Sala|Lab(?:orat[oó]rio)?|Audit[oó]rio|Pr[eé]dio|Bloco)[^|;\n]{1,40})""", RegexOption.IGNORE_CASE)
        return locRegex.find(text)?.groupValues?.get(1)?.trim(' ', '-', '–', ',', ';')
    }

    private fun isHeaderOrMetadataLine(line: String): Boolean {
        val upper = normalizeAsciiUpper(line)
        return upper.startsWith("UNIVERSIDADE FEDERAL") ||
            upper.startsWith("SISTEMA INTEGRADO") ||
            upper.startsWith("CODIGO") ||
            upper.startsWith("MATRICULA:") ||
            upper.startsWith("CPF:") ||
            upper.startsWith("CURSO:") ||
            upper.startsWith("EMITIDO EM") ||
            upper.startsWith("DOCUMENTO EMITIDO") ||
            upper.startsWith("PARA VERIFICAR A AUTENTICIDADE")
    }

    private fun findStatusToken(line: String): Pair<String, CourseStatus>? {
        val tokens = line.replace('|', ' ').split(Regex("""\s+""")).filter { it.isNotBlank() }
        for (tok in tokens.asReversed()) {
            val clean = normalizeAsciiUpper(tok).trim(',', ';', '.', ')')
            val mapped = when (clean) {
                "APR", "APRN", "APROVADO", "APROVADA" -> CourseStatus.APPROVED
                "REP", "REPN", "REPF", "REPMF", "REPROVADO", "REPROVADA" -> CourseStatus.FAILED
                "TRANC", "TRANCADO", "TRANCADA" -> CourseStatus.WITHDRAWN
                "CANC", "CANCELADO", "CANCELADA" -> CourseStatus.CANCELED
                "DISP", "DISPENSADO", "DISPENSADA", "APROVEITADO", "INCORP", "CUMPRIDO", "CUMP", "TRANS" -> CourseStatus.EXEMPT
                "MATR", "MATRICULADO", "MATRICULADA" -> CourseStatus.IN_PROGRESS
                else -> null
            }
            if (mapped != null) return tok to mapped
        }
        return null
    }

    private fun sigaaDigitToDayOfWeek(ch: Char): DayOfWeek? = when (ch) {
        '2' -> DayOfWeek.MONDAY
        '3' -> DayOfWeek.TUESDAY
        '4' -> DayOfWeek.WEDNESDAY
        '5' -> DayOfWeek.THURSDAY
        '6' -> DayOfWeek.FRIDAY
        '7' -> DayOfWeek.SATURDAY
        else -> null
    }

    private fun parseDecimal(raw: String): BigDecimal? =
        runCatching { BigDecimal(raw.trim().replace(',', '.')) }.getOrNull()

    fun normalizeAsciiUpper(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .uppercase(Locale.ROOT)
    }
}
