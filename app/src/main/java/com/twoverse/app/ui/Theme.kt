package com.twoverse.app.ui

import android.app.Activity
import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.twoverse.app.R
import com.twoverse.app.domain.AppearancePrefs
import com.twoverse.app.domain.ButtonShape
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.FontChoice
import com.twoverse.app.domain.Scene
import com.twoverse.app.domain.Style
import com.twoverse.app.domain.Styles
import java.io.File

/**
 * The active account's design tokens. Every colour, font and shape in the app is
 * read from here, so changing it repaints everything.
 */
object Look {
    var prefs by mutableStateOf(AppearancePrefs())
        private set
    var style by mutableStateOf(Styles.resolve(AppearancePrefs()))
        private set
    /** The user's own background picture, when one has been chosen. */
    var photo by mutableStateOf<ImageBitmap?>(null)
        private set
    private var files: File? = null
    var assets: AssetManager? = null
    private var photoOwner = ""

    val animations: Boolean get() = prefs.animations

    fun bind(next: AppearancePrefs, filesDirectory: File? = files) {
        files = filesDirectory
        prefs = next
        style = Styles.resolve(next)
    }

    fun photoFile(userId: String): File? = files?.let { File(File(it, "appearance").apply { mkdirs() }, "$userId.jpg") }

    fun loadPhoto(userId: String, reload: Boolean = false) {
        if (userId == photoOwner && !reload) return
        photoOwner = userId
        photo = photoFile(userId)?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }
}

val Pink: Color get() = Color(Look.style.accent)
val Gold: Color get() = Color(Look.style.metal)
val Cream: Color get() = Color(Look.style.text)
val Soft: Color get() = Color(Look.style.softText)
val Midnight: Color get() = Color(Look.style.skyTop)
val CardColour: Color get() = Color(Look.style.card)
val CardDeep: Color get() = Color(Look.style.cardDeep)
val ButtonColour: Color get() = Color(Look.style.button)
val OnButton: Color get() = Color(Look.style.onButton)
val Success: Color get() = Color(Look.style.success)
val Danger: Color get() = Color(Look.style.danger)

fun Color.argb(): Long = toArgb().toLong() and 0xFFFFFFFFL

fun shapeFor(style: Style, radius: Int = 22): Shape = when (style.shape) {
    ButtonShape.PILL -> RoundedCornerShape(radius.dp)
    ButtonShape.ROUNDED -> RoundedCornerShape((radius * 0.62f).dp)
    ButtonShape.SQUARE -> RoundedCornerShape(4.dp)
    ButtonShape.CUT -> CutCornerShape((radius * 0.5f).dp)
    ButtonShape.LEAF -> RoundedCornerShape(topStart = radius.dp, bottomEnd = radius.dp, topEnd = 6.dp, bottomStart = 6.dp)
}

fun buttonShapeFor(style: Style): Shape = when (style.shape) {
    ButtonShape.PILL -> RoundedCornerShape(50)
    ButtonShape.ROUNDED -> RoundedCornerShape(14.dp)
    ButtonShape.SQUARE -> RoundedCornerShape(3.dp)
    ButtonShape.CUT -> CutCornerShape(12.dp)
    ButtonShape.LEAF -> RoundedCornerShape(topStart = 22.dp, bottomEnd = 22.dp, topEnd = 4.dp, bottomStart = 4.dp)
}

/** [heavier] lifts faces whose strokes are fine. */
@OptIn(ExperimentalTextApi::class)
private fun variable(assets: AssetManager, name: String, heavier: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font("fonts/$name.ttf", assets, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight + heavier)))
    },
)

private val families = mutableMapOf<FontChoice, FontFamily>()

