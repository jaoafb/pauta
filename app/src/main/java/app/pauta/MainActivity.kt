package app.pauta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.pauta.ui.PautaApp
import app.pauta.ui.motion.installPautaSplashExit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val pautaApp = application as PautaApplication
        splashScreen.setKeepOnScreenCondition { pautaApp.container.recoveryGate.isRecoveryPending }
        installPautaSplashExit(splash = splashScreen)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PautaApp()
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? PautaApplication)?.container?.refreshClock()
    }
}
