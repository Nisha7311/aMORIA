package com.twoverse.app.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.R
import com.twoverse.app.domain.AppearancePrefs
import com.twoverse.app.domain.BorderLook
import com.twoverse.app.domain.ButtonShape
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.FontChoice
import com.twoverse.app.domain.IconLook
import com.twoverse.app.domain.Mode
import com.twoverse.app.domain.Scene
import com.twoverse.app.domain.Style
import com.twoverse.app.domain.Styles
import com.twoverse.app.domain.TextSize
import com.twoverse.app.domain.ThemeSpec
import com.twoverse.app.domain.Themes
import com.twoverse.app.domain.Tweaks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun sceneLabel(scene: Scene) = when (scene) {
    Scene.THEME -> "Theme's own"
    Scene.NONE -> "Plain"
    Scene.CASTLE -> "Castle"
    Scene.COUPLE -> "Royal couple"
    Scene.JOURNEY -> "Journey"
    Scene.STORYBOOK -> "Storybook"
    Scene.PHOTO -> "My photo"
    Scene.STARS -> "Stars"
    Scene.GALAXY -> "Galaxy"
    Scene.SNOW -> "Snow"
    Scene.PETALS -> "Petals"
    Scene.LEAVES -> "Leaves"
    Scene.WAVES -> "Waves"
    Scene.SUNSET -> "Sunset"
    Scene.CLOUDS -> "Clouds"
    Scene.NEON -> "Neon grid"
    Scene.PAPER -> "Old paper"
    Scene.BEANS -> "Coffee beans"
    Scene.SHINE -> "Shimmer"
}

private fun edge(s: Style): Brush {
    val metal = Color(s.metal)
    return when (s.border) {
        BorderLook.GRADIENT -> Brush.linearGradient(listOf(metal, metal.copy(alpha = 0.35f), Color(s.accent).copy(alpha = 0.25f), metal))
        BorderLook.SOLID -> Brush.linearGradient(listOf(metal, metal))
        BorderLook.THIN -> Brush.linearGradient(listOf(metal.copy(alpha = 0.45f), metal.copy(alpha = 0.45f)))
        BorderLook.GLOW -> Brush.linearGradient(listOf(Color(s.accent), metal, Color(s.accent)))
        BorderLook.NONE -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }
}

