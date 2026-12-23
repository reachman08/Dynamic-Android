package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * v1.3.2: 대기(IDLE) 상태 캐릭터 · 모양.
 *
 * - 내장 16종: PILL(순수 블랙 미니멀) + 15종 오리지널 캐릭터(CAT·DOG·BUNNY·BEAR·PANDA·OWL·PENGUIN·BLOB·GHOST·ROBOT·ALIEN·CLOUD·STAR·MOON·HEART)
 * - 원격 캐릭터(GitHub characters.json): SVG path + 간단 도형(shapes)을 안전 파서로 읽어 똑같이 렌더링
 * - 모든 그림은 외부 리소스 없는 순수 Canvas 벡터, IslandMorphLayout.dispatchDraw 안에서 그려 requestLayout 0회
 */
data class BuiltinCharacter(val id: String, val nameRes: Int, val anim: String)

object IslandCharacters {
    val builtin: List<BuiltinCharacter> = listOf(
        BuiltinCharacter("PILL", R.string.char_pill, "none"),
        BuiltinCharacter("CAT", R.string.char_cat, "breathe"),
        BuiltinCharacter("DOG", R.string.char_dog, "breathe"),
        BuiltinCharacter("BUNNY", R.string.char_bunny, "bounce"),
        BuiltinCharacter("BEAR", R.string.char_bear, "breathe"),
        BuiltinCharacter("PANDA", R.string.char_panda, "breathe"),
        BuiltinCharacter("OWL", R.string.char_owl, "breathe"),
        BuiltinCharacter("PENGUIN", R.string.char_penguin, "bounce"),
        BuiltinCharacter("BLOB", R.string.char_blob, "breathe"),
        BuiltinCharacter("GHOST", R.string.char_ghost, "float"),
        BuiltinCharacter("ROBOT", R.string.char_robot, "breathe"),
        BuiltinCharacter("ALIEN", R.string.char_alien, "float"),
        BuiltinCharacter("CLOUD", R.string.char_cloud, "float"),
        BuiltinCharacter("STAR", R.string.char_star, "twinkle"),
        BuiltinCharacter("MOON", R.string.char_moon, "float"),
        BuiltinCharacter("HEART", R.string.char_heart, "pulse")
    )

    fun findBuiltin(id: String): BuiltinCharacter? = builtin.firstOrNull { it.id.equals(id, ignoreCase = true) }
    fun isBuiltin(id: String): Boolean = findBuiltin(id) != null
}

/** v1.3.2: 캐릭터 색상 8색 팔레트 */
data class CharacterPaletteEntry(val hex: String, val nameRes: Int)

object IslandCharacterPalette {
    val entries: List<CharacterPaletteEntry> = listOf(
        CharacterPaletteEntry("#FFFFFF", R.string.char_color_white),
        CharacterPaletteEntry("#10B981", R.string.char_color_emerald),
        CharacterPaletteEntry("#4DA3FF", R.string.char_color_sky),
        CharacterPaletteEntry("#EC4899", R.string.char_color_pink),
        CharacterPaletteEntry("#F59E0B", R.string.char_color_yellow),
        CharacterPaletteEntry("#14B8A6", R.string.char_color_mint),
        CharacterPaletteEntry("#A78BFA", R.string.char_color_lavender),
        CharacterPaletteEntry("#FF6B6B", R.string.char_color_red)
    )

