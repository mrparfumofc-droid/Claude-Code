package com.jgcompany.central

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.media.AudioManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Mostradores de painel de instrumentos (estilo BMW, Mercedes, Audi). Só mostram dados reais:
 * velocidade e rumo pelo GPS, volume do som, hora, clima e o computador de bordo (km, tempo e média
 * desde que a central ligou). Giro do motor, combustível e marcha a central não recebe do carro.
 */

// ───────────────────────── computador de bordo ─────────────────────────

object Trip : Signal() {
    var km = 0.0; private set
    private var start = SystemClock.elapsedRealtime()
    private var pLat = Double.NaN
    private var pLon = Double.NaN
    private var demoMin: Int? = null

    /** Chamado a cada posição do GPS. */
    fun onFix(lat: Double, lon: Double, kmh: Float) {
        if (!pLat.isNaN() && kmh > 3f) {
            val d = dist(pLat, pLon, lat, lon)
            if (d < 0.5) km += d          // pulo de GPS maior que 500 m entre leituras é erro
        }
        pLat = lat; pLon = lon
        emit()
    }

    private fun dist(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371.0
        val dLa = Math.toRadians(c - a); val dLo = Math.toRadians(d - b)
        val h = sin(dLa / 2) * sin(dLa / 2) + cos(Math.toRadians(a)) * cos(Math.toRadians(c)) * sin(dLo / 2) * sin(dLo / 2)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    val minutes: Int get() = demoMin ?: ((SystemClock.elapsedRealtime() - start) / 60_000L).toInt()
    val avg: Int get() = if (minutes < 1) 0 else (km / (minutes / 60.0)).roundToInt()

    fun kmText() = String.format(BR, "%.1f km", km)
    fun timeText() = String.format(BR, "%02d:%02d h", minutes / 60, minutes % 60)
    fun avgText() = "$avg km/h"

    fun reset() { km = 0.0; start = SystemClock.elapsedRealtime(); pLat = Double.NaN; emit() }
    fun demo(km: Double, min: Int) { this.km = km; demoMin = min; emit() }
}

/** Texto do computador de bordo que se atualiza sozinho. */
@SuppressLint("ViewConstructor")
class TripText(ctx: Context, private val kind: Int) : TextView(ctx) {
    companion object { const val KM = 0; const val TEMPO = 1; const val MEDIA = 2 }
    private val l: () -> Unit = { update() }
    init { update() }
    private fun update() { text = when (kind) { KM -> Trip.kmText(); TEMPO -> Trip.timeText(); else -> Trip.avgText() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Trip.listen(l); Speed.listen(l) }
    override fun onDetachedFromWindow() { Trip.unlisten(l); Speed.unlisten(l); super.onDetachedFromWindow() }
}

// ───────────────────────── fonte do ponteiro ─────────────────────────

enum class Src { SPEED, VOLUME }

object Vol {
    var demo: Float? = null
    /** 0 a 1. */
    fun frac(c: Context): Float = demo ?: try {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    } catch (_: Throwable) { 0.4f }
}

/** Base dos mostradores: valor suavizado e atualização pelo GPS ou pelo volume. */
/** Antes de desenhar com degradê: o alfa da cor do Paint multiplica o degradê. */
internal fun Paint.opaque(): Paint { color = 0xFF000000.toInt(); return this }

abstract class Gauge(ctx: Context, protected val src: Src) : View(ctx) {
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    protected val r = RectF()
    private var shown = -1f
    private val l: () -> Unit = { invalidate() }
    private var born = 0L

    /** Máximo da escala. */
    protected val max: Float get() = if (src == Src.SPEED) Prefs.maxSpeed.toFloat() else 10f
    /** Passo dos números. */
    protected val step: Int get() = if (src == Src.VOLUME) 1 else if (max > 200) 30 else 20

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (src == Src.SPEED) Speed.listen(l); born = Anim.now() }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    private fun target() = if (src == Src.SPEED) Speed.kmh else Vol.frac(context) * 10f

