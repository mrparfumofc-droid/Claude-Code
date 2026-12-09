package com.jgcompany.central

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Emblema oval da Kia (o do Sorento 2016), desenhado em cromado. Largura = 2,1 × altura. */
class EmblemView(ctx: Context, private val light: Int = 0xFFF4F6F9.toInt(), private val dark: Int = 0xFF8A929E.toInt()) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(resolveSize((h * 2.1f).toInt(), wSpec), h)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val ew = min(w, h * 2.1f); val eh = ew / 2.1f
        val l = (w - ew) / 2f; val t = (h - eh) / 2f
        val sw = eh * 0.085f
        oval.set(l + sw / 2, t + sw / 2, l + ew - sw / 2, t + eh - sw / 2)
        p.shader = LinearGradient(0f, t, 0f, t + eh, intArrayOf(light, dark, light), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        p.style = Paint.Style.STROKE; p.strokeWidth = sw
        c.drawOval(oval, p)
        p.style = Paint.Style.FILL
        p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        p.letterSpacing = 0.06f
        p.textSize = eh * 0.6f
        p.textScaleX = 1.18f
        val m = p.fontMetrics
        c.drawText("KIA", l + ew / 2f, t + eh / 2f - (m.ascent + m.descent) / 2f, p)
        p.shader = null; p.textScaleX = 1f
    }
}

class CarStyle(
    val bodyTop: Int = 0xFF4A505A.toInt(),
    val bodyBottom: Int = 0xFF0D0F13.toInt(),
    val glow: Int = 0xFF6EC8FF.toInt(),
    val glass: Int = 0xFF05070A.toInt(),
    val rim: Int = 0xFFC9CED6.toInt(),
    val head: Int = 0xFFEAF6FF.toInt(),
    val tail: Int = 0xFFFF3B3B.toInt(),
    val floor: Int = 0x556EC8FF,
)

