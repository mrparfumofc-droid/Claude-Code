package com.jgcompany.central

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** O que cada tema pode pedir para a tela inicial fazer. */
interface Host {
    val ctx: Context
    fun openSlot(s: Slot)
    fun chooseSlot(s: Slot)
    fun openDrawer()
    fun openThemes()
    fun openSettings()
    fun askLocation()
    fun launch(a: AppInfo)
    fun dockApps(): List<AppInfo>
    fun slotApp(s: Slot): AppInfo?
    /** Painel com as funções nativas da central. */
    fun openPanel() {}
    fun openFunc(f: Func) {}
    fun chooseFunc(f: Func) {}
    /** Assistente de voz. */
    fun openVoice() {}
}

// ───────────────────────── Velocímetro ─────────────────────────

class GaugeStyle(
    val track: Int,
    val arc: IntArray,
    val tip: Int,
    val text: Int,
    val sub: Int,
    val tick: Int,
    val tf: Typeface,
    val face: Int = 0,
    val ring: Int = 0,
    val labels: Boolean = true,
)

class GaugeView(ctx: Context, private val st: GaugeStyle) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var shown = Speed.kmh.coerceIn(0f, Prefs.maxSpeed.toFloat())
    private val max get() = Prefs.maxSpeed.toFloat()
    private val l: () -> Unit = { invalidate() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    private fun pt(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
        val a = Math.toRadians(deg.toDouble())
        return Pair(cx + (cos(a) * r).toFloat(), cy + (sin(a) * r).toFloat())
    }

    override fun onDraw(c: Canvas) {
        val target = Speed.kmh.coerceIn(0f, max)
        shown += (target - shown) * 0.18f
        if (abs(target - shown) > 0.2f) postInvalidateOnAnimation() else shown = target

        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f
        val cy = height / 2f + size * 0.05f
        val stroke = size * 0.05f
        val r = size * 0.42f
        oval.set(cx - r, cy - r, cx + r, cy + r)

        if (st.face != 0) {
            p.shader = null; p.style = Paint.Style.FILL; p.color = st.face
            c.drawCircle(cx, cy, r + stroke * 1.1f, p)
        }
        if (st.ring != 0) {
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.006f; p.color = st.ring
            c.drawCircle(cx, cy, r + stroke * 1.1f, p)
        }

        // trilho
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = stroke
        p.shader = null
        p.color = st.track
        c.drawArc(oval, 135f, 270f, false, p)

        // arco aceso até a velocidade atual
        val sweep = 270f * shown / max
        if (sweep > 0.3f) {
            val n = st.arc.size
            val colors = IntArray(n + 1) { if (it < n) st.arc[it] else st.arc[0] }
            val pos = FloatArray(n + 1) { if (it < n) 0.75f * it / (n - 1).coerceAtLeast(1) else 1f }
            val sg = SweepGradient(cx, cy, colors, pos)
            sg.setLocalMatrix(Matrix().apply { setRotate(135f, cx, cy) })
            p.shader = sg
            p.color = 0xFF000000.toInt()   // sem isso o arco herda a transparência do trilho
            c.drawArc(oval, 135f, sweep, false, p)
            p.shader = null
        }

        // marcações
        p.strokeCap = Paint.Cap.BUTT
        val step = if (max > 220) 20 else 10
        var v = 0
        while (v <= max.toInt()) {
            val deg = 135f + 270f * v / max
            val major = v % (step * 2) == 0
            p.color = st.tick
            p.strokeWidth = if (major) size * 0.008f else size * 0.004f
            val (x1, y1) = pt(cx, cy, r - stroke * 1.0f, deg)
            val (x2, y2) = pt(cx, cy, r - stroke * (if (major) 1.9f else 1.5f), deg)
            c.drawLine(x1, y1, x2, y2, p)
            if (major && st.labels) {
                p.style = Paint.Style.FILL
                p.typeface = st.tf
                p.textSize = size * 0.05f
                p.textAlign = Paint.Align.CENTER
                p.color = st.sub
                val (tx, ty) = pt(cx, cy, r - stroke * 2.9f, deg)
                c.drawText(v.toString(), tx, ty + p.textSize * 0.35f, p)
                p.style = Paint.Style.STROKE
            }
            v += step
        }

        // marcador na ponta do arco
        val deg = 135f + sweep
        p.color = st.tip
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = size * 0.016f
        val (a1, b1) = pt(cx, cy, r - stroke * 2.0f, deg)
        val (a2, b2) = pt(cx, cy, r + stroke * 0.7f, deg)
        c.drawLine(a1, b1, a2, b2, p)

        // número grande no meio
        p.style = Paint.Style.FILL
        p.typeface = st.tf
        p.textAlign = Paint.Align.CENTER
        p.color = st.text
        p.textSize = size * 0.24f
        val num = if (Speed.allowed) shown.toInt().toString() else "--"
        c.drawText(num, cx, cy + size * 0.04f, p)
        p.color = st.sub
        p.textSize = size * 0.048f
        val sub = when {
            !Speed.allowed -> "toque: ligar GPS"
            !Speed.hasFix -> "buscando GPS"
            else -> "km/h"
        }
        c.drawText(sub, cx, cy + size * 0.125f, p)
    }
}

