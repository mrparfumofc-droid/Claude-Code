package com.jgcompany.central

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Equalizador do sistema (som de todos os apps). Usa o equalizador do Android na saída geral;
 * algumas centrais mandam o som por um DSP próprio e ignoram isso: aí vale o equalizador da central.
 */
object Eq {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    var supported = true; private set
    /** Só para a prévia no PC. */
    var demo = false

    private fun sp(ctx: Context) = ctx.getSharedPreferences("eq", Context.MODE_PRIVATE)

    val freqs: IntArray get() = eq?.let { e -> IntArray(e.numberOfBands.toInt()) { e.getCenterFreq(it.toShort()) / 1000 } } ?: intArrayOf(60, 230, 910, 3600, 14000)
    val rangeDb: Int get() = eq?.bandLevelRange?.let { maxOf(abs(it[0].toInt()), abs(it[1].toInt())) / 100 } ?: 12

    private fun open(): Boolean {
        if (eq != null || demo) return true
        return try {
            eq = Equalizer(1000, 0); bass = try { BassBoost(1000, 0) } catch (_: Exception) { null }
            true
        } catch (_: Throwable) { supported = false; false }
    }

    fun on(ctx: Context) = sp(ctx).getBoolean("on", false)
    fun level(ctx: Context, band: Int) = sp(ctx).getInt("b$band", 0)

    /** Mexer numa banda leva as vizinhas junto (50% e 25%), para a curva ficar suave. */
    fun influence(ctx: Context) = sp(ctx).getBoolean("influence", true)
    fun setInfluence(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("influence", v).apply() }
    fun bassLevel(ctx: Context) = sp(ctx).getInt("bass", 0)
    fun preset(ctx: Context) = sp(ctx).getString("preset", "Padrão") ?: "Padrão"

    /** Reaplica o som salvo (o launcher chama sempre que volta para a tela inicial). */
    fun apply(ctx: Context) {
        if (!on(ctx) && eq == null) return
        if (!open()) return
        try {
            val e = eq ?: return
            e.enabled = on(ctx)
            for (i in 0 until e.numberOfBands) e.setBandLevel(i.toShort(), (level(ctx, i) * 100).toShort())
            bass?.let { b -> if (b.strengthSupported) { b.enabled = on(ctx) && bassLevel(ctx) > 0; b.setStrength((bassLevel(ctx) * 10).toShort()) } }
        } catch (_: Exception) {}
    }

    fun setOn(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("on", v).apply(); apply(ctx) }
    fun setLevel(ctx: Context, band: Int, db: Int) { sp(ctx).edit().putInt("b$band", db).putString("preset", "Meu ajuste").apply(); apply(ctx) }
    fun setBass(ctx: Context, v: Int) { sp(ctx).edit().putInt("bass", v).apply(); apply(ctx) }

    /** Curvas prontas (dB por frequência), adaptadas às bandas que a central tiver. */
    val presets: List<Pair<String, List<Pair<Int, Int>>>> = listOf(
        "Padrão" to listOf(60 to 0, 1000 to 0, 14000 to 0),
        "Graves" to listOf(60 to 7, 230 to 4, 910 to 0, 3600 to 0, 14000 to 1),
        "Estrada" to listOf(60 to 4, 230 to 2, 910 to 0, 3600 to 2, 14000 to 3),
        "Rock" to listOf(60 to 5, 230 to 2, 910 to -2, 3600 to 3, 14000 to 5),
        "Pop" to listOf(60 to 2, 230 to 4, 910 to 3, 3600 to 1, 14000 to 2),
        "Sertanejo" to listOf(60 to 4, 230 to 3, 910 to 1, 3600 to 3, 14000 to 2),
        "Voz" to listOf(60 to -2, 230 to 0, 910 to 4, 3600 to 4, 14000 to 1),
    )

    private fun curveAt(pts: List<Pair<Int, Int>>, f: Int): Int {
        if (f <= pts.first().first) return pts.first().second
        if (f >= pts.last().first) return pts.last().second
        for (i in 0 until pts.size - 1) {
            val (f0, d0) = pts[i]; val (f1, d1) = pts[i + 1]
            if (f in f0..f1) {
                val t = (Math.log(f.toDouble()) - Math.log(f0.toDouble())) / (Math.log(f1.toDouble()) - Math.log(f0.toDouble()))
                return (d0 + (d1 - d0) * t).roundToInt()
            }
        }
        return 0
    }

