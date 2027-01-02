package app.pauta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Superfície autoral do **pauta** inspirada no símbolo **Fichas**:
 * - Opcionalmente exibe uma pequena aba arredondada acoplada no topo direito (espelhando a aba sálvia
 *   do ícone oficial) com rótulo curto (código da disciplina, horário, selo oficial etc.).
 * - Aplica fio tátil sutil (`borderSubtle`) para dar recorte de papelaria sem peso visual.
 */
@Composable
fun PautaFichaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = PautaTheme.colors.surfaceElevated,
    borderColor: Color = PautaTheme.colors.borderSubtle.copy(alpha = 0.55f),
    cornerRadius: Dp = PautaDimens.Radius24,
    contentPadding: PaddingValues = PaddingValues(PautaDimens.Space16),
    tabLabel: String? = null,
    tabContainerColor: Color = PautaTheme.colors.navSelection,
    tabContentColor: Color = PautaTheme.colors.textOnPastel,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bodyShape = if (!tabLabel.isNullOrBlank()) {
        RoundedCornerShape(
            topStart = cornerRadius,
            topEnd = cornerRadius,
            bottomStart = cornerRadius,
            bottomEnd = cornerRadius,
        )
    } else {
        RoundedCornerShape(cornerRadius)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!tabLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 22.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 12.dp,
                            topEnd = 12.dp,
                            bottomStart = 0.dp,
                            bottomEnd = 0.dp,
                        ),
                    )
                    .background(tabContainerColor)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = tabLabel,
                    style = PautaTextStyles.Caption13.copy(color = tabContentColor),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val clickableMod = if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(bodyShape)
                .background(containerColor)
                .border(1.dp, borderColor, bodyShape)
                .then(clickableMod)
                .padding(contentPadding),
            content = content,
        )
    }
}

/** Fio editorial sutil que evoca a linha de pauta entre título e métricas. */
@Composable
fun PautaRuleDivider(
    modifier: Modifier = Modifier,
    color: Color = PautaTheme.colors.borderSubtle.copy(alpha = 0.6f),
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color),
    )
}