// ───────────────────────── Relógios ─────────────────────────

class ClockText(ctx: Context, private val withSec: Boolean = false) : TextView(ctx) {
    private val tick = object : Runnable {
        override fun run() {
            update()
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    init { update() }

    fun update() {
        val f = if (Prefs.h24) (if (withSec) "HH:mm:ss" else "HH:mm") else (if (withSec) "h:mm:ss" else "h:mm")
        text = SimpleDateFormat(f, BR).format(Date())
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
}

class DateText(ctx: Context, private val pattern: String = "EEEE, d 'de' MMMM", private val upper: Boolean = false) : TextView(ctx) {
    private val tick = object : Runnable {
        override fun run() { update(); postDelayed(this, 30_000) }
    }

    init { update() }

    private fun update() {
        val s = SimpleDateFormat(pattern, BR).format(Date()).capitalizeBr()
        text = if (upper) s.uppercase(BR) else s
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
}

class AnalogStyle(
    val face: Int,
    val ring: Int,
    val marks: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val numerals: Int = 0,
    val tf: Typeface = Fonts.serif,
)

class AnalogClock(ctx: Context, private val st: AnalogStyle) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = object : Runnable {
        override fun run() { invalidate(); postDelayed(this, 1000 - System.currentTimeMillis() % 1000) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    private fun hand(c: Canvas, cx: Float, cy: Float, deg: Float, len: Float, tail: Float, w: Float, color: Int) {
        val a = Math.toRadians(deg.toDouble())
        val sx = sin(a).toFloat(); val cy2 = -cos(a).toFloat()
        p.color = color; p.strokeWidth = w; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        c.drawLine(cx - sx * tail, cy - cy2 * tail, cx + sx * len, cy + cy2 * len, p)
    }

    override fun onDraw(c: Canvas) {
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f; val cy = height / 2f
        val r = size * 0.46f
        p.style = Paint.Style.FILL; p.color = st.face
        c.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE; p.color = st.ring
        p.strokeWidth = size * 0.012f
        c.drawCircle(cx, cy, r, p)
        p.strokeWidth = size * 0.003f
        c.drawCircle(cx, cy, r * 0.9f, p)

        for (i in 0 until 60) {
            val major = i % 5 == 0
            val a = Math.toRadians(i * 6.0)
            val outer = r * 0.86f
            val inner = outer - if (major) r * 0.1f else r * 0.035f
            p.color = st.marks
            p.strokeWidth = if (major) size * 0.012f else size * 0.004f
            p.strokeCap = Paint.Cap.BUTT
            c.drawLine(cx + sin(a).toFloat() * inner, cy - cos(a).toFloat() * inner, cx + sin(a).toFloat() * outer, cy - cos(a).toFloat() * outer, p)
        }
        if (st.numerals != 0) {
            p.style = Paint.Style.FILL; p.color = st.numerals; p.typeface = st.tf
            p.textSize = size * 0.075f; p.textAlign = Paint.Align.CENTER
            val nums = arrayOf("XII", "III", "VI", "IX")
            for (i in 0 until 4) {
                val a = Math.toRadians(i * 90.0)
                val rr = r * 0.6f
                c.drawText(nums[i], cx + sin(a).toFloat() * rr, cy - cos(a).toFloat() * rr + p.textSize * 0.35f, p)
            }
        }
        val cal = Calendar.getInstance()
        val s = cal.get(Calendar.SECOND).toFloat()
        val m = cal.get(Calendar.MINUTE) + s / 60f
        val h = cal.get(Calendar.HOUR) + m / 60f
        hand(c, cx, cy, h * 30f, r * 0.48f, r * 0.08f, size * 0.026f, st.hour)
        hand(c, cx, cy, m * 6f, r * 0.72f, r * 0.08f, size * 0.016f, st.minute)
        hand(c, cx, cy, s * 6f, r * 0.8f, r * 0.18f, size * 0.006f, st.second)
        p.style = Paint.Style.FILL; p.color = st.second
        c.drawCircle(cx, cy, size * 0.022f, p)
        p.color = st.face
        c.drawCircle(cx, cy, size * 0.008f, p)
    }
}

// ───────────────────────── Velocidade em texto / barra ─────────────────────────

class SpeedText(ctx: Context, private val suffix: String = "") : TextView(ctx) {
    private val l: () -> Unit = { update() }
    init { update() }
    private fun update() {
        text = (if (Speed.allowed) Speed.kmh.toInt().toString() else "--") + suffix
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l); update() }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }
}

class HeadingText(ctx: Context) : TextView(ctx) {
    private val l: () -> Unit = { text = Speed.heading() }
    init { text = Speed.heading() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }
}

/** Barra de LEDs: verde → amarelo → vermelho conforme a velocidade. */
class SpeedBar(ctx: Context, private val on: IntArray, private val off: Int, private val segs: Int = 34) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val l: () -> Unit = { invalidate() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val max = (Prefs.maxSpeed * 0.8f).coerceAtLeast(60f)
        val lit = ceil(Speed.kmh / max * segs).toInt()
        val gap = width * 0.006f
        val w = (width - gap * (segs - 1)) / segs
        val rad = height * 0.18f
        for (i in 0 until segs) {
            p.color = if (i < lit) when {
                i < segs * 0.6 -> on[0]
                i < segs * 0.85 -> on[1]
                else -> on[2]
            } else off
            val x = i * (w + gap)
            rect.set(x, 0f, x + w, height.toFloat())
            c.drawRoundRect(rect, rad, rad, p)
        }
    }
}

// ───────────────────────── Música ─────────────────────────

class MediaStyle(
    val bg: Drawable?,
    val title: Int,
    val sub: Int,
    val btn: Int,
    val accent: Int,
    val track: Int,
    val tfTitle: Typeface = Fonts.medium,
    val tfSub: Typeface = Fonts.regular,
    val art: Boolean = true,
    val artBg: Int = 0x22FFFFFF,
    val vertical: Boolean = false,
    val titleSize: Number = 22,
    val playBg: Int = 0,
    val playIcon: Int = btn,
    val pad: Number = 16,
)

class ProgressLine(ctx: Context, private val color: Int, private val track: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = object : Runnable {
        override fun run() { invalidate(); if (MediaHub.playing) postDelayed(this, 500) }
    }
    private val l: () -> Unit = { removeCallbacks(tick); post(tick) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); MediaHub.listen(l); post(tick) }
    override fun onDetachedFromWindow() { MediaHub.unlisten(l); removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val r = h / 2
        p.color = track
        c.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, p)
        val d = MediaHub.duration
        if (d > 0) {
            val f = (MediaHub.currentPos().toFloat() / d).coerceIn(0f, 1f)
            p.color = color
            c.drawRoundRect(0f, 0f, width * f, h, r, r, p)
        }
    }
}

