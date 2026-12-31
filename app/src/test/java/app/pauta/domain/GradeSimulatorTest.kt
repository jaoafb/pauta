package app.pauta.domain

import app.pauta.domain.model.RequiredGradeStatus
import app.pauta.domain.model.SimulatedUnitInput
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class GradeSimulatorTest {

    @Test
    fun calculatesProjectedAverageAndEqualWeightExampleWithoutMutatingReal() {
        val units = listOf(
            SimulatedUnitInput(1, "Unidade 1", realScore = BigDecimal("8.7"), simulatedScore = null, weight = null),
            SimulatedUnitInput(2, "Unidade 2", realScore = null, simulatedScore = BigDecimal("8.0"), weight = null),
            SimulatedUnitInput(3, "Unidade 3", realScore = null, simulatedScore = BigDecimal("9.0"), weight = null),
        )
        val res = AcademicCalculator.simulateGrades(units, desiredAverage = BigDecimal("6.0"))
        assertEquals(BigDecimal("8.6"), res.projectedAverage)
        assertTrue(res.usesEqualWeights)
        assertEquals(true, res.meetsDirectApproval)
        assertEquals(RequiredGradeStatus.ALREADY_MET, res.guidance?.status)
    }

    @Test
    fun calculatesRequiredGradeWithMinUnitFourConstraint() {
        // U1=9,0 e U2=9,0 -> média desejada 6,0 exige soma 18,0 (0,0 na U3),
        // mas pela regra UFRN Art. 114 a unidade restante exige >= 4,0.
        val units = listOf(
            SimulatedUnitInput(1, "Unidade 1", realScore = BigDecimal("9.0"), simulatedScore = null, weight = null),
            SimulatedUnitInput(2, "Unidade 2", realScore = BigDecimal("9.0"), simulatedScore = null, weight = null),
            SimulatedUnitInput(3, "Unidade 3", realScore = null, simulatedScore = null, weight = null),
        )
        val res = AcademicCalculator.simulateGrades(units, desiredAverage = BigDecimal("6.0"))
        assertEquals(RequiredGradeStatus.ACHIEVABLE, res.guidance?.status)
        assertEquals(BigDecimal("4.0"), res.guidance?.requiredPerUnit)
        assertTrue(res.guidance?.minUnitConstraintApplied == true)
    }

    @Test
    fun blocksDirectApprovalGuidanceWhenAnyUnitBelowFour() {
        val units = listOf(
            SimulatedUnitInput(1, "Unidade 1", realScore = BigDecimal("3.9"), simulatedScore = null, weight = null),
            SimulatedUnitInput(2, "Unidade 2", realScore = BigDecimal("8.0"), simulatedScore = null, weight = null),
            SimulatedUnitInput(3, "Unidade 3", realScore = null, simulatedScore = null, weight = null),
        )
        val res = AcademicCalculator.simulateGrades(units, desiredAverage = BigDecimal("6.0"))
        assertEquals(RequiredGradeStatus.BLOCKED_BY_MIN_UNIT, res.guidance?.status)
        assertEquals("Unidade 1", res.guidance?.blockingUnitLabel)
    }

    @Test
    fun supportsWeightedAverageSimulationAndMakeupCalculation() {
        // Pesos 1, 2, 3 -> soma 6. U1=3,0 (3), U2=4,0 (8), U3=4,0 (12) -> soma=23 / 6 = 3,833 -> 3,8
        val units = listOf(
            SimulatedUnitInput(1, "Unidade 1", BigDecimal("3.0"), null, BigDecimal("1")),
            SimulatedUnitInput(2, "Unidade 2", BigDecimal("4.0"), null, BigDecimal("2")),
            SimulatedUnitInput(3, "Unidade 3", BigDecimal("4.0"), null, BigDecimal("3")),
        )
        val res = AcademicCalculator.simulateGrades(
            units = units,
            desiredAverage = BigDecimal("6.0"),
            makeupScore = BigDecimal("10.0"),
        )
        assertFalse(res.usesEqualWeights)
        assertEquals(BigDecimal("3.8"), res.projectedAverage)
        assertEquals(false, res.meetsDirectApproval)
        assertEquals(true, res.eligibleForMakeup)
        // Substituir U1 (peso 1) por 10,0: (10 + 8 + 12) / 6 = 5,0 exato!
        assertEquals(BigDecimal("10.0"), res.makeupRequiredScore)
        assertTrue(res.makeupPossible)
        assertNotNull(res.makeupSimulation)
        assertEquals(BigDecimal("5.0"), res.makeupSimulation!!.simulatedFinalAverage)
        assertTrue(res.makeupSimulation!!.meetsPostMakeupApproval)
    }

    @Test
    fun makeupEnforcesMinimumScoreFourAndAttendanceLimit() {
        val units = listOf(
            SimulatedUnitInput(1, "Unidade 1", BigDecimal("2.0"), null, null),
            SimulatedUnitInput(2, "Unidade 2", BigDecimal("7.0"), null, null),
            SimulatedUnitInput(3, "Unidade 3", BigDecimal("7.0"), null, null),
        )
        // Média = 5,33, elegível à reposição. Substituindo 2,0 -> (x + 14)/3 >= 5 => x >= 1,0, mas mínimo Art. 117 é 4,0.
        val resOk = AcademicCalculator.simulateGrades(units, makeupScore = BigDecimal("3.9"))
        assertEquals(BigDecimal("4.0"), resOk.makeupRequiredScore)
        assertFalse(resOk.makeupSimulation!!.meetsPostMakeupApproval)

        // Com frequência excedida -> bloqueado
        val resAtt = AcademicCalculator.simulateGrades(units, attendanceExceeded = true)
        assertTrue(resAtt.blockedByAttendance)
        assertEquals(false, resAtt.eligibleForMakeup)
        assertNull(resAtt.makeupRequiredScore)
    }

    @Test
    fun parseWeightAcceptsBlankCommaDotAndRejectsInvalid() {
        assertNull((GradeValidator.parseWeight("") as GradeParseResult.Valid).score)
        assertEquals(BigDecimal("2"), (GradeValidator.parseWeight("2") as GradeParseResult.Valid).score)
        assertEquals(BigDecimal("1.5"), (GradeValidator.parseWeight("1,5") as GradeParseResult.Valid).score)
        assertTrue(GradeValidator.parseWeight("0") is GradeParseResult.Invalid)
        assertTrue(GradeValidator.parseWeight("-1") is GradeParseResult.Invalid)
        assertTrue(GradeValidator.parseWeight("abc") is GradeParseResult.Invalid)
    }
}
