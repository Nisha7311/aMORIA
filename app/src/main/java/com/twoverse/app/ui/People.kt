package com.twoverse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.SharedFile
import com.twoverse.app.domain.file
import com.twoverse.app.domain.live
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import java.io.File

/**
 * A profile picture is stored with the stickers (same table and file handling),
 * marked with whose it is, so no database change is needed.
 */
fun avatarId(space: Space, slot: Int) = stableId("avatar", space.state.coupleId, slot)

fun Item.isAvatar() = data.containsKey("avatarOf")

fun avatarFile(space: Space, slot: Int): SharedFile? =
    space.items.live("sticker").firstOrNull { it.id == avatarId(space, slot) }?.file()

fun setAvatar(space: Space, file: SharedFile) {
    val id = avatarId(space, space.mySlot)
    space.save(
        "sticker", patchOf("avatarOf" to space.mySlot, "file" to file.toJson()),
        space.items.firstOrNull { it.id == id }, id, deleted = false,
    )
}

@Composable
fun Avatar(space: Space, slot: Int, size: Dp, online: Boolean = false) {
    val shared = avatarFile(space, slot)
    var picture by remember(shared?.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(shared?.id, space.state.offline) {
        if (picture == null && shared != null) picture = runCatching { space.app.engine.fetch(shared.id) }.getOrNull()
    }
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(Brush.linearGradient(listOf(ButtonColour, Pink)))
                .border(androidx.compose.ui.unit.Dp(2f), GoldEdge, CircleShape),
            Alignment.Center,
        ) {
            val image = picture
            if (image != null) {
                AsyncImage(image, "Profile picture", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            } else {
                Text(
                    space.nameOf(slot.toLong()).take(1).uppercase(),
                    color = OnButton, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp,
                )
            }
        }
        if (online) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.28f).clip(CircleShape)
                    .background(Success).border(androidx.compose.ui.unit.Dp(1.5f), CardColour, CircleShape),
            )
        }
    }
}