    /** Valor de agora (com a varredura de abertura e o ponteiro deslizando). */
    protected fun value(): Float {
        val t = target()
        if (Anim.off) return t
        if (shown < 0) shown = t
        shown += (t - shown) * 0.16f
        var v = shown
        val k = (Anim.now() - born) / 1500f
        if (k < 1f) { v = maxOf(v, max * (if (k < 0.5f) k * 2f else (1f - k) * 2f)); postInvalidateOnAnimation() }
        else if (abs(t - shown) > 0.15f) postInvalidateOnAnimation()
        if (src == Src.VOLUME) postInvalidateDelayed(500)
        return v
    }

    protected fun Canvas.textAt(s: String, x: Float, y: Float, size: Float, color: Int, tf: Typeface, align: Paint.Align = Paint.Align.CENTER) {
        p.style = Paint.Style.FILL; p.shader = null; p.maskFilter = null
        p.textAlign = align; p.typeface = tf; p.textSize = size; p.color = color
        drawText(s, x, y + size * 0.35f, p)
    }
}

// ───────────────────────── mostrador analógico (Mercedes, AMG) ─────────────────────────

class DialStyle(
    val face: IntArray? = intArrayOf(0xFF1B2229.toInt(), 0xFF07090B.toInt()),
    /** Aro cromado (cores em volta); null = sem aro. */
    val bezel: IntArray? = intArrayOf(0xFFEDF1F5.toInt(), 0xFF59606A.toInt(), 0xFFCDD3DA.toInt(), 0xFF3F454D.toInt(), 0xFFEDF1F5.toInt()),
    val bezelW: Float = 6f,
    /** Anel colorido grosso por fora (AMG). */
    val ring: Int = 0,
    val ringW: Float = 0f,
    val tick: Int = 0xDDFFFFFF.toInt(),
    val tickMinor: Int = 0x66FFFFFF,
    val num: Int = 0xFFFFFFFF.toInt(),
    val numSize: Float = 17f,
    val numTf: Typeface = Fonts.regular,
    val needle: Int = 0xFFFF6A1A.toInt(),
    /** Faixa acesa do zero até o ponteiro (0 = sem). */
    val arc: Int = 0,
    val arcW: Float = 9f,
    val cap: Int = 0xFF2B3036.toInt(),
    val digital: Boolean = false,
    val digitalSize: Float = 60f,
    val digitalColor: Int = 0xFFFFFFFF.toInt(),
    val label: String = "km/h",
    val labelColor: Int = 0x99FFFFFF.toInt(),
    /** Halo de luz atrás do mostrador. */
    val glow: Int = 0,
    val start: Float = 135f,
    val sweep: Float = 270f,
)

class Dial(ctx: Context, private val st: DialStyle, src: Src = Src.SPEED) : Gauge(ctx, src) {
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val R = min(w, h) / 2f - uf(4)
        val v = value()
        val frac = (v / max).coerceIn(0f, 1f)
        p.maskFilter = null; p.shader = null