fun fontFamily(choice: FontChoice): FontFamily = families.getOrPut(choice) {
    val assets = checkNotNull(Look.assets) { "fonts used before the app started" }
    when (choice) {
        FontChoice.AMORIA -> FontFamily.Default
        FontChoice.ROUNDED -> variable(assets, "nunito", 100)
        FontChoice.SCRIPT -> FontFamily(Font(R.font.great_vibes))
        FontChoice.CLEAN -> variable(assets, "inter", 0)
        FontChoice.HANDWRITTEN -> FontFamily(Font(R.font.patrick_hand))
        FontChoice.ROYAL -> variable(assets, "cormorant", 150)
        FontChoice.MINIMAL -> variable(assets, "jost", 0)
        FontChoice.TYPEWRITER -> FontFamily(Font(R.font.courier_prime), Font(R.font.courier_prime_bold, FontWeight.Bold))
        FontChoice.CLASSIC -> variable(assets, "eb_garamond", 50)
        FontChoice.BOLD -> FontFamily(Font(R.font.poppins), Font(R.font.poppins_bold, FontWeight.Bold))
        FontChoice.ROMANTIC -> variable(assets, "quicksand", 150)
    }
}

/** Some faces draw small or wide; this keeps them equally readable. */
fun fontScale(choice: FontChoice, heading: Boolean): Float = when (choice) {
    FontChoice.SCRIPT -> if (heading) 1.08f else 1.22f
    FontChoice.ROYAL -> 1.12f
    FontChoice.CLASSIC -> 1.08f
    FontChoice.HANDWRITTEN -> 1.08f
    FontChoice.TYPEWRITER -> 0.94f
    FontChoice.BOLD -> 0.95f
    else -> 1f
}

/** The heading face. */
val Script: FontFamily get() = headingFamily(Look.prefs.headingFont)

/** The original lettering pairs a script for headings with standard body text. */
fun headingFamily(choice: FontChoice): FontFamily = if (choice == FontChoice.AMORIA) FontFamily.Cursive else fontFamily(choice)

private fun TextUnit.times(factor: Float) = this * factor

private fun typography(prefs: AppearancePrefs): Typography {
    val base = Typography()
    val bodyScale = fontScale(prefs.bodyFont, heading = false)
    val headScale = fontScale(prefs.headingFont, heading = true)
    val weight = if (prefs.bodyFont == FontChoice.BOLD) FontWeight.Medium else null
    fun TextStyle.body() = copy(
        fontFamily = fontFamily(prefs.bodyFont), fontSize = fontSize.times(bodyScale), lineHeight = lineHeight.times(bodyScale),
        fontWeight = weight ?: fontWeight,
    )
    fun TextStyle.head() = copy(
        fontFamily = headingFamily(prefs.headingFont), fontSize = fontSize.times(headScale), lineHeight = lineHeight.times(headScale * 1.1f),
        fontWeight = FontWeight.Bold,
    )
    return Typography(
        displayLarge = base.displayLarge.head(), displayMedium = base.displayMedium.head(), displaySmall = base.displaySmall.head(),
        headlineLarge = base.headlineLarge.head(), headlineMedium = base.headlineMedium.head(), headlineSmall = base.headlineSmall.head(),
        titleLarge = base.titleLarge.head(), titleMedium = base.titleMedium.body(), titleSmall = base.titleSmall.body(),
        bodyLarge = base.bodyLarge.body(), bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.body(), labelMedium = base.labelMedium.body(), labelSmall = base.labelSmall.body(),
    )
}

/** Applies the chosen text size on top of the phone's own accessibility setting. */
@Composable
fun scaledDensity(): Density {
    val base = LocalDensity.current
    return Density(base.density, base.fontScale * Look.prefs.size.scale)
}

