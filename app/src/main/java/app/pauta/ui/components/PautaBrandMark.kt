package app.pauta.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pauta.ui.theme.PautaTheme

/**
 * Símbolo vetorial oficial **Fichas** em Compose puro, usando exclusivamente tokens semânticos
 * do tema atual (`cardColor` + `tabColor`) para funcionar em claro e escuro sem assets duplicados.
 */
@Composable
fun PautaFichasMark(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    cardColor: Color = PautaTheme.colors.textPrimary,
    tabColor: Color = PautaTheme.colors.navSelection,
    gapColor: Color = PautaTheme.colors.surfaceBackground,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = w * 0.14f

        rotate(degrees = -5f, pivot = Offset(w * 0.5f, h * 0.52f)) {
            // Ficha traseira deslocada para baixo/direita
            drawRoundRect(
                color = cardColor.copy(alpha = 0.88f),
                topLeft = Offset(w * 0.22f, h * 0.34f),
                size = Size(w * 0.68f, h * 0.50f),
                cornerRadius = CornerRadius(radius, radius),
            )
            // Recorte de separação entre ficha frontal e traseira
            drawRoundRect(
                color = gapColor,
                topLeft = Offset(w * 0.12f, h * 0.24f),
                size = Size(w * 0.72f, h * 0.54f),
                cornerRadius = CornerRadius(radius * 1.15f, radius * 1.15f),
            )
            // Aba sálvia superior (assinatura oficial do símbolo Fichas)
            drawRoundRect(
                color = tabColor,
                topLeft = Offset(w * 0.48f, h * 0.14f),
                size = Size(w * 0.28f, h * 0.18f),
                cornerRadius = CornerRadius(radius * 0.65f, radius * 0.65f),
            )
            // Ficha frontal principal
            drawRoundRect(
                color = cardColor,
                topLeft = Offset(w * 0.10f, h * 0.26f),
                size = Size(w * 0.68f, h * 0.50f),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}
