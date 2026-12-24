package com.jeiel85.byeolsatang.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jeiel85.byeolsatang.core.Jar
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/** The light of the sweet shop a jar stands in. */
class Shelf(val name: String, ground: Long, tray: Long, ink: Long) { val ground = Color(ground); val tray = Color(tray); val ink = Color(ink) }
val SHELVES = listOf(Shelf("아침 가게", 0xFFFDF1F3, 0xFFF7DDE3, 0xFF5A2E3C), Shelf("한낮 가게", 0xFFF0F6EC, 0xFFDDEBD6, 0xFF2E4634), Shelf("노을 가게", 0xFFFBEBDD, 0xFFF3D5BC, 0xFF5B3520), Shelf("달밤 가게", 0xFF1D2033, 0xFF2C3150, 0xFFECE8F6))
val Jar.shelf get() = SHELVES[(number - 1) % SHELVES.size]
/** The kinds of sweets by name: each has its own colour and its own outline. */
val NAMES = listOf("분홍 별사탕", "노랑 알사탕", "초록 박하사탕", "빨강 하트 젤리", "보라 마름모 사탕", "파랑 물방울 사탕")
private val TINT = listOf(0xFFF48FB1, 0xFFF6C445, 0xFF7FCFB0, 0xFFE8615A, 0xFF9C7BD8, 0xFF5AA6E6).map { Color(it) }
/** The outlines, each about one unit from its middle to its edge. */
private val SHAPES = listOf(
    Path().apply { for (k in 0 until 72) { val a = k * .08727f; val r = .8f + .15f * cos(a * 8); if (k == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a)) }; close() },
    Path().apply { addOval(Rect(-.84f, -.84f, .84f, .84f)) },
    Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(-.76f, -.76f, .76f, .76f, CornerRadius(.3f))) },
    Path().apply { for (k in 0 until 72) { val t = k * .08727f; val x = 16 * sin(t).pow(3) / 18f; val y = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)) / 18f - .08f; if (k == 0) moveTo(x, y) else lineTo(x, y) }; close() },
    Path().apply { moveTo(0f, -.95f); quadraticTo(.12f, -.82f, .8f, -.06f); quadraticTo(.86f, 0f, .8f, .06f); quadraticTo(.12f, .82f, 0f, .95f); quadraticTo(-.12f, .82f, -.8f, .06f); quadraticTo(-.86f, 0f, -.8f, -.06f); quadraticTo(-.12f, -.82f, 0f, -.95f); close() },
    Path().apply { moveTo(0f, -.98f); cubicTo(.3f, -.5f, .72f, -.15f, .72f, .25f); cubicTo(.72f, .66f, .4f, .95f, 0f, .95f); cubicTo(-.4f, .95f, -.72f, .66f, -.72f, .25f); cubicTo(-.72f, -.15f, -.3f, -.5f, 0f, -.98f); close() })
private val GLINT = Path().apply { for (k in 0 until 8) { val a = k * .7854f; val r = if (k % 2 == 0) .62f else .16f; if (k == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a)) }; close() }

/** Where the cells of a jar's tray lie in [area]; the same for the screen and the touches. */
class Tray(val jar: Jar, area: Rect, most: Float) {
    /** A split screen can leave no room at all; the cells are then small, never of no size. */
    val cell = minOf(area.width / (jar.wide + .3f), area.height / (jar.tall + .3f), most).coerceAtLeast(4f)
    val left = area.center.x - jar.wide * cell / 2
    val top = area.center.y - jar.tall * cell / 2
    val board = Rect(left, top, left + jar.wide * cell, top + jar.tall * cell)
    fun at(c: Int) = Offset(left + (c % jar.wide + .5f) * cell, top + (c / jar.wide + .5f) * cell)
    fun cellAt(p: Offset): Int? {
        val x = floor((p.x - left) / cell).toInt(); val y = floor((p.y - top) / cell).toInt()
        return if (x in 0 until jar.wide && y in 0 until jar.tall) y * jar.wide + x else null
    }
}

/** One sweet, [s] the width of its cell: its kind gives colour and outline, and a sparkling one carries a glint. */
fun DrawScope.sweet(value: Int, at: Offset, s: Float, alpha: Float = 1f) {
    if (s <= 0f || alpha <= 0f) return
    val kind = Jar.kind(value).mod(SHAPES.size); val tint = TINT[kind]; val r = s * .43f
    withTransform({ translate(at.x, at.y + r * .1f); scale(r, r, Offset.Zero) }) { drawPath(SHAPES[kind], lerp(tint, Color.Black, .26f).copy(alpha = alpha)) }
    withTransform({ translate(at.x, at.y - r * .04f); scale(r, r, Offset.Zero) }) {
        drawPath(SHAPES[kind], tint.copy(alpha = alpha))
        drawOval(Color.White.copy(alpha = .42f * alpha), Offset(-.46f, -.56f), Size(.4f, .26f))
        if (Jar.spark(value)) { drawCircle(Color.White.copy(alpha = .3f * alpha), .5f, Offset.Zero); drawPath(GLINT, Color.White.copy(alpha = .95f * alpha)) }
    }
}

/** The tray the sweets lie on. */
fun DrawScope.tray(tray: Tray, shelf: Shelf) {
    val c = tray.cell; val rim = c * .15f; val b = tray.board
    drawRoundRect(lerp(shelf.tray, Color.Black, .2f), b.topLeft - Offset(rim, rim - c * .07f), Size(b.width + rim * 2, b.height + rim * 2), CornerRadius(c * .32f))
    drawRoundRect(shelf.tray, b.topLeft - Offset(rim, rim), Size(b.width + rim * 2, b.height + rim * 2), CornerRadius(c * .32f))
    for (i in 0 until tray.jar.cells) if ((i % tray.jar.wide + i / tray.jar.wide) % 2 == 0) drawRoundRect(shelf.ink.copy(alpha = .05f), tray.at(i) - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), CornerRadius(c * .2f))
}

/** Draws [block] so that nothing of it shows beyond the tray: new sweets come in at its top edge. */
fun DrawScope.onTray(tray: Tray, block: DrawScope.() -> Unit) = clipRect(tray.board.left, tray.board.top - tray.cell * .1f, tray.board.right, tray.board.bottom + tray.cell * .1f) { block() }

/** A jar's tray as it lay at the start, as a picture for the album. */
fun portrait(jar: Jar, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) {
        val tray = Tray(jar, Rect(0f, 0f, side.toFloat(), side.toFloat()).deflate(side * .04f), side.toFloat())
        val start = com.jeiel85.byeolsatang.core.Gathering(jar)
        tray(tray, jar.shelf)
        for (c in 0 until jar.cells) sweet(start.at(c), tray.at(c), tray.cell)
    }
}
