package app.pauta.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Registro de limites medidos dos cartões/linhas de origem em coordenadas raiz.
 * Usa [HashMap] (não `mutableStateMapOf`) para não disparar recomposições/invalidações
 * de snapshot durante o scroll das listas.
 */
@Stable
class PautaOriginBoundsRegistry {
    private val bounds = HashMap<String, Rect>()

    fun record(key: String, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds[key] = rect
        }
    }

    fun get(key: String): Rect? = bounds[key]
}

val LocalPautaOriginBounds = staticCompositionLocalOf<PautaOriginBoundsRegistry?> { null }

@Composable
fun ProvidePautaOriginBounds(content: @Composable () -> Unit) {
    val registry = remember { PautaOriginBoundsRegistry() }
    CompositionLocalProvider(LocalPautaOriginBounds provides registry, content = content)
}

@Composable
fun Modifier.capturePautaOrigin(key: String): Modifier {
    val registry = LocalPautaOriginBounds.current ?: return this
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.record(key, coords.boundsInRoot())
        }
    }
}

private class MorphingClipRectShape(
    private val startRect: Rect,
    private val startCornerPx: Float,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val left = PautaMotionMath.lerp(startRect.left.coerceIn(0f, size.width), 0f, progress)
        val top = PautaMotionMath.lerp(startRect.top.coerceIn(0f, size.height), 0f, progress)
        val right = PautaMotionMath.lerp(startRect.right.coerceIn(left, size.width), size.width, progress)
        val bottom = PautaMotionMath.lerp(startRect.bottom.coerceIn(top, size.height), size.height, progress)
        val radius = PautaMotionMath.lerp(startCornerPx, 0f, progress)
        return Outline.Rounded(
            RoundRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                cornerRadius = CornerRadius(radius, radius),
            ),
        )
    }
}

@Stable
class PautaOriginTransitionController internal constructor(
    private val triggerCollapse: (onDone: () -> Unit) -> Unit,
) {
    fun close(onDone: () -> Unit) = triggerCollapse(onDone)
}

/**
 * Contêiner de expansão/recolhimento a partir da origem medida (**04A**, **05A** e **15A**).
 * Se não houver `originRect` ou o movimento estiver reduzido, preserva a navegação sem inventar coordenadas.
 * Nunca produz `titleOffsetYPx` negativo (impede o título de invadir o cabeçalho/barra de status).
 */
@Composable
fun PautaOriginExpandContainer(
    originKey: String,
    openDurationMs: Int,
    openFadeEndMs: Int,
    closeDurationMs: Int,
    closeFadeStartMs: Int,
    originCornerRadius: Dp = 24.dp,
    onDismissComplete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (controller: PautaOriginTransitionController, titleOffsetYPx: Float) -> Unit,
) {
    val registry = LocalPautaOriginBounds.current
    val originRect = remember(originKey) { registry?.get(originKey) }
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val scope = rememberCoroutineScope()
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember(originKey) {
        mutableFloatStateOf(
            if (originRect == null || policyState.value.reduced) openDurationMs.toFloat() else 0f,
        )
    }
    var isClosing by remember(originKey) { mutableStateOf(false) }
    var activeJob by remember(originKey) { mutableStateOf<Job?>(null) }

    LaunchedEffect(originKey) {
        if (originRect == null || policyState.value.reduced) {
            elapsedMs = openDurationMs.toFloat()
            return@LaunchedEffect
        }
        pautaMotionClock(openDurationMs, { policyState.value }) { t ->
            elapsedMs = t
        }
    }

    val controller = remember(originKey, originRect) {
        PautaOriginTransitionController { onDone ->
            if (originRect == null || policyState.value.reduced) {
                onDone()
                return@PautaOriginTransitionController
            }
            if (isClosing) {
                activeJob?.cancel()
                onDone()
                return@PautaOriginTransitionController
            }
            isClosing = true
            activeJob = scope.launch {
                pautaMotionClock(closeDurationMs, { policyState.value }) { t ->
                    elapsedMs = t
                }
                onDone()
            }
        }
    }

    val morphProgress: Float
    val alphaValue: Float
    if (originRect == null || policyState.value.reduced) {
        morphProgress = 1f
        alphaValue = 1f
    } else if (!isClosing) {
        morphProgress = PautaMotionMath.trackProgress(
            elapsedMs,
            0,
            openDurationMs,
            PautaMotionTokens.EmphasizedDecelerate,
        )
        alphaValue = PautaMotionMath.trackProgress(
            elapsedMs,
            0,
            openFadeEndMs,
            PautaMotionTokens.EmphasizedDecelerate,
        )
    } else {
        morphProgress = 1f - PautaMotionMath.trackProgress(
            elapsedMs,
            0,
            closeDurationMs,
            PautaMotionTokens.EmphasizedAccelerate,
        )
        alphaValue = 1f - PautaMotionMath.trackProgress(
            elapsedMs,
            closeFadeStartMs,
            closeDurationMs,
            PautaMotionTokens.EmphasizedAccelerate,
        )
    }

    val titleOffsetYPx = if (
        originRect != null &&
        !policyState.value.reduced &&
        morphProgress < 0.999f &&
        containerHeightPx > 0f
    ) {
        val startOffset = (originRect.top - 96f).coerceIn(0f, containerHeightPx * 0.45f)
        PautaMotionMath.lerp(startOffset, 0f, morphProgress).coerceAtLeast(0f)
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerHeightPx = it.height.toFloat() }
            .graphicsLayer {
                alpha = alphaValue
                if (originRect != null && !policyState.value.reduced && morphProgress < 0.999f) {
                    clip = true
                    shape = MorphingClipRectShape(
                        startRect = originRect,
                        startCornerPx = originCornerRadius.toPx(),
                        progress = morphProgress,
                    )
                }
            },
    ) {
        content(controller, titleOffsetYPx)
    }
}
