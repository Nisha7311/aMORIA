package com.twoverse.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.pow

/** Design tokens as plain numbers (0xAARRGGBB), so the rules can be tested without a phone. */
enum class Scene { THEME, NONE, CASTLE, COUPLE, JOURNEY, STORYBOOK, PHOTO, STARS, GALAXY, SNOW, PETALS, LEAVES, WAVES, SUNSET, CLOUDS, NEON, PAPER, BEANS, SHINE }

enum class ButtonShape(val label: String) { PILL("Pill"), ROUNDED("Rounded"), SQUARE("Square"), CUT("Cut corners"), LEAF("Leaf") }

enum class BorderLook(val label: String) { GRADIENT("Metallic"), SOLID("Solid"), THIN("Fine line"), GLOW("Glow"), NONE("None") }

enum class IconLook(val label: String) { COLOUR("Colourful"), ACCENT("Accent"), MONO("Monochrome") }

enum class Mode(val label: String) { AUTO("Theme's own"), LIGHT("Light"), DARK("Dark") }

enum class TextSize(val label: String, val scale: Float) { SMALL("Small", 0.9f), MEDIUM("Medium", 1f), LARGE("Large", 1.15f) }

enum class FontChoice(val label: String) {
    /** The first Amoria lettering: the phone's own script for headings and standard text. */
    AMORIA("Amoria Original"),
    ROUNDED("Modern Rounded"), SCRIPT("Elegant Script"), CLEAN("Clean Sans"), HANDWRITTEN("Playful Handwritten"),
    ROYAL("Royal Serif"), MINIMAL("Minimal Modern"), TYPEWRITER("Typewriter"), CLASSIC("Classic Elegant"),
    BOLD("Bold Modern"), ROMANTIC("Soft Romantic"),
}

@Serializable
data class ThemeSpec(
    val id: String,
    val name: String,
    val category: String,
    val skyTop: Long,
    val skyMiddle: Long,
    val skyBottom: Long,
    val card: Long,
    val accent: Long,
    val button: Long,
    val metal: Long,
    val text: Long,
    val light: Boolean = false,
    val scene: Scene = Scene.STARS,
    val shape: ButtonShape = ButtonShape.PILL,
    val border: BorderLook = BorderLook.GRADIENT,
    val icons: IconLook = IconLook.COLOUR,
    val cardAlpha: Float = 0.92f,
    /** Own colours for my chat bubble, when the theme has them. */
    val mineTop: Long? = null,
    val mineBottom: Long? = null,
)

object Themes {
    const val DEFAULT = "amoria"
    const val CUSTOM = "custom"

    private fun theme(
        id: String, name: String, category: String, sky: Triple<Long, Long, Long>, card: Long, accent: Long, button: Long,
        metal: Long, text: Long, scene: Scene, shape: ButtonShape = ButtonShape.PILL, border: BorderLook = BorderLook.GRADIENT,
        icons: IconLook = IconLook.COLOUR, light: Boolean = false,
    ) = ThemeSpec(id, name, category, sky.first, sky.second, sky.third, card, accent, button, metal, text, light, scene, shape, border, icons)

    /** The look the app had before the Theme Store: pink and gold over the purple kingdom. */
    private val original = theme(
        "amoria", "Amoria Original", "Royal", Triple(0xFF1B0D38, 0xFF34144F, 0xFF5B1E55), 0xFF3B1953, 0xFFFF6FAE, 0xFFC63C82,
        0xFFF2C879, 0xFFFFF1DC, Scene.CASTLE,
    ).copy(mineTop = 0xFFFFDDEE, mineBottom = 0xFFF5A3CE)

