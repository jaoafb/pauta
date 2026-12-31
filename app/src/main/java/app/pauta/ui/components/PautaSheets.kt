package app.pauta.ui.components

import android.graphics.Color as AndroidColor
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.pauta.R
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Insets reais da Activity host propagados aos `Dialog`s de bottom sheet,
 * evitando sobreposição com a barra de gestos/teclado em dispositivos Samsung/One UI
 * onde `Dialog` pode receber insets zerados no primeiro frame.
 */
@Immutable
data class PautaHostInsets(
    val statusBarTopPx: Int = 0,
    val navigationBarBottomPx: Int = 0,
)

val LocalPautaHostInsets = staticCompositionLocalOf { PautaHostInsets() }

/**
 * Modos de saída de folha conforme `ESPECIFICACAO.md`.
 * Nas cenas 08B, 09A, 10A e 11A, a saída já está embutida na cena — nunca repetir `07A`.
 */
enum class PautaSheetExitMode {
    RELEASE_07A,
    ABSENCE_08B,
    GRADE_09A,
    ASSESSMENT_10A,
    EVENT_11A,
}

@Stable
class PautaSheetController internal constructor(
    private val exitWith: (mode: PautaSheetExitMode, onClosed: () -> Unit) -> Unit,
) {
    fun dismissWith(mode: PautaSheetExitMode, onClosed: () -> Unit) = exitWith(mode, onClosed)
}

/**
 * Folha modal nativa do **pauta · Motion Design 1.0.1**:
 * - **06A · Deslizar** na entrada (`280 ms`, mola crítica normalizada, scrim até 47%).
 * - **07A · Liberar** no arraste, toque fora, botão fechar ou Voltar (`210 ms`, `EmphasizedAccelerate`).
 * - Janela do `Dialog` configurada com `decorFitsSystemWindows = false`, `ADJUST_RESIZE` e barras transparentes.
 * - Cabeçalho fixo e corpo rolável garantindo acesso a todos os botões com teclado ou fonte ampliada.
 */
