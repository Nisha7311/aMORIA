package com.twoverse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The shared name for the partner. Both phones show it everywhere; accounts, logins
 * and ownership of records are untouched.
 */
@Composable
fun PartnerNickname(space: Space, viewModel: AppViewModel, online: Boolean) {
    val partner = space.snapshot.partner ?: return
    val me = space.snapshot.me ?: return
    val scope = rememberCoroutineScope()
    // The value the edit started from, so a change made meanwhile is not overwritten.
    var started by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Panel("Partner Nickname 👑") {
        Text(partner.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Hint(
            if (partner.nickname.isEmpty()) "No nickname yet: showing the account name."
            else "Account name: ${partner.accountName}",
        )
        if (me.nickname.isNotEmpty()) Hint("${partner.displayName} calls you: ${me.nickname}")
        val from = started
        if (from == null) {
            RoyalButton(onClick = { started = partner.nickname; typed = partner.nickname }, enabled = online) { Text("✏️ Edit") }
            if (!online) Hint("Connect to the internet to change it.")
        } else {
            Field(typed, { typed = it.take(40) }, "Nickname (emoji welcome)")
            Hint("Both of you will see it. Leave empty to use the account name.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoyalButton(enabled = !busy && online, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val saved = space.app.backend.setPartnerNickname(typed.trim(), from)
                            viewModel.refresh()
                            if (saved) {
                                space.toast(if (typed.isBlank()) "Nickname removed." else "Saved. You both now see \"${typed.trim()}\".")
                                started = null
                            } else {
                                space.toast("It was just changed on the other phone. Check it, then edit again.")
                                started = null
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            space.toast(AppViewModel.describe(e))
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(if (busy) "Saving…" else "Save") }
                TextButton(enabled = !busy, onClick = { started = null }) { Text("Cancel") }
            }
        }
    }
}
