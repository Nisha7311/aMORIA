package com.twoverse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Account changes need an explicit confirmation and the current password, so an
 * unlocked phone or a stray tap cannot change who you are.
 */
@Composable
fun ConfirmWithPassword(
    space: Space,
    title: String,
    explanation: String,
    onDismiss: () -> Unit,
    change: suspend () -> String,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    ThemedDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title, color = Gold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(explanation)
                Field(password, { password = it }, "Your current password", KeyboardType.Password)
                if (problem.isNotEmpty()) Text(problem, color = Pink)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && password.isNotEmpty(), onClick = {
                busy = true
                problem = ""
                scope.launch {
                    try {
                        space.app.backend.confirmPassword(password)
                        space.toast(change())
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        problem = AppViewModel.describe(e)
                    } finally {
                        busy = false
                    }
                }
            }) { Text(if (busy) "Checking…" else "Confirm") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
