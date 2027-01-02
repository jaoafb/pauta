package app.pauta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Cabeçalho raiz das 4 abas principais (`pauta` + contexto/preferências 48 dp).
 * O recorte da barra de status é aplicado no contêiner pai para impedir invasão durante o scroll.
 */
@Composable
fun PautaRootHeader(
    contextLabel: String,
    title: String,
    subtitle: String? = null,
    showPreferencesButton: Boolean = false,
    onOpenPreferences: () -> Unit = {},
    topTrailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceBackground)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                ) {
                    PautaFichasMark(
                        size = 20.dp,
                        cardColor = colors.textPrimary,
                        tabColor = colors.navSelection,
                        gapColor = colors.surfaceBackground,
                    )
                    Text(
                        text = "pauta",
                        style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(0.75.dp, colors.borderSubtle.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = contextLabel,
                        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (topTrailing != null) {
                topTrailing()
            } else if (showPreferencesButton) {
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
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = title,
                style = PautaTextStyles.TitlePage48.copy(color = colors.textPrimary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = PautaTextStyles.Label16.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = PautaDimens.Space8),
                )
            }
        }
    }
}

/**
 * Cabeçalho opaco de tela secundária/detalhe com botão voltar 48 dp preservado no topo.
 * Impede que o conteúdo rolável ou o título invadam o botão Voltar, semestre ou ação `trailing`.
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
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(
                start = PautaDimens.Space12,
                end = PautaDimens.Space16,
                top = PautaDimens.Space4,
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = PautaDimens.Space4, end = PautaDimens.Space8),
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}
