package com.twoverse.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.twoverse.app.domain.BorderLook
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.IconLook
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The theme's card and button edge. */
val GoldEdge: Brush
    get() {
        val s = Look.style
        val metal = Color(s.metal)
        val accent = Color(s.accent)
        return when (s.border) {
            BorderLook.GRADIENT -> Brush.linearGradient(listOf(metal, metal.copy(alpha = 0.35f), accent.copy(alpha = 0.25f), metal))
            BorderLook.SOLID -> SolidColor(metal)
            BorderLook.THIN -> SolidColor(metal.copy(alpha = 0.45f))
            BorderLook.GLOW -> Brush.linearGradient(listOf(accent, metal, accent))
            BorderLook.NONE -> SolidColor(Color.Transparent)
        }
    }

/** Frosted royal glass with a golden rim. */
@Composable
fun Modifier.royalGlass(radius: Int = 22, strong: Boolean = false): Modifier {
    val s = Look.style
    val shape = shapeFor(s, radius)
    val solid = if (strong) minOf(1f, s.cardAlpha + 0.05f) else s.cardAlpha
    val glowing = s.border == BorderLook.GLOW
    return this
        .then(if (s.light) Modifier else Modifier.shadow(if (strong) 14.dp else 8.dp, shape, ambientColor = Pink, spotColor = if (glowing) Pink else Color.Black))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(CardColour.copy(alpha = solid), CardDeep.copy(alpha = solid))))
        .border(if (glowing) 1.8.dp else if (strong) 1.5.dp else 1.dp, GoldEdge, shape)
}

@Composable
fun RoyalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = PillButton(onClick, modifier, enabled, filled = true, content)

@Composable
fun RoyalOutlined(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = PillButton(onClick, modifier, enabled, filled = false, content)

@Composable
private fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    filled: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = buttonShapeFor(Look.style)
    val ink = if (filled) OnButton else Cream
    val fill = if (filled) {
        Brush.verticalGradient(listOf(ButtonColour, Color(Look.style.buttonDeep)))
    } else {
        Brush.verticalGradient(listOf(CardColour.copy(alpha = 0.7f), CardDeep.copy(alpha = 0.85f)))
    }
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .shadow(if (filled && !Look.style.light) 10.dp else 0.dp, shape, spotColor = ButtonColour, ambientColor = ButtonColour)
            .clip(shape)
            .background(fill)
            .border(1.2.dp, GoldEdge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
            androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color = ink, fontSize = 15.sp)) {
            content()
        }
        }
    }
}

/** Script page title between two little ornaments. */
@Composable
fun Heading(text: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val size = if (text.length > 15) 31 else 38
        Text(text, fontFamily = Script, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size + 10).sp, color = Cream, textAlign = TextAlign.Center)
        Ornament()
        if (subtitle != null) Text(subtitle, color = Soft, textAlign = TextAlign.Center)
    }
}

@Composable
fun Ornament(modifier: Modifier = Modifier) {
    Canvas(modifier.size(150.dp, 14.dp)) {
        val mid = size.height / 2
        val gap = 12 * density
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Gold), 0f, size.width / 2), Offset(0f, mid), Offset(size.width / 2 - gap, mid), 1.4f * density)
        drawLine(Brush.horizontalGradient(listOf(Gold, Color.Transparent), size.width / 2, size.width), Offset(size.width / 2 + gap, mid), Offset(size.width, mid), 1.4f * density)
        drawPath(heartPath(Offset(size.width / 2, mid), 4.5f * density), Pink)
        drawCircle(Gold, 1.8f * density, Offset(size.width / 2 - gap, mid))
        drawCircle(Gold, 1.8f * density, Offset(size.width / 2 + gap, mid))
    }
}