        if (st.glow != 0) {
            p.style = Paint.Style.FILL; p.opaque()
            val gr = min(w, h) / 2f
            p.shader = RadialGradient(cx, cy, gr, intArrayOf(st.glow, alpha(st.glow, (st.glow ushr 24) / 3), 0), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, gr, p); p.shader = null
        }
        var rr = R
        if (st.ring != 0) {
            p.style = Paint.Style.STROKE; p.strokeWidth = uf(st.ringW); p.opaque()
            p.shader = SweepGradient(cx, cy, intArrayOf(shade(st.ring, 0.45f), st.ring, shade(st.ring, 0.45f), st.ring, shade(st.ring, 0.45f)), null)
            c.drawCircle(cx, cy, rr - uf(st.ringW) / 2f, p); p.shader = null
            rr -= uf(st.ringW)
        }
        st.bezel?.let { b ->
            p.style = Paint.Style.STROKE; p.strokeWidth = uf(st.bezelW); p.opaque()
            p.shader = SweepGradient(cx, cy, b, null)
            c.drawCircle(cx, cy, rr - uf(st.bezelW) / 2f, p); p.shader = null
            rr -= uf(st.bezelW)
        }
        st.face?.let { f ->
            p.style = Paint.Style.FILL; p.opaque()
            p.shader = RadialGradient(cx, cy - rr * 0.2f, rr * 1.15f, f, null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rr, p); p.shader = null
        }
        // faixa acesa
        val ar = rr - uf(st.arcW) / 2f - uf(3)
        if (st.arc != 0 && frac > 0f) {
            r.set(cx - ar, cy - ar, cx + ar, cy + ar)
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
            p.strokeWidth = uf(st.arcW * 2.2f); p.color = alpha(st.arc, 0x40)
            c.drawArc(r, st.start, st.sweep * frac, false, p)
            p.strokeWidth = uf(st.arcW); p.color = st.arc
            c.drawArc(r, st.start, st.sweep * frac, false, p)
            p.strokeCap = Paint.Cap.ROUND
        }
        // traços e números
        val total = max
        val minors = if (src == Src.VOLUME) 20 else (total / (step / 2f)).roundToInt()
        p.style = Paint.Style.STROKE
        for (i in 0..minors) {
            val a = Math.toRadians((st.start + st.sweep * i / minors).toDouble())
            val major = i % 2 == 0
            val r1 = rr - uf(if (major) 4 else 4); val r2 = rr - uf(if (major) 16 else 10)
            p.color = if (major) st.tick else st.tickMinor; p.strokeWidth = uf(if (major) 2.6f else 1.4f)
            c.drawLine(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1, cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2, p)
            if (major) {
                val value = (total * i / minors).roundToInt()
                val rn = rr - uf(16) - uf(st.numSize) * 0.95f
                c.textAt(value.toString(), cx + cos(a).toFloat() * rn, cy + sin(a).toFloat() * rn, uf(st.numSize), st.num, st.numTf)
            }
        }
        // ponteiro
        val na = Math.toRadians((st.start + st.sweep * frac).toDouble())
        val nx = cos(na).toFloat(); val ny = sin(na).toFloat()
        val tip = rr - uf(8); val tail = if (st.digital) -rr * 0.58f else rr * 0.16f
        p.strokeCap = Paint.Cap.ROUND
        p.color = alpha(st.needle, 0x55); p.strokeWidth = uf(9)
        c.drawLine(cx - nx * tail, cy - ny * tail, cx + nx * tip, cy + ny * tip, p)
        p.color = st.needle; p.strokeWidth = uf(3.4f)
        c.drawLine(cx - nx * tail, cy - ny * tail, cx + nx * tip, cy + ny * tip, p)
        // miolo
        p.style = Paint.Style.FILL; p.opaque()
        if (!st.digital) {
            p.shader = RadialGradient(cx, cy - uf(4), uf(20), intArrayOf(0xFFE8ECF0.toInt(), 0xFF6A717A.toInt()), null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, uf(14), p); p.shader = null
            p.color = st.cap; c.drawCircle(cx, cy, uf(8), p)
            c.textAt(st.label, cx, cy + rr * 0.42f, uf(13), st.labelColor, Fonts.medium)
        } else {
            p.shader = RadialGradient(cx, cy, rr * 0.55f, intArrayOf(0xF0000000.toInt(), 0xC0000000.toInt(), 0x00000000), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rr * 0.55f, p); p.shader = null
            c.textAt(v.roundToInt().toString(), cx, cy - uf(4), uf(st.digitalSize), st.digitalColor, Fonts.light)
            c.textAt(st.label, cx, cy + uf(st.digitalSize) * 0.62f, uf(14), st.labelColor, Fonts.medium)
        }
    }
}