    val presets: List<ThemeSpec> = listOf(
        original,
        theme("royal_blue", "Royal Blue", "Royal", Triple(0xFF050B24, 0xFF0B1E56, 0xFF123080), 0xFF10245E, 0xFF5B8CFF, 0xFF2F5FD0, 0xFFE8C466, 0xFFF3F6FF, Scene.CASTLE, ButtonShape.ROUNDED),
        theme("royal_purple", "Royal Purple", "Royal", Triple(0xFF1B0D38, 0xFF34144F, 0xFF4E2A78), 0xFF3B1953, 0xFFB98CFF, 0xFF7E48C8, 0xFFE9C987, 0xFFFFF4FF, Scene.CASTLE),
        theme("rose_pink", "Rose Pink", "Romantic", Triple(0xFFFFE3EC, 0xFFFFD0DF, 0xFFF9B8D0), 0xFFFFF5F8, 0xFFC2316B, 0xFFD6407C, 0xFFB76E79, 0xFF45102A, Scene.PETALS, border = BorderLook.SOLID, light = true),
        theme("emerald", "Emerald Green", "Nature", Triple(0xFF03170F, 0xFF0A3524, 0xFF125238), 0xFF0E3B29, 0xFF45D69B, 0xFF16794F, 0xFFE2C275, 0xFFF1FFF8, Scene.LEAVES, ButtonShape.LEAF),
        theme("sunset", "Sunset Orange", "Nature", Triple(0xFF2C0A16, 0xFF7A1F2B, 0xFFD2612A), 0xFF55192A, 0xFFFFA24C, 0xFFB8481E, 0xFFFFD28A, 0xFFFFF6EC, Scene.SUNSET),
        theme("midnight", "Midnight Black", "Dark", Triple(0xFF000000, 0xFF0C0D10, 0xFF1B1D22), 0xFF17191E, 0xFFC9CED8, 0xFF3A3F4A, 0xFFB9C0CC, 0xFFF5F7FA, Scene.SHINE, ButtonShape.ROUNDED, BorderLook.THIN, IconLook.MONO),
        theme("ocean", "Ocean Teal", "Calm", Triple(0xFF02171C, 0xFF05424C, 0xFF0A6E77), 0xFF084852, 0xFF4FE3E0, 0xFF0B7F86, 0xFF9BEBDD, 0xFFEFFFFF, Scene.WAVES, border = BorderLook.THIN),
        theme("forest", "Forest Dark", "Nature", Triple(0xFF0B100A, 0xFF1B2616, 0xFF2F3A21), 0xFF25301B, 0xFFA7C46A, 0xFF566B2C, 0xFFC09A63, 0xFFF4F1E2, Scene.LEAVES, ButtonShape.ROUNDED, BorderLook.SOLID),
        theme("sky_lavender", "Sky Lavender", "Calm", Triple(0xFFDCEBFF, 0xFFE4DEFF, 0xFFD6C9FA), 0xFFFAF9FF, 0xFF5B4BB7, 0xFF6C5CC9, 0xFF7E8FD0, 0xFF211A4A, Scene.CLOUDS, border = BorderLook.THIN, light = true),
        theme("golden", "Golden Royal", "Royal", Triple(0xFF050402, 0xFF130F06, 0xFF2A2009), 0xFF19140A, 0xFFF2C14E, 0xFF8C6A14, 0xFFFFD976, 0xFFFFF8E4, Scene.SHINE, ButtonShape.CUT, icons = IconLook.ACCENT),
        theme("winter", "Winter Snow", "Calm", Triple(0xFFE8F6FF, 0xFFD3EBFA, 0xFFBBD7EC), 0xFFFBFEFF, 0xFF1F6F99, 0xFF2A7FAB, 0xFF8FA6B8, 0xFF0F2A3D, Scene.SNOW, ButtonShape.ROUNDED, BorderLook.SOLID, IconLook.ACCENT, light = true),
        theme("coffee", "Coffee Brown", "Calm", Triple(0xFF1E120C, 0xFF3A251A, 0xFF5A3C2A), 0xFF432C1F, 0xFFE9C9A0, 0xFF8A5A3B, 0xFFD6B08A, 0xFFFFF3E4, Scene.BEANS, ButtonShape.ROUNDED, BorderLook.THIN),
        theme("maroon", "Maroon Elite", "Royal", Triple(0xFF1F0309, 0xFF4A0B17, 0xFF6E1626), 0xFF531020, 0xFFEFD29A, 0xFF8E2436, 0xFFE6C88E, 0xFFFFF5E8, Scene.SHINE, ButtonShape.SQUARE),
        theme("vintage", "Vintage Beige", "Calm", Triple(0xFFF3E9D2, 0xFFE9DBBB, 0xFFDCC9A0), 0xFFFBF5E6, 0xFF7A4B24, 0xFF8B5A2E, 0xFF9C7A4D, 0xFF332214, Scene.PAPER, ButtonShape.SQUARE, BorderLook.SOLID, IconLook.ACCENT, light = true),
        theme("sakura", "Sakura Bloom", "Romantic", Triple(0xFF3B1533, 0xFF7A3463, 0xFFC0698F), 0xFF5C2450, 0xFFFFB7D0, 0xFFC4457A, 0xFFFFD9E4, 0xFFFFF7FA, Scene.PETALS, ButtonShape.LEAF, BorderLook.THIN),
        theme("galaxy", "Galaxy Night", "Dark", Triple(0xFF03021A, 0xFF17104A, 0xFF2B1F6E), 0xFF191452, 0xFF8FA8FF, 0xFF4B46C4, 0xFFC3A6FF, 0xFFF2F1FF, Scene.GALAXY, border = BorderLook.GLOW),
        theme("neon", "Neon Dark", "Dark", Triple(0xFF000000, 0xFF02050D, 0xFF07122A), 0xFF080D1A, 0xFF2EC5FF, 0xFF0B63B5, 0xFF35F0FF, 0xFFEAF8FF, Scene.NEON, ButtonShape.CUT, BorderLook.GLOW, IconLook.ACCENT),
    )

