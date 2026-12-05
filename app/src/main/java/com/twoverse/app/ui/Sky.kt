package com.twoverse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.twoverse.app.R
import com.twoverse.app.domain.Scene
import com.twoverse.app.domain.Style
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class Mote(val x: Float, val y: Float, val size: Float, val phase: Float)

private fun wave(value: Float) = sin(2 * PI * value).toFloat()

/** Draws one theme's scenery. [t] runs 0..1 and loops. */
fun DrawScope.scenery(style: Style, scene: Scene, motes: List<Mote>, t: Float) {
    val accent = Color(style.accent)
    val metal = Color(style.metal)
    val ink = Color(if (style.light) style.accent else 0xFFFFFFFF)
    val d = density
    fun stars(count: Int) = motes.take(count).forEach {
        val twinkle = 0.15f + 0.55f * ((wave(t * 5 + it.phase) + 1f) / 2f)
        drawCircle(ink.copy(alpha = twinkle), it.size * d, Offset(it.x * size.width, it.y * size.height))
    }
    fun falling(count: Int, speed: Float, draw: DrawScope.(Offset, Mote) -> Unit) = motes.drop(5).take(count).forEach {
        val y = ((it.y + t * speed) % 1f) * size.height
        val x = it.x * size.width + wave(t * 3 + it.phase) * 16 * d
        draw(Offset(x, y), it)
    }
    fun hills(base: Float, height: Float, color: Color, shift: Float) {
        val path = Path().apply {
            moveTo(0f, size.height)
            for (step in 0..24) {
                val x = size.width * step / 24f
                lineTo(x, size.height * base + wave(step / 12f + shift) * size.height * height)
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, color)
    }
    when (scene) {
        Scene.NONE, Scene.THEME, Scene.PHOTO -> Unit
        Scene.CASTLE, Scene.COUPLE, Scene.JOURNEY, Scene.STORYBOOK -> {
            glow(Offset(size.width * 0.78f, 36 * d), 70 * d, metal.copy(alpha = 0.2f))
            glow(Offset(0f, size.height), size.width * 0.7f, accent.copy(alpha = 0.18f))
            stars(40)
            falling(7, -1f) { at, m -> drawPath(heartPath(at, (3 + m.size * 2.4f) * d), accent.copy(alpha = 0.2f)) }
        }
        Scene.STARS -> stars(60)
        Scene.GALAXY -> {
            glow(Offset(size.width * 0.2f, size.height * 0.22f), size.width * 0.7f, accent.copy(alpha = 0.22f))
            glow(Offset(size.width * 0.9f, size.height * 0.6f), size.width * 0.8f, metal.copy(alpha = 0.2f))
            stars(70)
            val head = Offset(size.width * (1.2f - t * 1.6f), size.height * (0.05f + t * 0.3f))
            drawLine(Brush.linearGradient(listOf(Color.White, Color.Transparent), head, head + Offset(90 * d, -22 * d)), head, head + Offset(90 * d, -22 * d), 2 * d)
        }
        Scene.SNOW -> falling(50, 1f) { at, m -> drawCircle(Color.White.copy(alpha = 0.9f), (1.5f + m.size * 1.6f) * d, at) }
        Scene.PETALS -> {
            glow(Offset(size.width, 0f), size.width * 0.7f, accent.copy(alpha = 0.22f))
            falling(24, 1f) { at, m ->
                rotate(m.phase * 360 + t * 360, at) {
                    drawOval((if (m.phase > 0.5f) accent else metal).copy(alpha = 0.35f), at, Size((7 + m.size * 4) * d, (4 + m.size * 2) * d))
                }
            }
        }
        Scene.LEAVES -> {
            hills(0.9f, 0.02f, Color(style.skyTop).copy(alpha = 0.55f), 0.2f)
            falling(18, 1f) { at, m ->
                rotate(m.phase * 360 + wave(t + m.phase) * 70, at) {
                    val leaf = Path().apply {
                        moveTo(at.x, at.y - 9 * d); quadraticTo(at.x + 7 * d, at.y, at.x, at.y + 9 * d); quadraticTo(at.x - 7 * d, at.y, at.x, at.y - 9 * d); close()
                    }
                    drawPath(leaf, accent.copy(alpha = 0.28f))
                }
            }
        }
        Scene.WAVES -> {
            stars(14)
            hills(0.80f, 0.015f, accent.copy(alpha = 0.16f), t)
            hills(0.86f, 0.018f, accent.copy(alpha = 0.18f), -t + 0.3f)
            hills(0.93f, 0.012f, metal.copy(alpha = 0.18f), t * 2 + 0.6f)
            falling(14, -1f) { at, m -> drawCircle(metal.copy(alpha = 0.35f), (2 + m.size) * d, at, style = Stroke(d)) }
        }
        Scene.SUNSET -> {
            val sun = Offset(size.width * 0.72f, size.height * 0.2f)
            glow(sun, size.width * 0.6f, metal.copy(alpha = 0.4f))
            drawCircle(metal.copy(alpha = 0.75f), 44 * d, sun)
            hills(0.84f, 0.035f, Color(style.skyTop).copy(alpha = 0.45f), 0.1f)
            hills(0.91f, 0.025f, Color(style.skyTop).copy(alpha = 0.7f), 0.65f)
        }
        Scene.CLOUDS -> motes.take(9).forEach {
            val x = ((it.x + t * (0.3f + it.phase * 0.4f)) % 1.3f - 0.15f) * size.width
            val y = it.y * size.height
            listOf(Offset(0f, 0f) to 26f, Offset(24f, 6f) to 20f, Offset(-24f, 8f) to 18f).forEach { (o, r) ->
                drawCircle(Color.White.copy(alpha = 0.5f), r * d, Offset(x + o.x * d, y + o.y * d))
            }
        }
        Scene.NEON -> {
            val horizon = size.height * 0.72f
            glow(Offset(size.width / 2, horizon), size.width * 0.8f, accent.copy(alpha = 0.22f))
            for (i in -8..8) drawLine(accent.copy(alpha = 0.22f), Offset(size.width / 2 + i * 14 * d, horizon), Offset(size.width / 2 + i * 90 * d, size.height), d)
            for (i in 0..9) {
                val f = ((i + t * 6) % 10) / 10f
                val y = horizon + f * f * (size.height - horizon)
                drawLine(accent.copy(alpha = 0.1f + f * 0.25f), Offset(0f, y), Offset(size.width, y), d)
            }
            stars(18)
        }
        Scene.PAPER -> {
            var y = 40 * d
            while (y < size.height) {
                drawLine(metal.copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y), d)
                y += 30 * d
            }
            motes.forEach { drawCircle(metal.copy(alpha = 0.16f), it.size * 1.8f * d, Offset(it.x * size.width, it.y * size.height)) }
            drawRect(metal.copy(alpha = 0.5f), Offset(8 * d, 8 * d), Size(size.width - 16 * d, size.height - 16 * d), style = Stroke(d))
        }
        Scene.BEANS -> {
            glow(Offset(size.width * 0.1f, size.height * 0.1f), size.width * 0.6f, accent.copy(alpha = 0.14f))
            motes.take(22).forEach {
                val at = Offset(it.x * size.width, it.y * size.height)
                rotate(it.phase * 180, at) {
                    drawOval(metal.copy(alpha = 0.18f), at, Size(15 * d, 21 * d))
                    drawLine(Color(style.skyTop).copy(alpha = 0.7f), at + Offset(7.5f * d, 2 * d), at + Offset(7.5f * d, 19 * d), 1.5f * d)
                }
            }
        }
        Scene.SHINE -> {
            val sweep = (t * 2.4f - 0.7f) * size.width
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, metal.copy(alpha = 0.14f), Color.Transparent), sweep - 90 * d, sweep + 90 * d),
                Offset(sweep + 120 * d, 0f), Offset(sweep - 120 * d, size.height), 150 * d,
            )
            for (i in 0..5) drawRoundRect(
                metal.copy(alpha = 0.07f), Offset(size.width - (40 + i * 26) * d, -(40 + i * 26) * d),
                Size((80 + i * 52) * d, (80 + i * 52) * d), CornerRadius(1000f), style = Stroke(d),
            )
            stars(16)
        }
    }
}

