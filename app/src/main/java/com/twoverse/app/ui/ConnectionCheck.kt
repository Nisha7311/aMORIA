package com.twoverse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Finds out why calls fail: tests this network, holds the relay settings and shows the call log. */
@Composable
fun ConnectionCheck(space: Space, onDismiss: () -> Unit) {
    val settings = space.app.settings
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var urls by remember { mutableStateOf(settings.relayUrls) }
    var user by remember { mutableStateOf(settings.relayUser) }
    var password by remember { mutableStateOf(settings.relayPassword) }
    var result by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(space.app.callReport.text()) }

    fun save() {
        settings.relayUrls = urls.trim()
        settings.relayUser = user.trim()
        settings.relayPassword = password.trim()
    }

    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("🩺 Connection check", color = Gold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Run this on both phones, on the network you want to call from.")
                RoyalButton(enabled = !testing, onClick = {
                    save()
                    testing = true
                    result = "Testing… up to 15 seconds."
                    scope.launch {
                        result = space.app.calls.testConnection()
                        report = space.app.callReport.text()
                        testing = false
                    }
                }) { Text("Test this network") }
                if (result.isNotEmpty()) Text(result)
                Text("Call relay (TURN)", color = Gold)
                Hint("Needed when two networks cannot reach each other directly. Enter the same details on both phones.")
                Field(urls, { urls = it }, "Relay addresses (turn:…)", lines = 2)
                Field(user, { user = it }, "User name")
                Field(password, { password = it }, "Password", KeyboardType.Password)
                RoyalOutlined(onClick = { save(); space.toast("Relay settings saved on this phone.") }) { Text("Save relay") }
                Text("Recent call log", color = Gold)
                Text(report.ifEmpty { "No calls logged yet." }, fontSize = 11.sp)
                Hint("The log holds times and results only: no addresses, passwords or message text.")
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString((result + "\n" + report).trim()))
                    space.toast("Report copied.")
                }) { Text("📋 Copy report") }
                TextButton(onClick = { space.app.callReport.clear(); report = "" }) { Text("Clear log") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
