package com.jgcompany.central

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable.Orientation
import android.media.AudioManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.Locale

/*
 * Tela em módulos (ideia do GDM Launcher, refeita para a TS18): seis áreas invisíveis, de A a F —
 * uma alta à esquerda, uma grande e uma larga no centro e três pequenas à direita. Cada módulo vai
 * em qualquer área ou fica de fora, e se ajusta ao tamanho dela.
 */

enum class Area(val letter: String, val size: Sz) { A("A", Sz.TALL), B("B", Sz.LARGE), C("C", Sz.WIDE), D("D", Sz.SMALL), E("E", Sz.SMALL), F("F", Sz.SMALL) }
enum class Sz { TALL, LARGE, WIDE, SMALL }

enum class Mod(val title: String, val icon: Int) {
    SPEED("Velocímetro", R.drawable.ic_speed),
    MAP("Mapa ao vivo", R.drawable.ic_nav),
    MEDIA("Tocando agora", R.drawable.ic_music),
    CLOCK("Relógio", R.drawable.ic_clock),
    WEATHER("Clima", R.drawable.ic_sun),
    FUNCS("Funções da central", R.drawable.ic_dashboard),
    COMPASS("Bússola", R.drawable.ic_compass),
    CAR("Meu Sorento", R.drawable.ic_car),
    GPS("Dados do GPS", R.drawable.ic_gps),
    VOLUME("Volume", R.drawable.ic_volume),
    PHOTO("Foto", R.drawable.ic_image),
    NONE("Vazio", R.drawable.ic_close);

    companion object {
        val defaults = mapOf(Area.A to SPEED, Area.B to MAP, Area.C to MEDIA, Area.D to CLOCK, Area.E to WEATHER, Area.F to VOLUME)
    }
}

object Layout {
    fun get(): Map<Area, Mod> {
        val saved = Prefs.modLayout.split(",").mapNotNull { p ->
            val (a, m) = p.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            val area = Area.values().firstOrNull { it.name == a } ?: return@mapNotNull null
            val mod = Mod.values().firstOrNull { it.name == m } ?: return@mapNotNull null
            area to mod
        }.toMap()
        return Area.values().associateWith { saved[it] ?: Mod.defaults.getValue(it) }
    }

    fun set(m: Map<Area, Mod>) { Prefs.modLayout = m.entries.joinToString(",") { "${it.key.name}:${it.value.name}" } }

    /** Põe [mod] na [area]; se ele já estava em outra área, as duas trocam. */
    fun put(area: Area, mod: Mod) {
        val cur = get().toMutableMap()
        val old = cur.getValue(area)
        if (mod != Mod.NONE) cur.entries.firstOrNull { it.value == mod && it.key != area }?.let { cur[it.key] = old }
        cur[area] = mod
        set(cur)
    }

    fun reset() { Prefs.modLayout = "" }
}

private val WH = 0xFFF4F7FB.toInt()
private val GR = 0xFF9AA4B2.toInt()

object Modular : Theme("modular", "Modular", "Você escolhe o que vai em cada área da tela (A a F)") {
    override val baseAccent = 0xFF2EE6D6.toInt()
    override val customColor = true

    /** Fundo: preto, ou um tom bem escuro da cor do tema (opção em Ajustes). */
    fun bgColors(acc: Int) = if (Prefs.tintBg) intArrayOf(shade(acc, 0.16f), shade(acc, 0.07f)) else intArrayOf(0xFF0D1015.toInt(), 0xFF06070A.toInt())
    fun card(acc: Int) = if (Prefs.tintBg) round(alpha(shade(acc, 0.28f), 0xE6), 24, alpha(acc, 0x33), 1) else round(0xFF12151B.toInt(), 24, 0x1FFFFFFF, 1)