/** A miniature of the app drawn purely from [prefs], so it can be judged before applying. */
@Composable
fun ThemePreview(prefs: AppearancePrefs, modifier: Modifier = Modifier, compact: Boolean = false) {
    val s = Styles.resolve(prefs)
    val particles = remember { motes() }
    val heading = headingFamily(prefs.headingFont)
    val body = fontFamily(prefs.bodyFont)
    val scale = prefs.size.scale
    val art = when (s.scene) {
        Scene.CASTLE -> R.drawable.art_castle
        Scene.COUPLE -> R.drawable.art_couple
        Scene.JOURNEY -> R.drawable.art_trip
        Scene.STORYBOOK -> R.drawable.art_book
        else -> null
    }
    Box(
        modifier.clip(shapeFor(s, 18))
            .background(Brush.verticalGradient(listOf(Color(s.skyTop), Color(s.skyMiddle), Color(s.skyBottom)))),
    ) {
        val photo = Look.photo
        if (s.scene == Scene.PHOTO && photo != null) {
            Image(photo, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Color(s.skyTop).copy(alpha = 0.62f)))
        }
        if (art != null) {
            Image(
                ImageBitmap.imageResource(art), null, Modifier.fillMaxWidth().height(if (compact) 54.dp else 96.dp).fadeBottom(0.4f),
                contentScale = ContentScale.Crop, colorFilter = artFilter(s),
            )
        }
        Canvas(Modifier.matchParentSize()) { clipRect { scenery(s, s.scene, particles, 0.32f) } }
        Column(Modifier.fillMaxWidth().padding(if (compact) 8.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)) {
            Text(
                if (compact) "Amoria" else "Our Kingdom", fontFamily = heading, fontWeight = FontWeight.Bold,
                fontSize = ((if (compact) 19 else 28) * scale * fontScale(prefs.headingFont, true)).sp, color = Color(s.text), maxLines = 1,
            )
            Column(
                Modifier.fillMaxWidth().clip(shapeFor(s, 16))
                    .background(Color(s.card).copy(alpha = s.cardAlpha)).border(1.2.dp, edge(s), shapeFor(s, 16))
                    .padding(if (compact) 7.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PreviewIcon(s, "💌", if (compact) 12 else 18)
                    Text(
                        " Good morning", fontFamily = body, color = Color(s.text), maxLines = 1,
                        fontSize = ((if (compact) 10 else 15) * scale * fontScale(prefs.bodyFont, false)).sp,
                    )
                }
                if (!compact) {
                    Text("Plans and memories look like this.", fontFamily = body, color = Color(s.softText), fontSize = (12 * scale * fontScale(prefs.bodyFont, false)).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color(s.text).copy(alpha = 0.2f))) {
                        Box(Modifier.fillMaxWidth(0.62f).height(7.dp).background(Brush.horizontalGradient(listOf(Color(s.accent), Color(s.metal)))))
                    }
                    Box(Modifier.align(Alignment.End).clip(shapeFor(s, 14)).background(Color(s.mine)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text("Miss you! ❤️", fontFamily = body, color = Color(s.onMine), fontSize = (13 * scale).sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(buttonShapeFor(s)).background(Brush.verticalGradient(listOf(Color(s.button), Color(s.buttonDeep))))
                        .border(1.dp, edge(s), buttonShapeFor(s)).padding(horizontal = if (compact) 10.dp else 18.dp, vertical = if (compact) 3.dp else 8.dp),
                ) { Text(if (compact) "Aa" else "Button", fontFamily = body, color = Color(s.onButton), fontSize = (if (compact) 10 else 14).sp) }
                listOf("🏰", "💬", "💰").forEach { PreviewIcon(s, it, if (compact) 12 else 20) }
            }
        }
    }
}

@Composable
private fun PreviewIcon(s: Style, icon: String, size: Int) {
    val tint = when (s.icons) {
        IconLook.COLOUR -> null
        IconLook.ACCENT -> Color(s.accent)
        IconLook.MONO -> Color(s.text)
    }
    if (tint == null) Text(icon, fontSize = size.sp) else ThemedIcon(icon, size, tint)
}

private val swatches = listOf(
    0xFF000000, 0xFFFFFFFF, 0xFF0B1E56, 0xFF2F5FD0, 0xFF34144F, 0xFF7E48C8, 0xFFD6407C, 0xFFFFD0DF,
    0xFF0A3524, 0xFF16794F, 0xFF05424C, 0xFF4FE3E0, 0xFF7A1F2B, 0xFFD2612A, 0xFFFFA24C, 0xFFF2C14E,
    0xFF3A251A, 0xFF8A5A3B, 0xFFF3E9D2, 0xFF1B1D22, 0xFFB9C0CC, 0xFFD3EBFA, 0xFF6C5CC9, 0xFF2EC5FF,
)

@Composable
private fun ColourDialog(title: String, current: Long, allowDefault: Boolean, onDismiss: () -> Unit, onPick: (Long?) -> Unit) {
    var colour by remember { mutableStateOf(current) }
    var hex by remember { mutableStateOf(Colour.hex(current)) }
    fun choose(next: Long) {
        colour = next
        hex = Colour.hex(next)
    }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(44.dp).clip(shapeFor(Look.style, 12)).background(Color(colour)).border(1.dp, GoldEdge, shapeFor(Look.style, 12)))
                swatches.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        row.forEach { option ->
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(option)).border(if (option == colour) 3.dp else 1.dp, Gold, CircleShape).clickable { choose(option) })
                        }
                    }
                }
                listOf("Red" to 16, "Green" to 8, "Blue" to 0).forEach { (name, shift) ->
                    Hint(name)
                    Slider(
                        value = ((colour shr shift) and 0xFF).toFloat(), valueRange = 0f..255f,
                        onValueChange = { choose((colour and (0xFFL shl shift).inv()) or (it.toLong() shl shift)) },
                    )
                }
                Field(hex, { typed -> hex = typed; Colour.parse(typed)?.let { colour = it } }, "Colour code (#RRGGBB)")
                if (allowDefault) TextButton(onClick = { onPick(null); onDismiss() }) { Text("Use the theme's colour") }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(colour); onDismiss() }) { Text("Use colour") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ColourRow(label: String, value: Long, changed: Boolean, allowDefault: Boolean = true, onPick: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(value)).border(1.5.dp, Gold, CircleShape))
        Text("  $label", Modifier.weight(1f))
        Hint(if (changed) Colour.hex(value) else "theme")
    }
    if (open) ColourDialog(label, value, allowDefault, { open = false }, onPick)
}