    val categories = listOf("Romantic", "Royal", "Nature", "Calm", "Dark")
}

/** Personal changes layered over the chosen theme. Null means "as the theme has it". */
@Serializable
data class Tweaks(
    val skyTop: Long? = null,
    val skyBottom: Long? = null,
    val card: Long? = null,
    val accent: Long? = null,
    val button: Long? = null,
    val metal: Long? = null,
    val text: Long? = null,
    val cardAlpha: Float? = null,
    val scene: Scene? = null,
    val shape: ButtonShape? = null,
    val border: BorderLook? = null,
    val icons: IconLook? = null,
)

/** Everything one account has chosen about appearance. It is never shared with the partner. */
@Serializable
data class AppearancePrefs(
    val themeId: String = Themes.DEFAULT,
    val headingFont: FontChoice = FontChoice.AMORIA,
    val bodyFont: FontChoice = FontChoice.AMORIA,
    val size: TextSize = TextSize.MEDIUM,
    val mode: Mode = Mode.AUTO,
    val animations: Boolean = true,
    val tweaks: Tweaks = Tweaks(),
    val custom: ThemeSpec? = null,
    val favourites: List<String> = emptyList(),
    val recents: List<String> = emptyList(),
    val updatedAt: Long = 0,
) {
    fun theme(): ThemeSpec =
        if (themeId == Themes.CUSTOM && custom != null) custom
        else Themes.presets.firstOrNull { it.id == themeId } ?: Themes.presets.first { it.id == Themes.DEFAULT }

    /** Switching theme starts from that theme's own look. */
    fun withTheme(id: String) = copy(
        themeId = id,
        tweaks = if (id == themeId) tweaks else Tweaks(),
        mode = if (id == themeId) mode else Mode.AUTO,
        recents = (listOf(id) + recents).distinct().take(6),
    )

    fun toggleFavourite(id: String) =
        copy(favourites = if (id in favourites) favourites - id else favourites + id)

    /** Restores the default look but keeps saved favourites and the custom theme. */
    fun reset() = AppearancePrefs(favourites = favourites, recents = recents, custom = custom)
}

/** The final colours after theme, light or dark choice, personal changes and readability. */
data class Style(
    val spec: ThemeSpec,
    val skyTop: Long,
    val skyMiddle: Long,
    val skyBottom: Long,
    val card: Long,
    val cardDeep: Long,
    val accent: Long,
    val button: Long,
    val buttonDeep: Long,
    val onButton: Long,
    val metal: Long,
    val text: Long,
    val softText: Long,
    val mine: Long,
    val mineEnd: Long,
    val onMine: Long,
    val success: Long,
    val danger: Long,
    val light: Boolean,
    val scene: Scene,
    val shape: ButtonShape,
    val border: BorderLook,
    val icons: IconLook,
    val cardAlpha: Float,
)

object Colour {
    private fun channel(c: Long, shift: Int) = ((c shr shift) and 0xFF).toInt()

    fun mix(a: Long, b: Long, amount: Float): Long {
        fun part(shift: Int) = (channel(a, shift) + (channel(b, shift) - channel(a, shift)) * amount).toInt().coerceIn(0, 255)
        return 0xFF000000L or (part(16).toLong() shl 16) or (part(8).toLong() shl 8) or part(0).toLong()
    }