/** Silhueta lateral de um SUV grande no estilo do Sorento 2016, com brilho e reflexo no chão. */
class CarView(ctx: Context, private val st: CarStyle = CarStyle()) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = Path()
    private val glassP = Path()
    private val tmp = Path()
    private val r = RectF()

    init {
        // contorno da carroceria num quadro de 100 × 42 (chão em y = 41)
        body.moveTo(4f, 31f)
        body.quadTo(2.4f, 30f, 2.4f, 27.5f)
        body.lineTo(2.6f, 25.5f)
        body.quadTo(3f, 22.8f, 6.5f, 22f)
        body.lineTo(20f, 20.2f)
        body.lineTo(33.5f, 18.6f)
        body.lineTo(44f, 9.6f)
        body.quadTo(46f, 8.4f, 49f, 8.2f)
        body.lineTo(82f, 8.4f)
        body.quadTo(87f, 8.6f, 89.5f, 10.2f)
        body.lineTo(93.5f, 16.8f)
        body.quadTo(95.6f, 18f, 95.8f, 21f)
        body.lineTo(96.4f, 28.5f)
        body.quadTo(96.6f, 31.5f, 94.5f, 32.4f)
        body.lineTo(87.1f, 32.6f)
        body.arcTo(RectF(78.5f - 8.6f, 33.6f - 8.6f, 78.5f + 8.6f, 33.6f + 8.6f), -7f, -166f, false)
        body.lineTo(30.5f, 32.6f)
        body.arcTo(RectF(22f - 8.6f, 33.6f - 8.6f, 22f + 8.6f, 33.6f + 8.6f), -7f, -166f, false)
        body.lineTo(6f, 32.6f)
        body.quadTo(4.2f, 32.6f, 4f, 31f)
        body.close()

        glassP.moveTo(35.5f, 18f)
        glassP.lineTo(44.8f, 10.4f)
        glassP.quadTo(46.5f, 9.6f, 49f, 9.5f)
        glassP.lineTo(81.5f, 9.7f)
        glassP.quadTo(85.5f, 9.9f, 87.6f, 11.3f)
        glassP.lineTo(91f, 16.6f)
        glassP.quadTo(91.4f, 17.5f, 90.4f, 17.6f)
        glassP.lineTo(36f, 18.2f)
        glassP.close()
    }

    private fun poly(vararg xy: Float): Path {
        tmp.reset(); tmp.moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) { tmp.lineTo(xy[i], xy[i + 1]); i += 2 }
        tmp.close(); return tmp
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val s = min(w / 100f, h / 36f)
        c.save()
        c.translate((w - 100f * s) / 2f, h - 42f * s)
        c.scale(s, s)

        // reflexo no chão
        c.save(); c.scale(1f, 0.14f, 50f, 41f)
        p.shader = RadialGradient(50f, 41f, 52f, intArrayOf(st.floor, 0x00000000), null, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        c.drawCircle(50f, 41f, 52f, p)
        c.restore()

        // brilho do contorno (três traços, do mais largo e fraco ao fino)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
        for ((wd, a) in listOf(2.6f to 0x14, 1.4f to 0x30, 0.55f to 0xC0)) {
            p.strokeWidth = wd; p.color = alpha(st.glow, a); c.drawPath(body, p)
        }

        // carroceria
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 8f, 0f, 33f, intArrayOf(st.bodyTop, st.bodyBottom), null, Shader.TileMode.CLAMP)
        c.drawPath(body, p)
        // faixa de reflexo na lateral
        p.shader = LinearGradient(0f, 20f, 0f, 27f, intArrayOf(0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawPath(body, p)
        p.shader = null

        // vidros e colunas
        p.shader = LinearGradient(0f, 9.5f, 0f, 18f, intArrayOf(0xFF2A313B.toInt(), st.glass), null, Shader.TileMode.CLAMP)
        c.drawPath(glassP, p)
        p.shader = null
        p.color = st.bodyTop
        c.drawPath(poly(58.2f, 9.5f, 59.8f, 9.5f, 59.6f, 18.2f, 58.4f, 18.2f), p)
        c.drawPath(poly(76.6f, 9.7f, 78.2f, 9.7f, 78f, 17.9f, 76.8f, 17.9f), p)
        c.drawPath(poly(37f, 18.6f, 41f, 17.6f, 41.6f, 19.6f, 37.6f, 20.2f), p)   // retrovisor

        // barras do teto
        p.color = st.rim; p.style = Paint.Style.STROKE; p.strokeWidth = 0.7f; p.strokeCap = Paint.Cap.ROUND
        c.drawLine(51f, 7.3f, 84f, 7.5f, p)
        p.strokeWidth = 0.5f
        c.drawLine(52f, 7.4f, 52.4f, 8.2f, p); c.drawLine(83f, 7.6f, 82.6f, 8.4f, p)

        // linhas das portas e vinco lateral
        p.color = 0x55000000; p.strokeWidth = 0.25f
        c.drawLine(59f, 18.3f, 58.4f, 31.8f, p)
        c.drawLine(36f, 18.6f, 33.2f, 25.5f, p)
        c.drawLine(77.2f, 18f, 73.5f, 26.5f, p)
        tmp.reset(); tmp.moveTo(7f, 25.4f); tmp.quadTo(50f, 22.4f, 94.5f, 22.6f)
        p.color = 0x40FFFFFF; p.strokeWidth = 0.3f; c.drawPath(tmp, p)

        // maçanetas
        p.style = Paint.Style.FILL; p.color = 0x66FFFFFF
        r.set(51.5f, 20.6f, 54.2f, 21.2f); c.drawRoundRect(r, 0.3f, 0.3f, p)
        r.set(70f, 20.4f, 72.7f, 21f); c.drawRoundRect(r, 0.3f, 0.3f, p)

        // faróis, grade e lanternas
        p.color = st.head
        c.drawPath(poly(3.3f, 24.3f, 9.6f, 22.4f, 10.3f, 23.4f, 4.4f, 25.9f), p)
        p.color = alpha(st.head, 0x40)
        c.drawPath(poly(2f, 24f, 11f, 21.6f, 11.6f, 24f, 3f, 26.8f), p)
        p.color = 0xFF07080A.toInt()
        c.drawPath(poly(2.7f, 26.4f, 5f, 26.1f, 5f, 29.2f, 2.8f, 29.4f), p)
        p.color = st.tail
        c.drawPath(poly(93.7f, 18.3f, 95.7f, 19.2f, 96f, 23.6f, 93.3f, 22.5f), p)
        p.color = alpha(st.tail, 0x44)
        c.drawPath(poly(92.8f, 17.4f, 96.6f, 18.8f, 97f, 24.6f, 92.4f, 23.2f), p)

        // rodas
        for (cx in floatArrayOf(22f, 78.5f)) wheel(c, cx, 33.6f)

        c.restore()
    }

    private fun wheel(c: Canvas, cx: Float, cy: Float) {
        p.shader = null; p.style = Paint.Style.FILL
        p.color = 0xFF050608.toInt(); c.drawCircle(cx, cy, 7.4f, p)
        p.color = 0xFF16191E.toInt(); c.drawCircle(cx, cy, 5.2f, p)
        p.style = Paint.Style.STROKE; p.color = st.rim; p.strokeWidth = 0.55f
        c.drawCircle(cx, cy, 4.9f, p)
        p.strokeWidth = 0.9f; p.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 5) {
            val a = Math.toRadians(i * 72.0 - 90)
            c.drawLine(cx + 1.3f * cos(a).toFloat(), cy + 1.3f * sin(a).toFloat(), cx + 4.6f * cos(a).toFloat(), cy + 4.6f * sin(a).toFloat(), p)
        }
        p.style = Paint.Style.FILL; c.drawCircle(cx, cy, 1.1f, p)
        p.color = alpha(st.glow, 0x66); p.style = Paint.Style.STROKE; p.strokeWidth = 0.35f
        c.drawCircle(cx, cy, 7.4f, p)
    }
}