@Composable
private fun <T> Picker(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Hint(label)
    Chips(options.map { name(it) to name(it) }, name(selected)) { chosen -> onPick(options.first { name(it) == chosen }) }
}

@Composable
private fun ThemeTile(spec: ThemeSpec, prefs: AppearancePrefs, selected: Boolean, favourite: Boolean, modifier: Modifier, onFavourite: () -> Unit, onSelect: () -> Unit) {
    Column(modifier.royalGlass(18, strong = selected).clickable(onClick = onSelect).padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val preview = remember(spec, prefs.custom) {
            AppearancePrefs(themeId = spec.id, custom = prefs.custom, headingFont = prefs.headingFont, bodyFont = prefs.bodyFont)
        }
        ThemePreview(preview, Modifier.fillMaxWidth().height(138.dp), compact = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text((if (selected) "✓ " else "") + spec.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Hint(spec.category)
            }
            Text(if (favourite) "★" else "☆", Modifier.clickable(onClickLabel = "Favourite ${spec.name}", onClick = onFavourite).padding(6.dp), color = Gold, fontSize = 22.sp)
        }
    }
}

@Composable
private fun Gallery(draft: AppearancePrefs, saved: AppearancePrefs, onDraft: (AppearancePrefs) -> Unit, onFavourite: (String) -> Unit, onCreate: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    Field(query, { query = it }, "Search themes")
    Chips((listOf("All", "Favourites", "Recent") + Themes.categories + "Custom").map { it to it }, filter) { filter = it }
    val all = Themes.presets + listOfNotNull(saved.custom ?: draft.custom)
    val shown = all.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.category.contains(query.trim(), true) }
        .filter {
            when (filter) {
                "All" -> true
                "Favourites" -> it.id in saved.favourites
                "Recent" -> it.id in saved.recents
                else -> it.category == filter
            }
        }
        .let { list -> if (filter == "Recent") list.sortedBy { saved.recents.indexOf(it.id) } else list }
    if (shown.isEmpty()) Panel { Hint(if (filter == "Custom") "You have not made a theme yet." else "No themes here yet.") }
    shown.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            pair.forEach { spec ->
                ThemeTile(spec, draft, draft.themeId == spec.id, spec.id in saved.favourites, Modifier.weight(1f), { onFavourite(spec.id) }) {
                    onDraft(draft.withTheme(spec.id).copy(custom = draft.custom ?: saved.custom))
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
    RoyalOutlined(onClick = onCreate) { Text("＋ Create my own theme") }
}

@Composable
private fun Fonts(draft: AppearancePrefs, onDraft: (AppearancePrefs) -> Unit) {
    var target by rememberSaveable { mutableStateOf("Headings") }
    Chips(listOf("Headings", "Body text").map { it to it }, target) { target = it }
    val headings = target == "Headings"
    Panel {
        FontChoice.entries.forEach { font ->
            val chosen = if (headings) draft.headingFont == font else draft.bodyFont == font
            fun pick() = onDraft(if (headings) draft.copy(headingFont = font) else draft.copy(bodyFont = font))
            Row(Modifier.fillMaxWidth().clickable { pick() }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(chosen, { pick() })
                Column(Modifier.weight(1f)) {
                    Text(font.label, fontFamily = if (headings) headingFamily(font) else fontFamily(font), fontSize = (20 * fontScale(font, headings)).sp)
                    Text("Our little universe · 123 ₹", fontFamily = if (headings) headingFamily(font) else fontFamily(font), fontSize = 13.sp, color = Soft)
                }
            }
        }
    }
    Panel("Text size") {
        Picker("Applies to the whole app, on top of your phone's own setting.", TextSize.entries, draft.size, { it.label }) { onDraft(draft.copy(size = it)) }
    }
}

@Composable
private fun Customise(space: Space, draft: AppearancePrefs, onDraft: (AppearancePrefs) -> Unit) {
    val s = Styles.resolve(draft)
    val t = draft.tweaks
    fun tweak(change: Tweaks.() -> Tweaks) = onDraft(draft.copy(tweaks = t.change()))
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                if (savePhoto(context, uri, space.snapshot.userId)) tweak { copy(scene = Scene.PHOTO) }
                else space.toast("That picture could not be used.")
            }
        }
    }
    Panel("Light and dark") { Picker("Appearance", Mode.entries, draft.mode, { it.label }) { onDraft(draft.copy(mode = it)) } }
    Panel("Colours") {
        ColourRow("Background top", s.skyTop, t.skyTop != null) { tweak { copy(skyTop = it) } }
        ColourRow("Background bottom", s.skyBottom, t.skyBottom != null) { tweak { copy(skyBottom = it) } }
        ColourRow("Cards", s.card, t.card != null) { tweak { copy(card = it) } }
        ColourRow("Buttons", s.button, t.button != null) { tweak { copy(button = it) } }
        ColourRow("Accent", s.accent, t.accent != null) { tweak { copy(accent = it) } }
        ColourRow("Borders and ornaments", s.metal, t.metal != null) { tweak { copy(metal = it) } }
        ColourRow("Text", s.text, t.text != null) { tweak { copy(text = it) } }
        if (t.text != null && t.text != s.text) Hint("Your text colour was adjusted so it stays readable.")
        Hint("Card transparency")
        Slider(value = s.cardAlpha, valueRange = 0.55f..1f, onValueChange = { tweak { copy(cardAlpha = it) } })
    }
    Panel("Shapes and icons") {
        Picker("Buttons and cards", ButtonShape.entries, s.shape, { it.label }) { tweak { copy(shape = it) } }
        Picker("Borders", BorderLook.entries, s.border, { it.label }) { tweak { copy(border = it) } }
        Picker("Icons", IconLook.entries, s.icons, { it.label }) { tweak { copy(icons = it) } }
    }
    Panel("Background") {
        Picker("Illustration or effect", Scene.entries, t.scene ?: Scene.THEME, ::sceneLabel) { tweak { copy(scene = it) } }
        RoyalOutlined(onClick = { photo.launch(arrayOf("image/*")) }) { Text("🖼 Choose my own picture") }
        Hint("Your picture stays on this phone.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Animation effects", Modifier.weight(1f))
            Switch(draft.animations, { onDraft(draft.copy(animations = it)) })
        }
    }
    RoyalOutlined(onClick = { onDraft(draft.copy(tweaks = Tweaks(), mode = Mode.AUTO)) }) { Text("Clear my changes to this theme") }
}