    fun parseHex(hex: String?, fallback: Int = Color.WHITE): Int {
        val s = hex?.trim()?.removePrefix("#") ?: return fallback
        return try {
            when (s.length) {
                6 -> 0xFF000000.toInt() or s.toLong(16).toInt()
                8 -> s.toLong(16).toInt()
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }
}

/** v1.3.2: 원격 characters.json 도형 한 조각 (좌표는 viewBox 단위) */
class RemoteShape(
    val type: String,
    val path: Path? = null,
    val cx: Float = 0f,
    val cy: Float = 0f,
    val r: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 0f,
    val h: Float = 0f,
    val corner: Float = 0f,
    val x1: Float = 0f,
    val y1: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val fill: String? = null,
    val stroke: String? = null,
    val strokeWidth: Float = 0f,
    val alpha: Float = 1f
)

/** v1.3.2: 원격 캐릭터 정의 */
data class RemoteCharacter(
    val id: String,
    val nameKo: String,
    val nameEn: String,
    val nameJa: String,
    val category: String,
    val accentHex: String,
    val anim: String,
    val viewBox: Float,
    val shapes: List<RemoteShape>
) {
    fun localizedName(lang: String): String = when (lang) {
        "ko" -> nameKo
        "ja" -> nameJa
        else -> nameEn
    }.ifBlank { nameEn.ifBlank { nameKo.ifBlank { id } } }
}

/**
 * v1.3.2: 외부 라이브러리 없이 SVG pathData 문자열(M/L/H/V/C/S/Q/T/A/Z, 대·소문자)을
 * Android Path 로 변환하는 안전 파서. 실패하면 null 을 돌려주고 앱은 기본 캐릭터로 동작합니다.
 */
object SvgPathParser {

    fun parse(d: String?): Path? {
        if (d.isNullOrBlank() || d.length > 4000) return null
        return try {
            val p = Path()
            Parser(d).parseInto(p)
            p
        } catch (_: Throwable) {
            null
        }
    }

    private class Parser(private val s: String) {
        private var i = 0

        private fun skipWs() {
            while (i < s.length && (s[i].isWhitespace() || s[i] == ',')) i++
        }

        private fun peek(): Char {
            skipWs()
            return if (i < s.length) s[i] else '\u0000'
        }

        private fun isCmd(c: Char): Boolean = c in "MmLlHhVvCcSsQqTtAaZz"

        private fun nextNumber(): Float {
            skipWs()
            val start = i
            if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
            var sawDot = false
            var sawDigit = false
            while (i < s.length) {
                val c = s[i]
                if (c.isDigit()) {
                    sawDigit = true; i++
                } else if (c == '.' && !sawDot) {
                    sawDot = true; i++
                } else break
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                val save = i
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                var expDigit = false
                while (i < s.length && s[i].isDigit()) {
                    expDigit = true; i++
                }
                if (!expDigit) i = save
            }
            if (!sawDigit) throw IllegalArgumentException("number expected @$start")
            val v = s.substring(start, i).toFloat()
            if (v.isNaN() || v.isInfinite()) throw IllegalArgumentException("bad number")
            return v.coerceIn(-100000f, 100000f)
        }

        private fun nextFlag(): Boolean {
            skipWs()
            if (i >= s.length) throw IllegalArgumentException("flag expected")
            val c = s[i]
            if (c != '0' && c != '1') throw IllegalArgumentException("bad flag")
            i++
            return c == '1'
        }

        fun parseInto(path: Path) {
            var cmd = ' '
            var cx = 0f
            var cy = 0f
            var sx = 0f
            var sy = 0f
            var lastCtrlX = 0f
            var lastCtrlY = 0f
            var prevCmd = ' '
            var guard = 0
            while (true) {
                skipWs()
                if (i >= s.length) break
                if (++guard > 4000) throw IllegalArgumentException("too many segments")
                val c = s[i]
                if (isCmd(c)) {
                    cmd = c
                    i++
                    if (cmd == 'Z' || cmd == 'z') {
                        path.close()
                        cx = sx; cy = sy
                        prevCmd = cmd
                        continue
                    }
                } else if (cmd == ' ') {
                    throw IllegalArgumentException("command expected")
                }
                val rel = cmd.isLowerCase()
                when (cmd.uppercaseChar()) {
                    'M' -> {
                        val nx = nextNumber(); val ny = nextNumber()
                        cx = if (rel) cx + nx else nx
                        cy = if (rel) cy + ny else ny
                        path.moveTo(cx, cy)
                        sx = cx; sy = cy
                        cmd = if (rel) 'l' else 'L'
                        prevCmd = if (rel) 'm' else 'M'
                    }
                    'L' -> {
                        val nx = nextNumber(); val ny = nextNumber()
                        cx = if (rel) cx + nx else nx
                        cy = if (rel) cy + ny else ny
                        path.lineTo(cx, cy)
                        prevCmd = cmd
                    }
                    'H' -> {
                        val nx = nextNumber()
                        cx = if (rel) cx + nx else nx
                        path.lineTo(cx, cy)
                        prevCmd = cmd
                    }
                    'V' -> {
                        val ny = nextNumber()
                        cy = if (rel) cy + ny else ny
                        path.lineTo(cx, cy)
                        prevCmd = cmd
                    }
                    'C' -> {
                        val x1 = nextNumber(); val y1 = nextNumber()
                        val x2 = nextNumber(); val y2 = nextNumber()
                        val x = nextNumber(); val y = nextNumber()
                        val c1x = if (rel) cx + x1 else x1
                        val c1y = if (rel) cy + y1 else y1
                        val c2x = if (rel) cx + x2 else x2
                        val c2y = if (rel) cy + y2 else y2
                        val ex = if (rel) cx + x else x
                        val ey = if (rel) cy + y else y
                        path.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                        lastCtrlX = c2x; lastCtrlY = c2y
                        cx = ex; cy = ey
                        prevCmd = cmd
                    }
                    'S' -> {
                        val x2 = nextNumber(); val y2 = nextNumber()
                        val x = nextNumber(); val y = nextNumber()
                        val refl = prevCmd == 'C' || prevCmd == 'c' || prevCmd == 'S' || prevCmd == 's'
                        val c1x = if (refl) 2f * cx - lastCtrlX else cx
                        val c1y = if (refl) 2f * cy - lastCtrlY else cy
                        val c2x = if (rel) cx + x2 else x2
                        val c2y = if (rel) cy + y2 else y2
                        val ex = if (rel) cx + x else x
                        val ey = if (rel) cy + y else y
                        path.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                        lastCtrlX = c2x; lastCtrlY = c2y
                        cx = ex; cy = ey
                        prevCmd = cmd
                    }
                    'Q' -> {
                        val x1 = nextNumber(); val y1 = nextNumber()
                        val x = nextNumber(); val y = nextNumber()
                        val qx = if (rel) cx + x1 else x1
                        val qy = if (rel) cy + y1 else y1
                        val ex = if (rel) cx + x else x
                        val ey = if (rel) cy + y else y
                        path.quadTo(qx, qy, ex, ey)
                        lastCtrlX = qx; lastCtrlY = qy
                        cx = ex; cy = ey
                        prevCmd = cmd
                    }
                    'T' -> {
                        val x = nextNumber(); val y = nextNumber()
                        val refl = prevCmd == 'Q' || prevCmd == 'q' || prevCmd == 'T' || prevCmd == 't'
                        val qx = if (refl) 2f * cx - lastCtrlX else cx
                        val qy = if (refl) 2f * cy - lastCtrlY else cy
                        val ex = if (rel) cx + x else x
                        val ey = if (rel) cy + y else y
                        path.quadTo(qx, qy, ex, ey)
                        lastCtrlX = qx; lastCtrlY = qy
                        cx = ex; cy = ey
                        prevCmd = cmd
                    }
                    'A' -> {
                        val rx = nextNumber(); val ry = nextNumber()
                        val rot = nextNumber()
                        val large = nextFlag()
                        val sweep = nextFlag()
                        val x = nextNumber(); val y = nextNumber()
                        val ex = if (rel) cx + x else x
                        val ey = if (rel) cy + y else y
                        arcToBezier(path, cx, cy, rx, ry, rot, large, sweep, ex, ey)
                        cx = ex; cy = ey
                        prevCmd = cmd
                    }
                    else -> throw IllegalArgumentException("unsupported cmd $cmd")
                }
            }
        }
    }

    private fun arcToBezier(
        path: Path, x1: Float, y1: Float, rxIn: Float, ryIn: Float,
        rotDeg: Float, largeArc: Boolean, sweep: Boolean, x2: Float, y2: Float
    ) {
        var rx = abs(rxIn)
        var ry = abs(ryIn)
        if (rx < 1e-4f) rx = 0.01f
        if (ry < 1e-4f) ry = 0.01f
        if (abs(x1 - x2) < 1e-5f && abs(y1 - y2) < 1e-5f) return
        val phi = Math.toRadians(rotDeg.toDouble())
        val cosP = cos(phi)
        val sinP = sin(phi)
        val dx = (x1 - x2) / 2.0
        val dy = (y1 - y2) / 2.0
        val x1p = cosP * dx + sinP * dy
        val y1p = -sinP * dx + cosP * dy
        var rxd = rx.toDouble()
        var ryd = ry.toDouble()
        val lambda = (x1p * x1p) / (rxd * rxd) + (y1p * y1p) / (ryd * ryd)
        if (lambda > 1.0) {
            val k = sqrt(lambda)
            rxd *= k; ryd *= k
        }
        val num = rxd * rxd * ryd * ryd - rxd * rxd * y1p * y1p - ryd * ryd * x1p * x1p
        val den = rxd * rxd * y1p * y1p + ryd * ryd * x1p * x1p
        var coef = if (den > 1e-9) sqrt((num / den).coerceAtLeast(0.0)) else 0.0
        if (largeArc == sweep) coef = -coef
        val cxp = coef * rxd * y1p / ryd
        val cyp = -coef * ryd * x1p / rxd
        val cxc = cosP * cxp - sinP * cyp + (x1 + x2) / 2.0
        val cyc = sinP * cxp + cosP * cyp + (y1 + y2) / 2.0
        fun ang(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val dot = ux * vx + uy * vy
            val len = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
            var a = Math.acos((dot / (len + 1e-12)).coerceIn(-1.0, 1.0))
            if (ux * vy - uy * vx < 0) a = -a
            return a
        }
        val ux = (x1p - cxp) / rxd
        val uy = (y1p - cyp) / ryd
        val vx = (-x1p - cxp) / rxd
        val vy = (-y1p - cyp) / ryd
        var theta1 = ang(1.0, 0.0, ux, uy)
        var dTheta = ang(ux, uy, vx, vy)
        if (!sweep && dTheta > 0) dTheta -= Math.PI * 2
        if (sweep && dTheta < 0) dTheta += Math.PI * 2
        val segments = max(1, Math.ceil(abs(dTheta) / (Math.PI / 2)).toInt())
        val delta = dTheta / segments
        val alpha = 4.0 / 3.0 * tan(delta / 4.0)

        fun ex(t: Double): Double = cxc + cosP * rxd * cos(t) - sinP * ryd * sin(t)
        fun ey(t: Double): Double = cyc + sinP * rxd * cos(t) + cosP * ryd * sin(t)
        fun dxdt(t: Double): Double = -cosP * rxd * sin(t) - sinP * ryd * cos(t)
        fun dydt(t: Double): Double = -sinP * rxd * sin(t) + cosP * ryd * cos(t)

        var t = theta1
        for (seg in 0 until segments) {
            val t2 = t + delta
            val p1x = ex(t); val p1y = ey(t)
            val p2x = ex(t2); val p2y = ey(t2)
            val c1x = p1x + alpha * dxdt(t)
            val c1y = p1y + alpha * dydt(t)
            val c2x = p2x - alpha * dxdt(t2)
            val c2y = p2y - alpha * dydt(t2)
            path.cubicTo(c1x.toFloat(), c1y.toFloat(), c2x.toFloat(), c2y.toFloat(), p2x.toFloat(), p2y.toFloat())
            t = t2
        }
    }
}

/** v1.3.2: 내장 16종 + 원격 캐릭터를 그리는 순수 Canvas 렌더러 (0..100 좌표계) */
object IslandCharacterRenderer {

    private const val DARK = 0xFF0B0B0F.toInt()
    private const val TWO_PI = 6.2831855f
    private const val PI_F = 3.1415927f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val path = Path()
    private val tmpPath = Path()

    fun draw(
        canvas: Canvas,
        id: String,
        cx: Float,
        cy: Float,
        box: Float,
        tSec: Float,
        accent: Int,
        remote: RemoteCharacter? = null
    ) {
        if (box <= 0.5f) return
        if (remote != null) {
            drawRemote(canvas, remote, cx, cy, box, tSec, accent)
            return
        }
        val s = box / 100f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(s, s)
        canvas.translate(-50f, -50f)
        when (id.uppercase()) {
            "CAT" -> drawCat(canvas, tSec, accent)
            "DOG" -> drawDog(canvas, tSec, accent)
            "BUNNY" -> drawBunny(canvas, tSec, accent)
            "BEAR" -> drawBear(canvas, tSec, accent)
            "PANDA" -> drawPanda(canvas, tSec, accent)
            "OWL" -> drawOwl(canvas, tSec, accent)
            "PENGUIN" -> drawPenguin(canvas, tSec, accent)
            "BLOB" -> drawBlob(canvas, tSec, accent)
            "GHOST" -> drawGhost(canvas, tSec, accent)
            "ROBOT" -> drawRobot(canvas, tSec, accent)
            "ALIEN" -> drawAlien(canvas, tSec, accent)
            "CLOUD" -> drawCloud(canvas, tSec, accent)
            "STAR" -> drawStar(canvas, tSec, accent)
            "MOON" -> drawMoon(canvas, tSec, accent)
            "HEART" -> drawHeart(canvas, tSec, accent)
            else -> { /* PILL 등은 아무것도 그리지 않음 */ }
        }
        canvas.restore()
    }

    // ------------------------------------------------------------ helpers

    private fun blend(c: Int, other: Int, f: Float): Int {
        val k = f.coerceIn(0f, 1f)
        val r = (Color.red(c) * (1f - k) + Color.red(other) * k).toInt().coerceIn(0, 255)
        val g = (Color.green(c) * (1f - k) + Color.green(other) * k).toInt().coerceIn(0, 255)
        val b = (Color.blue(c) * (1f - k) + Color.blue(other) * k).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lighten(c: Int, f: Float): Int = blend(c, Color.WHITE, f)
    private fun darken(c: Int, f: Float): Int = blend(c, Color.BLACK, f)

    private fun withA(c: Int, a: Float): Int {
        val al = (a.coerceIn(0f, 1f) * Color.alpha(c)).toInt().coerceIn(0, 255)
        return (Color.red(c) shl 16) or (Color.green(c) shl 8) or Color.blue(c) or (al shl 24)
    }

    /** 0.16초 정도 눈을 감는 깜빡임. 반환값 1=뜸, 0.1=감음 */
    private fun blinkOpen(t: Float, period: Float = 3.6f, offset: Float = 0f, dur: Float = 0.18f): Float {
        val ph = ((t + offset) % period + period) % period
        if (ph < period - dur) return 1f
        val k = (ph - (period - dur)) / dur
        val closed = sin(k * PI_F)
        return 1f - 0.9f * closed
    }

    private fun bump(x: Float, c: Float, w: Float): Float {
        val d = (x - c) / w
        return exp(-(d * d)).toFloat()
    }

    private fun drawEye(c: Canvas, x: Float, y: Float, r: Float, open: Float, color: Int = DARK) {
        val ry = r * max(0.12f, open)
        rect.set(x - r, y - ry, x + r, y + ry)
        fillPaint.color = color
        c.drawOval(rect, fillPaint)
    }

    private fun circle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fillPaint.color = color
        c.drawCircle(x, y, r, fillPaint)
    }

    private fun oval(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int) {
        rect.set(l, t, r, b)
        fillPaint.color = color
        c.drawOval(rect, fillPaint)
    }

    private fun roundRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int) {
        rect.set(l, t, r, b)
        fillPaint.color = color
        c.drawRoundRect(rect, rad, rad, fillPaint)
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        strokePaint.color = color
        strokePaint.strokeWidth = width
        c.drawLine(x1, y1, x2, y2, strokePaint)
    }

    private fun pathFill(c: Canvas, p: Path, color: Int) {
        fillPaint.color = color
        c.drawPath(p, fillPaint)
    }

    private fun pathStroke(c: Canvas, p: Path, color: Int, width: Float) {
        strokePaint.color = color
        strokePaint.strokeWidth = width
        c.drawPath(p, strokePaint)
    }

    // ------------------------------------------------------------ builtin: CAT

    private fun drawCat(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.4f, 0.4f)
        val tilt = sin(t * TWO_PI / 3.0f) * 3f
        c.save()
        c.rotate(tilt, 50f, 56f)
        path.reset()
        path.moveTo(27f, 38f); path.lineTo(21f, 13f); path.lineTo(43f, 28f); path.close()
        pathFill(c, path, accent)
        c.save()
        c.rotate(sin(t * TWO_PI / 2.8f) * 6f, 64f, 32f)
        path.reset()
        path.moveTo(73f, 38f); path.lineTo(79f, 13f); path.lineTo(57f, 28f); path.close()
        pathFill(c, path, accent)
        c.restore()
        circle(c, 50f, 56f, 28f, accent)
        val w = sin(t * TWO_PI / 2.2f) * 1.6f
        line(c, 25f, 57f, 8f, 54f + w, accent, 2.2f)
        line(c, 25f, 63f, 9f, 66f + w, accent, 2.2f)
        line(c, 75f, 57f, 92f, 54f + w, accent, 2.2f)
        line(c, 75f, 63f, 91f, 66f + w, accent, 2.2f)
        drawEye(c, 39f, 55f, 4.8f, open)
        drawEye(c, 61f, 55f, 4.8f, open)
        path.reset()
        path.moveTo(46.5f, 61.5f); path.lineTo(53.5f, 61.5f); path.lineTo(50f, 66f); path.close()
        pathFill(c, path, DARK)
        path.reset()
        path.moveTo(50f, 66f); path.quadTo(47f, 70.5f, 43f, 68.5f)
        path.moveTo(50f, 66f); path.quadTo(53f, 70.5f, 57f, 68.5f)
        pathStroke(c, path, DARK, 1.6f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: DOG

    private fun drawDog(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.8f, 1.1f)
        val light = lighten(accent, 0.55f)
        val sway = sin(t * TWO_PI / 2.6f) * 7f
        c.save(); c.rotate(-18f + sway, 30f, 36f); oval(c, 16f, 22f, 36f, 66f, accent); c.restore()
        c.save(); c.rotate(18f - sway, 70f, 36f); oval(c, 64f, 22f, 84f, 66f, accent); c.restore()
        circle(c, 50f, 55f, 27f, accent)
        oval(c, 35f, 54f, 65f, 78f, light)
        drawEye(c, 39f, 50f, 4.6f, open)
        drawEye(c, 61f, 50f, 4.6f, open)
        val nx = sin(t * TWO_PI / 1.4f) * 1.1f
        oval(c, 45f + nx, 57f, 55f + nx, 64.5f, DARK)
        path.reset()
        path.moveTo(50f, 64.5f); path.lineTo(50f, 67f)
        path.moveTo(50f, 67f); path.quadTo(46f, 71.5f, 43f, 69f)
        path.moveTo(50f, 67f); path.quadTo(54f, 71.5f, 57f, 69f)
        pathStroke(c, path, DARK, 1.6f)
        // tongue
        oval(c, 47f, 70.5f, 53f, 76f, withA(lighten(accent, 0.1f), 0.9f))
    }

    // ------------------------------------------------------------ builtin: BUNNY

    private fun drawBunny(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.2f, 0.8f)
        val light = lighten(accent, 0.55f)
        val twitch = max(0f, sin(t * TWO_PI / 2.4f)) * 9f
        val tilt = sin(t * TWO_PI / 3.6f) * 2.5f
        c.save()
        c.rotate(tilt, 50f, 62f)
        c.save(); c.rotate(-7f - twitch, 40f, 44f)
        oval(c, 32f, 5f, 47f, 48f, accent); oval(c, 36f, 12f, 43f, 42f, light)
        c.restore()
        c.save(); c.rotate(7f, 60f, 44f)
        oval(c, 53f, 5f, 68f, 48f, accent); oval(c, 57f, 12f, 64f, 42f, light)
        c.restore()
        circle(c, 50f, 62f, 25f, accent)
        drawEye(c, 41f, 60f, 4.4f, open)
        drawEye(c, 59f, 60f, 4.4f, open)
        oval(c, 47.4f, 66.5f, 52.6f, 70.5f, DARK)
        oval(c, 46.5f, 71.5f, 53.5f, 77.5f, light)
        line(c, 50f, 71.5f, 50f, 77.5f, withA(DARK, 0.5f), 1.1f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: BEAR

    private fun drawBear(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.9f, 0.2f)
        val light = lighten(accent, 0.55f)
        val br = 1f + 0.025f * sin(t * TWO_PI / 2.6f)
        c.save(); c.scale(br, br, 50f, 78f)
        circle(c, 30f, 31f, 10f, accent)
        circle(c, 70f, 31f, 10f, accent)
        circle(c, 30f, 31f, 5f, light)
        circle(c, 70f, 31f, 5f, light)
        circle(c, 50f, 55f, 28f, accent)
        oval(c, 34f, 53f, 66f, 78f, light)
        drawEye(c, 39.5f, 51f, 4.4f, open)
        drawEye(c, 60.5f, 51f, 4.4f, open)
        oval(c, 45.5f, 57.5f, 54.5f, 64f, DARK)
        path.reset()
        path.moveTo(50f, 64f); path.lineTo(50f, 66.5f)
        path.moveTo(50f, 66.5f); path.quadTo(46f, 70.5f, 43f, 68.5f)
        path.moveTo(50f, 66.5f); path.quadTo(54f, 70.5f, 57f, 68.5f)
        pathStroke(c, path, DARK, 1.6f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: PANDA

    private fun drawPanda(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 4.4f, 0.6f, 0.26f)
        val tilt = sin(t * TWO_PI / 4.0f) * 2f
        c.save()
        c.rotate(tilt, 50f, 56f)
        circle(c, 30f, 31f, 10f, DARK)
        circle(c, 70f, 31f, 10f, DARK)
        circle(c, 50f, 56f, 28f, accent)
        c.save(); c.rotate(-22f, 40f, 53f); oval(c, 31f, 42f, 49f, 64f, DARK); c.restore()
        c.save(); c.rotate(22f, 60f, 53f); oval(c, 51f, 42f, 69f, 64f, DARK); c.restore()
        drawEye(c, 40f, 53f, 3.4f, open, accent)
        drawEye(c, 60f, 53f, 3.4f, open, accent)
        oval(c, 46f, 61.5f, 54f, 67f, DARK)
        path.reset()
        path.moveTo(50f, 67f); path.lineTo(50f, 69f)
        path.moveTo(50f, 69f); path.quadTo(46.5f, 72.5f, 44f, 70.5f)
        path.moveTo(50f, 69f); path.quadTo(53.5f, 72.5f, 56f, 70.5f)
        pathStroke(c, path, DARK, 1.6f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: OWL

    private fun drawOwl(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.7f, 1.4f)
        val light = lighten(accent, 0.68f)
        val dark2 = darken(accent, 0.35f)
        path.reset(); path.moveTo(31f, 34f); path.lineTo(23f, 14f); path.lineTo(43f, 26f); path.close()
        pathFill(c, path, accent)
        path.reset(); path.moveTo(69f, 34f); path.lineTo(77f, 14f); path.lineTo(57f, 26f); path.close()
        pathFill(c, path, accent)
        c.save(); c.rotate(-12f, 24f, 58f); oval(c, 17f, 46f, 27f, 74f, dark2); c.restore()
        c.save(); c.rotate(12f, 76f, 58f); oval(c, 73f, 46f, 83f, 74f, dark2); c.restore()
        oval(c, 22f, 22f, 78f, 86f, accent)
        val ry = 11f * max(0.12f, open)
        oval(c, 28f, 48f - ry, 50f, 48f + ry, light)
        oval(c, 50f, 48f - ry, 72f, 48f + ry, light)
        if (open > 0.35f) {
            val px = sin(t * TWO_PI / 2.8f) * 3.6f
            circle(c, 39f + px, 48f, 5.2f, DARK)
            circle(c, 61f + px, 48f, 5.2f, DARK)
            circle(c, 37.5f + px, 46f, 1.5f, light)
            circle(c, 59.5f + px, 46f, 1.5f, light)
        }
        path.reset(); path.moveTo(45f, 55f); path.lineTo(55f, 55f); path.lineTo(50f, 64f); path.close()
        pathFill(c, path, DARK)
        // belly feathers
        path.reset()
        path.moveTo(40f, 74f); path.quadTo(45f, 79f, 50f, 74f); path.quadTo(55f, 79f, 60f, 74f)
        pathStroke(c, path, withA(light, 0.55f), 2f)
    }

    // ------------------------------------------------------------ builtin: PENGUIN

    private fun drawPenguin(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.5f, 2.0f)
        val light = lighten(accent, 0.62f)
        val dark2 = darken(accent, 0.4f)
        val wad = sin(t * TWO_PI / 1.2f) * 5f
        c.save()
        c.rotate(wad, 50f, 86f)
        oval(c, 28f, 79f, 46f, 88f, dark2)
        oval(c, 54f, 79f, 72f, 88f, dark2)
        c.save(); c.rotate(-14f - wad * 0.5f, 28f, 46f); oval(c, 17f, 42f, 28f, 70f, accent); c.restore()
        c.save(); c.rotate(14f + wad * 0.5f, 72f, 46f); oval(c, 72f, 42f, 83f, 70f, accent); c.restore()
        oval(c, 24f, 22f, 76f, 86f, accent)
        oval(c, 33f, 40f, 67f, 84f, light)
        drawEye(c, 40f, 42f, 4.2f, open)
        drawEye(c, 60f, 42f, 4.2f, open)
        path.reset(); path.moveTo(43f, 47f); path.lineTo(57f, 47f); path.lineTo(50f, 57f); path.close()
        pathFill(c, path, DARK)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: BLOB

    private fun drawBlob(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.3f, 0.3f)
        val light = lighten(accent, 0.38f)
        val sq = sin(t * TWO_PI / 2.0f) * 0.05f
        c.save()
        c.scale(1f + sq, 1f - sq, 50f, 78f)
        oval(c, 22f, 24f, 78f, 82f, accent)
        circle(c, 50f, 27f, 7f, accent)
        drawEye(c, 41f, 52f, 4.8f, open)
        drawEye(c, 59f, 52f, 4.8f, open)
        oval(c, 27f, 60f, 35f, 66f, withA(light, 0.85f))
        oval(c, 65f, 60f, 73f, 66f, withA(light, 0.85f))
        path.reset(); path.moveTo(44f, 62f); path.quadTo(50f, 68f, 56f, 62f)
        pathStroke(c, path, DARK, 2f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: GHOST

    private fun drawGhost(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.8f, 0.9f)
        val float = sin(t * TWO_PI / 2.0f) * 3f
        val sway = sin(t * TWO_PI / 3.0f) * 2.5f
        val a = 0.86f + 0.14f * (0.5f + 0.5f * sin(t * TWO_PI / 2.0f + 1f))
        val body = withA(accent, a)
        c.save()
        c.translate(0f, float)
        c.rotate(sway, 50f, 52f)
        oval(c, 13f, 50f, 26f, 64f, body)
        oval(c, 74f, 50f, 87f, 64f, body)
        path.reset()
        path.moveTo(24f, 50f)
        rect.set(24f, 24f, 76f, 76f)
        path.arcTo(rect, 180f, 180f, false)
        path.lineTo(76f, 72f)
        path.quadTo(70f, 85f, 63f, 74f)
        path.quadTo(56f, 85f, 50f, 74f)
        path.quadTo(43f, 85f, 37f, 74f)
        path.quadTo(30f, 85f, 24f, 74f)
        path.close()
        pathFill(c, path, body)
        drawEye(c, 41f, 48f, 5f, open)
        drawEye(c, 59f, 48f, 5f, open)
        oval(c, 46.3f, 57f, 53.7f, 62.5f, DARK)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: ROBOT

    private fun drawRobot(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 4.0f, 1.6f)
        val light = lighten(accent, 0.5f)
        line(c, 50f, 27f, 50f, 13f, accent, 3f)
        circle(c, 50f, 10f, 4.2f, withA(accent, 0.55f + 0.45f * (0.5f + 0.5f * sin(t * TWO_PI / 1.4f))))
        circle(c, 22.5f, 52f, 4.5f, accent)
        circle(c, 77.5f, 52f, 4.5f, accent)
        roundRect(c, 25f, 27f, 75f, 77f, 15f, accent)
        roundRect(c, 31f, 40f, 69f, 58f, 8f, DARK)
        val ey = 4.2f * max(0.12f, open)
        oval(c, 36.5f, 49f - ey, 44.5f, 49f + ey, accent)
        oval(c, 55.5f, 49f - ey, 63.5f, 49f + ey, accent)
        if (open > 0.5f) {
            val x = 34f + ((t * 0.5f) % 1f) * 32f
            line(c, x, 42f, x, 56f, withA(accent, 0.75f), 2f)
        }
        roundRect(c, 44f, 64f, 56f, 68f, 2f, withA(DARK, 0.85f))
        circle(c, 30f, 64f, 2.4f, light)
        circle(c, 70f, 64f, 2.4f, light)
    }

    // ------------------------------------------------------------ builtin: ALIEN

    private fun drawAlien(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.6f, 0.5f)
        val light = lighten(accent, 0.5f)
        val sway = sin(t * TWO_PI / 1.6f) * 5f
        val lx = 37f - sway
        val rx = 63f + sway
        line(c, 41f, 30f, lx, 13f, accent, 3f)
        line(c, 59f, 30f, rx, 13f, accent, 3f)
        circle(c, lx, 11f, 4.2f, light)
        circle(c, rx, 11f, 4.2f, light)
        oval(c, 22f, 26f, 78f, 78f, accent)
        val ry = 11f * max(0.12f, open)
        c.save(); c.rotate(-18f, 40f, 50f); oval(c, 32f, 50f - ry, 48f, 50f + ry, DARK); c.restore()
        c.save(); c.rotate(18f, 60f, 50f); oval(c, 52f, 50f - ry, 68f, 50f + ry, DARK); c.restore()
        if (open > 0.5f) {
            circle(c, 38f, 46f, 2.2f, light)
            circle(c, 62f, 46f, 2.2f, light)
        }
        oval(c, 46.5f, 64f, 53.5f, 66.5f, DARK)
    }

    // ------------------------------------------------------------ builtin: CLOUD

    private fun drawCloud(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 4.1f, 1.0f)
        val light = lighten(accent, 0.35f)
        val drift = sin(t * TWO_PI / 3.0f) * 3f
        val float = sin(t * TWO_PI / 2.2f) * 1.8f
        c.save()
        c.translate(drift, float)
        circle(c, 34f, 55f, 14f, accent)
        circle(c, 50f, 44f, 18f, accent)
        circle(c, 66f, 55f, 14f, accent)
        roundRect(c, 20f, 54f, 80f, 72f, 9f, accent)
        drawEye(c, 43f, 56f, 4f, open)
        drawEye(c, 57f, 56f, 4f, open)
        path.reset(); path.moveTo(46f, 63f); path.quadTo(50f, 67f, 54f, 63f)
        pathStroke(c, path, DARK, 1.8f)
        oval(c, 31f, 59f, 38f, 64f, withA(light, 0.8f))
        oval(c, 62f, 59f, 69f, 64f, withA(light, 0.8f))
        c.restore()
    }

    // ------------------------------------------------------------ builtin: STAR

    private fun buildStar(p: Path, cx: Float, cy: Float, outer: Float, inner: Float, points: Int) {
        p.reset()
        val step = PI_F / points
        var angle = -PI_F / 2f
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outer else inner
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            angle += step
        }
        p.close()
    }

