package app.pauta.domain.time

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Fonte de tempo injetável (padrão reaproveitado do Miolo e estendido para horários de aula).
 * Permite testar determinismo de agenda, fuso e viradas de dia/mês/ano.
 */
interface TimeProvider {
    fun now(): Instant
    fun today(): LocalDate
    fun currentTime(): LocalTime
    fun zoneId(): ZoneId
}

class SystemTimeProvider(
    private val clock: Clock = Clock.systemDefaultZone(),
) : TimeProvider {
    override fun now(): Instant = clock.instant()
    override fun today(): LocalDate = LocalDate.now(clock)
    override fun currentTime(): LocalTime = LocalTime.now(clock)
    override fun zoneId(): ZoneId = clock.zone
}