// ───────────────────────── arco de borda (BMW Live Cockpit) ─────────────────────────

/**
 * Mostrador que abraça a lateral da tela: a escala sobe pela borda e a faixa acende com luz
 * da cor do tema até o ponteiro. [right] espelha (lado direito).
 */
class EdgeArc(ctx: Context, private val color: Int, private val right: Boolean, src: Src = Src.SPEED,
              private val frame: Int = 0xBBFFFFFF.toInt(), private val label: String = "km/h") : Gauge(ctx, src) {
    private val band = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val v = value(); val frac = (v / max).coerceIn(0f, 1f)
        val bw = uf(30)
        val R = minOf(h * 0.5f - bw / 2f - uf(14), w * 1.1f)
        val cx = uf(18) + bw / 2f + uf(8) + R; val cy = h * 0.5f
        val a0 = 100f; val sw = 165f               // de baixo (100°) subindo pela esquerda até o alto (265°)
        p.maskFilter = null; p.shader = null

        c.save()
        if (right) c.scale(-1f, 1f, w / 2f, h / 2f)
        // moldura de linha (fora e dentro da faixa)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        for ((rad, a) in listOf(R + bw / 2f + uf(8) to 0xFF, R - bw / 2f - uf(4) to 0x55)) {
            r.set(cx - rad, cy - rad, cx + rad, cy + rad)
            p.color = alpha(frame, ((frame ushr 24) * a / 255)); p.strokeWidth = uf(2)
            c.drawArc(r, a0 - 4f, sw + 8f, false, p)
        }
        // fundo da faixa
        r.set(cx - R, cy - R, cx + R, cy + R)
        p.strokeCap = Paint.Cap.BUTT; p.strokeWidth = bw
        p.color = 0x14FFFFFF
        c.drawArc(r, a0, sw, false, p)
        // faixa acesa: brilho largo + cor degradê
        if (frac > 0f) {
            p.strokeWidth = bw * 1.7f; p.color = alpha(color, 0x38)
            c.drawArc(r, a0, sw * frac, false, p)
            p.strokeWidth = bw; p.opaque()
            p.shader = SweepGradient(cx, cy, intArrayOf(shade(color, 0.25f), shade(color, 0.25f), color, mix(color, 0xFFFFFFFF.toInt(), 0.35f), shade(color, 0.25f)),
                floatArrayOf(0f, a0 / 360f, (a0 + sw * 0.6f) / 360f, (a0 + sw) / 360f, 1f))
            c.drawArc(r, a0, sw * frac, false, p); p.shader = null
        }
        // traços
        val n = (max / (step / 2f)).roundToInt()
        for (i in 0..n) {
            val a = Math.toRadians((a0 + sw * i / n).toDouble())
            val major = i % 2 == 0
            val r1 = R + bw / 2f + uf(8); val r2 = r1 - uf(if (major) 14 else 8)
            p.color = if (major) frame else alpha(frame, 0x77); p.strokeWidth = uf(if (major) 2.4f else 1.4f)
            c.drawLine(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1, cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2, p)
        }
        // ponteiro
        val na = Math.toRadians((a0 + sw * frac).toDouble())
        val r1 = R - bw / 2f - uf(10); val r2 = R + bw / 2f + uf(10)
        p.strokeCap = Paint.Cap.ROUND
        p.color = alpha(0xFFFFFFFF.toInt(), 0x50); p.strokeWidth = uf(8)
        c.drawLine(cx + cos(na).toFloat() * r1, cy + sin(na).toFloat() * r1, cx + cos(na).toFloat() * r2, cy + sin(na).toFloat() * r2, p)
        p.color = 0xFFFFFFFF.toInt(); p.strokeWidth = uf(3)
        c.drawLine(cx + cos(na).toFloat() * r1, cy + sin(na).toFloat() * r1, cx + cos(na).toFloat() * r2, cy + sin(na).toFloat() * r2, p)
        c.restore()

        // números (fora do espelho, para não ficarem ao contrário)
        for (i in 0..(max / step).toInt()) {
            val f = i * step / max
            val a = Math.toRadians((a0 + sw * f).toDouble())
            val rn = R - bw / 2f - uf(26)
            var x = cx + cos(a).toFloat() * rn; val y = cy + sin(a).toFloat() * rn
            if (right) x = w - x
            c.textAt((i * step).toString(), x, y, uf(16), 0xEEFFFFFF.toInt(), Fonts.medium)
        }
        val lx = cx - R * 0.35f
        c.textAt(label, if (right) w - lx else lx, cy + R * 0.55f, uf(13), 0x99FFFFFF.toInt(), Fonts.medium)
    }
}