@Composable
fun TwoVerseTheme(content: @Composable () -> Unit) {
    val s = Look.style
    val card = Color(s.card)
    val base = if (s.light) lightColorScheme() else darkColorScheme()
    val colors = base.copy(
        primary = Pink,
        onPrimary = Color(Colour.on(s.accent)),
        secondary = Gold,
        onSecondary = Color(Colour.on(s.metal)),
        tertiary = Gold,
        background = Midnight,
        onBackground = Cream,
        surface = card,
        onSurface = Cream,
        surfaceVariant = card,
        onSurfaceVariant = Soft,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = CardDeep,
        primaryContainer = Color(s.mine),
        onPrimaryContainer = Color(s.onMine),
        secondaryContainer = Color(s.mine),
        onSecondaryContainer = Color(s.onMine),
        outline = Gold,
        outlineVariant = Gold.copy(alpha = 0.4f),
        inverseSurface = Cream,
        inverseOnSurface = Color(Colour.on(s.text)),
        inversePrimary = ButtonColour,
        error = Danger,
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = s.light
                isAppearanceLightNavigationBars = s.light
            }
        }
    }
    CompositionLocalProvider(LocalDensity provides scaledDensity()) {
        MaterialTheme(
            colorScheme = colors,
            typography = typography(Look.prefs),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(if (s.shape == ButtonShape.SQUARE) 2.dp else 8.dp),
                medium = RoundedCornerShape(if (s.shape == ButtonShape.SQUARE) 4.dp else 18.dp),
                large = RoundedCornerShape(if (s.shape == ButtonShape.SQUARE) 4.dp else 26.dp),
            ),
            content = content,
        )
    }
}

/** 0..1 looping clock, frozen when animations are switched off. */
@Composable
fun rememberLoop(millis: Int): State<Float> {
    if (!Look.animations) return remember { mutableStateOf(0.3f) }
    return rememberInfiniteTransition(label = "loop").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
        label = "time",
    )
}

fun heartPath(center: Offset, r: Float) = Path().apply {
    moveTo(center.x, center.y + r)
    cubicTo(center.x - 1.8f * r, center.y - 0.2f * r, center.x - 0.8f * r, center.y - 1.4f * r, center.x, center.y - 0.5f * r)
    cubicTo(center.x + 0.8f * r, center.y - 1.4f * r, center.x + 1.8f * r, center.y - 0.2f * r, center.x, center.y + r)
    close()
}

fun DrawScope.glow(center: Offset, radius: Float, color: Color) = drawCircle(
    Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center,
)

/** Fades one side edge of a painting. */
fun Modifier.fadeSide(fromStart: Boolean): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val stops = if (fromStart) arrayOf(0f to Color.Transparent, 0.55f to Color.Black)
        else arrayOf(0.45f to Color.Black, 1f to Color.Transparent)
        drawRect(Brush.horizontalGradient(*stops), blendMode = BlendMode.DstIn)
    }

/** Softly fades the upper part of artwork into what is above it. */
fun Modifier.fadeTop(to: Float = 0.45f): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, to to Color.Black), blendMode = BlendMode.DstIn)
    }

/** Softly fades the lower part of artwork into the sky. */
fun Modifier.fadeBottom(from: Float = 0.6f): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(from to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }

/** The paintings were made for the purple kingdom; other themes recolour them to match. */
fun artFilter(style: Style): ColorFilter? {
    if (style.spec.id in listOf("amoria", "royal_purple") && !style.light) return null
    val low = Color(if (style.light) Colour.mix(style.accent, Colour.BLACK, 0.35f) else style.skyTop)
    val high = Color(if (style.light) style.skyTop else Colour.mix(style.metal, Colour.WHITE, 0.25f))
    fun row(from: Float, to: Float): FloatArray {
        val range = (to - from) * 1.15f
        return floatArrayOf(range * 0.299f, range * 0.587f, range * 0.114f, 0f, from * 255f)
    }
    return ColorFilter.colorMatrix(
        ColorMatrix(row(low.red, high.red) + row(low.green, high.green) + row(low.blue, high.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)),
    )
}

@Composable
fun Art(id: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) = Image(
    bitmap = ImageBitmap.imageResource(id),
    contentDescription = null,
    modifier = modifier,
    contentScale = scale,
    filterQuality = FilterQuality.High,
    colorFilter = artFilter(Look.style),
)

/** A wide painted banner with content laid over its lower edge. */
@Composable
fun Banner(id: Int, ratio: Float, content: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth()) {
        Art(id, Modifier.fillMaxWidth().aspectRatio(ratio).fadeBottom(0.7f))
        content()
    }
}

/** True when the theme or user asked for painted scenery. */
val Style.painted: Boolean get() = scene in listOf(Scene.CASTLE, Scene.COUPLE, Scene.JOURNEY, Scene.STORYBOOK)
