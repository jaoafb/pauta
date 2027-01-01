package app.pauta.domain.importer

import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.CourseStatus
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalTime

enum class ImportDocumentType(val label: String) {
    HISTORICO_ACADEMICO("Histórico acadêmico"),
    ATESTADO_MATRICULA("Atestado de matrícula"),
}

enum class ImportFailureReason(val defaultMessage: String) {
    FILE_TOO_LARGE("O arquivo excede o limite de 12 MB suportado para leitura local."),
    PASSWORD_PROTECTED("PDF protegido por senha. Remova a proteção antes de importar."),
    NO_SEARCHABLE_TEXT("PDF escaneado ou sem texto pesquisável. Baixe o PDF original diretamente do SIGAA."),
    EMPTY_DOCUMENT("O arquivo selecionado está vazio ou não contém páginas."),
    CORRUPTED_OR_UNREADABLE("Não foi possível ler o PDF. O arquivo pode estar corrompido ou não ser um PDF válido."),
    UNSUPPORTED_FORMAT("Formato não reconhecido como Histórico Acadêmico ou Atestado de Matrícula do SIGAA/UFRN."),
    CANCELLED("Leitura cancelada."),
    WRITE_FAILED("Não foi possível concluir a gravação. Nenhum dado foi alterado."),
}

class AcademicImportException(
    val reason: ImportFailureReason,
    override val message: String = reason.defaultMessage,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

enum class ImportRecordStatus(val label: String) {
    NEW("Novo"),
    IDENTICAL("Já existente"),
    DIVERGENT("Divergente"),
    INVALID("Inválido"),
}

enum class ImportResolution {
    KEEP_EXISTING,
    USE_PDF,
    SKIP,
}

data class ParsedScheduleSlot(
    val dayOfWeek: DayOfWeek,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val location: String? = null,
)

data class ParsedCourseRecord(
    val termCode: String,
    val code: String?,
    val name: String,
    val classGroup: String? = null,
    val workloadHours: Int? = null,
    val finalGrade: BigDecimal? = null,
    val status: CourseStatus = CourseStatus.IN_PROGRESS,
    val schedules: List<ParsedScheduleSlot> = emptyList(),
    val invalidReason: String? = null,
)

data class ParsedIndicatorRecord(
    val termCode: String,
    val type: AcademicIndicatorType,
    val value: BigDecimal,
)

data class ParsedAcademicDocument(
    val type: ImportDocumentType,
    val fileName: String,
    val documentSha256: String,
    val referenceTermCode: String?,
    val courses: List<ParsedCourseRecord>,
    val indicators: List<ParsedIndicatorRecord>,
)

data class PlannedCourseImport(
    val itemKey: String,
    val parsed: ParsedCourseRecord,
    val status: ImportRecordStatus,
    val existingCourseId: Long? = null,
    val existingTermId: Long? = null,
    val existingSummary: String? = null,
    val pdfSummary: String? = null,
    val divergenceLabel: String? = null,
    val resolution: ImportResolution,
)

data class PlannedIndicatorImport(
    val parsed: ParsedIndicatorRecord,
    val status: ImportRecordStatus,
    val existingValue: BigDecimal? = null,
    val resolution: ImportResolution,
)

data class AcademicImportPlan(
    val document: ParsedAcademicDocument,
    val courseItems: List<PlannedCourseImport>,
    val indicatorItems: List<PlannedIndicatorImport>,
) {
    val termCodes: List<String>
        get() = courseItems.map { it.parsed.termCode }.distinct().sortedDescending()

    val termCount: Int get() = termCodes.size
    val courseCount: Int get() = courseItems.size
    val newCount: Int get() = courseItems.count { it.status == ImportRecordStatus.NEW }
    val identicalCount: Int get() = courseItems.count { it.status == ImportRecordStatus.IDENTICAL }
    val divergentCount: Int get() = courseItems.count { it.status == ImportRecordStatus.DIVERGENT }
    val invalidCount: Int get() = courseItems.count { it.status == ImportRecordStatus.INVALID }
    val actionableCount: Int
        get() = courseItems.count {
            (it.status == ImportRecordStatus.NEW && it.resolution == ImportResolution.USE_PDF) ||
                (it.status == ImportRecordStatus.DIVERGENT && it.resolution == ImportResolution.USE_PDF)
        }
}

data class AcademicImportSummary(
    val importedCount: Int,
    val updatedCount: Int,
    val ignoredCount: Int,
    val preservedDivergencesCount: Int,
    val indicatorsSavedCount: Int,
)
