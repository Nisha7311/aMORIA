package com.twoverse.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.twoverse.app.domain.BundledSound
import com.twoverse.app.domain.ImportedSound
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.SoundPrefs
import com.twoverse.app.domain.SoundRef
import com.twoverse.app.notify.DeviceTone
import com.twoverse.app.notify.Notifier
import com.twoverse.app.notify.PhoneSound
import com.twoverse.app.notify.Push
import com.twoverse.app.notify.SoundProblem
import com.twoverse.app.notify.preview
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val audioTypes = arrayOf("audio/*", "application/ogg")

/** Settings → Sounds & Notifications: the list, or the editor for one kind of alert. */
@Composable
fun SoundsScreen(space: Space) {
    val app = space.app
    var editing by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("ringtones") }
    // Android settings can change while the user is away; look again on return.
    var returned by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { returned++ } }
    DisposableEffect(editing, tab) { onDispose { app.preview.stop() } }

    val category = SoundCategory.entries.firstOrNull { it.id == editing }
    if (category != null) {
        BackHandler { editing = "" }
        SoundEditor(space, category, returned) { editing = "" }
        return
    }

    BackHandler { space.navigate("more") }
    val prefs by app.sounds.prefs.collectAsStateWithLifecycle()
    Title("Sounds & Notifications")
    PermissionPanel(space, returned)
    Chips(listOf("ringtones" to "Ringtones", "notices" to "Notification tones", "mine" to "My sounds"), tab) { tab = it }
    when (tab) {
        "ringtones" -> {
            Panel("Incoming calls") {
                SoundCategory.entries.filter { it.ringtone }.forEach { CategoryRow(space, it, prefs) { editing = it.id } }
            }
            RingVolume(space, prefs)
        }
        "notices" -> Panel("Notification tones") {
            SoundCategory.entries.filterNot { it.ringtone }.forEach { CategoryRow(space, it, prefs) { editing = it.id } }
        }
        else -> MySounds(space, prefs)
    }
    Limits()
    var confirming by remember { mutableStateOf(false) }
    TextButton(onClick = { confirming = true }) { Text("Reset all sounds to default", color = Gold) }
    if (confirming) {
        Confirm("Return every sound, vibration and ring volume to the default? Imported files are kept.", "Reset", { confirming = false }) {
            app.preview.stop()
            app.sounds.resetAll()
            syncSounds(space)
        }
    }
}

private fun syncSounds(space: Space) {
    space.app.scope.launch { space.app.sounds.sync(space.snapshot.userId) }
}

@Composable
private fun PermissionPanel(space: Space, returned: Int) {
    val activity = LocalContext.current as? Activity
    var answered by remember { mutableIntStateOf(0) }
    val on = remember(returned, answered) {
        Notifier.allowed(space.app) &&
            space.app.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
    }
    fun openSettings() {
        activity?.startActivity(
            Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(SystemSettings.EXTRA_APP_PACKAGE, space.app.packageName),
        )
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        answered++
        // After two refusals Android no longer asks, so go to the settings screen instead.
        if (!granted && activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false) openSettings()
    }
    Panel {
        if (!on) {
            Text("Notifications are off. Nothing will sound while Amoria is closed.", color = Danger)
            RoyalButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(space.app)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else openSettings()
            }, modifier = Modifier.fillMaxWidth()) { Text("Allow notifications") }
        } else {
            Text("Notifications are allowed.")
            TextButton(onClick = ::openSettings) { Text("Android notification settings", color = Gold) }
        }
        Hint(
            if (Push.configured) "This build includes instant push. It needs the server steps in the setup guide."
            else "Instant push is not configured in this build. While the app is closed, news arrives about every 15 minutes, and calls may be missed.",
        )
    }
}