class CompassStyle(val ring: Int, val ticks: Int, val text: Int, val north: Int, val sub: Int, val face: Int = 0)

/** Bússola que gira com o rumo do carro (a frente fica sempre em cima). */
class CompassView(ctx: Context, private val st: CompassStyle) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tri = Path()
    private val l: () -> Unit = { invalidate() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val rr = min(w, h) / 2f * 0.9f
        val cx = w / 2f; val cy = h / 2f
        val b = if (Speed.bearing >= 0) Speed.bearing else 0f
        if (st.face != 0) { p.style = Paint.Style.FILL; p.color = st.face; c.drawCircle(cx, cy, rr * 1.04f, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = rr * 0.03f; p.color = st.ring
        c.drawCircle(cx, cy, rr, p)
        c.save(); c.rotate(-b, cx, cy)
        p.strokeCap = Paint.Cap.ROUND
        for (d in 0 until 360 step 10) {
            val major = d % 90 == 0
            p.color = st.ticks; p.strokeWidth = rr * (if (major) 0.025f else 0.012f)
            val a = Math.toRadians(d - 90.0)
            val r1 = rr * 0.92f; val r2 = rr * (if (major) 0.78f else 0.85f)
            c.drawLine(cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(), cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat(), p)
        }
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = Fonts.medium; p.textSize = rr * 0.17f
        for ((d, t) in listOf(0 to "N", 90 to "L", 180 to "S", 270 to "O")) {
            val a = Math.toRadians(d - 90.0)
            val tx = cx + rr * 0.64f * cos(a).toFloat(); val ty = cy + rr * 0.64f * sin(a).toFloat()
            c.save(); c.rotate(b, tx, ty)
            p.color = if (d == 0) st.north else st.text
            c.drawText(t, tx, ty + p.textSize * 0.36f, p)
            c.restore()
        }
        c.restore()
        // ponteiro fixo em cima
        tri.reset(); tri.moveTo(cx, cy - rr * 1.02f); tri.lineTo(cx - rr * 0.07f, cy - rr * 0.86f); tri.lineTo(cx + rr * 0.07f, cy - rr * 0.86f); tri.close()
        p.color = st.north; c.drawPath(tri, p)
        p.color = st.text; p.typeface = Fonts.light; p.textSize = rr * 0.34f
        c.drawText(if (Speed.bearing >= 0) Speed.heading() else "--", cx, cy + rr * 0.1f, p)
        p.color = st.sub; p.typeface = Fonts.regular; p.textSize = rr * 0.12f
        c.drawText(if (Speed.bearing >= 0) "${Speed.bearing.toInt()}°" else "rumo", cx, cy + rr * 0.32f, p)
    }
}
