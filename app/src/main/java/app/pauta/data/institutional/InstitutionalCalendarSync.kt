package app.pauta.data.institutional

import app.pauta.domain.model.DataOrigin
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sincroniza o catálogo institucional local (JSON empacotado) com o banco Room v2.
 * Preserva o campus selecionado pelo usuário e atualiza apenas períodos sem datas preenchidas.
 */
class InstitutionalCalendarSync(
    private val repository: PautaRepository,
    private val time: TimeProvider,
    private val catalogProvider: () -> BundledInstitutionalCalendar = {
        UfrnCalendarCatalogLoader.loadBundledCatalog()
    },
) {
    private val mutex = Mutex()

    fun officialBounds(termCode: String): OfficialTermBounds? =
        catalogProvider().termBoundsByCode[termCode]

    fun officialBoundsMap(): Map<String, OfficialTermBounds> =
        catalogProvider().termBoundsByCode

    suspend fun ensureSynced() = mutex.withLock {
        val catalog = catalogProvider()
        val currentMeta = repository.getInstitutionalMeta()
        val preservedCampus = currentMeta?.campus ?: UfrnCampus.NATAL
        val currentEvents = if (currentMeta?.calendarVersion == catalog.meta.calendarVersion) {
            repository.getInstitutionalEvents()
        } else {
            emptyList()
        }

        if (currentMeta?.calendarVersion != catalog.meta.calendarVersion || currentEvents.isEmpty()) {
            repository.replaceInstitutionalCalendar(
                meta = catalog.meta.copy(campus = preservedCampus),
                events = catalog.events,
            )
        }

        // Preenche limites oficiais em períodos existentes que ainda não tenham datas definidas.
        val terms = repository.getAllTerms()
        val now = time.now()
        for (term in terms) {
            if (term.startDate == null && term.endDate == null) {
                val bounds = catalog.termBoundsByCode[term.code] ?: continue
                repository.updateTerm(
                    term.copy(
                        startDate = bounds.startDate,
                        endDate = bounds.endDate,
                        origin = DataOrigin.INSTITUTIONAL_CALENDAR,
                        updatedAt = now,
                    ),
                )
            }
        }
    }
}
