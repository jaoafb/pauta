package app.pauta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pauta.R
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Cabeçalho raiz das 4 abas principais (`pauta.` + contexto/preferências 48 dp).
 */
@Composable
fun PautaRootHeader(
    contextLabel: String,
    title: String,
    subtitle: String? = null,
    showPreferencesButton: Boolean = false,
    onOpenPreferences: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                start = PautaDimens.ScreenHorizontalPadding,
                end = PautaDimens.ScreenHorizontalPadding,
                top = PautaDimens.Space16,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "pauta.",
                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                )
                Text(
                    text = contextLabel,
                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                )
            }
            if (showPreferencesButton) {
                PautaIconButton(
                    iconRes = R.drawable.ic_settings,
                    contentDescription = "Preferências",
                    onClick = onOpenPreferences,
                )
            }
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = title,
                style = PautaTextStyles.TitlePage48.copy(color = colors.textPrimary),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = PautaTextStyles.Label16.copy(color = colors.textSecondary),
                    modifier = Modifier.padding(bottom = PautaDimens.Space8),
                )
            }
        }
    }
}

/**
 * Cabeçalho de tela secundária/detalhe com botão voltar 48 dp preservado no topo.
 */
@Composable
fun PautaDetailHeader(
    contextLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = PautaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                start = PautaDimens.Space12,
                end = PautaDimens.ScreenHorizontalPadding,
                top = PautaDimens.Space8,
                bottom = PautaDimens.Space4,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            PautaBackButton(onClick = onBack)
            Text(
                text = contextLabel,
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                modifier = Modifier.padding(start = PautaDimens.Space4),
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}
