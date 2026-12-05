package com.twoverse.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.sp
import com.twoverse.app.R
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.data.SessionState
import com.twoverse.app.data.Snapshot
import com.twoverse.app.domain.Rules

@Composable
fun TwoVerseRoot(viewModel: AppViewModel, target: String?, onTargetUsed: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onForeground() }

    FantasySky {
        val snapshot = state.snapshot
        when {
            state.session == SessionState.LOADING -> Loading()
            state.session == SessionState.SIGNED_OUT ->
                if (snapshot == null) AuthScreen(state, viewModel) else SavedCopyScreen(state, snapshot, viewModel)
            snapshot == null -> Page {
                Title("Opening your world…")
                if (state.busy) CircularProgressIndicator()
                RoyalButton(onClick = viewModel::onForeground) { Text("Retry") }
                SignOutButton(viewModel, !state.busy)
            }
            !snapshot.isPaired -> LinkScreen(state, snapshot, viewModel)
            else -> MainScreen(state, snapshot, viewModel, target, onTargetUsed)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 80.dp))
    }
}

@Composable
private fun Loading() {
    val beat by rememberLoop(1200)
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Text("💖", fontSize = 56.sp, modifier = Modifier.scale(1f + 0.15f * kotlin.math.sin(beat * 6.2832f)))
    }
}

@Composable
fun SetupNeededScreen() = FantasySky {
    Page {
        Title("Amoria 👑", "Two hearts. One kingdom.")
        Banner(R.drawable.art_couple, 310f / 125f)
        Panel {
            Text("This build has no server settings.")
            Text("Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties, then rebuild. See docs/SETUP.md.")
        }
    }
}

@Composable
private fun AuthScreen(state: UiState, viewModel: AppViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // never written to saved instance state
    Page {
        Title("Amoria 👑", "Two hearts. One kingdom.")
        Banner(R.drawable.art_couple, 310f / 125f)
        Panel {
            if (creating) Field(name, { name = it }, "Your name")
            Field(email, { email = it }, "Email", KeyboardType.Email)
            Field(password, { password = it }, "Password", KeyboardType.Password)
            RoyalButton(
                onClick = {
                    if (creating) viewModel.signUp(name, email, password) else viewModel.signIn(email, password)
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.busy) "Please wait…" else if (creating) "Create account" else "Sign in") }
            TextButton(onClick = { creating = !creating }, modifier = Modifier.fillMaxWidth()) {
                Text(if (creating) "I already have an account" else "Create a new account")
            }
        }
        if (state.savedCopy != null) {
            RoyalOutlined(onClick = viewModel::openSavedCopy) { Text("Open the copy saved on this phone") }
        }
    }
}

@Composable
private fun SavedCopyScreen(state: UiState, snapshot: Snapshot, viewModel: AppViewModel) {
    val app = LocalContext.current.applicationContext as TwoVerseApp
    LaunchedEffect(snapshot.userId) { app.openSpace(snapshot) }
    val shared by app.engine.state.collectAsStateWithLifecycle()
    Page {
        Panel {
            Text("You are not signed in. This is the read-only copy saved on this phone.")
            Hint("${shared.items.count { !it.deleted && it.kind != "receipt" }} saved records. A backup includes all of them.")
            SaveBackupButton(app, viewModel, !state.busy)
            TextButton(onClick = viewModel::closeSavedCopy) { Text("Back to sign in") }
        }
        Title(snapshot.couple?.name.orEmpty())
        History(snapshot, limit = 20)
    }
}

@Composable
private fun LinkScreen(state: UiState, snapshot: Snapshot, viewModel: AppViewModel) {
    var worldName by rememberSaveable { mutableStateOf("Our World") }
    var code by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    Page {
        Title("Link your two hearts", "One of you invites, the other joins.")
        if (state.offline) Panel { Text("Offline. Showing the last saved information.") }

        Panel {
            val couple = snapshot.couple
            if (couple == null) {
                Text("Start a new world", style = MaterialTheme.typography.titleLarge)
                Field(worldName, { worldName = it }, "World name")
                RoyalButton(onClick = { viewModel.createSpace(worldName) }, enabled = !state.busy) { Text("Create world") }
            } else {
                Text(couple.name, style = MaterialTheme.typography.titleLarge)
                val invite = state.invite
                if (invite != null) {
                    Text("Your partner scans this or types the code. Valid for 24 hours, one use.")
                    QrCode(Rules.inviteLink(invite.code), Modifier.size(220.dp).align(Alignment.CenterHorizontally))
                    Text(
                        Rules.formatInvite(invite.code),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                RoyalButton(onClick = viewModel::createInvite, enabled = !state.busy) {
                    Text(if (invite == null) "Show invite code" else "Make a new code")
                }
            }
        }

        Panel {
            Text("Join your partner", style = MaterialTheme.typography.titleLarge)
            if (snapshot.couple != null) Text("Joining replaces the empty world you created.")
            Field(code, { code = it }, "Invite code")
            RoyalButton(onClick = { viewModel.redeem(code) }, enabled = !state.busy) { Text("Join") }
            RoyalOutlined(
                enabled = !state.busy,
                onClick = {
                    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(context, options).startScan()
                        .addOnSuccessListener { viewModel.redeem(it.rawValue.orEmpty()) }
                        .addOnFailureListener { viewModel.show("Scanner unavailable. Type the code instead.") }
                },
            ) { Text("Scan QR code") }
        }
        SignOutButton(viewModel, !state.busy)
    }
}

@Composable
private fun QrCode(content: String, modifier: Modifier) {
    val image = remember(content) {
        val size = 480
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { i ->
            if (matrix[i % size, i / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(modifier) {
        Image(image, "Invite QR code", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
    }
}