// ───────────────────────── chevron (BMW modo Technology) ─────────────────────────

class ChevronGauge(ctx: Context, private val color: Int, private val right: Boolean, src: Src = Src.SPEED) : Gauge(ctx, src) {
    private val path = Path()
    private val seg = Path()
    private val pm = PathMeasure()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val v = value(); val frac = (v / max).coerceIn(0f, 1f)
        val bw = w * 0.13f
        fun X(x: Float) = if (right) w - x else x
        path.reset()
        path.moveTo(X(w * 0.80f), h * 0.97f); path.lineTo(X(w * 0.14f + bw / 2), h * 0.5f); path.lineTo(X(w * 0.80f), h * 0.03f)
        p.maskFilter = null; p.shader = null
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.MITER; p.strokeCap = Paint.Cap.BUTT
        // contorno prata e fundo vidro
        p.strokeWidth = bw + uf(5); p.opaque()
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xFFE9EDF1.toInt(), 0xFF5D646D.toInt(), 0xFFC9CFD6.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        p.strokeWidth = bw
        p.shader = LinearGradient(X(0f), 0f, X(w), 0f, intArrayOf(0xFF2A2E34.toInt(), 0xFF121417.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        // parte acesa
        pm.setPath(path, false)
        val len = pm.length
        if (frac > 0f) {
            seg.reset(); pm.getSegment(0f, len * frac, seg, true)
            p.strokeWidth = bw * 0.82f; p.opaque()
            p.shader = LinearGradient(0f, h, 0f, 0f, intArrayOf(shade(color, 0.55f), color, mix(color, 0xFFFFFFFF.toInt(), 0.3f)), null, Shader.TileMode.CLAMP)
            c.drawPath(seg, p); p.shader = null
        }
        // números ao lado de dentro
        val pos = FloatArray(2)
        for (i in 0..(max / step).toInt()) {
            val f = i * step / max
            pm.getPosTan(len * f, pos, null)
            c.textAt((i * step).toString(), pos[0] + (if (right) -1 else 1) * (bw * 0.5f + uf(26)), pos[1], uf(16), 0xEEFFFFFF.toInt(), Fonts.medium)
        }
        // linha de corte do ponteiro
        pm.getPosTan(len * frac, pos, null)
        p.color = 0xFFFFFFFF.toInt(); p.strokeWidth = uf(3); p.strokeCap = Paint.Cap.ROUND
        c.drawLine(pos[0] - bw * 0.55f, pos[1], pos[0] + bw * 0.55f, pos[1], p)
    }
}

// ───────────────────────── escala de pista (modo Track) ─────────────────────────

class TrackScale(ctx: Context, private val color: Int, private val right: Boolean, src: Src = Src.SPEED) : Gauge(ctx, src) {
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val v = value(); val frac = (v / max).coerceIn(0f, 1f)
        val R = h * 0.82f
        val cx = w * 0.55f + R; val cy = h / 2f
        val a0 = 152f; val sw = 56f
        val n = 44
        p.maskFilter = null; p.shader = null; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        fun X(x: Float) = if (right) w - x else x
        for (i in 0..n) {
            val f = i / n.toFloat()
            val a = Math.toRadians((a0 + sw * f).toDouble())
            val on = f <= frac
            val r1 = R; val r2 = R + uf(if (i % 11 == 0) 34 else 22)
            val x1 = X(cx + cos(a).toFloat() * r1); val x2 = X(cx + cos(a).toFloat() * r2)
            val y1 = cy - sin(a).toFloat() * r1; val y2 = cy - sin(a).toFloat() * r2
            p.color = if (on) mix(shade(color, 0.6f), color, f / frac.coerceAtLeast(0.01f)) else 0x2AFFFFFF
            p.strokeWidth = uf(5)
            c.drawLine(x1, y1, x2, y2, p)
        }
        // linha fina de dentro
        for (k in 0..4) {
            val f = k / 4f
            val a = Math.toRadians((a0 + sw * f).toDouble())
            val x = X(cx + cos(a).toFloat() * (R - uf(26))); val y = cy - sin(a).toFloat() * (R - uf(26))
            c.textAt((max * f).roundToInt().toString(), x, y, uf(18), 0xEEFFFFFF.toInt(), Fonts.medium)
        }
    }
}