/** A square golden shortcut with an optional count. */
@Composable
fun Tile(icon: String, label: String, modifier: Modifier = Modifier, badge: Int = 0, onClick: () -> Unit) {
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().royalGlass(20, strong = true).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ThemedIcon(icon, 30)
            Text(label, color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    Text(
        if (count > 99) "99+" else "$count",
        modifier.clip(CircleShape).background(ButtonColour).border(1.dp, Cream, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp),
        color = OnButton, fontSize = 11.sp, fontWeight = FontWeight.Bold,
    )
}

data class NavItem(val route: String, val icon: String, val label: String)

val navItems = listOf(
    NavItem("home", "🏰", "Home"),
    NavItem("chat", "💬", "Chat"),
    NavItem("money", "💰", "Money"),
    NavItem("add", "➕", "Quick Add"),
    NavItem("plans", "📅", "Plans"),
    NavItem("more", "✨", "More"),
)

/** The six permanent tabs, with a raised heart for Quick Add. */
@Composable
fun RoyalNavBar(selected: String, unread: Int, onSelect: (String) -> Unit) {
    val pulse by rememberLoop(2400)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).royalGlass(34, strong = true).padding(horizontal = 4.dp, vertical = 5.dp),
        ) {
            navItems.forEach { item ->
                val active = item.route == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .background(if (active) Brush.radialGradient(listOf(Pink.copy(alpha = 0.75f), Color.Transparent)) else Brush.radialGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable(role = Role.Tab) { onSelect(item.route) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(28.dp), Alignment.Center) {
                        if (item.route != "add") ThemedIcon(item.icon, 20)
                        if (item.route == "chat" && unread > 0) Badge(unread, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-4).dp))
                    }
                    FitText(item.label, if (active) Gold else Cream, active)
                }
            }
        }
        // The floating heart sits over the fourth of the six slots.
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            repeat(3) { Box(Modifier.weight(1f)) }
            Box(Modifier.weight(1f), Alignment.TopCenter) {
                val beat = 1f + 0.06f * sin(2 * PI * pulse).toFloat()
                Box(
                    Modifier.graphicsLayer { scaleX = beat; scaleY = beat }.size(46.dp).clickable(role = Role.Tab) { onSelect("add") },
                    Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        glow(center, size.width * 0.8f, Pink.copy(alpha = 0.8f))
                        val shape = heartPath(Offset(center.x, center.y + 2 * density), size.width * 0.34f)
                        drawPath(shape, Brush.verticalGradient(listOf(ButtonColour, Color(Look.style.buttonDeep))))
                        drawPath(shape, Gold, style = Stroke(1.6f * density))
                    }
                    Text("+", color = OnButton, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
            repeat(2) { Box(Modifier.weight(1f)) }
        }
    }
}

/** Progress with a gentle fill animation. */
@Composable
fun Bar(percent: Int, color: Color? = null) {
    val target = (percent / 100f).coerceIn(0f, 1f)
    val shown by animateFloatAsState(target, tween(if (Look.animations) 900 else 0), label = "bar")
    val accent = color ?: Pink
    val track = Cream.copy(alpha = 0.22f)
    val end2 = Gold
    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
        val y = size.height / 2
        drawLine(track, Offset(y, y), Offset(size.width - y, y), size.height, StrokeCap.Round)
        if (shown > 0f) {
            val end = y + (size.width - size.height) * shown
            drawLine(Brush.horizontalGradient(listOf(accent, end2)), Offset(y, y), Offset(end, y), size.height, StrokeCap.Round)
        }
    }
}

val chartColors: List<Color>
    get() = listOf(Pink, Gold, Success, ButtonColour, Color(Colour.mix(Look.style.accent, Look.style.success, 0.5f)), Soft)