    fun usePreset(ctx: Context, name: String) {
        val pts = presets.firstOrNull { it.first == name }?.second ?: return
        val ed = sp(ctx).edit()
        freqs.forEachIndexed { i, f -> ed.putInt("b$i", curveAt(pts, f).coerceIn(-rangeDb, rangeDb)) }
        ed.putString("preset", name).putBoolean("on", true).apply()
        apply(ctx)
    }

    fun init(ctx: Context) { open() }
}

/** Barra vertical de arrastar (−max a +max), com o valor em cima e a frequência embaixo. */
@SuppressLint("ViewConstructor")
class EqSlider(ctx: Context, private val max: Int, private val accent: Int, private val label: String, start: Int, private val onChange: (Int) -> Unit) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    var value = start; private set

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val top = uf(40); val bot = h - uf(40); val cx = w / 2f
        val tw = uf(8)
        p.color = 0x22FFFFFF; r.set(cx - tw / 2, top, cx + tw / 2, bot); c.drawRoundRect(r, tw, tw, p)
        val mid = (top + bot) / 2f
        val y = mid - (value.toFloat() / max) * (bot - top) / 2f
        p.color = accent; r.set(cx - tw / 2, minOf(mid, y), cx + tw / 2, maxOf(mid, y)); c.drawRoundRect(r, tw, tw, p)
        p.color = 0x33FFFFFF; c.drawRect(cx - uf(14), mid - 1, cx + uf(14), mid + 1, p)
        p.color = alpha(accent, 0x44); c.drawCircle(cx, y, uf(22), p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, y, uf(13), p)
        p.textAlign = Paint.Align.CENTER; p.typeface = Fonts.medium; p.textSize = uf(17)
        p.color = 0xFFF4F7FB.toInt(); c.drawText((if (value > 0) "+" else "") + value, cx, uf(24), p)
        p.typeface = Fonts.regular; p.textSize = uf(14); p.color = 0xFF9AA4B2.toInt()
        c.drawText(label, cx, h - uf(10), p)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val top = uf(40); val bot = height - uf(40)
        val v = (((top + bot) / 2f - e.y) / ((bot - top) / 2f) * max).roundToInt().coerceIn(-max, max)
        when (e.action) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { onChange(value); return true }
        }
        if (v != value) { value = v; invalidate() }
        return true
    }
}