    override fun build(h: Host): View {
        val c = h.ctx
        val acc = accent
        val lay = Layout.get()
        val used = lay.values.toSet()

        val root = FrameLayout(c).bg(grad(bgColors(acc), orient = Orientation.TOP_BOTTOM))
        root.addView(View(c).bg(radial(intArrayOf(alpha(acc, 0x22), 0x00000000), 460)), fr(u(900), u(700), Gravity.TOP or Gravity.END, r = u(-260), t = u(-300)))

        val colm = c.col().pad(20, 14, 20, 14)
        // barra de cima: emblema, data; relógio e clima só se não estiverem num módulo
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(logoView(c, 38, WH), lin(WRAP, u(38)))
        top.addView(DateText(c).style(16, GR, Fonts.regular), lin(WRAP, WRAP, l = u(18)))
        top.addView(c.space(), lin(0, 1, 1f))
        if (Mod.WEATHER !in used) top.addView(WeatherView(c, WH, GR, acc, 20), lin(WRAP, WRAP, r = u(18)))
        if (Mod.CLOCK !in used) top.addView(ClockText(c).style(30, WH, Fonts.light), lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, u(44)))

        val g = u(12)
        val grid = c.row(Gravity.NO_GRAVITY)
        fun cell(a: Area) = module(h, lay.getValue(a), a.size, acc)
        grid.addView(cell(Area.A), lin(0, MATCH, 300f))
        val mid = c.col()
        mid.addView(cell(Area.B), lin(MATCH, 0, 270f))
        mid.addView(cell(Area.C), lin(MATCH, 0, 150f, t = g))
        grid.addView(mid, lin(0, MATCH, 420f, l = g))
        val right = c.col()
        right.addView(cell(Area.D), lin(MATCH, 0, 1f))
        right.addView(cell(Area.E), lin(MATCH, 0, 1f, t = g))
        right.addView(cell(Area.F), lin(MATCH, 0, 1f, t = g))
        grid.addView(right, lin(0, MATCH, 240f, l = g))
        colm.addView(grid, lin(MATCH, 0, 1f, t = u(8)))

