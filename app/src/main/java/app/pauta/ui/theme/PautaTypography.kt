package app.pauta.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.pauta.R

/**
 * Bricolage Grotesque ExtraBold 800 empacotada localmente (OFL).
 * Eixos observados no Figma: wght 800, wdth 100, opsz 14.
 */
@OptIn(ExperimentalTextApi::class)
val BricolageGrotesqueFamily = FontFamily(
    Font(
        resId = R.font.bricolage_grotesque_variable,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(800),
            FontVariation.width(100f),
            FontVariation.opticalSizing(14.sp),
        ),
    ),
)

/** Manrope Regular (400) e Bold (700) empacotada localmente (OFL). */
@OptIn(ExperimentalTextApi::class)
val ManropeFamily = FontFamily(
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
        ),
    ),
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
        ),
    ),
)

/** Os 12 estilos tipográficos nominais de `dados/tokens.json` (tamanhos/alturas em sp). */
object PautaTextStyles {
    val Display58 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 58.sp,
        lineHeight = 66.sp,
        letterSpacing = 0.sp,
    )
    val TitlePage48 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 48.sp,
        lineHeight = 58.sp,
        letterSpacing = 0.sp,
    )
    val TitleDetail40 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = 0.sp,
    )
    val TitleSection28 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 35.sp,
        letterSpacing = 0.sp,
    )
    val TitleCard24 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = 0.sp,
    )
    val NumberHighlight45 = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 45.sp,
        lineHeight = 54.sp,
        letterSpacing = 0.sp,
    )
    val Body16 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
    )
    val Body14 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val Label16 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    )
    val Label14 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val Caption13 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    )
    val Section20 = TextStyle(
        fontFamily = ManropeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = 0.sp,
    )
}

val PautaMaterialTypography = Typography(
    displayLarge = PautaTextStyles.Display58,
    displayMedium = PautaTextStyles.TitlePage48,
    displaySmall = PautaTextStyles.NumberHighlight45,
    headlineLarge = PautaTextStyles.TitleDetail40,
    headlineMedium = PautaTextStyles.TitleSection28,
    headlineSmall = PautaTextStyles.TitleCard24,
    titleLarge = PautaTextStyles.Section20,
    titleMedium = PautaTextStyles.Label16,
    titleSmall = PautaTextStyles.Label14,
    bodyLarge = PautaTextStyles.Body16,
    bodyMedium = PautaTextStyles.Body14,
    bodySmall = PautaTextStyles.Caption13,
    labelLarge = PautaTextStyles.Label16,
    labelMedium = PautaTextStyles.Label14,
    labelSmall = PautaTextStyles.Caption13,
)