    private fun drawStar(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 4.3f, 0.7f)
        val tw = 1f + 0.05f * sin(t * TWO_PI / 1.3f)
        val rot = sin(t * TWO_PI / 2.6f) * 6f
        val a = 0.86f + 0.14f * (0.5f + 0.5f * sin(t * TWO_PI / 1.3f))
        val col = withA(accent, a)
        val sp = 0.5f + 0.5f * sin(t * TWO_PI / 1.1f)
        val sparkCol = lighten(accent, 0.4f)
        circle(c, 84f, 20f, 1.5f + 1.8f * sp, withA(sparkCol, 0.35f + 0.65f * sp))
        circle(c, 14f, 72f, 1.2f + 1.4f * (1f - sp), withA(sparkCol, 0.3f + 0.5f * (1f - sp)))
        c.save()
        c.rotate(rot, 50f, 52f)
        c.scale(tw, tw, 50f, 52f)
        buildStar(path, 50f, 52f, 34f, 15f, 5)
        pathFill(c, path, col)
        drawEye(c, 44f, 52f, 3.3f, open)
        drawEye(c, 56f, 52f, 3.3f, open)
        path.reset(); path.moveTo(46.5f, 58f); path.quadTo(50f, 61f, 53.5f, 58f)
        pathStroke(c, path, DARK, 1.6f)
        c.restore()
    }

    // ------------------------------------------------------------ builtin: MOON

    private fun drawMoon(c: Canvas, t: Float, accent: Int) {
        val sway = sin(t * TWO_PI / 2.8f) * 5f
        val float = sin(t * TWO_PI / 2.1f) * 2f
        val light = lighten(accent, 0.45f)
        val sp = 0.5f + 0.5f * sin(t * TWO_PI / 1.4f)
        circle(c, 80f, 24f, 1.4f + 1.6f * sp, withA(light, 0.3f + 0.6f * sp))
        circle(c, 88f, 46f, 1f + 1f * (1f - sp), withA(light, 0.3f + 0.4f * (1f - sp)))
        c.save()
        c.rotate(sway, 50f, 52f)
        c.translate(0f, float)
        path.reset()
        rect.set(18f, 20f, 78f, 80f)
        path.addOval(rect, Path.Direction.CW)
        tmpPath.reset()
        rect.set(34f, 14f, 94f, 74f)
        tmpPath.addOval(rect, Path.Direction.CW)
        path.op(tmpPath, Path.Op.DIFFERENCE)
        pathFill(c, path, accent)
        // sleepy closed eye + small smile on the thick left side
        path.reset(); path.moveTo(27f, 49f); path.lineTo(35f, 49f)
        pathStroke(c, path, DARK, 2.2f)
        path.reset(); path.moveTo(30f, 62f); path.quadTo(34f, 66f, 38f, 62f)
        pathStroke(c, path, DARK, 2f)
        oval(c, 24f, 55f, 30f, 60f, withA(light, 0.8f))
        c.restore()
    }

    // ------------------------------------------------------------ builtin: HEART

    private fun drawHeart(c: Canvas, t: Float, accent: Int) {
        val open = blinkOpen(t, 3.9f, 1.8f)
        val ph = (t % 1.2f) / 1.2f
        val b1 = bump(ph, 0.08f, 0.055f)
        val b2 = bump(ph, 0.26f, 0.065f)
        val sc = 1f + 0.10f * max(b1, 0.75f * b2)
        c.save()
        c.scale(sc, sc, 50f, 56f)
        path.reset()
        path.moveTo(50f, 82f)
        path.cubicTo(44f, 74f, 18f, 58f, 18f, 38f)
        path.cubicTo(18f, 24f, 34f, 18f, 50f, 32f)
        path.cubicTo(66f, 18f, 82f, 24f, 82f, 38f)
        path.cubicTo(82f, 58f, 56f, 74f, 50f, 82f)
        path.close()
        pathFill(c, path, accent)
        drawEye(c, 42f, 48f, 4.3f, open)
        drawEye(c, 58f, 48f, 4.3f, open)
        path.reset(); path.moveTo(45f, 57f); path.quadTo(50f, 62f, 55f, 57f)
        pathStroke(c, path, DARK, 1.8f)
        oval(c, 28f, 30f, 35f, 37f, withA(lighten(accent, 0.6f), 0.75f))
        c.restore()
    }

    // ------------------------------------------------------------ remote (GitHub pack)

    fun resolveColor(token: String?, accent: Int): Int? {
        val t = token?.trim()?.lowercase() ?: return null
        if (t.isEmpty()) return null
        return when (t) {
            "accent" -> accent
            "light" -> lighten(accent, 0.55f)
            "dark", "eye" -> DARK
            "mid", "dim" -> darken(accent, 0.3f)
            else -> IslandCharacterPalette.parseHex(t, accent)
        }
    }

    private fun drawRemote(c: Canvas, rc: RemoteCharacter, cx: Float, cy: Float, box: Float, t: Float, accent: Int) {
        val vb = rc.viewBox.coerceIn(20f, 200f)
        val s = box / vb
        c.save()
        c.translate(cx, cy)
        c.scale(s, s)
        c.translate(-vb / 2f, -vb / 2f)
        val mid = vb / 2f
        var alphaMul = 1f
        when (rc.anim.lowercase()) {
            "float" -> {
                c.translate(0f, sin(t * TWO_PI / 2.0f) * vb * 0.035f)
                c.rotate(sin(t * TWO_PI / 3.4f) * 2.5f, mid, mid)
            }
            "pulse" -> {
                val ph = (t % 1.2f) / 1.2f
                val sc = 1f + 0.10f * max(bump(ph, 0.08f, 0.055f), 0.75f * bump(ph, 0.26f, 0.065f))
                c.scale(sc, sc, mid, mid)
            }
            "twinkle" -> {
                c.rotate(sin(t * TWO_PI / 3.0f) * 6f, mid, mid)
                val sc = 1f + 0.05f * sin(t * TWO_PI / 1.3f)
                c.scale(sc, sc, mid, mid)
                alphaMul = 0.82f + 0.18f * (0.5f + 0.5f * sin(t * TWO_PI / 1.3f))
            }
            "bounce" -> {
                val b = abs(sin(t * TWO_PI / 1.4f))
                c.translate(0f, -b * vb * 0.05f)
                val sq = 1f - 0.05f * (1f - b)
                c.scale(1f / sq, sq, mid, vb)
            }
            "blink" -> {
                val sc = 1f + 0.035f * sin(t * TWO_PI / 2.4f)
                c.scale(sc, sc, mid, mid)
                val ph = ((t % 3.4f) + 3.4f) % 3.4f
                if (ph > 3.2f) {
                    val k = sin((ph - 3.2f) / 0.2f * PI_F)
                    c.scale(1f, 1f - 0.10f * k, mid, mid)
                }
            }
            else -> {
                val sc = 1f + 0.05f * sin(t * TWO_PI / 2.4f)
                c.scale(sc, sc, mid, mid)
            }
        }
        for (sh in rc.shapes) drawRemoteShape(c, sh, accent, alphaMul * sh.alpha, vb)
        c.restore()
    }

    private fun drawRemoteShape(c: Canvas, sh: RemoteShape, accent: Int, alpha: Float, vb: Float) {
        val a = alpha.coerceIn(0f, 1f)
        val fillCol = if (sh.type == "line") null else resolveColor(sh.fill, accent)
        val strokeCol = resolveColor(sh.stroke, accent)
        if (fillCol != null) {
            fillPaint.color = withA(fillCol, a)
            when (sh.type) {
                "path" -> sh.path?.let { c.drawPath(it, fillPaint) }
                "circle" -> c.drawCircle(sh.cx, sh.cy, sh.r, fillPaint)
                "oval" -> {
                    rect.set(sh.cx - sh.rx, sh.cy - sh.ry, sh.cx + sh.rx, sh.cy + sh.ry)
                    c.drawOval(rect, fillPaint)
                }
                "roundrect", "rect" -> {
                    rect.set(sh.x, sh.y, sh.x + sh.w, sh.y + sh.h)
                    val cr = if (sh.type == "roundrect") sh.corner.coerceIn(0f, min(sh.w, sh.h) / 2f) else 0f
                    c.drawRoundRect(rect, cr, cr, fillPaint)
                }
            }
        }
        if (strokeCol != null) {
            strokePaint.color = withA(strokeCol, a)
            strokePaint.strokeWidth = sh.strokeWidth.coerceIn(0.5f, vb * 0.25f)
            when (sh.type) {
                "path" -> sh.path?.let { c.drawPath(it, strokePaint) }
                "circle" -> c.drawCircle(sh.cx, sh.cy, sh.r, strokePaint)
                "oval" -> {
                    rect.set(sh.cx - sh.rx, sh.cy - sh.ry, sh.cx + sh.rx, sh.cy + sh.ry)
                    c.drawOval(rect, strokePaint)
                }
                "roundrect", "rect" -> {
                    rect.set(sh.x, sh.y, sh.x + sh.w, sh.y + sh.h)
                    val cr = if (sh.type == "roundrect") sh.corner.coerceIn(0f, min(sh.w, sh.h) / 2f) else 0f
                    c.drawRoundRect(rect, cr, cr, strokePaint)
                }
                "line" -> c.drawLine(sh.x1, sh.y1, sh.x2, sh.y2, strokePaint)
            }
        }
    }
}