/** Spending by category as a ring, with the balance in the middle. */
@Composable
fun Donut(parts: List<Pair<String, Long>>, center: String, caption: String, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    val ring = Cream.copy(alpha = 0.15f)
    val colours = chartColors
    val reveal = remember { Animatable(if (Look.animations) 0f else 1f) }
    LaunchedEffect(parts) { reveal.animateTo(1f, tween(900)) }
    Box(modifier, Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val stroke = Stroke(size.minDimension * 0.14f)
            drawArc(ring, 0f, 360f, false, style = stroke)
            var start = -90f
            parts.forEachIndexed { index, part ->
                val sweep = 360f * part.second / total * reveal.value
                drawArc(colours[index % colours.size], start, sweep, false, style = stroke)
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(center, color = Cream, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            Text(caption, color = Cream.copy(alpha = 0.75f), fontSize = 10.sp)
        }
    }
}

/** Stacks of glinting gold for the treasure vault. */
@Composable
fun GoldCoins(modifier: Modifier = Modifier) {
    val metal = Gold
    val deep = Color(Colour.mix(Look.style.metal, Colour.BLACK, 0.3f))
    val shade = Color(Colour.mix(Look.style.metal, Colour.BLACK, 0.55f))
    val bright = Color(Colour.mix(Look.style.metal, Colour.WHITE, 0.6f))
    val time by rememberLoop(3200)
    Canvas(modifier) {
        val w = size.width / 5.2f
        val h = w * 0.34f
        listOf(0.05f to 3, 0.27f to 6, 0.5f to 4, 0.72f to 7).forEachIndexed { stack, (x, count) ->
            repeat(count) { level ->
                val top = size.height - h - level * h * 0.55f
                val left = x * size.width
                drawOval(shade, Offset(left, top + h * 0.22f), Size(w, h))
                drawOval(Brush.horizontalGradient(listOf(deep, bright, metal), left, left + w), Offset(left, top), Size(w, h))
                drawOval(bright.copy(alpha = 0.6f), Offset(left + w * 0.2f, top + h * 0.2f), Size(w * 0.6f, h * 0.6f), style = Stroke(density))
            }
            val spark = ((sin(2 * PI * (time + stack * 0.27f)).toFloat() + 1f) / 2f)
            val at = Offset(x * size.width + w * 0.65f, size.height - h - count * h * 0.55f)
            drawLine(Color.White.copy(alpha = spark), at.copy(x = at.x - 5 * density), at.copy(x = at.x + 5 * density), 1.4f * density)
            drawLine(Color.White.copy(alpha = spark), at.copy(y = at.y - 5 * density), at.copy(y = at.y + 5 * density), 1.4f * density)
        }
    }
}

/** A short burst of hearts and confetti. Draws only, so touches pass through. */
@Composable
fun Celebration(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (Look.animations) progress.animateTo(1f, tween(2200, easing = LinearEasing))
        onDone()
    }
    val pieces = remember { val r = Random(3); List(60) { Triple(r.nextFloat() * 2 * PI.toFloat(), 0.2f + r.nextFloat() * 0.8f, r.nextInt(chartColors.size)) } }
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        pieces.forEachIndexed { index, (angle, speed, color) ->
            val reach = size.width * 0.75f * speed * t
            val at = Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach + t * t * size.height * 0.25f)
            val fade = (1f - t).coerceIn(0f, 1f)
            if (index % 2 == 0) drawPath(heartPath(at, 7 * density), Pink.copy(alpha = fade))
            else drawCircle(chartColors[color].copy(alpha = fade), 4 * density, at)
        }
    }
}

/** Draws an icon in the theme's icon style: full colour, or a silhouette in one colour. */
@Composable
fun ThemedIcon(icon: String, size: Int, tint: Color? = null) {
    val colour = tint ?: when (Look.style.icons) {
        IconLook.COLOUR -> null
        IconLook.ACCENT -> Pink
        IconLook.MONO -> Cream
    }
    Text(icon, if (colour == null) Modifier else Modifier.duotone(colour), fontSize = size.sp)
}

/** One line that reduces its size until the whole label is visible. */
@Composable
private fun FitText(label: String, colour: Color, bold: Boolean) {
    var size by remember(label, Look.prefs.bodyFont, Look.prefs.size) { mutableStateOf(10f) }
    Text(
        label, fontSize = size.sp, maxLines = 1, softWrap = false, color = colour,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        onTextLayout = { if (it.hasVisualOverflow && size > 7f) size -= 0.5f },
    )
}

/** Recolours an icon in two tones of [tint], keeping its detail. */
private fun Modifier.duotone(tint: Color): Modifier = drawWithContent {
    val low = androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.5f)
    val high = androidx.compose.ui.graphics.lerp(tint, Color.White, 0.6f)
    fun row(from: Float, to: Float) = floatArrayOf((to - from) * 0.299f, (to - from) * 0.587f, (to - from) * 0.114f, 0f, from * 255f)
    val paint = androidx.compose.ui.graphics.Paint().apply {
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix(row(low.red, high.red) + row(low.green, high.green) + row(low.blue, high.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)),
        )
    }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), paint)
        drawContent()
        canvas.restore()
    }
}
