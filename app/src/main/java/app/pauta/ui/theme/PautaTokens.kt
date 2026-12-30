package app.pauta.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Tokens semânticos exatos exportados de `dados/tokens.json` (pauta · 2.0, Figma v2438564817299838502).
 *
 * Regra crítica de contraste:
 * - Sobre superfícies pastéis (`highlightPeach`, `categoryAssessment`, `navSelection`), usar sempre `textOnPastel` (#173134) em ambos os temas.
 * - Sobre `categoryClass` e `categoryStudy` no modo escuro, usar `textPrimary` (#F4F3E9).
 */
@Immutable
data class PautaColorPalette(
    val isDark: Boolean,
    val surfaceBackground: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderSubtle: Color,
    val borderControl: Color,
    val highlightPeach: Color,
    val categoryClass: Color,
    val categoryStudy: Color,
    val categoryAssessment: Color,
    val categoryStudyMarker: Color,
    val navBackground: Color,
    val navContent: Color,
    val navSelection: Color,
    val actionAccent: Color,
    val textOnPastel: Color,
    val feedbackError: Color,
    val actionPrimary: Color,
    val actionOnPrimary: Color,
)

val PautaLightColors = PautaColorPalette(
    isDark = false,
    surfaceBackground = Color(0xFFEFF2E8),
    surfaceElevated = Color(0xFFE7EBE0),
    textPrimary = Color(0xFF173134),
    textSecondary = Color(0xFF50625C),
    borderSubtle = Color(0xFFC5CFC5),
    borderControl = Color(0xFF71867E),
    highlightPeach = Color(0xFFF5CCA6),
    categoryClass = Color(0xFFDAE8DF),
    categoryStudy = Color(0xFFE7E1F3),
    categoryAssessment = Color(0xFFF1C3CE),
    categoryStudyMarker = Color(0xFF695184),
    navBackground = Color(0xFF183437),
    navContent = Color(0xFFF2F4EC),
    navSelection = Color(0xFFB6D8CB),
    actionAccent = Color(0xFF285C50),
    textOnPastel = Color(0xFF173134),
    feedbackError = Color(0xFF992F43),
    actionPrimary = Color(0xFF183437),
    actionOnPrimary = Color(0xFFF2F4EC),
)

val PautaDarkColors = PautaColorPalette(
    isDark = true,
    surfaceBackground = Color(0xFF14292F),
    surfaceElevated = Color(0xFF263D41),
    textPrimary = Color(0xFFF4F3E9),
    textSecondary = Color(0xFFBBCDC9),
    borderSubtle = Color(0xFF4B6567),
    borderControl = Color(0xFF7C9696),
    highlightPeach = Color(0xFFF0C7A8),
    categoryClass = Color(0xFF29443F),
    categoryStudy = Color(0xFF3C384F),
    categoryAssessment = Color(0xFFE6B7C5),
    categoryStudyMarker = Color(0xFFC6BCDF),
    navBackground = Color(0xFF294348),
    navContent = Color(0xFFF4F3E9),
    navSelection = Color(0xFFA8CDBE),
    actionAccent = Color(0xFFB6D8CB),
    textOnPastel = Color(0xFF173134),
    feedbackError = Color(0xFFFFB4BC),
    actionPrimary = Color(0xFFA8CDBE),
    actionOnPrimary = Color(0xFF173134),
)

/** Espaçamentos, raios e tamanhos nominais de `dados/tokens.json`. */
object PautaDimens {
    // Espaçamentos
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space24 = 24.dp
    val Space32 = 32.dp
    val Space40 = 40.dp
    val Space48 = 48.dp

    // Raios
    val Radius12 = 12.dp
    val Radius16 = 16.dp
    val Radius18 = 18.dp
    val Radius20 = 20.dp
    val Radius24 = 24.dp
    val Radius28 = 28.dp
    val Radius30 = 30.dp
    val Radius32 = 32.dp
    val Radius36 = 36.dp

    // Dimensões de controle e layout
    val TouchTarget = 48.dp
    val ButtonHeight = 56.dp
    val FieldHeight = 72.dp
    val NavBarHeight = 76.dp
    val NavBarBottomMargin = 16.dp
    val ScreenHorizontalPadding = 24.dp
    val CourseCardMinHeight = 136.dp
}
