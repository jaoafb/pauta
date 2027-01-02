package app.pauta

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.pauta.data.reminders.PautaReminderScheduler
import app.pauta.ui.PautaApp
import app.pauta.ui.motion.installPautaSplashExit
import app.pauta.ui.widget.PautaWidgetActions
import app.pauta.ui.widget.PautaWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow

data class PautaLaunchCommand(
    val action: String,
    val courseId: Long? = null,
    val seq: Long = System.nanoTime(),
)

class MainActivity : ComponentActivity() {
    private val launchCommands = MutableStateFlow<PautaLaunchCommand?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val pautaApp = application as PautaApplication
        splashScreen.setKeepOnScreenCondition { pautaApp.container.recoveryGate.isRecoveryPending }
        installPautaSplashExit(splash = splashScreen)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        dispatchLaunchIntent(intent)
        setContent {
            PautaApp(launchCommands = launchCommands)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as? PautaApplication)?.container?.refreshClock()
    }

    override fun onStop() {
        super.onStop()
        PautaWidgetUpdater.updateAll(this)
        PautaReminderScheduler.sync(this)
    }

    private fun dispatchLaunchIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            PautaWidgetActions.ACTION_OPEN_CALENDAR,
            PautaWidgetActions.ACTION_NEW_COURSE,
            PautaWidgetActions.ACTION_IMPORT_PDF,
            PautaWidgetActions.ACTION_OPEN_COURSE,
            -> {
                val courseId = intent.getLongExtra(PautaWidgetActions.EXTRA_COURSE_ID, -1L).takeIf { it > 0L }
                launchCommands.value = PautaLaunchCommand(action = action, courseId = courseId)
            }
        }
    }
}
