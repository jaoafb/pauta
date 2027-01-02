package app.pauta.domain

import app.pauta.domain.importer.AcademicImportException
import app.pauta.domain.importer.ImportDocumentType
import app.pauta.domain.importer.ImportFailureReason
import app.pauta.domain.importer.SigaaUfrnParser
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.CourseStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalTime

class SigaaUfrnParserTest {

    @Test
    fun parsesSyntheticUfrnHistoricoWithTermsCoursesIndicatorsAndInvalidRow() {
        val text = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SISTEMA INTEGRADO DE GESTÃO DE ATIVIDADES ACADÊMICAS - SIGAA
            HISTÓRICO ESCOLAR

            Índices Acadêmicos
            MC: 8,92   MCN: 512,40   IEA: 7,85   IEAN: 498,10

            Componentes Curriculares Cursados/Cursando
            2026.2
            DIR0101 DIREITO CIVIL I 60h 9,3 APR
            DIR0102 DIREITO CONSTITUCIONAL I 60h 9,0 APRN
            DIR0103 TEORIA GERAL DO ESTADO 60h -- TRANC
            DIR0199 COMPONENTE INVALIDO 60h 12,5 APR

            2026.1
            DIR0050 INTRODUÇÃO AO ESTUDO DO DIREITO 60h 8,5 APR
            DIR0051 FILOSOFIA DO DIREITO 60h 4,2 REP
        """.trimIndent()

        val parsed = SigaaUfrnParser.parse(text, "historico_sintetico.pdf", "abc123")
        assertEquals(ImportDocumentType.HISTORICO_ACADEMICO, parsed.type)
        assertEquals("2026.2", parsed.referenceTermCode)
        assertEquals(6, parsed.courses.size)

        val civil = parsed.courses.first { it.code == "DIR0101" }
        assertEquals("2026.2", civil.termCode)
        assertEquals(60, civil.workloadHours)
        assertEquals(BigDecimal("9.3"), civil.finalGrade)
        assertEquals(CourseStatus.APPROVED, civil.status)
        assertTrue(civil.schedules.isEmpty()) // Histórico nunca inventa horários

        val tranc = parsed.courses.first { it.code == "DIR0103" }
        assertNull(tranc.finalGrade)
        assertEquals(CourseStatus.WITHDRAWN, tranc.status)

        val invalid = parsed.courses.first { it.code == "DIR0199" }
        assertNotNull(invalid.invalidReason)

        val rep = parsed.courses.first { it.code == "DIR0051" }
        assertEquals("2026.1", rep.termCode)
        assertEquals(CourseStatus.FAILED, rep.status)
        assertEquals(BigDecimal("4.2"), rep.finalGrade)

        assertEquals(4, parsed.indicators.size)
        assertEquals(BigDecimal("8.92"), parsed.indicators.first { it.type == AcademicIndicatorType.MC }.value)
        assertEquals(BigDecimal("512.40"), parsed.indicators.first { it.type == AcademicIndicatorType.MCN }.value)
        assertEquals(BigDecimal("7.85"), parsed.indicators.first { it.type == AcademicIndicatorType.IEA }.value)
        assertEquals(BigDecimal("498.10"), parsed.indicators.first { it.type == AcademicIndicatorType.IEAN }.value)
    }

    @Test
    fun parsesSyntheticUfrnAtestadoWithSigaaSchedulesAndNeverInventsGrades() {
        val text = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SIGAA - ATESTADO DE MATRÍCULA
            Período Letivo: 2027.1

            Componentes Curriculares Matriculados
            DIR0201 - DIREITO CIVIL II | Turma 01 | 60h | 24M12 | Setor I - Sala 06
            DIR0202 - DIREITO CONSTITUCIONAL II | Turma 02 | 60h | 35T34 | Setor I - Sala 12
            DIR0203 - DIREITO PENAL I | Turma 01 | 60h | 6N12
        """.trimIndent()

        val parsed = SigaaUfrnParser.parse(text, "atestado_sintetico.pdf", "def456")
        assertEquals(ImportDocumentType.ATESTADO_MATRICULA, parsed.type)
        assertEquals("2027.1", parsed.referenceTermCode)
        assertEquals(3, parsed.courses.size)
        assertTrue(parsed.indicators.isEmpty())

        val civil2 = parsed.courses.first { it.code == "DIR0201" }
        assertNull(civil2.finalGrade) // Atestado nunca inventa notas
        assertEquals("01", civil2.classGroup)
        assertEquals(60, civil2.workloadHours)
        assertEquals(2, civil2.schedules.size)
        assertEquals(DayOfWeek.MONDAY, civil2.schedules[0].dayOfWeek)
        assertEquals(LocalTime.of(7, 0), civil2.schedules[0].startTime)
        assertEquals(LocalTime.of(8, 40), civil2.schedules[0].endTime)
        assertEquals(DayOfWeek.WEDNESDAY, civil2.schedules[1].dayOfWeek)

        val penal = parsed.courses.first { it.code == "DIR0203" }
        assertEquals(1, penal.schedules.size)
        assertEquals(DayOfWeek.FRIDAY, penal.schedules[0].dayOfWeek)
        assertEquals(LocalTime.of(18, 45), penal.schedules[0].startTime)
        assertEquals(LocalTime.of(20, 25), penal.schedules[0].endTime)
    }

