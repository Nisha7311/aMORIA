package com.twoverse.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.isImeVisible
import com.twoverse.app.domain.Plans
import com.twoverse.app.domain.live
import com.twoverse.app.domain.text
import androidx.activity.compose.BackHandler
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.call.CallManager
import com.twoverse.app.call.CallState
import com.twoverse.app.call.Phase
import com.twoverse.app.data.Snapshot
import com.twoverse.app.domain.Chat
import com.twoverse.app.notify.Push
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** Asks for call permissions, then runs the action. */
@Composable
private fun rememberCallGate(onDenied: () -> Unit): (Boolean, () -> Unit) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.isNotEmpty() && result.values.all { it }) waiting?.invoke() else onDenied()
        waiting = null
    }
    return { video, action ->
        val needed = listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA.takeIf { video })
        if (needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            action()
        } else {
            waiting = action
            launcher.launch(needed.toTypedArray())
        }
    }
}

@Composable
fun MainScreen(
    state: UiState,
    snapshot: Snapshot,
    viewModel: AppViewModel,
    target: String?,
    onTargetUsed: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as TwoVerseApp
    val owner = LocalLifecycleOwner.current
    var route by rememberSaveable { mutableStateOf("home") }
    val shared by app.engine.state.collectAsStateWithLifecycle()
    val call by app.calls.state.collectAsStateWithLifecycle()

    LaunchedEffect(target) {
        if (target != null) {
            route = if (target == "call") "chat" else target
            onTargetUsed()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        Push.token(app::registerPush)
    }

    // While visible: follow server changes, with a slow tick as a safety net.
    LaunchedEffect(snapshot.userId, snapshot.couple?.id, snapshot.members.size) {
        app.openSpace(snapshot)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Calls are checked on their own short cycle, never waiting behind a sync or download.
            launch {
                while (true) {
                    app.calls.poll()
                    delay(2_500)
                }
            }
            launch {
                app.backend.changes().catch { }.conflate().collect {
                    app.syncAndNotify()
                }
            }
            while (true) {
                app.syncAndNotify()
                if (app.settings.shareLastSeen) runCatching { app.backend.touchPresence() }
                delay(25_000)
            }
        }
    }

    val space = Space(app, snapshot, shared) { route = it }
    val gate = rememberCallGate { space.toast("Calls need the microphone, and the camera for video. Allow them in Phone settings → Apps → Amoria → Permissions.") }
    BackHandler(route != "home") { route = "home" }

    if (!shared.loaded) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Opening…", color = Cream) }
        return
    }
    if (call.phase != Phase.IDLE) {
        CallScreen(space, app.calls, call) { gate(call.video) { app.calls.accept() } }
        return
    }
    LaunchedEffect(call.note) {
        call.note?.let {
            space.toast(it)
            app.calls.clearNote()
        }
    }

    // Celebrate each goal once, whichever partner finished it.
    var celebrating by remember { mutableStateOf(false) }
    val achieved = shared.items.live("goal").filter { Plans.percent(shared.items, it) >= 100 }
    LaunchedEffect(achieved.map { it.id }) {
        val fresh = achieved.filter { app.settings.firstTime("celebrate:${it.id}") }
        if (fresh.isNotEmpty()) {
            celebrating = true
            space.toast("🏆 Goal achieved: ${fresh.first().text("title")}")
        }
    }

    val unread = Chat.unread(shared.items, shared.coupleId, space.mySlot)
    @OptIn(ExperimentalLayoutApi::class)
    val typing = WindowInsets.isImeVisible
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                // Hidden only while the keyboard is up, to leave room for typing.
                if (!typing) {
                    val tab = when (route) {
                        in planRoutes -> "plans"
                        "themes", "sounds", "routines" -> "more"
                        "memories" -> "home"
                        else -> route
                    }
                    RoyalNavBar(tab, unread) { route = it }
                }
            },
        ) { padding ->
            AnimatedContent(
                targetState = route,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                transitionSpec = {
                    if (!Look.animations) EnterTransition.None togetherWith ExitTransition.None
                    else (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 24 }) togetherWith fadeOut(tween(140))
                },
                label = "page",
            ) { shown ->
                if (shown == "chat") {
                    ChatScreen(space) { video -> gate(video) { app.calls.start(video) } }
                } else {
                    Page {
                        if (state.offline || shared.offline) Panel { Text("Offline. Your changes are saved and will sync later.") }
                        when (shown) {
                            "money" -> MoneyScreen(space)
                            "add" -> QuickAddScreen(space)
                            in planRoutes -> PlansScreen(space, shown)
                            "memories" -> MemoriesScreen(space)
                            "more" -> MoreScreen(space, state, viewModel)
                            "themes" -> ThemeStore(space)
                            "sounds" -> SoundsScreen(space)
                            "routines" -> RoutinesScreen(space)
                            else -> HomeScreen(space)
                        }
                    }
                }
            }
        }
        if (celebrating) Celebration { celebrating = false }
    }
}