@Composable
fun PautaModalSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(controller: PautaSheetController) -> Unit,
) {
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val hostInsets = LocalPautaHostInsets.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var enterProgress by remember { mutableFloatStateOf(if (policyState.value.reduced) 1f else 0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var exitMode by remember { mutableStateOf<PautaSheetExitMode?>(null) }
    var exitProgress by remember { mutableFloatStateOf(0f) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        if (policyState.value.reduced) {
            enterProgress = 1f
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S06_SHEET_OPEN_MS, { policyState.value }) { t ->
            enterProgress = PautaMotionMath.trackProgress(
                t,
                0,
                PautaMotionTokens.S06_SHEET_OPEN_MS,
                PautaMotionTokens.CriticalSpring,
            )
        }
    }

    fun runExit(mode: PautaSheetExitMode, onClosed: () -> Unit) {
        if (exitMode != null) return
        activeJob?.cancel()
        if (policyState.value.reduced) {
            onClosed()
            return
        }
        exitMode = mode
        val duration = when (mode) {
            PautaSheetExitMode.RELEASE_07A -> PautaMotionTokens.S07_SHEET_CLOSE_MS
            PautaSheetExitMode.ABSENCE_08B -> PautaMotionTokens.S08B_SHEET_END
            PautaSheetExitMode.GRADE_09A -> PautaMotionTokens.S09_SHEET_END
            PautaSheetExitMode.ASSESSMENT_10A -> PautaMotionTokens.S10_SHEET_EXIT_END
            PautaSheetExitMode.EVENT_11A -> PautaMotionTokens.S11_SHEET_EXIT_END
        }
        val easing = when (mode) {
            PautaSheetExitMode.RELEASE_07A -> PautaMotionTokens.EmphasizedAccelerate
            PautaSheetExitMode.ABSENCE_08B -> PautaMotionTokens.Standard
            PautaSheetExitMode.GRADE_09A,
            PautaSheetExitMode.ASSESSMENT_10A,
            PautaSheetExitMode.EVENT_11A -> PautaMotionTokens.EmphasizedDecelerate
        }
        activeJob = scope.launch {
            pautaMotionClock(duration, { policyState.value }) { t ->
                exitProgress = PautaMotionMath.trackProgress(t, 0, duration, easing)
            }
            onClosed()
        }
    }

    val controller = remember {
        PautaSheetController { mode, onClosed -> runExit(mode, onClosed) }
    }

    val dragState = rememberDraggableState { delta ->
        if (exitMode == null) {
            dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
        }
    }

    val effectiveHeight = if (sheetHeightPx > 0f) sheetHeightPx else with(density) { 420.dp.toPx() }
    val dragDismissFraction = (dragOffsetPx / effectiveHeight).coerceIn(0f, 1f)

    val translationYPx: Float
    val sheetAlpha: Float
    val scrimFraction: Float

    val currentExit = exitMode
    if (currentExit == null) {
        translationYPx = effectiveHeight * (1f - enterProgress) + dragOffsetPx
        sheetAlpha = 1f
        scrimFraction = enterProgress * (1f - dragDismissFraction)
    } else {
        scrimFraction = (1f - dragDismissFraction) * (1f - exitProgress)
        when (currentExit) {
            PautaSheetExitMode.RELEASE_07A,
            PautaSheetExitMode.GRADE_09A -> {
                translationYPx = dragOffsetPx + (effectiveHeight - dragOffsetPx).coerceAtLeast(0f) * exitProgress
                sheetAlpha = 1f
            }
            PautaSheetExitMode.ABSENCE_08B -> {
                translationYPx = dragOffsetPx + with(density) { PautaMotionTokens.SheetExit08BOffsetY.toPx() } * exitProgress
                sheetAlpha = 1f - exitProgress
            }
            PautaSheetExitMode.ASSESSMENT_10A,
            PautaSheetExitMode.EVENT_11A -> {
                translationYPx = dragOffsetPx + with(density) { PautaMotionTokens.SheetExitFormOffsetY.toPx() } * exitProgress
                sheetAlpha = 1f - exitProgress
            }
        }
    }

    Dialog(
        onDismissRequest = { runExit(PautaSheetExitMode.RELEASE_07A, onDismiss) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // Configura janela edge-to-edge + resize de teclado dentro do Dialog.
        val dialogView = LocalView.current
        LaunchedEffect(dialogView, colors.isDark) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window.statusBarColor = AndroidColor.TRANSPARENT
            window.navigationBarColor = AndroidColor.TRANSPARENT
            val applyDialogBars = {
                val controllerCompat = WindowCompat.getInsetsController(window, window.decorView)
                // Topo sempre tem scrim escuro de 47%: ícones claros mantêm contraste em ambos os temas.
                controllerCompat.isAppearanceLightStatusBars = false
                controllerCompat.isAppearanceLightNavigationBars = !colors.isDark
            }
            applyDialogBars()
            dialogView.post { applyDialogBars() }
        }

        val dialogStatusTopPx = WindowInsets.statusBars.getTop(density)
        val dialogNavBottomPx = WindowInsets.navigationBars.getBottom(density)
        val dialogImeBottomPx = WindowInsets.ime.getBottom(density)

        val safeTopDp = with(density) { max(dialogStatusTopPx, hostInsets.statusBarTopPx).toDp() }
        val safeNavBottomPx = max(dialogNavBottomPx, hostInsets.navigationBarBottomPx)
        val safeBottomDp = with(density) { max(safeNavBottomPx, dialogImeBottomPx).toDp() }

        BackHandler(enabled = exitMode == null) {
            runExit(PautaSheetExitMode.RELEASE_07A, onDismiss)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Scrim até 47% conforme cena 06A, sem alterar escala do fundo.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimFraction.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = PautaMotionTokens.SheetScrimMaxAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = exitMode == null,
                    ) { runExit(PautaSheetExitMode.RELEASE_07A, onDismiss) },
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(top = safeTopDp + PautaDimens.Space24)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = translationYPx
                        alpha = sheetAlpha
                    }
                    .clip(RoundedCornerShape(topStart = PautaDimens.Radius32, topEnd = PautaDimens.Radius32))
                    .background(colors.surfaceBackground)
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        enabled = exitMode == null,
                        onDragStopped = { velocity ->
                            val shouldDismiss = dragOffsetPx > effectiveHeight * 0.30f || velocity > 1400f
                            if (shouldDismiss) {
                                runExit(PautaSheetExitMode.RELEASE_07A, onDismiss)
                            } else {
                                val start = dragOffsetPx
                                activeJob?.cancel()
                                activeJob = scope.launch {
                                    pautaMotionClock(PautaMotionTokens.S06_SHEET_OPEN_MS, { policyState.value }) { t ->
                                        val p = PautaMotionMath.trackProgress(
                                            t,
                                            0,
                                            PautaMotionTokens.S06_SHEET_OPEN_MS,
                                            PautaMotionTokens.CriticalSpring,
                                        )
                                        dragOffsetPx = PautaMotionMath.lerp(start, 0f, p)
                                    }
                                    dragOffsetPx = 0f
                                }
                            }
                        },
                    ),
            ) {
                // Alça superior fixa
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.borderControl.copy(alpha = 0.6f)),
                    )
                }

                // Cabeçalho fixo (título + fechar sempre visíveis mesmo com scroll/teclado)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = subtitle,
                                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                            )
                        }
                    }
                    PautaIconButton(
                        iconRes = R.drawable.ic_close,
                        contentDescription = "Fechar",
                        onClick = { runExit(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                    )
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space16))

                // Corpo rolável recortado acima da barra de gestos / teclado.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(bottom = safeBottomDp)
                        .clipToBounds()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space24),
                ) {
                    content(controller)
                }
            }
        }
    }
}

@Composable
fun PautaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirmar",
    dismissLabel: String = "Cancelar",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.surfaceBackground,
            shape = RoundedCornerShape(PautaDimens.Radius28),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(PautaDimens.Space24)) {
                Text(
                    text = title,
                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = message,
                    style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space24))
                PautaPrimaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    containerColor = if (isDestructive) colors.feedbackError else colors.actionPrimary,
                    contentColor = if (isDestructive) colors.surfaceBackground else colors.actionOnPrimary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                PautaTextButton(
                    text = dismissLabel,
                    onClick = onDismiss,
                    color = colors.textPrimary,
                    fullWidth = true,
                )
            }
        }
    }
}

@Composable
fun PautaSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        var toastAlpha by remember(data) {
            mutableFloatStateOf(if (policyState.value.reduced) 1f else 0f)
        }
        LaunchedEffect(data) {
            if (policyState.value.reduced) {
                toastAlpha = 1f
                return@LaunchedEffect
            }
            val duration = PautaMotionTokens.S08B_TOAST_END - PautaMotionTokens.S08B_TOAST_START
            pautaMotionClock(duration, { policyState.value }) { t ->
                toastAlpha = PautaMotionMath.trackProgress(t, 0, duration, PautaMotionTokens.Standard)
            }
        }
        Snackbar(
            snackbarData = data,
            containerColor = colors.navBackground,
            contentColor = colors.navContent,
            actionColor = colors.navSelection,
            shape = RoundedCornerShape(PautaDimens.Radius20),
            modifier = Modifier
                .graphicsLayer { alpha = toastAlpha }
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                .padding(bottom = PautaDimens.Space8),
        )
    }
}
