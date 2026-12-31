package app.pauta.ui.motion

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlin.coroutines.coroutineContext

@Immutable
data class PautaMotionPolicy(
    val reduced: Boolean = false,
    val hapticsEnabled: Boolean = true,
) {
    fun effectiveDuration(ms: Int): Int = if (reduced) 0 else ms.coerceAtLeast(0)
}

val LocalPautaMotionPolicy = staticCompositionLocalOf { PautaMotionPolicy() }

/**
 * Observador único de redução de movimento do sistema (`ANIMATOR_DURATION_SCALE`).
 * A escala não nula do Android é aplicada uma única vez através de [MotionDurationScale].
 */
@Composable
fun ProvidePautaMotionPolicy(
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var systemDisabled by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemDisabled = !ValueAnimator.areAnimatorsEnabled()
            }
        }
        val registered = runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        }.isSuccess
        systemDisabled = !ValueAnimator.areAnimatorsEnabled()
        onDispose {
            if (registered) {
                runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    CompositionLocalProvider(
        LocalPautaMotionPolicy provides PautaMotionPolicy(
            reduced = systemDisabled,
            hapticsEnabled = hapticsEnabled,
        ),
        content = content,
    )
}

/**
 * Relógio único baseado em `withFrameNanos` para coordenar trilhas de uma mesma cena.
 * Respeita `MotionDurationScale` uma única vez e entrega o estado final imediatamente
 * quando `reduced == true` ou `scaleFactor == 0f`.
 */
suspend fun pautaMotionClock(
    durationMs: Int,
    policy: () -> PautaMotionPolicy,
    onFrame: (elapsedMs: Float) -> Unit,
) {
    val systemScale = coroutineContext[MotionDurationScale]
    if (durationMs <= 0 || policy().reduced || systemScale?.scaleFactor == 0f) {
        onFrame(durationMs.toFloat())
        return
    }
    onFrame(0f)
    var previousNanos = withFrameNanos { it }
    var elapsedMs = 0f
    while (elapsedMs < durationMs.toFloat()) {
        val nowNanos = withFrameNanos { it }
        val scale = systemScale?.scaleFactor ?: 1f
        if (policy().reduced || scale <= 0f) {
            onFrame(durationMs.toFloat())
            return
        }
        elapsedMs += ((nowNanos - previousNanos).coerceAtLeast(0L) / 1_000_000.0).toFloat() / scale
        previousNanos = nowNanos
        onFrame(elapsedMs.coerceAtMost(durationMs.toFloat()))
    }
}

/** Feedbacks hápticos semânticos especificados no Motion Design 1.0. */
enum class PautaHapticKind {
    /** Troca de aba (03) e seleção de data no calendário (14). */
    Selection,
    /** Confirmação após persistência real (08, 09, 10, 11, 17, 19). */
    Confirm,
    /** Erro de validação preservando dados digitados (20). */
    Error,
}

/** Impede disparos duplicados em toques muito rápidos sem bloquear confirmações/erros reais. */
internal class PautaHapticThrottle(private val minSelectionIntervalMs: Long = 55L) {
    private var lastSelectionMs: Long? = null

    fun shouldEmit(kind: PautaHapticKind, nowMs: Long): Boolean {
        if (kind != PautaHapticKind.Selection) return true
        val last = lastSelectionMs
        if (last != null && nowMs - last < minSelectionIntervalMs) return false
        lastSelectionMs = nowMs
        return true
    }
}

private val SharedHapticThrottle = PautaHapticThrottle()

internal fun nativeHapticConstant(kind: PautaHapticKind): Int = when (kind) {
    PautaHapticKind.Selection -> if (Build.VERSION.SDK_INT >= 34) {
        HapticFeedbackConstants.SEGMENT_TICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    PautaHapticKind.Confirm -> if (Build.VERSION.SDK_INT >= 30) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }
    PautaHapticKind.Error -> if (Build.VERSION.SDK_INT >= 30) {
        HapticFeedbackConstants.REJECT
    } else {
        HapticFeedbackConstants.LONG_PRESS
    }
}

@Composable
fun rememberPautaHaptics(): (PautaHapticKind) -> Unit {
    val view: View = LocalView.current
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    return remember(view) {
        { kind ->
            if (policyState.value.hapticsEnabled &&
                SharedHapticThrottle.shouldEmit(kind, SystemClock.elapsedRealtime())
            ) {
                // Sem flags de override para sempre respeitar as preferências de vibração do Android.
                view.performHapticFeedback(nativeHapticConstant(kind))
            }
        }
    }
}
