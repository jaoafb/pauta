package app.pauta.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.ui.theme.PautaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * **Cena 21A · Pressão** (`140 ms`, `[0.4, 0, 0.2, 1]`): escala `1f -> 0.96f -> 1f`.
 * Interrompe imediatamente quando houver cancelamento/arraste ou movimento reduzido.
 */
fun Modifier.pautaPressScale(interactionSource: InteractionSource): Modifier = composed {
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    var scale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(interactionSource) {
        var pressJob: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressJob?.cancel()
                    if (policyState.value.reduced) {
                        scale = 1f
                    } else {
                        pressJob = launch {
                            pautaMotionClock(PautaMotionTokens.S21_PRESS_MS, { policyState.value }) { t ->
                                scale = PautaMotionMath.pressScale(t)
                            }
                            scale = 1f
                        }
                    }
                }
                is PressInteraction.Cancel -> {
                    pressJob?.cancel()
                    scale = 1f
                }
                is PressInteraction.Release -> {
                    // Se ainda estiver no pulso rápido de 140 ms, deixa concluir naturalmente até 1f.
                }
            }
        }
    }

    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * **Cena 18A · Percurso** (`1100 ms`, `[0.4, 0, 0.2, 1]`):
 * Trilho indeterminado com trecho de 34% que percorre a largura sem simular porcentagem.
 * Interrompe imediatamente quando `active == false`. Exibe sinal estático em modo reduzido.
 */
@Composable
fun PautaReadingTrack(
    active: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    trackColor: Color = PautaTheme.colors.borderSubtle,
    indicatorColor: Color = PautaTheme.colors.actionAccent,
) {
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    var rawFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active, policyState.value.reduced) {
        if (!active || policyState.value.reduced) {
            rawFraction = 0.2f
            return@LaunchedEffect
        }
        var previous = withFrameNanos { it }
        var elapsed = 0f
        while (true) {
            val now = withFrameNanos { it }
            if (policyState.value.reduced) {
                rawFraction = 0.2f
                return@LaunchedEffect
            }
            elapsed += ((now - previous).coerceAtLeast(0L) / 1_000_000.0).toFloat()
            previous = now
            val cycle = (elapsed % PautaMotionTokens.S18_READ_DOCUMENT_MS) / PautaMotionTokens.S18_READ_DOCUMENT_MS
            rawFraction = cycle
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height)),
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = corner)
        val segWidth = size.width * PautaMotionTokens.ReadingSegmentFraction
        val offsetX = if (policyState.value.reduced) {
            (size.width - segWidth) / 2f
        } else {
            PautaMotionMath.readingSegmentOffsetPx(rawFraction, size.width)
        }
        drawRoundRect(
            color = indicatorColor,
            topLeft = Offset(offsetX, 0f),
            size = Size(segWidth, size.height),
            cornerRadius = corner,
        )
    }
}

/**
 * **Cena 19A · Traço** (`260 ms`, `[0.2, 0, 0, 1]`):
 * Ícone de confirmação revelado da esquerda para a direita com háptico `Confirm` único.
 */
@Composable
fun PautaSuccessCheck(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    playKey: Any = Unit,
) {
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val haptic = rememberPautaHaptics()
    var reveal by remember(playKey) {
        mutableFloatStateOf(if (policyState.value.reduced) 1f else 0f)
    }

    LaunchedEffect(playKey) {
        haptic(PautaHapticKind.Confirm)
        if (policyState.value.reduced) {
            reveal = 1f
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S19_SUCCESS_MS, { policyState.value }) { t ->
            reveal = PautaMotionMath.trackProgress(
                t,
                0,
                PautaMotionTokens.S19_SUCCESS_MS,
                PautaMotionTokens.EmphasizedDecelerate,
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .drawWithContent {
                clipRect(right = this.size.width * reveal) {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

/**
 * **Cenas 10A · Inserção e 11A · Horário**:
 * Revelação horizontal esquerda → direita sem deformar o texto interno.
 */
@Composable
fun PautaHorizontalReveal(
    animate: Boolean,
    startDelayMs: Int,
    endMs: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    var reveal by remember(animate) {
        mutableFloatStateOf(if (!animate || policyState.value.reduced) 1f else 0f)
    }

    LaunchedEffect(animate) {
        if (!animate || policyState.value.reduced) {
            reveal = 1f
            return@LaunchedEffect
        }
        pautaMotionClock(endMs, { policyState.value }) { t ->
            reveal = PautaMotionMath.trackProgress(
                t,
                startDelayMs,
                endMs,
                PautaMotionTokens.EmphasizedDecelerate,
            )
        }
    }

    Box(
        modifier = modifier.drawWithContent {
            if (reveal >= 0.999f) {
                drawContent()
            } else {
                clipRect(right = size.width * reveal) {
                    this@drawWithContent.drawContent()
                }
            }
        },
    ) {
        content()
    }
}
