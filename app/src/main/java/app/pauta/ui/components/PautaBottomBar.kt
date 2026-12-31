package app.pauta.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaHapticKind
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.motion.rememberPautaHaptics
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
 * Barra inferior flutuante v2 com **Cena 03A · Percurso** (`210 ms`, mola crítica normalizada).
 *
 * Otimizada para 120 Hz:
 * - `pillIndex` é lido exclusivamente dentro de `graphicsLayer` (camada de desenho, zero layout pass por frame).
 * - `elapsedMs` é lido apenas dentro de [AnimatedTabIcon] (folha), evitando recompor a barra inteira,
 *   rótulos e abas inativas a cada quadro da transição.
 */
@Composable
fun PautaBottomBar(
    selectedTab: PautaTab,
    onSelectTab: (PautaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val haptic = rememberPautaHaptics()
    val density = LocalDensity.current

    val targetIndex = selectedTab.ordinal
    var fromIndex by remember { mutableIntStateOf(targetIndex) }
    val pillIndexState = remember { mutableFloatStateOf(targetIndex.toFloat()) }
    val elapsedMsState = remember { mutableFloatStateOf(PautaMotionTokens.S03_BOTTOM_BAR_MS.toFloat()) }
    var innerWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(targetIndex) {
        if (targetIndex == fromIndex && elapsedMsState.floatValue >= PautaMotionTokens.S03_BOTTOM_BAR_MS.toFloat()) {
            return@LaunchedEffect
        }
        val startPos = pillIndexState.floatValue
        val previousTabIndex = fromIndex
        if (startPos == targetIndex.toFloat()) {
            fromIndex = targetIndex
            elapsedMsState.floatValue = PautaMotionTokens.S03_BOTTOM_BAR_MS.toFloat()
            return@LaunchedEffect
        }
        if (previousTabIndex != targetIndex) {
            haptic(PautaHapticKind.Selection)
        }
        if (policyState.value.reduced) {
            fromIndex = targetIndex
            pillIndexState.floatValue = targetIndex.toFloat()
            elapsedMsState.floatValue = PautaMotionTokens.S03_BOTTOM_BAR_MS.toFloat()
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S03_BOTTOM_BAR_MS, { policyState.value }) { t ->
            elapsedMsState.floatValue = t
            val progress = PautaMotionMath.trackProgress(
                t,
                0,
                PautaMotionTokens.S03_BOTTOM_BAR_MS,
                PautaMotionTokens.CriticalSpring,
            )
            pillIndexState.floatValue = PautaMotionMath.lerp(startPos, targetIndex.toFloat(), progress)
        }
        fromIndex = targetIndex
        pillIndexState.floatValue = targetIndex.toFloat()
    }

    val pillWidthDp = 52.dp
    val pillHeightDp = 30.dp
    val pillWidthPx = with(density) { pillWidthDp.toPx() }
    val tabCount = PautaTab.entries.size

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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .height(PautaDimens.NavBarHeight)
                .clip(RoundedCornerShape(PautaDimens.Radius32))
                .background(colors.navBackground)
                .padding(horizontal = PautaDimens.Space8)
                .onSizeChanged { innerWidthPx = it.width.toFloat() },
        ) {
            // Cápsula única em camada de desenho (zero recomposição por quadro).
            if (innerWidthPx > 0f) {
                val slotWidthPx = innerWidthPx / tabCount
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(bottom = 18.dp)
                        .size(width = pillWidthDp, height = pillHeightDp)
                        .graphicsLayer {
                            val centerX = (pillIndexState.floatValue + 0.5f) * slotWidthPx
                            translationX = centerX - (pillWidthPx / 2f)
                        }
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(colors.navSelection),
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize(),
            ) {
                PautaTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val isLeaving = tab.ordinal == fromIndex && tab.ordinal != targetIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .clip(RoundedCornerShape(PautaDimens.Radius20))
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) onSelectTab(tab)
                                },
                            )
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(width = pillWidthDp, height = pillHeightDp),
                        ) {
                            AnimatedTabIcon(
                                iconRes = tab.iconRes,
                                isSelected = isSelected,
                                isLeaving = isLeaving,
                                elapsedMsState = elapsedMsState,
                                activeColor = colors.textOnPastel,
                                inactiveColor = colors.navContent,
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            style = PautaTextStyles.Caption13.copy(color = colors.navContent),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Leaf composable: apenas os ícones em transição recompõem durante a cena 03A. */
@Composable
private fun AnimatedTabIcon(
    @DrawableRes iconRes: Int,
    isSelected: Boolean,
    isLeaving: Boolean,
    elapsedMsState: State<Float>,
    activeColor: Color,
    inactiveColor: Color,
) {
    val tint = when {
        isSelected -> {
            val enterP = PautaMotionMath.trackProgress(
                elapsedMsState.value,
                PautaMotionTokens.S03_NEW_ICON_START,
                PautaMotionTokens.S03_BOTTOM_BAR_MS,
                PautaMotionTokens.CriticalSpring,
            )
            lerpColor(inactiveColor, activeColor, enterP)
        }
        isLeaving -> {
            val leaveP = PautaMotionMath.trackProgress(
                elapsedMsState.value,
                0,
                PautaMotionTokens.S03_OLD_ICON_END,
                PautaMotionTokens.CriticalSpring,
            )
            lerpColor(activeColor, inactiveColor, leaveP)
        }
        else -> inactiveColor
    }
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}