@Composable
private fun CategoryRow(space: Space, category: SoundCategory, prefs: SoundPrefs, open: () -> Unit) {
    val library = space.app.soundLibrary
    val choice = prefs.choice(category)
    val ref = SoundRef.parse(choice.sound)
    val shown = space.app.settings.enabled(category.id)
    val summary = when {
        !shown -> "Notification off"
        !choice.soundOn -> "Sound off"
        else -> library.title(ref, category.ringtone)
    } + if (choice.vibrate) " · vibrates" else ""
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = open).padding(vertical = 6.dp)) {
            Text(category.label, fontSize = 16.sp)
            Hint(summary)
            if (category.note.isNotEmpty()) Hint(category.note)
        }
        PlayButton(space, "row:${category.id}", ref, category.ringtone)
        Text("›", Modifier.clickable(onClick = open).padding(start = 4.dp, end = 4.dp), color = Gold, fontSize = 24.sp)
    }
}

@Composable
private fun PlayButton(space: Space, key: String, ref: SoundRef, ringtone: Boolean) {
    val app = space.app
    val playing by app.preview.playing.collectAsStateWithLifecycle()
    val active = playing == key
    IconButton(onClick = {
        if (active) app.preview.stop()
        else if (!app.preview.preview(app.soundLibrary, key, ref, ringtone, app.sounds.prefs.value.ringVolume)) {
            space.toast("That sound could not be played.")
        }
    }) {
        Icon(if (active) Icons.Filled.Close else Icons.Filled.PlayArrow, if (active) "Stop preview" else "Play preview", tint = Gold)
    }
}

@Composable
private fun SoundOption(space: Space, ref: SoundRef, label: String, ringtone: Boolean, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).selectable(selected, role = Role.RadioButton, onClick = onSelect).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected, null)
            Text(label, Modifier.padding(start = 10.dp))
        }
        PlayButton(space, "pick:${ref.text}", ref, ringtone)
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, change)
    }
}

@Composable
private fun rememberSoundImport(space: Space, onImported: (ImportedSound) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    onImported(space.app.soundLibrary.import(uri))
                } catch (e: SoundProblem) {
                    space.toast(e.message.orEmpty())
                }
            }
        }
    }
    return { launcher.launch(audioTypes) }
}