// ───────────────────────── carro visto de cima (Audi/Mercedes) ─────────────────────────

/** Estrada em perspectiva com faixas, para o meio do painel (estilo Mercedes azul). */
class LaneView(ctx: Context, private val color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = RadialGradient(w / 2f, h * 0.92f, w * 0.75f, intArrayOf(alpha(color, 0x90), alpha(color, 0x30), 0), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = uf(2)
        for (s in listOf(-1f, 1f)) {
            p.shader = LinearGradient(0f, h * 0.2f, 0f, h, 0x00FFFFFF, alpha(color, 0xDD), Shader.TileMode.CLAMP)
            c.drawLine(w / 2f + s * w * 0.06f, h * 0.2f, w / 2f + s * w * 0.46f, h, p)
        }
        p.shader = null; p.style = Paint.Style.FILL
    }
}

/** Fundo com o horizonte curvo e luz, atrás dos dois mostradores (estilo Mercedes). */
class HorizonBg(ctx: Context, private val top: Int, private val bottom: Int, private val light: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(top, bottom, 0xFF030405.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w / 2f, h * 0.52f, w * 0.42f, intArrayOf(alpha(light, 0x88), alpha(light, 0x20), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, 0.35f, w / 2f, h * 0.52f); c.drawCircle(w / 2f, h * 0.52f, w * 0.42f, p); c.restore()
        p.shader = null
        p.color = alpha(light, 0xAA); p.strokeWidth = uf(1.5f); p.style = Paint.Style.STROKE
        c.drawLine(w * 0.18f, h * 0.52f, w * 0.82f, h * 0.52f, p)
        p.style = Paint.Style.FILL
    }
}

/** Faixa de cima do painel: linhas de luz que se afinam para os lados (BMW/Mercedes). */
class GlowLine(ctx: Context, private val color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0, color, 0), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, h / 2f - uf(1), w, h / 2f + uf(1), p)
        p.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0, alpha(color, 0x40), 0), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
    }
}

@Suppress("unused")
private fun blur(r: Float) = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)

/** Cartão de informação estilo menu do painel (linhas com valor à direita, a do meio destacada). */
fun infoMenu(c: Context, acc: Int, rows: List<Pair<String, View>>, highlight: Int = 0): View {
    val col = c.col()
    rows.forEachIndexed { i, (k, v) ->
        val r = c.row(Gravity.CENTER_VERTICAL).pad(12, 6)
        if (i == highlight) r.background = round(alpha(acc, 0x22), 6, acc, 1)
        r.addView(c.label(k, 14, if (i == highlight) 0xFFFFFFFF.toInt() else 0xFF8F97A1.toInt(), Fonts.regular), lin(0, WRAP, 1f))
        r.addView(v, lin(WRAP, WRAP))
        col.addView(r, lin(MATCH, WRAP, t = u(2)))
    }
    return col
}
