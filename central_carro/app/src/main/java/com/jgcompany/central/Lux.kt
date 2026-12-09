package com.jgcompany.central

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Peças dos temas de luxo animados: o Sorento de verdade (foto), velocímetros com luzes que
 * mudam de cor com a velocidade, modos de condução, pista animada e luz ambiente.
 */

/** Animações ligadas (os testes no PC desligam para a foto sair sempre igual). */
object Anim {
    var off = false
    fun now() = SystemClock.uptimeMillis()
}

// ───────────────────────── modos de condução ─────────────────────────

/** Só muda o visual (cores e luzes do painel); o modo real do motor é do carro. */
enum class DriveMode(val title: String, val sub: String, val color: Int, val hot: Int) {
    ECO("ECO", "Econômico", 0xFF3DDC84.toInt(), 0xFFFFC94D.toInt()),
    CONFORTO("CONFORTO", "Conforto", 0xFF4FA3FF.toInt(), 0xFFFF9F43.toInt()),
    SPORT("SPORT", "Esportivo", 0xFFFF3B30.toInt(), 0xFFFFE14D.toInt());

    companion object {
        val now: DriveMode get() = values().getOrElse(Prefs.mode) { CONFORTO }
    }
}

fun mix(a: Int, b: Int, t: Float): Int {
    val f = t.coerceIn(0f, 1f)
    fun ch(s: Int) = (((a shr s) and 0xFF) + (((b shr s) and 0xFF) - ((a shr s) and 0xFF)) * f).toInt() shl s
    return ch(24) or ch(16) or ch(8) or ch(0)
}

/** Cor da velocidade: a cor do modo até metade do mostrador, esquenta até vermelho no fim. */
fun speedColor(frac: Float, m: DriveMode = DriveMode.now): Int = when {
    frac < 0.5f -> m.color
    frac < 0.75f -> mix(m.color, m.hot, (frac - 0.5f) / 0.25f)
    else -> mix(m.hot, 0xFFFF2D2D.toInt(), (frac - 0.75f) / 0.25f)
}

/** Três botões ECO · CONFORTO · SPORT. */
fun modeBar(c: Context, slanted: Boolean = false, size: Number = 14): View {
    val r = c.row(Gravity.CENTER)
    val cur = DriveMode.now
    for (m in DriveMode.values()) {
        val sel = m == cur
        val t = c.label(m.title, size, if (sel) 0xFF0A0B0E.toInt() else 0xCCFFFFFF.toInt(), Fonts.bold, Gravity.CENTER).apply { letterSpacing = 0.12f }
        t.background = if (sel) round(m.color, if (slanted) 4 else 20) else round(0x00000000, if (slanted) 4 else 20, 0x33FFFFFF, 1)
        if (slanted) t.skewText(-0.25f)
        t.pad(16, 6)
        t.onTap { Prefs.mode = m.ordinal }.pressable()
        r.addView(t, lin(WRAP, WRAP, l = u(4), r = u(4)))
    }
    return r
}

private fun TextView.skewText(k: Float) { paint.textSkewX = k }

// ───────────────────────── o Sorento (foto) ─────────────────────────

