package com.twoverse.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.twoverse.app.data.SessionState
import com.twoverse.app.ui.Look
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.twoverse.app.ui.AppViewModel
import com.twoverse.app.ui.SetupNeededScreen
import com.twoverse.app.ui.TwoVerseRoot
import com.twoverse.app.ui.TwoVerseTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels {
        val app = application as TwoVerseApp
        viewModelFactory { initializer { AppViewModel(app.backend, app.cache, app::forgetAccount) } }
    }

    /** The screen a tapped notification asks for. */
    private val target = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TwoVerseApp
        if (app.settings.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState == null) readTarget(intent)
        setContent {
            val appearance by app.appearance.prefs.collectAsState()
            LaunchedEffect(appearance) { Look.bind(appearance) }
            val session by viewModel.state.collectAsState()
            val userId = session.snapshot?.userId
            val signedIn = session.session == SessionState.SIGNED_IN
            // Each account brings its own look; signing out keeps it for the sign-in screen.
            LaunchedEffect(userId, signedIn) {
                if (userId != null) {
                    app.appearance.use(userId)
                    app.sounds.use(userId)
                    Look.loadPhoto(userId)
                    if (signedIn) {
                        app.appearance.sync(userId)
                        app.sounds.sync(userId)
                    }
                } else {
                    Look.loadPhoto(app.appearance.lastAccount)
                }
            }
            TwoVerseTheme {
                if (app.isConfigured) TwoVerseRoot(viewModel, target.value) { target.value = null }
                else SetupNeededScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readTarget(intent)
    }

    private fun readTarget(intent: Intent) {
        val value = intent.getStringExtra(TARGET) ?: return
        // The activity is exported, so only known screen names are accepted.
        if (value in listOf("chat", "money", "plans", "tasks", "goals", "memories", "call", "nudges", "routines")) target.value = value
    }

    companion object {
        const val TARGET = "target"
    }
}