/** Choices are tried out here and take effect only on Save. */
@Composable
private fun SoundEditor(space: Space, category: SoundCategory, returned: Int, close: () -> Unit) {
    val app = space.app
    val activity = LocalContext.current as? Activity
    val scope = rememberCoroutineScope()
    val prefs by app.sounds.prefs.collectAsStateWithLifecycle()
    val imported by app.soundLibrary.imported.collectAsStateWithLifecycle()
    val saved = prefs.choice(category)
    var sound by rememberSaveable(category) { mutableStateOf(saved.sound) }
    var soundOn by rememberSaveable(category) { mutableStateOf(saved.soundOn) }
    var vibrate by rememberSaveable(category) { mutableStateOf(saved.vibrate) }
    var shown by rememberSaveable(category) { mutableStateOf(app.settings.enabled(category.id)) }
    var phone by remember(category) { mutableStateOf<List<PhoneSound>?>(null) }
    val changed = sound != saved.sound || soundOn != saved.soundOn || vibrate != saved.vibrate || shown != app.settings.enabled(category.id)
    val ref = SoundRef.parse(sound)
    val importSound = rememberSoundImport(space) { sound = SoundRef.Imported(it.id).text; soundOn = true }

    fun select(next: SoundRef) {
        sound = next.text
        soundOn = true
        app.preview.preview(app.soundLibrary, "pick:${next.text}", next, category.ringtone, prefs.ringVolume)
    }

    Title(category.label)
    TextButton(onClick = close) { Text("‹ Back to all sounds", color = Gold) }

    Panel {
        SwitchRow("Show notification", shown) { shown = it }
        SwitchRow("Sound", soundOn) { soundOn = it; if (!it) app.preview.stop() }
        SwitchRow("Vibrate", vibrate) { vibrate = it }
        val systemNote = remember(returned, prefs) { app.channels.systemOverride(category, prefs) }
        if (systemNote != null) Text(systemNote, color = Danger)
        Hint("Selected: ${app.soundLibrary.title(ref, category.ringtone)}")
        RoyalButton(onClick = {
            app.preview.stop()
            app.settings.setEnabled(category.id, shown)
            val next = saved.copy(sound = sound, soundOn = soundOn, vibrate = vibrate)
            if (next != saved) {
                app.sounds.choose(category, next)
                syncSounds(space)
            }
            space.toast("Saved.")
            close()
        }, enabled = changed, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        RoyalOutlined(onClick = {
            app.preview.stop()
            sound = category.defaults.sound
            soundOn = category.defaults.soundOn
            vibrate = category.defaults.vibrate
            shown = true
            app.settings.setEnabled(category.id, true)
            app.sounds.reset(category)
            syncSounds(space)
            space.toast("Restored the default.")
        }, modifier = Modifier.fillMaxWidth()) { Text("Reset to default") }
    }

    Panel("Default") {
        SoundOption(space, SoundRef.Default, app.soundLibrary.title(SoundRef.Default, category.ringtone), category.ringtone, ref == SoundRef.Default) {
            select(SoundRef.Default)
        }
    }

    Panel("Amoria sounds") {
        BundledSound.entries.sortedByDescending { it.ringtone == category.ringtone }.forEach {
            val option = SoundRef.Bundled(it.resource)
            SoundOption(space, option, it.label, category.ringtone, ref == option) { select(option) }
        }
    }

    Panel("My sounds") {
        if (imported.isEmpty()) Hint("Nothing imported yet.")
        imported.forEach {
            val option = SoundRef.Imported(it.id)
            SoundOption(space, option, "${it.name} (${it.extension.uppercase()})", category.ringtone, ref == option) { select(option) }
        }
        RoyalOutlined(onClick = importSound, modifier = Modifier.fillMaxWidth()) { Text("Import audio file") }
    }

    Panel("This phone's sounds") {
        val list = phone
        if (list == null) {
            RoyalOutlined(onClick = { scope.launch { phone = app.soundLibrary.phoneSounds(category.ringtone) } }, modifier = Modifier.fillMaxWidth()) {
                Text(if (category.ringtone) "Show phone ringtones" else "Show phone notification sounds")
            }
        } else {
            if (list.isEmpty()) Hint("This phone did not list any.")
            list.forEach { SoundOption(space, it.ref, it.title, category.ringtone, ref == it.ref) { select(it.ref) } }
        }
    }

    Panel("Check and Android settings") {
        Hint("Tests use the saved choice.")
        RoyalOutlined(onClick = { Notifier.test(app, category)?.let(space::toast) }, enabled = !changed, modifier = Modifier.fillMaxWidth()) {
            Text("Test notification now")
        }
        RoyalOutlined(onClick = {
            space.toast("Leave Amoria now. The test arrives in 8 seconds.")
            app.scope.launch {
                delay(8_000)
                Notifier.test(app, category)?.let(space::toast)
            }
        }, enabled = !changed, modifier = Modifier.fillMaxWidth()) { Text("Test in the background") }
        RoyalOutlined(onClick = {
            activity?.startActivity(
                Intent(SystemSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(SystemSettings.EXTRA_APP_PACKAGE, app.packageName)
                    .putExtra(SystemSettings.EXTRA_CHANNEL_ID, app.channels.id(category)),
            )
        }, modifier = Modifier.fillMaxWidth()) { Text("Open this channel in Android") }
    }

    DevicePanel(space, ref, category.ringtone, returned)
}

/** Changing the whole phone's sound is separate, and always asked for. */
@Composable
private fun DevicePanel(space: Space, ref: SoundRef, ringtone: Boolean, returned: Int) {
    val activity = LocalContext.current as? Activity
    val scope = rememberCoroutineScope()
    val what = if (ringtone) "phone ringtone" else "phone notification sound"
    var confirming by remember { mutableStateOf(false) }
    val allowed = remember(returned) { DeviceTone.allowed(space.app) }
    Panel("For the whole phone") {
        Hint("Optional. This changes the $what for every app, not only Amoria.")
        if (!allowed) {
            Hint("Android first needs your permission: turn on \"Modify system settings\" for Amoria, then come back.")
            RoyalOutlined(onClick = { activity?.startActivity(DeviceTone.permissionScreen(space.app)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open permission screen")
            }
        } else {
            RoyalOutlined(onClick = { confirming = true }, enabled = ref != SoundRef.Default, modifier = Modifier.fillMaxWidth()) {
                Text("Set selected as $what")
            }
        }
    }
    if (confirming) {
        Confirm("Use \"${space.app.soundLibrary.title(ref, ringtone)}\" as the $what for all apps?", "Set", { confirming = false }) {
            scope.launch { space.toast(DeviceTone.set(space.app, space.app.soundLibrary, ref, ringtone)) }
        }
    }
}

@Composable
private fun RingVolume(space: Space, prefs: SoundPrefs) {
    var volume by remember(prefs.ringVolume) { mutableFloatStateOf(prefs.ringVolume) }
    Panel("Ringing volume in Amoria") {
        Slider(
            volume, { volume = it },
            valueRange = 0.1f..1f,
            onValueChangeFinished = {
                space.app.sounds.update(space.app.sounds.prefs.value.copy(ringVolume = volume))
                syncSounds(space)
            },
        )
        Hint("${(volume * 100).toInt()}% of the phone's ring volume, for calls ringing inside Amoria and for previews. Android sets the volume of notifications.")
    }
}

@Composable
private fun MySounds(space: Space, prefs: SoundPrefs) {
    val imported by space.app.soundLibrary.imported.collectAsStateWithLifecycle()
    val importSound = rememberSoundImport(space) { space.toast("Imported \"${it.name}\". Choose it under a ringtone or notification tone.") }
    var deleting by remember { mutableStateOf<ImportedSound?>(null) }
    var assigning by remember { mutableStateOf<ImportedSound?>(null) }
    Panel("My sounds") {
        Hint("MP3, M4A, AAC, WAV, OGG, OPUS or FLAC up to 10 MB. Amoria keeps its own copy on this phone; it is not uploaded.")
        imported.forEach { sound ->
            val ref = SoundRef.Imported(sound.id)
            val used = SoundCategory.entries.filter { prefs.choice(it).sound == ref.text }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(role = Role.Button) { assigning = sound }) {
                    Text(sound.name)
                    Hint(if (used.isEmpty()) "${sound.extension.uppercase()} · tap to use" else "Used for ${used.joinToString { it.label.lowercase() }}")
                }
                PlayButton(space, "mine:${sound.id}", ref, false)
                IconButton(onClick = { deleting = sound }) { Icon(Icons.Filled.Delete, "Delete ${sound.name}", tint = Gold) }
            }
        }
        RoyalButton(onClick = importSound, modifier = Modifier.fillMaxWidth()) { Text("Import audio file") }
    }
    deleting?.let { sound ->
        Confirm("Delete \"${sound.name}\" from Amoria? Anything using it returns to the default.", "Delete", { deleting = null }) {
            space.app.preview.stop()
            space.app.soundLibrary.delete(sound)
            val next = space.app.sounds.prefs.value.without(sound.id)
            if (next != space.app.sounds.prefs.value) {
                space.app.sounds.update(next)
                syncSounds(space)
            }
        }
    }
    assigning?.let { sound ->
        ThemedDialog(
            onDismissRequest = { assigning = null },
            confirmButton = { TextButton(onClick = { assigning = null }) { Text("Close") } },
            title = { Text("Use \"${sound.name}\" for") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    SoundCategory.entries.forEach { category ->
                        Text(
                            category.label,
                            Modifier.fillMaxWidth().clickable {
                                val choice = space.app.sounds.prefs.value.choice(category)
                                space.app.sounds.choose(category, choice.copy(sound = SoundRef.Imported(sound.id).text, soundOn = true))
                                syncSounds(space)
                                space.toast("${category.label} now use \"${sound.name}\".")
                                assigning = null
                            }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun Limits() {
    Panel("What these settings control") {
        Hint("Inside Amoria: previews, and the ringtone when a call arrives while Amoria is open. The phone's silent, vibrate and Do Not Disturb settings still apply.")
        Hint("Android notifications: each kind has its own channel. When Amoria is closed, Android plays it, and anything you change in Android settings takes priority. Battery saving can delay or stop alerts.")
        Hint("The whole phone: Amoria never changes the phone's ringtone by itself. It can, only if you allow it and choose it for a sound.")
    }
}