class PhotoCar(
    ctx: Context,
    private val glow: Int,
    private val reflect: Boolean = true,
    private val sweep: Boolean = false,
) : View(ctx) {
    companion object {
        private var bmp: Bitmap? = null
        private var refl: Bitmap? = null
        fun bitmap(c: Context): Bitmap? = bmp ?: try {
            BitmapFactory.decodeResource(c.resources, R.drawable.sorento).also { bmp = it }
        } catch (_: Throwable) { null }

        /** Reflexo pronto: a foto de cabeça para baixo, achatada e sumindo (feito uma vez). */
        fun reflection(c: Context): Bitmap? = refl ?: bitmap(c)?.let { b ->
            try {
                val w = b.width; val rh = (b.height * 0.45f).toInt().coerceAtLeast(1)
                val src = IntArray(w * b.height); b.getPixels(src, 0, w, 0, 0, w, b.height)
                val out = IntArray(w * rh)
                for (y in 0 until rh) {
                    val sy = (b.height - 1 - (y / 0.45f).toInt()).coerceIn(0, b.height - 1)
                    val fade = 0.33f * (1f - y / rh.toFloat())
                    for (x in 0 until w) {
                        val px = src[sy * w + x]
                        val a = ((px ushr 24) * fade).toInt()
                        out[y * w + x] = if (a <= 0) 0 else (a shl 24) or (px and 0x00FFFFFF)
                    }
                }
                Bitmap.createBitmap(out, w, rh, Bitmap.Config.ARGB_8888).also { refl = it }
            } catch (_: Throwable) { null }
        }
        /** Farol e milha, em fração da foto. */
        val lights = listOf(0.23f to 0.42f, 0.20f to 0.64f)
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var flashT = 0f
    private val born = Anim.now()

    /** Pisca os faróis (abertura e troca de modo). */
    fun flash(times: Int = 2) {
        if (Anim.off) return
        ValueAnimator.ofFloat(0f, times.toFloat()).apply {
            duration = 420L * times
            addUpdateListener { val v = it.animatedValue as Float; flashT = sin((v % 1f) * Math.PI).toFloat(); invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val b = bitmap(context) ?: return
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val area = if (reflect) h * 0.80f else h
        val s = min(w / b.width, area / b.height)
        val bw = b.width * s; val bh = b.height * s
        val x = (w - bw) / 2f; val y = area - bh
        dst.set(x, y, x + bw, y + bh)

        // luz no chão
        floorGlow(c, p, w / 2f, y + bh * 0.93f, bw * 0.62f, glow, 0x66)

        // reflexo
        // (o simulador de testes do PC pinta uma caixa em volta do reflexo: lá ele fica desligado)
        if (reflect && !Anim.off) reflection(context)?.let { r ->
            dst.set(x, y + bh * 0.97f, x + bw, y + bh * 0.97f + r.height * s)
            c.drawBitmap(r, null, dst, p)
            dst.set(x, y, x + bw, y + bh)
        }

        // o carro, com a faixa de luz passando (showroom)
        if (sweep && !Anim.off) {
            val n = c.saveLayer(dst, null)
            c.drawBitmap(b, null, dst, p)
            val t = ((Anim.now() - born) % 4200L) / 4200f
            val bx = x - bw * 0.4f + (bw * 1.8f) * t
            p.shader = LinearGradient(bx - bw * 0.12f, y, bx + bw * 0.12f, y + bh, intArrayOf(0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            c.drawRect(dst, p)
            p.xfermode = null; p.shader = null
            c.restoreToCount(n)
            postInvalidateDelayed(33)
        } else c.drawBitmap(b, null, dst, p)

        // faróis acesos
        if (flashT > 0.01f) {
            for ((fx, fy) in lights) {
                val cx = x + bw * fx; val cy = y + bh * fy
                p.shader = RadialGradient(cx, cy, bw * 0.12f, intArrayOf(alpha(0xFFFFFFFF.toInt(), (230 * flashT).toInt()), alpha(0xFFBFE4FF.toInt(), (110 * flashT).toInt()), 0), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, bw * 0.12f, p)
            }
            p.shader = null
        }
    }
}

/** Luz oval no chão embaixo do carro (sem escalar o canvas). */
internal fun floorGlow(c: Canvas, p: Paint, cx: Float, cy: Float, r: Float, color: Int, a: Int) {
    // escala o canvas (e não o shader): funciona igual em qualquer aparelho
    val cb = c.clipBounds
    val rr = minOf(r, cx - cb.left, cb.right - cx).coerceAtLeast(1f)
    p.color = 0xFF000000.toInt(); p.style = Paint.Style.FILL
    p.shader = RadialGradient(cx, cy, rr, intArrayOf(alpha(color, a), alpha(color, a / 4), 0), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    c.save(); c.scale(1f, 0.16f, cx, cy)
    c.drawCircle(cx, cy, rr, p)
    c.restore()
    p.shader = null
}

// ───────────────────────── velocímetros ─────────────────────────

/** Velocidade mostrada, suavizada (o ponteiro não pula). */
private class Smooth(private val v: View) {
    var shown = Speed.kmh
    fun step(): Float {
        val target = Speed.kmh
        if (Anim.off) { shown = target; return shown }
        shown += (target - shown) * 0.18f
        if (kotlin.math.abs(target - shown) > 0.2f) v.postInvalidateOnAnimation() else shown = target
        return shown
    }
}

/**
 * Anel de LEDs: cada luz acende conforme a velocidade e a cor muda com ela (verde/azul → laranja →
 * vermelho, pelo modo). Ao abrir, as luzes varrem até o fim e voltam, como nos painéis de luxo.
 */
class LedSpeedo(
    ctx: Context,
    private val segs: Int = 46,
    private val ringW: Number = 20,
    private val numSize: Number = 86,
    private val showMode: Boolean = true,
) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val sm = Smooth(this)
    private val l: () -> Unit = { invalidate() }
    private var sweepStart = 0L

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l); sweepStart = Anim.now() }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val rw = uf(ringW)
        val r = min(w, h) / 2f - rw - uf(6)
        val mx = Prefs.maxSpeed.toFloat()
        val v = sm.step()
        var frac = (v / mx).coerceIn(0f, 1f)
        // varredura de abertura
        if (!Anim.off) {
            val t = (Anim.now() - sweepStart) / 1600f
            if (t < 1f) { frac = max(frac, if (t < 0.5f) t * 2f else (1f - t) * 2f); postInvalidateOnAnimation() }
        }
        val m = DriveMode.now
        val lit = (frac * segs).toInt()
        for (i in 0 until segs) {
            val a = Math.toRadians((135.0 + 270.0 * i / (segs - 1)))
            val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
            val x1 = cx + ca * (r - rw * 0.5f); val y1 = cy + sa * (r - rw * 0.5f)
            val x2 = cx + ca * (r + rw * 0.5f); val y2 = cy + sa * (r + rw * 0.5f)
            if (i < lit) {
                val col = speedColor(i / (segs - 1f), m)
                p.color = alpha(col, 0x50); p.strokeWidth = uf(9); c.drawLine(x1, y1, x2, y2, p)
                p.color = col; p.strokeWidth = uf(4.5f); c.drawLine(x1, y1, x2, y2, p)
            } else {
                p.color = 0x1FFFFFFF; p.strokeWidth = uf(4.5f); c.drawLine(x1, y1, x2, y2, p)
            }
        }
        // halo
        val col = speedColor(frac, m)
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 0.8f, intArrayOf(alpha(col, 0x30), 0), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 0.8f, p); p.shader = null
        // número
        p.textAlign = Paint.Align.CENTER
        p.typeface = Fonts.light; p.textSize = uf(numSize); p.color = 0xFFF4F7FB.toInt()
        c.drawText(v.toInt().toString(), cx, cy + uf(numSize) * 0.34f, p)
        p.typeface = Fonts.medium; p.textSize = uf(15); p.color = 0xFF9AA4B2.toInt()
        c.drawText("km/h", cx, cy + uf(numSize) * 0.34f + uf(26), p)
        if (showMode) {
            p.typeface = Fonts.bold; p.textSize = uf(14); p.color = m.color; p.letterSpacing = 0.2f
            c.drawText(m.title, cx, cy + r * 0.78f, p); p.letterSpacing = 0f
        }
    }
}

/** Número grande que brilha na cor da velocidade. */
@SuppressLint("ViewConstructor")
class GlowSpeed(ctx: Context, size: Number, tf: Typeface = Fonts.light, private val italic: Boolean = false) : TextView(ctx) {
    private val l: () -> Unit = { update() }
    init {
        style(size, 0xFFFFFFFF.toInt(), if (italic) Typeface.create(tf, Typeface.BOLD_ITALIC) else tf, Gravity.START or Gravity.CENTER_VERTICAL)
        includeFontPadding = false
        update()
    }
    private fun update() {
        val f = (Speed.kmh / Prefs.maxSpeed).coerceIn(0f, 1f)
        val col = speedColor(f)
        text = Speed.kmh.toInt().toString()
        setTextColor(mix(0xFFFFFFFF.toInt(), col, 0.15f + f * 0.6f))
        setShadowLayer(uf(22), 0f, 0f, alpha(col, 0xCC))
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }
}

/** Barra inclinada de segmentos (estilo M): acende e esquenta com a velocidade. */
class SlantBar(ctx: Context, private val segs: Int = 28) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val sm = Smooth(this)
    private val l: () -> Unit = { invalidate() }
    private var sweepStart = 0L
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l); sweepStart = Anim.now() }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        var frac = (sm.step() / Prefs.maxSpeed).coerceIn(0f, 1f)
        if (!Anim.off) {
            val t = (Anim.now() - sweepStart) / 1400f
            if (t < 1f) { frac = max(frac, if (t < 0.5f) t * 2f else (1f - t) * 2f); postInvalidateOnAnimation() }
        }
        val gap = uf(4); val skew = h * 0.45f
        val sw = (w - skew - gap * (segs - 1)) / segs
        val m = DriveMode.now
        for (i in 0 until segs) {
            // os segmentos sobem: os da direita são mais altos
            val hh = h * (0.35f + 0.65f * i / (segs - 1))
            val x = i * (sw + gap)
            path.reset()
            path.moveTo(x + skew * (hh / h), h - hh); path.lineTo(x + sw + skew * (hh / h), h - hh)
            path.lineTo(x + sw, h); path.lineTo(x, h); path.close()
            val on = i < frac * segs
            p.color = if (on) speedColor(i / (segs - 1f), m) else 0x1AFFFFFF
            c.drawPath(path, p)
        }
    }
}

