package com.twoverse.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.domain.Rules
import com.twoverse.app.notify.Notifier
import com.twoverse.app.notify.Push
import kotlinx.coroutines.launch

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember(label) { mutableStateOf(value) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, { on = it; onChange(it) })
    }
}

/** A settings row that opens in place. */
@Composable
private fun Section(icon: String, title: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 22.sp)
            Text("  $title", Modifier.weight(1f), fontSize = 16.sp)
            Text(if (open) "⌄" else "›", color = Gold, fontSize = 24.sp)
        }
        if (open) content()
    }
}

@Composable
fun MoreScreen(space: Space, state: UiState, viewModel: AppViewModel) {
    val settings = space.app.settings
    val activity = LocalContext.current as? Activity
    var world by rememberSaveable(space.snapshot.couple?.name) { mutableStateOf(space.snapshot.couple?.name.orEmpty()) }
    val accountName = space.snapshot.me?.accountName?.ifEmpty { space.myName } ?: space.myName
    var name by remember(space.snapshot.userId, accountName) { mutableStateOf(accountName) }
    var confirming by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var currency by remember { mutableStateOf(settings.currency) }
    var section by rememberSaveable { mutableStateOf("") }
    fun toggle(key: String) { section = if (section == key) "" else key }
    val photo = rememberFilePicker(space) { setAvatar(space, it) }

    Title("More ✨")

    Panel("Our World") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🏰", fontSize = 40.sp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) { Field(world, { world = it }, "World name") }
        }
        RoyalButton(onClick = { viewModel.renameSpace(world) }, enabled = !state.busy && !state.offline, modifier = Modifier.fillMaxWidth()) {
            Text("Rename for both of us")
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            listOfNotNull(space.snapshot.me, space.snapshot.partner).forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(space, it.slot, 56.dp)
                    Text(it.displayName)
                }
            }
        }
    }

    PartnerNickname(space, viewModel, !state.offline)

    Panel("Account") {
        Hint("Signed in as ${space.app.backend.currentEmail()}. Changes here affect only this account.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(space, space.mySlot, 60.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) { Field(name, { name = it }, "Your account name") }
        }
        TextButton(onClick = { photo(arrayOf("image/*")) }) { Text("📷 Change profile picture") }
        RoyalButton(onClick = {
            val problem = Rules.displayNameError(name)
            when {
                problem != null -> space.toast(problem)
                name.trim() == accountName -> space.toast("That is already your name.")
                else -> confirming = "name"
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = !state.offline) { Text("Change my name") }
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(),
            label = { Text("🔒 New password") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { Text(if (showPassword) "🙈" else "👁️", Modifier.clickable { showPassword = !showPassword }.padding(8.dp)) },
        )
        RoyalButton(onClick = {
            if (password.length < 8) space.toast("Password needs at least 8 characters.")
            else confirming = "password"
        }, modifier = Modifier.fillMaxWidth(), enabled = !state.offline) { Text("Change password") }
        Hint("Currency")
        Chips(listOf("₹", "$", "€", "£").map { it to it }, currency) { currency = it; settings.currency = it }
    }

    if (confirming == "name") {
        val before = accountName
        val after = name.trim()
        ConfirmWithPassword(space, "Change your name?", "\"$before\" will become \"$after\". Your partner will see it, and the change is recorded.", { confirming = "" }) {
            val changed = space.app.backend.updateName(after, before)
            viewModel.onForeground()
            if (changed) "Your name was changed." else "Your name had already changed elsewhere. Check it and try again."
        }
    }
    if (confirming == "password") {
        ConfirmWithPassword(space, "Change your password?", "Other phones signed in to this account will be signed out.", { confirming = "" }) {
            space.app.backend.changePassword(password)
            password = ""
            "Password changed."
        }
    }

    Panel("Your data") {
        Hint("A backup includes chat, money, plans, tasks, goals, memories and their files. It is not encrypted.")
        SaveBackupButton(space.app, viewModel, !state.busy)
        RestoreBackupButton(space.app, viewModel, !state.busy && !state.offline)
    }

    Section("⚙️", "App settings & privacy", section == "app", { toggle("app") }) {
        Toggle("Hide message text in notifications", settings.hidePreviews) { settings.hidePreviews = it }
        Toggle("Send read receipts", settings.readReceipts) { settings.readReceipts = it }
        Toggle("Share when I'm online", settings.shareLastSeen) { settings.shareLastSeen = it }
        Toggle("Block screenshots", settings.blockScreenshots) {
            settings.blockScreenshots = it
            if (it) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        Text(
            when {
                space.state.offline -> "Offline. Changes are saved here and sent later."
                space.state.pending.isNotEmpty() -> "${space.state.pending.size} changes waiting to upload."
                else -> "Everything is synchronised."
            },
        )
        if (space.state.failed > 0) Text("${space.state.failed} changes were refused by the server and are kept only on this phone.")
        TextButton(onClick = { space.app.scope.launch { space.app.syncAndNotify() } }) { Text("Sync now") }
    }

    Section("🔔", "Notifications", section == "notify", { toggle("notify") }) {
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (!it) space.toast("Notifications stay off until allowed in phone settings.")
        }
        Hint(
            if (Push.configured) "This build includes instant push. It needs the server steps in the setup guide."
            else "Instant push is not configured in this build. While the app is closed, news arrives about every 15 minutes.",
        )
        RoyalOutlined(onClick = {
            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Allow notifications") }
        RoyalOutlined(onClick = {
            activity?.startActivity(
                Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(SystemSettings.EXTRA_APP_PACKAGE, space.app.packageName),
            )
        }) { Text("Sounds and phone settings") }
        Notifier.types.forEach { (type, label) -> Toggle(label, settings.enabled(type)) { settings.setEnabled(type, it) } }
    }

    Panel(onClick = { space.navigate("themes") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ThemedIcon("🎨", 22)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("Theme & appearance", fontSize = 16.sp)
                Hint("${Look.prefs.theme().name} · ${Look.prefs.headingFont.label}")
            }
            Text("›", color = Gold, fontSize = 24.sp)
        }
    }

    Section("🎧", "Help & support", section == "help", { toggle("help") }) {
        Text("• Not syncing? Check the internet, then use App settings → Sync now.")
        Text("• Late alerts? Allow notifications and exclude Amoria from battery saving.")
        Text("• Calls stuck on Connecting? Try Wi-Fi; some mobile networks need a relay.")
        Text("• Server paused? Free projects pause when unused; reopen it in the Supabase dashboard.")
        Text("• Keep your memories safe: save a backup now and then.")
        Hint("Amoria is free for you both: no ads, subscriptions or purchases.")
    }

    History(space.snapshot, limit = 3)
    SignOutButton(viewModel, !state.busy, space.state.pending.size + space.state.failed)
}
