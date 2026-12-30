package app.pauta.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/** Espaço inferior reservado nas telas principais para a barra flutuante v2. */
val LocalPautaBottomBarPadding = staticCompositionLocalOf { 0.dp }

enum class PautaTab(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    HOME("home", "Início", R.drawable.ic_home),
    COURSES("courses", "Disciplinas", R.drawable.ic_courses),
    CALENDAR("calendar", "Calendário", R.drawable.ic_calendar),
    HISTORY("history", "Histórico", R.drawable.ic_history),
}

/**
 * Barra inferior flutuante revisada v2 (Figma 364 × 76 dp, margem lateral 24 dp).
 * Quatro destinos iguais, cápsula `navSelection` no ícone ativo com `textOnPastel`.
 * Sem Motion Design autoral nesta fase.
 */
@Composable
fun PautaBottomBar(
    selectedTab: PautaTab,
    onSelectTab: (PautaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = PautaDimens.ScreenHorizontalPadding,
                end = PautaDimens.ScreenHorizontalPadding,
                bottom = PautaDimens.NavBarBottomMargin,
            ),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .height(PautaDimens.NavBarHeight)
                .clip(RoundedCornerShape(PautaDimens.Radius32))
                .background(colors.navBackground)
                .padding(horizontal = PautaDimens.Space8),
        ) {
            PautaTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .clip(RoundedCornerShape(PautaDimens.Radius20))
                        .semantics { selected = isSelected }
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) },
                        )
                        .padding(vertical = 4.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = 52.dp)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (isSelected) colors.navSelection else colors.navBackground),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            tint = if (isSelected) colors.textOnPastel else colors.navContent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = PautaTextStyles.Caption13.copy(
                            color = colors.navContent,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