/** A tela do equalizador (separada da Activity para a prévia no PC poder desenhá-la). */
fun eqScreen(ctx: Context, accent: Int, onBack: () -> Unit, onNative: (() -> Unit)?, rebuild: () -> Unit): View {
    val white = 0xFFF4F7FB.toInt(); val grey = 0xFF9AA4B2.toInt(); val card = 0xFF14171D.toInt()
    val root = ctx.col().bg(grad(intArrayOf(0xFF0B0D11.toInt(), 0xFF07080A.toInt()), orient = android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM)).pad(28, 20, 28, 20)

    val top = ctx.row(Gravity.CENTER_VERTICAL)
    top.addView(ctx.icon(R.drawable.ic_back, white).bg(circle(0xFF1C2026.toInt())).pad(14).onTap { onBack() }.pressable(0.88f), lin(u(54), u(54)))
    top.addView(ctx.icon(R.drawable.ic_eq, accent), lin(u(30), u(30), l = u(18)))
    top.addView(ctx.label("Equalizador", 26, white, Fonts.light), lin(0, WRAP, 1f, l = u(12)))
    val on = Eq.on(ctx)
    val sw = ctx.label(if (on) "LIGADO" else "DESLIGADO", 15, if (on) 0xFF0B0D11.toInt() else white, Fonts.medium, Gravity.CENTER)
        .bg(if (on) round(accent, 24) else round(0x00000000, 24, 0x44FFFFFF, 1)).pad(22, 0)
    sw.onTap { Eq.setOn(ctx, !Eq.on(ctx)); rebuild() }.pressable()
    val inf = Eq.influence(ctx)
    val infl = ctx.label("Influência", 15, if (inf) 0xFF0B0D11.toInt() else white, Fonts.medium, Gravity.CENTER)
        .bg(if (inf) round(accent, 24) else round(0x00000000, 24, 0x44FFFFFF, 1)).pad(22, 0)
    infl.onTap { Eq.setInfluence(ctx, !inf); rebuild() }.pressable()
    top.addView(infl, lin(WRAP, u(48), r = u(10)))
    top.addView(sw, lin(WRAP, u(48)))
    root.addView(top, lin(MATCH, WRAP))

    if (!Eq.supported && !Eq.demo) {
        root.addView(ctx.label("Esta central não deixa apps mexerem no som do sistema. Use o equalizador da própria central (botão abaixo).", 16, grey)
            .bg(round(card, 18)).pad(18, 14), lin(MATCH, WRAP, t = u(16)))
    }

    val chips = ctx.row()
    val cur = Eq.preset(ctx)
    for ((name, _) in Eq.presets) {
        val sel = name == cur
        val chip = ctx.label(name, 16, if (sel) 0xFF0B0D11.toInt() else white, Fonts.medium, Gravity.CENTER)
            .bg(if (sel) round(accent, 22) else round(card, 22, 0x22FFFFFF, 1)).pad(20, 0)
        chip.onTap { Eq.usePreset(ctx, name); rebuild() }.pressable()
        chips.addView(chip, lin(WRAP, u(46), r = u(10)))
    }
    root.addView(chips, lin(MATCH, WRAP, t = u(18)))

    val bands = ctx.row(Gravity.NO_GRAVITY).bg(round(card, 26, 0x1AFFFFFF, 1)).pad(16, 10)
    val max = Eq.rangeDb
    Eq.freqs.forEachIndexed { i, f ->
        val lab = if (f >= 1000) "${(f / 100) / 10.0}".removeSuffix(".0") + " kHz" else "$f Hz"
        val start = Eq.level(ctx, i).coerceIn(-max, max)
        bands.addView(EqSlider(ctx, max, accent, lab, start) { v ->
            val d = v - start
            Eq.setLevel(ctx, i, v)
            if (d != 0 && Eq.influence(ctx)) for ((o, f) in listOf(-2 to 0.25f, -1 to 0.5f, 1 to 0.5f, 2 to 0.25f)) {
                val j = i + o
                if (j in Eq.freqs.indices) Eq.setLevel(ctx, j, (Eq.level(ctx, j) + Math.round(d * f)).coerceIn(-max, max))
            }
            rebuild()
        }, lin(0, MATCH, 1f))
    }
    root.addView(bands, lin(MATCH, 0, 1f, t = u(16)))

    val bottom = ctx.row(Gravity.CENTER_VERTICAL)
    val bassBox = ctx.row(Gravity.CENTER_VERTICAL).bg(round(card, 22, 0x1AFFFFFF, 1)).pad(18, 0)
    bassBox.addView(ctx.label("Reforço de graves", 16, white, Fonts.medium), lin(WRAP, WRAP))
    val bl = Eq.bassLevel(ctx)
    for (lvl in listOf(0, 25, 50, 75, 100)) {
        val sel = (bl + 12) / 25 * 25 == lvl
        val b = ctx.label(if (lvl == 0) "Off" else "$lvl%", 15, if (sel) 0xFF0B0D11.toInt() else white, Fonts.medium, Gravity.CENTER)
            .bg(if (sel) round(accent, 18) else round(0x00000000, 18, 0x22FFFFFF, 1))
        b.onTap { Eq.setBass(ctx, lvl); rebuild() }.pressable()
        bassBox.addView(b, lin(u(70), u(40), l = u(10)))
    }
    bottom.addView(bassBox, lin(WRAP, u(64)))
    bottom.addView(ctx.space(), lin(0, 1, 1f))
    if (onNative != null) {
        val nat = ctx.row(Gravity.CENTER).bg(round(card, 22, 0x33FFFFFF, 1)).pad(20, 0)
        nat.addView(ctx.icon(R.drawable.ic_tune, white), lin(u(22), u(22)))
        nat.addView(ctx.label("Equalizador da central", 16, white, Fonts.medium), lin(WRAP, WRAP, l = u(10)))
        nat.onTap { onNative() }.pressable()
        bottom.addView(nat, lin(WRAP, u(64)))
    }
    root.addView(bottom, lin(MATCH, WRAP, t = u(16)))
    return root
}

class EqActivity : Activity() {
    private lateinit var host: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Screen.prepare(this)
        Eq.init(this)
        host = FrameLayout(this)
        setContentView(host)
        render()
    }

    private fun render() {
        val nat = Functions.app(this, Func.EQ)
        host.removeAllViews()
        host.addView(eqScreen(this, Themes.byId(Prefs.theme).accent, { finish() },
            nat?.let { { Apps.launch(this, it) } } ?: { Toast.makeText(this, "Não achei o equalizador da central", Toast.LENGTH_LONG).show() },
        ) { host.post { render() } }, LinearLayout.LayoutParams(MATCH, MATCH))
    }
}