        colm.addView(dock(h, DockStyle(bg = card(acc), sys = WH, iconSize = 42, gap = 16, padH = 20, max = 6)), lin(MATCH, u(66), t = u(12)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }

    /** O módulo pronto para a área, já no cartão. */
    fun module(h: Host, m: Mod, sz: Sz, acc: Int): View {
        val c = h.ctx
        val box = FrameLayout(c)
        if (m == Mod.NONE) return box
        box.background = card(acc)
        val small = sz == Sz.SMALL
        val wide = sz == Sz.WIDE
        val v: View = when (m) {
            Mod.SPEED -> if (small || wide) {
                c.row(Gravity.CENTER_VERTICAL).pad(18, 0).apply {
                    addView(SpeedText(c).style(if (small) 46 else 58, WH, Fonts.light), lin(WRAP, WRAP))
                    addView(c.label("km/h", 14, GR, Fonts.medium), lin(WRAP, WRAP, l = u(8), t = u(16)))
                    addView(SpeedBar(c, intArrayOf(shade(acc, 0.55f), acc), 0x22FFFFFF, 14), lin(0, u(14), 1f, l = u(16)))
                    onTap { if (!Speed.allowed) h.askLocation() }
                }
            } else GaugeView(c, GaugeStyle(
                track = 0x22FFFFFF, arc = intArrayOf(shade(acc, 0.5f), acc, WH), tip = WH, text = WH, sub = GR,
                tick = 0x55FFFFFF, tf = Fonts.light, labels = sz == Sz.TALL,
            )).apply { onTap { if (!Speed.allowed) h.askLocation() } }
            Mod.MAP -> FrameLayout(c).apply {
                val map = MapView(c, MapStyle(car = acc, carGlow = alpha(acc, 0x55), carY = 0.6f))
                mapTap(h, map)
                addView(map, fr(MATCH, MATCH))
                box.clip()
            }
            Mod.MEDIA -> MediaView(h, MediaStyle(
                bg = null, title = WH, sub = GR, btn = WH, accent = acc, track = 0x26FFFFFF,
                art = false, playBg = acc, playIcon = 0xFF0B0E13.toInt(), titleSize = if (small) 15 else 18, pad = 12,
                vertical = sz == Sz.TALL,
            ))
            Mod.CLOCK -> c.col(Gravity.CENTER).apply {
                addView(ClockText(c).style(when (sz) { Sz.TALL, Sz.LARGE -> 96; Sz.WIDE -> 66; Sz.SMALL -> 50 }, WH, Fonts.thin, Gravity.CENTER), lin(WRAP, WRAP))
                addView(DateText(c, if (small) "EEE, d MMM" else "EEEE, d 'de' MMMM").style(if (small) 14 else 17, acc, Fonts.medium, Gravity.CENTER), lin(WRAP, WRAP, t = u(4)))
            }
            Mod.WEATHER -> c.col(Gravity.CENTER).apply {
                addView(WeatherView(c, WH, GR, acc, if (small) 26 else 36), lin(WRAP, WRAP))
            }
            Mod.FUNCS -> {
                val all = listOf(Func.RADIO, Func.CAMERA, Func.EQ, Func.PHONE, Func.CAR, Func.MIRROR)
                val (n, cols) = when (sz) { Sz.SMALL -> 3 to 3; Sz.WIDE -> 3 to 3; Sz.LARGE -> 6 to 3; Sz.TALL -> 6 to 2 }
                val st = FuncStyle(card = { round(0x14FFFFFF, 18) }, ring = alpha(acc, 0x44), icon = acc, title = WH, sub = GR,
                    iconSize = if (small) 32 else 40, titleSize = if (small) 11 else 13, horizontal = false)
                grid(c, all.take(n).map { funcTile(h, it, st, showSub = false) }, cols, u(8)).pad(10)
            }
            Mod.COMPASS -> CompassView(c, CompassStyle(ring = alpha(acc, 0x88), ticks = alpha(acc, 0x99), text = WH, north = acc, sub = GR, face = 0)).pad(8)
            Mod.CAR -> c.col().apply {
                val car = CarView(c, CarStyle(glow = acc, floor = alpha(acc, 0x60), tail = 0xFFFF3B3B.toInt()))
                if (sz == Sz.TALL) {
                    // no alto e estreito, o carro fica no meio com o velocímetro embaixo
                    addView(c.space(), lin(MATCH, 0, 1f))
                    addView(car, lin(MATCH, u(200)))
                    addView(SpeedText(c, " km/h").style(30, WH, Fonts.light, Gravity.CENTER), lin(MATCH, WRAP, t = u(6)))
                    addView(c.space(), lin(MATCH, 0, 1f))
                } else addView(car, lin(MATCH, 0, 1f))
                if (!small) addView(c.label("KIA SORENTO  ·  V6", 13, GR, Fonts.medium, Gravity.CENTER).apply { letterSpacing = 0.3f }, lin(MATCH, WRAP, b = u(10)))
            }
            Mod.GPS -> GpsBox(c, acc, small)
            Mod.VOLUME -> VolumeBox(c, acc, small)
            Mod.PHOTO -> {
                val bm = Photos.bg(c)
                box.clip()
                if (bm != null) ImageView(c).apply { setImageBitmap(bm); scaleType = ImageView.ScaleType.CENTER_CROP }
                else c.label("Escolha uma foto em Ajustes › Personalizar", 14, GR, Fonts.regular, Gravity.CENTER).apply { maxLines = 3; isSingleLine = false }.pad(14)
            }
            Mod.NONE -> View(c)
        }
        box.addView(v, fr(MATCH, MATCH))
        return box
    }
}

/** Latitude, longitude, rumo e velocidade — sem internet. */
@SuppressLint("ViewConstructor")
class GpsBox(c: Context, acc: Int, small: Boolean) : LinearLayout(c) {
    private val lines = List(if (small) 2 else 4) { c.label("", if (small) 15 else 18, WH, Fonts.medium) }
    private val l: () -> Unit = { update() }
    init {
        orientation = VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(u(18), u(8), u(18), u(8))
        addView(c.label("GPS", 12, acc, Fonts.bold).apply { letterSpacing = 0.3f }, lin(WRAP, WRAP, b = u(4)))
        lines.forEach { addView(it, lin(MATCH, WRAP, t = u(3))) }
        update()
    }
    private fun f(v: Double, pos: String, neg: String) = if (v.isNaN()) "—" else String.format(Locale.US, "%.5f° %s", kotlin.math.abs(v), if (v >= 0) pos else neg)
    private fun update() {
        val vals = listOf("Lat  ${f(Speed.lat, "N", "S")}", "Lon  ${f(Speed.lon, "L", "O")}", "Rumo  ${Speed.heading()}", "Vel.  ${Speed.kmh.toInt()} km/h")
        lines.forEachIndexed { i, t -> t.text = vals[i] }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); super.onDetachedFromWindow() }
}