private suspend fun savePhoto(context: android.content.Context, uri: Uri, userId: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val target = Look.photoFile(userId) ?: return@runCatching false
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1600) decoder.setTargetSize(info.size.width * 1600 / longest, info.size.height * 1600 / longest)
            }
        } else {
            context.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }!!
        }
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        true
    }.getOrDefault(false).also { if (it) withContext(Dispatchers.Main) { Look.loadPhoto(userId, reload = true) } }
}

@Composable
private fun Creator(draft: AppearancePrefs, onUse: (AppearancePrefs) -> Unit, onDraft: (AppearancePrefs) -> Unit) {
    val start = draft.custom ?: remember { Styles.resolve(draft).let { s ->
        Styles.custom("My Theme", s.skyTop, s.skyBottom, s.card, s.accent, s.button, s.text, s.scene, s.shape, s.border, s.icons)
    } }
    fun change(next: ThemeSpec) = onDraft(draft.copy(themeId = Themes.CUSTOM, custom = next, tweaks = Tweaks(), mode = Mode.AUTO))
    fun rebuild(
        name: String = start.name, top: Long = start.skyTop, bottom: Long = start.skyBottom, card: Long = start.card, accent: Long = start.accent,
        button: Long = start.button, text: Long = start.text, scene: Scene = start.scene, shape: ButtonShape = start.shape,
        border: BorderLook = start.border, icons: IconLook = start.icons,
    ) = change(Styles.custom(name, top, bottom, card, accent, button, text, scene, shape, border, icons).copy(name = name.take(30)))
    Panel("My own theme") {
        Field(start.name, { rebuild(name = it) }, "Theme name")
        ColourRow("Background top", start.skyTop, true, false) { it?.let { c -> rebuild(top = c) } }
        ColourRow("Background bottom", start.skyBottom, true, false) { it?.let { c -> rebuild(bottom = c) } }
        ColourRow("Cards", start.card, true, false) { it?.let { c -> rebuild(card = c) } }
        ColourRow("Buttons", start.button, true, false) { it?.let { c -> rebuild(button = c) } }
        ColourRow("Accent", start.accent, true, false) { it?.let { c -> rebuild(accent = c) } }
        ColourRow("Text", start.text, true, false) { it?.let { c -> rebuild(text = c) } }
        Picker("Scenery", Scene.entries.filter { it != Scene.THEME }, start.scene, ::sceneLabel) { rebuild(scene = it) }
        Picker("Buttons and cards", ButtonShape.entries, start.shape, { it.label }) { rebuild(shape = it) }
        Picker("Borders", BorderLook.entries, start.border, { it.label }) { rebuild(border = it) }
        Picker("Icons", IconLook.entries, start.icons, { it.label }) { rebuild(icons = it) }
        Hint("If a text colour would be hard to read, it is adjusted automatically.")
        RoyalButton(onClick = {
            val finished = start.copy(name = start.name.trim().ifEmpty { "My Theme" })
            onUse(draft.copy(custom = finished).withTheme(Themes.CUSTOM))
        }, modifier = Modifier.fillMaxWidth()) { Text("Save and use my theme") }
    }
}