@SuppressLint("ViewConstructor")
class MediaView(private val h: Host, private val st: MediaStyle) : LinearLayout(h.ctx) {
    private val art = ImageView(context)
    private val title = TextView(context).style(st.titleSize, st.title, st.tfTitle)
    private val artist = TextView(context).style(st.titleSize.toFloat() * 0.72f, st.sub, st.tfSub)
    private val play = ImageView(context)
    private val l: () -> Unit = { update() }

    init {
        background = st.bg
        val pd = u(st.pad)
        setPadding(pd, pd, pd, pd)
        gravity = Gravity.CENTER_VERTICAL
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.background = round(st.artBg, 12)
        art.clipToOutline = true

        val texts = context.col().apply {
            addView(title, lin(MATCH, WRAP))
            addView(artist, lin(MATCH, WRAP, t = u(6)))
            addView(ProgressLine(context, st.accent, st.track), lin(MATCH, u(4), t = u(12)))
        }
        texts.setOnClickListener { tapInfo() }
        art.setOnClickListener { tapInfo() }

        val controls = context.row(Gravity.CENTER).apply {
            addView(btn(R.drawable.ic_prev, st.btn) { MediaHub.prev(context) }, lin(u(48), u(48)))
            play.apply {
                setImageResource(R.drawable.ic_play); setColorFilter(st.playIcon)
                val pp = u(12); setPadding(pp, pp, pp, pp)
                if (st.playBg != 0) background = circle(st.playBg)
                setOnClickListener { MediaHub.playPause(context) }
                pressable(0.88f)
            }
            addView(play, lin(u(60), u(60), l = u(8), r = u(8)))
            addView(btn(R.drawable.ic_next, st.btn) { MediaHub.next(context) }, lin(u(48), u(48)))
        }

        if (st.vertical) {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            if (st.art) addView(art, lin(MATCH, 0, 1f, b = u(16)))
            addView(texts, lin(MATCH, WRAP))
            addView(controls, lin(MATCH, WRAP, t = u(14)))
        } else {
            orientation = HORIZONTAL
            if (st.art) addView(art, lin(0, MATCH, 0f, r = u(16)))
            addView(texts, lin(0, WRAP, 1f))
            addView(controls, lin(WRAP, WRAP, l = u(12)))
        }
        update()
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, hh, ow, oh)
        if (!st.vertical && st.art) {
            val side = hh - paddingTop - paddingBottom
            val lp = art.layoutParams
            if (lp.width != side) { lp.width = side; post { art.layoutParams = lp } }
        }
    }

    private fun btn(res: Int, color: Int, f: () -> Unit) = ImageView(context).apply {
        setImageResource(res); setColorFilter(color)
        val pp = u(8); setPadding(pp, pp, pp, pp)
        setOnClickListener { f() }
        pressable(0.85f)
    }

    private fun tapInfo() {
        val pkg = MediaHub.appPkg
        if (pkg == null || !Apps.launchPkg(context, pkg)) h.openSlot(Slot.MUSIC)
    }

    private fun update() {
        when {
            MediaHub.title.isNullOrBlank() -> {
                title.text = if (MediaHub.playing) "Tocando agora" else "Música"
                artist.text = h.slotApp(Slot.MUSIC)?.let { "Toque para abrir ${it.label}" } ?: "Toque para abrir o player"
            }
            else -> {
                title.text = MediaHub.title
                artist.text = MediaHub.artist ?: ""
            }
        }
        val bmp = MediaHub.art
        if (bmp != null) {
            art.clearColorFilter(); art.setImageBitmap(bmp)
            art.scaleType = ImageView.ScaleType.CENTER_CROP
            art.setPadding(0, 0, 0, 0)
        } else {
            art.setImageResource(R.drawable.ic_music); art.setColorFilter(st.accent)
            art.scaleType = ImageView.ScaleType.FIT_CENTER
            val pp = u(if (st.vertical) 70 else 14); art.setPadding(pp, pp, pp, pp)
        }
        play.setImageResource(if (MediaHub.playing) R.drawable.ic_pause else R.drawable.ic_play)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); MediaHub.listen(l); update() }
    override fun onDetachedFromWindow() { MediaHub.unlisten(l); super.onDetachedFromWindow() }
}

