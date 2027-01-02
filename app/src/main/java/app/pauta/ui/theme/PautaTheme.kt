package app.pauta.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pauta.domain.model.ThemeMode

val LocalPautaColors = staticCompositionLocalOf { PautaLightColors }

object PautaTheme {
    val colors: PautaColorPalette
        @Composable get() = LocalPautaColors.current
}

private val PautaLightColorScheme = lightColorScheme(
    primary = PautaLightColors.actionPrimary,
    onPrimary = PautaLightColors.actionOnPrimary,
    primaryContainer = PautaLightColors.highlightPeach,
    onPrimaryContainer = PautaLightColors.textOnPastel,
    secondary = PautaLightColors.actionAccent,
    onSecondary = PautaLightColors.actionOnPrimary,
    secondaryContainer = PautaLightColors.categoryClass,
    onSecondaryContainer = PautaLightColors.textPrimary,
    tertiary = PautaLightColors.categoryStudyMarker,
    onTertiary = PautaLightColors.actionOnPrimary,
    tertiaryContainer = PautaLightColors.categoryStudy,
    onTertiaryContainer = PautaLightColors.textPrimary,
    background = PautaLightColors.surfaceBackground,
    onBackground = PautaLightColors.textPrimary,
    surface = PautaLightColors.surfaceBackground,
    onSurface = PautaLightColors.textPrimary,
    surfaceVariant = PautaLightColors.surfaceElevated,
    onSurfaceVariant = PautaLightColors.textSecondary,
    outline = PautaLightColors.borderControl,
    outlineVariant = PautaLightColors.borderSubtle,
    error = PautaLightColors.feedbackError,
    onError = PautaLightColors.actionOnPrimary,
)

private val PautaDarkColorScheme = darkColorScheme(
    primary = PautaDarkColors.actionPrimary,
    onPrimary = PautaDarkColors.actionOnPrimary,
    primaryContainer = PautaDarkColors.highlightPeach,
    onPrimaryContainer = PautaDarkColors.textOnPastel,
    secondary = PautaDarkColors.actionAccent,
    onSecondary = PautaDarkColors.actionOnPrimary,
    secondaryContainer = PautaDarkColors.categoryClass,
    onSecondaryContainer = PautaDarkColors.textPrimary,
    tertiary = PautaDarkColors.categoryStudyMarker,
    onTertiary = PautaDarkColors.textOnPastel,
    tertiaryContainer = PautaDarkColors.categoryStudy,
    onTertiaryContainer = PautaDarkColors.textPrimary,
    background = PautaDarkColors.surfaceBackground,
    onBackground = PautaDarkColors.textPrimary,
    surface = PautaDarkColors.surfaceBackground,
    onSurface = PautaDarkColors.textPrimary,
    surfaceVariant = PautaDarkColors.surfaceElevated,
    onSurfaceVariant = PautaDarkColors.textSecondary,
    outline = PautaDarkColors.borderControl,
    outlineVariant = PautaDarkColors.borderSubtle,
    error = PautaDarkColors.feedbackError,
    onError = PautaDarkColors.textOnPastel,
)

private val PautaShapes = Shapes(
    small = RoundedCornerShape(PautaDimens.Radius12),
    medium = RoundedCornerShape(PautaDimens.Radius20),
    large = RoundedCornerShape(PautaDimens.Radius28),
    extraLarge = RoundedCornerShape(PautaDimens.Radius32),
)

@Composable
fun PautaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (isDark) PautaDarkColors else PautaLightColors
    val colorScheme = if (isDark) PautaDarkColorScheme else PautaLightColorScheme

    PautaSystemBars(isDarkTheme = isDark)

    CompositionLocalProvider(LocalPautaColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PautaMaterialTypography,
            shapes = PautaShapes,
            content = content,
        )
    }
}

/**
 * Configura ícones claros/escuros nas barras nativas do sistema (padrão reaproveitado do Miolo).
 * Edge-to-edge sem desenhar hora, bateria ou gestos fictícios.
 */
@Composable
fun PautaSystemBars(isDarkTheme: Boolean) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    if (!view.isInEditMode) {
        DisposableEffect(isDarkTheme, view, lifecycleOwner) {
            val activity = view.context as? Activity
            val componentActivity = activity as? ComponentActivity
            val applyBars = {
                val style = if (isDarkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                componentActivity?.enableEdgeToEdge(
                    statusBarStyle = style,
                    navigationBarStyle = style,
                )
                activity?.window?.let { window ->
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
            applyBars()
            // Reaplica após ViewRootImpl/SplashScreen e ao retornar de seletores do sistema (SAF).
            view.post { applyBars() }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    applyBars()
                    view.post { applyBars() }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }
}
