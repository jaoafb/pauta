package app.pauta.ui.motion

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import androidx.core.splashscreen.SplashScreen
import java.util.concurrent.atomic.AtomicBoolean

/**
 * **Cena 01A · Encontro (Encaixe)** — saída coordenada na SplashScreen do sistema.
 * Não cria uma segunda splash, não impõe espera artificial e não executa replay ao retomar.
 * Remove o overlay exatamente uma vez mesmo se cancelado ou com movimento reduzido.
 */
fun installPautaSplashExit(
    splash: SplashScreen,
    onRemoved: () -> Unit = {},
) {
    splash.setOnExitAnimationListener { provider ->
        val removed = AtomicBoolean(false)
        fun removeOnce() {
            if (removed.compareAndSet(false, true)) {
                provider.remove()
                onRemoved()
            }
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            removeOnce()
            return@setOnExitAnimationListener
        }
        val exitDurationMs = (PautaMotionTokens.S01_EXIT_END - PautaMotionTokens.S01_EXIT_START).toLong()
        provider.view.animate()
            .alpha(0f)
            .setDuration(exitDurationMs)
            .setInterpolator(PathInterpolator(0.2f, 0f, 0f, 1f))
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = removeOnce()
                override fun onAnimationCancel(animation: Animator) = removeOnce()
            })
            .start()
    }
}