/** Volume do som: − barra +, acompanha o volante. */
@SuppressLint("ViewConstructor")
class VolumeBox(c: Context, private val acc: Int, small: Boolean) : LinearLayout(c) {
    private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val bar = Bar(c)
    private val num = c.label("", if (small) 20 else 24, WH, Fonts.medium, Gravity.CENTER)
    private val rx = object : BroadcastReceiver() { override fun onReceive(x: Context?, i: Intent?) { update() } }

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(u(12), 0, u(12), 0)
        fun btn(res: Int, dir: Int) = c.icon(res, WH).bg(circle(0x1FFFFFFF)).pad(10).onTap {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0); update()
        }.pressable(0.85f)
        addView(btn(R.drawable.ic_minus, AudioManager.ADJUST_LOWER), lin(u(46), u(46)))
        val mid = c.col(Gravity.CENTER)
        mid.addView(num, lin(MATCH, WRAP))
        mid.addView(bar, lin(MATCH, u(10), t = u(8)))
        addView(mid, lin(0, WRAP, 1f, l = u(10), r = u(10)))
        addView(btn(R.drawable.ic_plus, AudioManager.ADJUST_RAISE), lin(u(46), u(46)))
        update()
    }

    private fun update() {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val v = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        num.text = v.toString(); bar.f = v.toFloat() / max; bar.invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        try { context.registerReceiver(rx, IntentFilter("android.media.VOLUME_CHANGED_ACTION")) } catch (_: Exception) {}
        update()
    }
    override fun onDetachedFromWindow() { try { context.unregisterReceiver(rx) } catch (_: Exception) {}; super.onDetachedFromWindow() }

    private inner class Bar(c: Context) : View(c) {
        var f = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF()
        override fun onDraw(cv: Canvas) {
            val h = height.toFloat()
            p.color = 0x22FFFFFF; r.set(0f, 0f, width.toFloat(), h); cv.drawRoundRect(r, h, h, p)
            p.color = acc; r.set(0f, 0f, width * f.coerceIn(0f, 1f), h); cv.drawRoundRect(r, h, h, p)
        }
    }
}