// ───────────────────────── pista animada ─────────────────────────

/**
 * O Sorento andando numa pista: as faixas e os postes de luz passam na velocidade do GPS,
 * os faróis iluminam a estrada e o carro balança de leve.
 */
class RoadView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val dst = RectF()
    private var phase = 0.35f
    private var last = 0L
    private val l: () -> Unit = { invalidate() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l); last = Anim.now() }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val m = DriveMode.now
        val acc = m.color
        val now = Anim.now()
        val dt = ((now - last).coerceIn(0, 100)) / 1000f
        last = now
        val kmh = Speed.kmh
        if (!Anim.off) phase = (phase + dt * (kmh / 60f).coerceAtMost(3f)) % 1f

        // céu e horizonte
        val vx = w * 0.80f; val vy = h * 0.34f
        p.shader = LinearGradient(0f, 0f, 0f, vy, intArrayOf(0xFF05070A.toInt(), mix(0xFF05070A.toInt(), acc, 0.18f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, vy, p)
        p.shader = LinearGradient(0f, vy, 0f, h, intArrayOf(0xFF0A0C10.toInt(), 0xFF050608.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, vy, w, h, p)
        p.shader = RadialGradient(vx, vy, w * 0.45f, intArrayOf(alpha(acc, 0x55), 0), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        p.color = alpha(acc, 0x88); p.strokeWidth = uf(1.5f); c.drawLine(0f, vy, w, vy, p)

        // pista: do ponto de fuga (atrás do carro) até embaixo à esquerda
        val bx = w * 0.30f; val hw = w * 0.62f
        fun pt(f: Float, side: Float): Pair<Float, Float> {
            val cx = vx + (bx - vx) * f; val cy = vy + (h - vy) * f
            return (cx + side * hw * f) to cy
        }
        path.reset()
        pt(0f, -1f).let { path.moveTo(it.first, it.second) }
        pt(1.05f, -1f).let { path.lineTo(it.first, it.second) }
        pt(1.05f, 1f).let { path.lineTo(it.first, it.second) }
        path.close()
        p.shader = LinearGradient(vx, vy, bx, h, intArrayOf(0xFF101318.toInt(), 0xFF1A1E25.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        // bordas acesas
        for (side in listOf(-1f, 1f)) {
            val a = pt(0f, side); val b = pt(1.05f, side)
            p.shader = LinearGradient(a.first, a.second, b.first, b.second, alpha(acc, 0x22), alpha(acc, 0xEE), Shader.TileMode.CLAMP)
            p.strokeWidth = uf(3); c.drawLine(a.first, a.second, b.first, b.second, p)
        }
        p.shader = null
        // faixas do meio e postes, em perspectiva
        val n = 9
        for (k in 0 until n) {
            val t = ((k + phase) / n)
            val f0 = t * t; val f1 = ((k + phase + 0.45f) / n).let { it * it }
            val a = pt(f0, -0.02f); val b = pt(f1, -0.02f)
            p.color = alpha(0xFFFFFFFF.toInt(), (40 + 200 * t).toInt()); p.strokeWidth = uf(1 + 9 * t)
            c.drawLine(a.first, a.second, b.first, b.second, p)
            for (side in listOf(-1.25f, 1.25f)) {
                val q = pt(f0, side)
                val r = uf(2 + 10 * t)
                p.shader = RadialGradient(q.first, q.second, r * 3, intArrayOf(alpha(acc, (90 + 150 * t).toInt()), 0), null, Shader.TileMode.CLAMP)
                c.drawCircle(q.first, q.second, r * 3, p); p.shader = null
                p.color = 0xEEFFFFFF.toInt(); c.drawCircle(q.first, q.second, r * 0.45f, p)
            }
        }

        // o carro
        val bmp = PhotoCar.bitmap(context) ?: return
        val cw = w * 0.50f
        val s = cw / bmp.width
        val ch = bmp.height * s
        val bob = if (kmh > 3 && !Anim.off) (sin(now / 90.0) * uf(1.2f)).toFloat() else 0f
        val cx = w * 0.46f - cw / 2f; val cy = h * 0.93f - ch + bob
        dst.set(cx, cy, cx + cw, cy + ch)
        // sombra e luz no chão
        floorGlow(c, p, cx + cw / 2f, cy + ch * 0.95f, cw * 0.6f, acc, 0x55)
        // faróis iluminando a estrada à frente
        val (lx, ly) = PhotoCar.lights[0]
        val hx = cx + cw * lx; val hy = cy + ch * ly
        p.shader = RadialGradient(hx - cw * 0.25f, hy + ch * 0.45f, cw * 0.35f, intArrayOf(0x40DDEEFF, 0), null, Shader.TileMode.CLAMP)
        c.drawCircle(hx - cw * 0.25f, hy + ch * 0.45f, cw * 0.35f, p); p.shader = null
        c.drawBitmap(bmp, null, dst, p)
        p.shader = RadialGradient(hx, hy, cw * 0.06f, intArrayOf(0xE6FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawCircle(hx, hy, cw * 0.06f, p); p.shader = null

        if (!Anim.off && kmh > 0.5f) postInvalidateDelayed(33)
    }
}

// ───────────────────────── luz ambiente ─────────────────────────

/** Faixas de luz que correm em cima e embaixo da tela, na cor do modo (estilo cabine de luxo). */
class AmbientView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val m = DriveMode.now
        val t = if (Anim.off) 0.3f else ((Anim.now() % 6000L) / 6000f)
        val breathe = if (Anim.off) 1f else (0.75f + 0.25f * sin(t * Math.PI * 2).toFloat())
        val c1 = m.color; val c2 = mix(m.color, m.hot, 0.6f)
        for ((y, bend) in listOf(h * 0.06f to h * 0.05f, h * 0.94f to -h * 0.05f)) {
            path.reset(); path.moveTo(0f, y); path.quadTo(w / 2f, y + bend, w, y)
            val off = w * t
            p.shader = LinearGradient(off - w, 0f, off, 0f, intArrayOf(alpha(c1, 0), alpha(c1, (220 * breathe).toInt()), alpha(c2, (220 * breathe).toInt()), alpha(c1, 0)), null, Shader.TileMode.MIRROR)
            p.style = Paint.Style.STROKE
            p.strokeWidth = uf(10); p.alpha = (60 * breathe).toInt(); c.drawPath(path, p)
            p.strokeWidth = uf(2.5f); p.alpha = 255; c.drawPath(path, p)
        }
        p.shader = null; p.style = Paint.Style.FILL
        if (!Anim.off) postInvalidateDelayed(40)
    }
}

/** Fundo de fibra de carbono com riscos diagonais (tema M Sport). */
class CarbonView(ctx: Context, private val accent: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = LinearGradient(0f, 0f, w, h, 0xFF0D0E11.toInt(), 0xFF050506.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        p.color = 0x0AFFFFFF; p.strokeWidth = uf(2)
        var x = -h
        while (x < w) { c.drawLine(x, h, x + h, 0f, p); x += uf(9) }
        // três faixas M (azul claro, azul escuro, cor do modo)
        val cols = intArrayOf(0xFF56B4FF.toInt(), 0xFF1E3C96.toInt(), accent)
        for ((i, col) in cols.withIndex()) {
            p.color = col; p.strokeWidth = uf(7)
            val o = uf(14) * i
            c.drawLine(w * 0.62f + o, 0f, w * 0.62f + o - h * 0.18f, h * 0.18f, p)
        }
    }
}

// ───────────────────────── abertura ─────────────────────────

/** Ao ligar a central: emblema, o Sorento chega, pisca os faróis e some revelando a tela. */
@SuppressLint("ViewConstructor")
class IntroView(ctx: Context, private val acc: Int, private val done: () -> Unit) : FrameLayout(ctx) {
    private val car = PhotoCar(ctx, acc, reflect = true)
    private val logo = logoView(ctx, 70, 0xFFFFFFFF.toInt())
    private val name = ctx.label("SORENTO", 26, 0xFFFFFFFF.toInt(), Fonts.light, Gravity.CENTER).apply { letterSpacing = 0.9f }
    private var ended = false

    init {
        setBackgroundColor(0xFF000000.toInt())
        isClickable = true
        setOnClickListener { finish(160) }
        addView(View(ctx).bg(radial(intArrayOf(alpha(acc, 0x40), 0x00000000), 520)), fr(u(1100), u(700), Gravity.CENTER))
        addView(logo, fr(WRAP, u(70), Gravity.CENTER_HORIZONTAL or Gravity.TOP, t = u(60)))
        addView(car, fr(u(720), u(330), Gravity.CENTER, t = u(60)))
        addView(name, fr(MATCH, WRAP, Gravity.BOTTOM, b = u(56)))
        logo.alpha = 0f; logo.scaleX = 0.85f; logo.scaleY = 0.85f
        car.alpha = 0f; car.translationX = uf(700)
        name.alpha = 0f
    }

    fun play() {
        val dec = DecelerateInterpolator(2.2f)
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).start()
        car.animate().alpha(1f).translationX(0f).setStartDelay(350).setDuration(1100).setInterpolator(dec)
            .withEndAction { car.flash(2) }.start()
        name.animate().alpha(1f).setStartDelay(1200).setDuration(600).start()
        postDelayed({ finish(650) }, 3000)
    }

    private fun finish(ms: Long) {
        if (ended) return
        ended = true
        car.animate().translationX(-uf(600)).alpha(0f).setStartDelay(0).setDuration(ms).start()
        animate().alpha(0f).setDuration(ms).withEndAction { (parent as? FrameLayout)?.removeView(this); done() }.start()
    }
}