    @Test
    fun ignoresSigaaLegendStripsFrequencyAndGluedDecimalsAndSkipsIndeferidoInAtestado() {
        val realStyleHistorico = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SISTEMA INTEGRADO DE GESTÃO DE ATIVIDADES ACADÊMICAS - SIGAA
            HISTÓRICO ESCOLAR

            2026.2
            COM0101 • COMUNICAÇÃO, DIREITOS HUMANOS E POLÍTICAS PÚBLICAS 60 01 88.010.0 10.0 APR
            DIR0102 INTRODUÇÃO AO ESTUDO DO DIREITO II 60 01 97.0 5.0 7.0 APR
            DIR0103 DIREITO CONSTITUCIONAL I 60 01 100.0 10.0 10.0 APR

            2026.1
            DIR0050 FILOSOFIA GERAL E DO DIREITO 60 01 100.0 7.7 9.2 APR

            Legenda
            APR Aprovado por média Aluno com média maior ou igual a 6,0
            APRN Aprovado por nota mínima Aluno com média entre 5,0 e 6,0 e nota mínima superior a 3,0 após a substituição.
            CANC Cancelado Matrícula em turma cancelada.
            DISP Dispensado Aproveitou o componente e foi dispensado.
            MATR Matriculado na turma.
            REPMF Reprovado por média e falta Aluno com média inferior a 5,0 além de não atender aos critérios de assiduidade.
            TRANC Trancado Matrícula em turma trancada.
            Incorporado Fez o componente durante mobilidade estudantil.
        """.trimIndent()

        val parsed = SigaaUfrnParser.parse(realStyleHistorico, "historico_real_layout.pdf", "h999")
        assertEquals(4, parsed.courses.size)

        val com = parsed.courses[0]
        assertEquals("COMUNICAÇÃO, DIREITOS HUMANOS E POLÍTICAS PÚBLICAS", com.name)
        assertEquals(BigDecimal("10.0"), com.finalGrade)

        val ied2 = parsed.courses[1]
        assertEquals("INTRODUÇÃO AO ESTUDO DO DIREITO II", ied2.name)
        assertEquals(BigDecimal("7.0"), ied2.finalGrade)

        val fil = parsed.courses[3]
        assertEquals("FILOSOFIA GERAL E DO DIREITO", fil.name)
        assertEquals(BigDecimal("9.2"), fil.finalGrade)

        // Atestado com disciplina INDEFERIDO deve ignorar a indeferida
        val atestadoComIndeferido = """
            UNIVERSIDADE FEDERAL DO RIO GRANDE DO NORTE
            SIGAA - ATESTADO DE MATRÍCULA
            Período Letivo: 2027.1
            DIR0201 - DIREITO CIVIL II | Turma 01 | 60h | 24M12 | MATRICULADO
            DIR0299 - DIREITO TRIBUTÁRIO | Turma 01 | 60h | 35T34 | INDEFERIDO
        """.trimIndent()
        val parsedAtestado = SigaaUfrnParser.parse(atestadoComIndeferido, "atestado_indef.pdf", "a999")
        assertEquals(1, parsedAtestado.courses.size)
        assertEquals("DIR0201", parsedAtestado.courses.single().code)
    }

    @Test
    fun rejectsUnrecognizedOrEmptyTextDeterministically() {
        try {
            SigaaUfrnParser.parse("   ", "vazio.pdf", "000")
            fail("Deveria falhar para texto vazio")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.NO_SEARCHABLE_TEXT, e.reason)
        }

        try {
            SigaaUfrnParser.parse("Boleto bancário genérico número 1234567890 vencimento amanhã", "boleto.pdf", "111")
            fail("Deveria falhar para documento não reconhecido")
        } catch (e: AcademicImportException) {
            assertEquals(ImportFailureReason.UNSUPPORTED_FORMAT, e.reason)
        }
    }
}