// ───────────────────────── Botões grandes (tiles) ─────────────────────────

class TileStyle(
    val bg: (Int) -> Drawable?,
    val iconColor: (Int) -> Int,
    val text: Int,
    val tf: Typeface,
    val iconSize: Number = 58,
    val textSize: Number = 19,
    val iconBg: ((Int) -> Drawable?)? = null,
    val glow: Boolean = false,
    val sub: Int = 0,
    val horizontal: Boolean = false,
)

/** [accent] é a cor própria do botão (cada tema decide se usa). */
fun tile(h: Host, icon: Int, title: String, st: TileStyle, accent: Int, subtitle: String? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit): View {
    val c = h.ctx
    val ic = c.icon(icon, st.iconColor(accent))
    val box: View = if (st.iconBg != null) FrameLayout(c).apply {
        background = st.iconBg.invoke(accent)
        addView(ic, fr(u(st.iconSize.toFloat() * 0.55f), u(st.iconSize.toFloat() * 0.55f), Gravity.CENTER))
    } else ic
    val t = c.label(title, st.textSize, st.text, st.tf, Gravity.CENTER)
    if (st.glow) t.glow(accent, 16)
    val v = if (st.horizontal) c.row().apply {
        pad(18, 0)
        addView(box, lin(u(st.iconSize), u(st.iconSize)))
        val txt = c.col().apply {
            t.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            addView(t, lin(MATCH, WRAP))
            if (subtitle != null && st.sub != 0) addView(c.label(subtitle, st.textSize.toFloat() * 0.72f, st.sub, Fonts.regular), lin(MATCH, WRAP, t = u(4)))
        }
        addView(txt, lin(0, WRAP, 1f, l = u(16)))
    } else c.col(Gravity.CENTER).apply {
        pad(8)
        addView(box, lin(u(st.iconSize), u(st.iconSize)))
        addView(t, lin(MATCH, WRAP, t = u(14)))
        if (subtitle != null && st.sub != 0) addView(c.label(subtitle, st.textSize.toFloat() * 0.7f, st.sub, Fonts.regular, Gravity.CENTER), lin(MATCH, WRAP, t = u(4)))
    }
    v.background = st.bg(accent)
    v.setOnClickListener { onClick() }
    if (onLong != null) v.setOnLongClickListener { onLong(); true }
    v.pressable()
    return v
}

