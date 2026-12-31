package app.pauta.data.institutional

import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.UfrnCampus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

data class BundledInstitutionalCalendar(
    val meta: InstitutionalCalendarMeta,
    val termBoundsByCode: Map<String, OfficialTermBounds>,
    val events: List<InstitutionalCalendarEvent>,
)

@Serializable
private data class RawCatalogDto(
    val version: String,
    val sourceTitle: String,
    val sourceResolution: String,
    val sourcePublication: String,
    val referencePeriod: String,
    val verifiedAt: String,
    val terms: List<RawTermBoundsDto>,
    val events: List<RawInstitutionalEventDto>,
)

@Serializable
private data class RawTermBoundsDto(
    val termCode: String,
    val startDate: String,
    val endDate: String,
    val finalConsolidationDate: String,
    val recessStartDate: String,
    val recessEndDate: String,
)

@Serializable
private data class RawInstitutionalEventDto(
    val id: String,
    val termCode: String? = null,
    val category: String,
    val title: String,
    val startDate: String,
    val endDate: String? = null,
    val campus: String? = null,
    val suspendsClasses: Boolean = false,
    val description: String? = null,
)

/**
 * Carregador offline do catálogo oficial do Calendário Universitário UFRN 2027
 * (Boletim de Serviço nº 209/2026, fls. 10–19). Sem rede e sem scraping.
 */
object UfrnCalendarCatalogLoader {
    private const val RESOURCE_PATH = "ufrn/ufrn_calendar_2027.json"

    private val json = Json {
        ignoreUnknownKeys = true
    }

    @Volatile
    private var cached: BundledInstitutionalCalendar? = null

    fun loadBundledCatalog(defaultCampus: UfrnCampus = UfrnCampus.NATAL): BundledInstitutionalCalendar {
        val existing = cached
        if (existing != null) {
            return if (existing.meta.campus == defaultCampus) existing
            else existing.copy(meta = existing.meta.copy(campus = defaultCampus))
        }
        val stream = checkNotNull(
            UfrnCalendarCatalogLoader::class.java.classLoader?.getResourceAsStream(RESOURCE_PATH)
                ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(RESOURCE_PATH),
        ) {
            "Catálogo oficial $RESOURCE_PATH não encontrado nos recursos."
        }
        val rawText = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val dto = json.decodeFromString<RawCatalogDto>(rawText)

        val meta = InstitutionalCalendarMeta(
            calendarVersion = dto.version,
            sourceTitle = dto.sourceTitle,
            sourceResolution = dto.sourceResolution,
            sourcePublication = dto.sourcePublication,
            referencePeriod = dto.referencePeriod,
            campus = defaultCampus,
            verifiedAt = LocalDate.parse(dto.verifiedAt),
        )
        val termBounds = dto.terms.associate { term ->
            term.termCode to OfficialTermBounds(
                termCode = term.termCode,
                startDate = LocalDate.parse(term.startDate),
                endDate = LocalDate.parse(term.endDate),
                finalConsolidationDate = LocalDate.parse(term.finalConsolidationDate),
                recessStartDate = LocalDate.parse(term.recessStartDate),
                recessEndDate = LocalDate.parse(term.recessEndDate),
            )
        }
        val events = dto.events.map { ev ->
            InstitutionalCalendarEvent(
                id = ev.id,
                calendarVersion = dto.version,
                termCode = ev.termCode,
                category = InstitutionalEventCategory.valueOf(ev.category),
                title = ev.title,
                startDate = LocalDate.parse(ev.startDate),
                endDate = ev.endDate?.let(LocalDate::parse),
                campus = ev.campus?.let(UfrnCampus::valueOf),
                suspendsClasses = ev.suspendsClasses,
                description = ev.description,
            )
        }
        return BundledInstitutionalCalendar(
            meta = meta,
            termBoundsByCode = termBounds,
            events = events,
        ).also { cached = it }
    }
}