fun motes(): List<Mote> {
    val random = Random(7)
    return List(70) { Mote(random.nextFloat(), random.nextFloat(), 0.6f + random.nextFloat() * 1.4f, random.nextFloat()) }
}

/** The active theme's sky and scenery behind every screen. */
@Composable
fun FantasySky(decorated: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val style = Look.style
    val particles = remember { motes() }
    val time = rememberLoop(16_000)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(style.skyTop), Color(style.skyMiddle), Color(style.skyBottom))))) {
        val photo = Look.photo
        if (style.scene == Scene.PHOTO && photo != null) {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // A veil of the theme colour keeps text readable over any picture.
            Box(Modifier.fillMaxSize().background(Color(style.skyTop).copy(alpha = 0.62f)))
        }
        if (decorated) {
            when (style.scene) {
                Scene.CASTLE -> {
                    Art(R.drawable.art_castle, Modifier.align(Alignment.TopEnd).width(220.dp).height(132.dp).fadeSide(fromStart = true).fadeBottom(0.45f))
                    Art(R.drawable.art_corner, Modifier.align(Alignment.TopStart).width(96.dp).height(131.dp).fadeSide(fromStart = false).fadeBottom(0.55f))
                }
                Scene.COUPLE -> Art(R.drawable.art_couple, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(150.dp).fadeBottom(0.3f))
                Scene.JOURNEY -> Art(R.drawable.art_trip, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(140.dp).fadeBottom(0.3f))
                Scene.STORYBOOK -> Art(R.drawable.art_book, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(130.dp).fadeBottom(0.3f))
                else -> Unit
            }
        }
        Canvas(Modifier.fillMaxSize()) { scenery(style, style.scene, particles, time.value) }
        CompositionLocalProvider(LocalContentColor provides Cream) { content() }
    }
}