/** Montar a tela do tema Modular: toque num módulo e depois numa área (ou o contrário). */
class LayoutActivity : Activity() {
    private lateinit var body: FrameLayout
    private var selMod: Mod? = null
    private var selArea: Area? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Screen.prepare(this)
        body = FrameLayout(this)
        setContentView(body)
        render()
    }

    private fun render() {
        body.removeAllViews()
        val acc = Modular.accent
        val c = this
        val root = c.col().bg(grad(Modular.bgColors(acc), orient = Orientation.TOP_BOTTOM)).pad(26, 20, 26, 20)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(c.icon(R.drawable.ic_back, WH).bg(circle(0xFF1C2026.toInt())).pad(14).onTap { finish() }.pressable(0.88f), lin(u(54), u(54)))
        top.addView(c.label("Montar a tela", 26, WH, Fonts.light), lin(0, WRAP, 1f, l = u(18)))
        top.addView(c.label("Padrão", 15, WH, Fonts.medium, Gravity.CENTER).bg(round(0x00000000, 22, 0x44FFFFFF, 1)).pad(20, 0)
            .onTap { Layout.reset(); selMod = null; selArea = null; render() }.pressable(), lin(WRAP, u(46), r = u(10)))
        top.addView(c.label("Usar este tema", 15, 0xFF0B0D11.toInt(), Fonts.medium, Gravity.CENTER).bg(round(acc, 22)).pad(20, 0)
            .onTap { Prefs.theme = Modular.id; finish() }.pressable(), lin(WRAP, u(46)))
        root.addView(top, lin(MATCH, WRAP))
        root.addView(c.label(when {
            selMod != null -> "Agora toque na área onde o ${selMod!!.title} vai ficar"
            selArea != null -> "Agora escolha o módulo da área ${selArea!!.letter}"
            else -> "Toque num módulo e depois numa área. Se a área já tiver outro, os dois trocam de lugar."
        }, 15, GR), lin(MATCH, WRAP, t = u(12)))

        val main = c.row(Gravity.NO_GRAVITY)
        // miniatura da tela
        val lay = Layout.get()
        val mini = c.row(Gravity.NO_GRAVITY).bg(round(0x14FFFFFF, 22, 0x22FFFFFF, 1)).pad(12)
        fun box(a: Area): View {
            val m = lay.getValue(a)
            val sel = a == selArea
            val b = c.col(Gravity.CENTER).bg(round(if (sel) alpha(acc, 0x55) else 0xFF161A21.toInt(), 16, if (sel) acc else 0x22FFFFFF, if (sel) 2 else 1))
            b.addView(c.label(a.letter, 13, acc, Fonts.bold, Gravity.CENTER), lin(WRAP, WRAP))
            if (m != Mod.NONE) b.addView(c.icon(m.icon, WH), lin(u(28), u(28), t = u(4)))
            b.addView(c.label(m.title, 13, if (m == Mod.NONE) GR else WH, Fonts.medium, Gravity.CENTER).apply { maxLines = 2; isSingleLine = false }, lin(MATCH, WRAP, t = u(4)))
            b.onTap { onArea(a) }.pressable(0.96f)
            return b
        }
        val g = u(8)
        mini.addView(box(Area.A), lin(0, MATCH, 300f))
        val mid = c.col()
        mid.addView(box(Area.B), lin(MATCH, 0, 270f)); mid.addView(box(Area.C), lin(MATCH, 0, 150f, t = g))
        mini.addView(mid, lin(0, MATCH, 420f, l = g))
        val right = c.col()
        right.addView(box(Area.D), lin(MATCH, 0, 1f)); right.addView(box(Area.E), lin(MATCH, 0, 1f, t = g)); right.addView(box(Area.F), lin(MATCH, 0, 1f, t = g))
        mini.addView(right, lin(0, MATCH, 240f, l = g))
        main.addView(mini, lin(0, MATCH, 1.45f))

        // módulos
        val list = c.col()
        Mod.values().toList().chunked(2).forEach { pair ->
            val r = c.row()
            pair.forEach { m ->
                val sel = m == selMod
                val where = lay.entries.firstOrNull { it.value == m && m != Mod.NONE }?.key?.letter
                val chip = c.row(Gravity.CENTER_VERTICAL).bg(if (sel) round(acc, 16) else round(0xFF161A21.toInt(), 16, 0x22FFFFFF, 1)).pad(12, 0)
                val fg = if (sel) 0xFF0B0D11.toInt() else WH
                chip.addView(c.icon(m.icon, if (sel) fg else acc), lin(u(22), u(22)))
                chip.addView(c.label(m.title, 14, fg, Fonts.medium), lin(0, WRAP, 1f, l = u(8)))
                if (where != null) chip.addView(c.label(where, 13, if (sel) fg else acc, Fonts.bold), lin(WRAP, WRAP, l = u(4)))
                chip.onTap { onMod(m) }.pressable(0.96f)
                r.addView(chip, lin(0, u(50), 1f, r = u(8)))
            }
            list.addView(r, lin(MATCH, WRAP, b = u(8)))
        }
        main.addView(ScrollView(c).apply { addView(list) }, lin(0, MATCH, 1f, l = u(18)))
        root.addView(main, lin(MATCH, 0, 1f, t = u(14)))
        body.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun onMod(m: Mod) {
        val a = selArea
        if (a != null) { Layout.put(a, m); selArea = null; selMod = null } else selMod = if (selMod == m) null else m
        render()
    }

    private fun onArea(a: Area) {
        val m = selMod
        if (m != null) { Layout.put(a, m); selMod = null; selArea = null } else selArea = if (selArea == a) null else a
        render()
    }
}