/**
 * v1.3.2: 설정 ⑧ 카드 4열 그리드 미리보기 타일 전용 경량 View.
 * 선택된 타일만 애니메이션(30fps)을 돌리고 나머지는 정지 포즈로 그립니다.
 */
class CharacterPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var characterId: String = "PILL"
    private var accentColor: Int = Color.WHITE
    private var remote: RemoteCharacter? = null
    private var animateNow: Boolean = false
    private var animEnabled: Boolean = true
    private var speed: Float = 1f
    private var startAt: Long = SystemClock.uptimeMillis()

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.BLACK }
    private val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x40FFFFFF
        strokeWidth = 1.2f * resources.displayMetrics.density
    }
    private val rect = RectF()

    private val frame = object : Runnable {
        override fun run() {
            if (!animateNow || !isAttachedToWindow) return
            invalidate()
            postDelayed(this, 33L)
        }
    }

    fun setCharacter(
        id: String,
        accent: Int,
        remote: RemoteCharacter?,
        animateNow: Boolean,
        animEnabled: Boolean,
        speed: Float
    ) {
        val changed = characterId != id || accentColor != accent || this.remote !== remote ||
            this.animateNow != animateNow || this.animEnabled != animEnabled || this.speed != speed
        characterId = id
        accentColor = accent
        this.remote = remote
        this.animateNow = animateNow
        this.animEnabled = animEnabled
        this.speed = speed
        if (changed) startAt = SystemClock.uptimeMillis()
        removeCallbacks(frame)
        if (animateNow && animEnabled && isAttachedToWindow) postDelayed(frame, 33L)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animateNow && animEnabled) postDelayed(frame, 33L)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frame)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return
        if (characterId.equals("PILL", ignoreCase = true) && remote == null) {
            val ph = h * 0.30f
            val pw = min(w * 0.78f, ph * 3.4f)
            rect.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f)
            canvas.drawRoundRect(rect, ph / 2f, ph / 2f, pillPaint)
            canvas.drawRoundRect(rect, ph / 2f, ph / 2f, pillStroke)
            return
        }
        val t = if (animateNow && animEnabled) {
            ((SystemClock.uptimeMillis() - startAt) / 1000f) * speed
        } else 0f
        val box = min(w, h) * 0.88f
        IslandCharacterRenderer.draw(canvas, characterId, w / 2f, h / 2f, box, t, accentColor, remote)
    }
}