fun slotTile(h: Host, s: Slot, st: TileStyle, accent: Int): View =
    tile(h, s.icon, s.title, st, accent, h.slotApp(s)?.label ?: "Escolher app", { h.chooseSlot(s) }) { h.openSlot(s) }

fun appsTile(h: Host, st: TileStyle, accent: Int): View =
    tile(h, R.drawable.ic_apps, "Apps", st, accent, "Todos os aplicativos") { h.openDrawer() }

/** Distribui as views numa grade com [cols] colunas, todas do mesmo tamanho. */
fun grid(c: Context, views: List<View>, cols: Int, gap: Int): LinearLayout {
    val g = c.col()
    val rows = views.chunked(cols)
    rows.forEachIndexed { i, r ->
        val line = c.row(Gravity.NO_GRAVITY)
        r.forEachIndexed { j, v -> line.addView(v, lin(0, MATCH, 1f, l = if (j > 0) gap else 0)) }
        repeat(cols - r.size) { line.addView(c.space(), lin(0, MATCH, 1f, l = gap)) }
        g.addView(line, lin(MATCH, 0, 1f, t = if (i > 0) gap else 0))
    }
    return g
}

// ───────────────────────── Barra de apps ─────────────────────────

class DockStyle(
    val bg: Drawable?,
    val sys: Int,
    val iconSize: Number = 50,
    val gap: Number = 20,
    val padH: Number = 20,
    val max: Int = 7,
    val sysButtons: Boolean = true,
    val sysBg: Drawable? = null,
)

fun dock(h: Host, st: DockStyle): LinearLayout {
    val c = h.ctx
    val r = c.row().apply { background = st.bg; setPadding(u(st.padH), 0, u(st.padH), 0) }
    for (a in h.dockApps().take(st.max)) {
        val iv = ImageView(c).apply {
            setImageDrawable(a.newIcon())
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener { h.launch(a) }
            contentDescription = a.label
            pressable(0.86f)
        }
        r.addView(iv, lin(u(st.iconSize), u(st.iconSize), r = u(st.gap)))
    }
    r.addView(c.space(), lin(0, 1, 1f))
    if (st.sysButtons) sysButtons(h, r, st.sys, st.iconSize.toFloat() * 0.85f, st.sysBg)
    return r
}

fun sysButtons(h: Host, into: LinearLayout, color: Int, size: Number = 42, bg: Drawable? = null, apps: Boolean = true) {
    val c = h.ctx
    fun b(res: Int, desc: String, f: () -> Unit) = c.icon(res, color).apply {
        val pp = u(size.toFloat() * 0.2f); setPadding(pp, pp, pp, pp)
        background = bg?.constantState?.newDrawable()?.mutate()
        contentDescription = desc
        setOnClickListener { f() }
        pressable(0.85f)
    }
    into.addView(b(R.drawable.ic_mic, "Assistente de voz") { h.openVoice() }, lin(u(size), u(size), l = u(10)))
    into.addView(b(R.drawable.ic_dashboard, "Painel do carro") { h.openPanel() }, lin(u(size), u(size), l = u(10)))
    if (apps) into.addView(b(R.drawable.ic_apps, "Todos os apps") { h.openDrawer() }, lin(u(size), u(size), l = u(10)))
    into.addView(b(R.drawable.ic_palette, "Trocar tema") { h.openThemes() }, lin(u(size), u(size), l = u(10)))
    into.addView(b(R.drawable.ic_tune, "Ajustes") { h.openSettings() }, lin(u(size), u(size), l = u(10)))
}