@Composable
fun ThemeStore(space: Space) {
    val saved = Look.prefs
    // The draft restarts from the saved choice whenever that changes, for this account only.
    val applied = saved.copy(updatedAt = 0, favourites = emptyList(), recents = emptyList())
    var draft by remember(space.snapshot.userId, applied) { mutableStateOf(saved) }
    var tab by rememberSaveable { mutableStateOf("Themes") }
    val changed = draft.copy(updatedAt = 0, favourites = emptyList(), recents = emptyList()) !=
        saved.copy(updatedAt = 0, favourites = emptyList(), recents = emptyList())

    TextButton(onClick = { space.navigate("more") }) { Text("← Settings") }
    Title("Theme Store 🎨", "Only your Amoria changes")
    Panel(if (changed) "Preview (not applied yet)" else "Your current look") {
        ThemePreview(draft, Modifier.fillMaxWidth().height(292.dp))
        Text("${draft.theme().name} · ${draft.headingFont.label} + ${draft.bodyFont.label} · ${draft.size.label}", fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoyalButton(enabled = changed, onClick = {
                val next = if (draft.themeId != saved.themeId) draft.copy(recents = (listOf(draft.themeId) + saved.recents).distinct().take(6)) else draft
                space.setAppearance(next.copy(favourites = saved.favourites))
                space.toast("${next.theme().name} applied.")
            }) { Text("Apply theme") }
            if (changed) RoyalOutlined(onClick = { draft = saved }) { Text("Undo") }
        }
        TextButton(onClick = {
            space.setAppearance(saved.reset())
            space.toast("Back to the default look.")
        }) { Text("Reset to default") }
    }
    Chips(listOf("Themes", "Fonts", "Customise", "My theme").map { it to it }, tab) { tab = it }
    when (tab) {
        "Fonts" -> Fonts(draft) { draft = it }
        "Customise" -> Customise(space, draft) { draft = it }
        "My theme" -> Creator(draft, { space.setAppearance(it); space.toast("Your theme is saved and applied.") }) { draft = it }
        else -> Gallery(draft, saved, { draft = it }, { id -> space.setAppearance(saved.toggleFavourite(id)) }) { tab = "My theme" }
    }
    Hint("Every theme, font and option is free.")
}