    fun luminance(c: Long): Double {
        fun linear(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(channel(c, 16)) + 0.7152 * linear(channel(c, 8)) + 0.0722 * linear(channel(c, 0))
    }

    fun contrast(a: Long, b: Long): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    const val WHITE = 0xFFFFFFFF
    const val BLACK = 0xFF000000

    /** Black or white, whichever reads better on [background]. */
    fun on(background: Long): Long = if (contrast(WHITE, background) >= contrast(BLACK, background)) WHITE else BLACK

    /** Moves [colour] towards black or white until it reads against every background. */
    fun readable(colour: Long, backgrounds: List<Long>, minimum: Double): Long {
        fun worst(c: Long) = backgrounds.minOf { contrast(c, it) }
        if (worst(colour) >= minimum) return colour
        val target = if (worst(WHITE) >= worst(BLACK)) WHITE else BLACK
        for (step in 1..10) {
            val candidate = mix(colour, target, step / 10f)
            if (worst(candidate) >= minimum) return candidate
        }
        return target
    }

    fun parse(hex: String): Long? {
        val digits = hex.trim().removePrefix("#")
        if (digits.length != 6) return null
        return digits.toLongOrNull(16)?.let { 0xFF000000L or it }
    }

    fun hex(c: Long) = "#%06X".format(c and 0xFFFFFF)
}

object Styles {
    fun resolve(prefs: AppearancePrefs): Style {
        val spec = prefs.theme()
        val t = prefs.tweaks
        val wantLight = when (prefs.mode) {
            Mode.LIGHT -> true
            Mode.DARK -> false
            Mode.AUTO -> spec.light
        }
        // Converting keeps each theme's hue while swapping which end is bright.
        fun surface(c: Long, light: Float, dark: Float) = when {
            wantLight == spec.light -> c
            wantLight -> Colour.mix(c, Colour.WHITE, light)
            else -> Colour.mix(c, Colour.BLACK, dark)
        }
        val top = t.skyTop ?: surface(spec.skyTop, 0.90f, 0.86f)
        val bottom = t.skyBottom ?: surface(spec.skyBottom, 0.72f, 0.66f)
        val middle = if (t.skyTop == null && t.skyBottom == null) surface(spec.skyMiddle, 0.82f, 0.76f) else Colour.mix(top, bottom, 0.5f)
        val card = t.card ?: surface(spec.card, 0.94f, 0.76f)
        val alpha = (t.cardAlpha ?: spec.cardAlpha).coerceIn(0.55f, 1f)
        // What a card looks like once the sky shows through it.
        val seen = listOf(Colour.mix(top, card, alpha), Colour.mix(bottom, card, alpha))
        val wantedText = t.text ?: if (wantLight == spec.light) spec.text else Colour.on(card)
        val text = Colour.readable(wantedText, seen, 4.5)
        val button = t.button ?: spec.button
        val onButton = Colour.on(button)
        val accent = Colour.readable(t.accent ?: spec.accent, seen, 3.0)
        val metal = Colour.readable(t.metal ?: spec.metal, seen, 3.0)
        // A theme's own bubble colours apply only while its cards and accent are untouched.
        val own = spec.mineTop?.takeIf { wantLight == spec.light && t.accent == null && t.card == null }
        val mine = own ?: Colour.mix(card, accent, if (wantLight) 0.22f else 0.38f)
        val mineEnd = if (own != null) spec.mineBottom ?: own else Colour.mix(mine, card, 0.25f)
        return Style(
            spec = spec,
            skyTop = top, skyMiddle = middle, skyBottom = bottom,
            card = card, cardDeep = Colour.mix(card, if (wantLight) Colour.WHITE else Colour.BLACK, 0.28f),
            accent = accent,
            button = button, buttonDeep = Colour.mix(button, if (onButton == Colour.WHITE) Colour.BLACK else Colour.WHITE, 0.22f),
            onButton = onButton,
            metal = metal,
            text = text,
            softText = Colour.readable(Colour.mix(text, card, 0.22f), seen, 4.5),
            mine = mine, mineEnd = mineEnd, onMine = Colour.readable(if (own != null) 0xFF3A0B30 else text, listOf(mine, mineEnd), 4.5),
            success = if (wantLight) 0xFF1B7F45 else 0xFF5FE39A,
            danger = if (wantLight) 0xFFC4263C else 0xFFFF8A80,
            light = wantLight,
            scene = t.scene?.takeIf { it != Scene.THEME } ?: spec.scene,
            shape = t.shape ?: spec.shape,
            border = t.border ?: spec.border,
            icons = t.icons ?: spec.icons,
            cardAlpha = alpha,
        )
    }

    /** Builds the user's own theme from a few colours. */
    fun custom(
        name: String, skyTop: Long, skyBottom: Long, card: Long, accent: Long, button: Long, text: Long,
        scene: Scene, shape: ButtonShape, border: BorderLook, icons: IconLook,
    ) = ThemeSpec(
        id = Themes.CUSTOM, name = name.trim().take(30).ifEmpty { "My Theme" }, category = "Custom",
        skyTop = skyTop, skyMiddle = Colour.mix(skyTop, skyBottom, 0.5f), skyBottom = skyBottom,
        card = card, accent = accent, button = button, metal = Colour.mix(accent, Colour.WHITE, 0.35f), text = text,
        light = Colour.luminance(card) > 0.4, scene = scene, shape = shape, border = border, icons = icons,
    )
}
