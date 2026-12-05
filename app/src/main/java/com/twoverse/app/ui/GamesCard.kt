package com.twoverse.app.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.R
import com.twoverse.app.domain.GameLink

/** Declared by the packaged game library; named as text so Amoria compiles without it. */
private const val GAME_ACTIVITY = "com.unity3d.player.UnityPlayerGameActivity"

private fun openGame(space: Space) {
    val intent = Intent()
        .setClassName(space.app.packageName, GAME_ACTIVITY)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("amoria.me", space.myName)
        .putExtra("amoria.partner", space.partnerName)
        .putExtra("amoria.slot", if (space.mySlot == 0) 1 else space.mySlot)
    space.state.coupleId.takeIf { it.isNotEmpty() }?.let { intent.putExtra("amoria.room", GameLink.room(it)) }
    runCatching { space.app.startActivity(intent) }.onFailure { space.toast("The game could not be opened on this phone.") }
}

@Composable
fun GamesCard(space: Space) {
    // Read so the card is rebuilt with the screen's context.
    LocalContext.current
    Panel("Games", onClick = { openGame(space) }) {
        Image(
            painterResource(R.drawable.art_duoverse), "DuoVerse game preview",
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text("DuoVerse", fontFamily = Script, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Gold)
                Hint("Enter Your Shared World")
            }
            Button(onClick = { openGame(space) }) { Text("Play Now") }
        }
    }
}
