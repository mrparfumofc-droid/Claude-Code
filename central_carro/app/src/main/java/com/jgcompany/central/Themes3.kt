package com.jgcompany.central

import android.graphics.drawable.GradientDrawable.Orientation
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

private val WHITE = 0xFFF4F7FB.toInt()
private val GREY = 0xFF9AA4B2.toInt()

/** Cartões de função no vidro escuro, para ficarem em cima do mapa. */
private fun glassFuncs(accent: Int, iconSize: Number = 44, title: Number = 14) = FuncStyle(
    card = { glass(20, 0xC8) }, ring = accent, icon = WHITE, title = WHITE, sub = GREY, iconSize = iconSize, titleSize = title,
)

// ═══════════════════════ EXECUTIVO PAINEL — mapa na tela toda + funções da central ═══════════════════════
object ExecutivoPainel : Theme("executivo_painel", "Executivo Painel", "Mapa ao vivo com as funções da central à mão") {
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = accent; val deep = shade(accent, 0.62f)

        val root = FrameLayout(c).bg(round(0xFF0B0D10.toInt(), 0))
        val map = MapView(c, MapStyle(car = acc, carGlow = alpha(acc, 0x55), carY = 0.6f))
        mapTap(h, map)
        root.addView(map, fr(MATCH, MATCH))
        root.addView(View(c).bg(fade(Orientation.LEFT_RIGHT, 0xF2)), fr(u(470), MATCH, Gravity.START))
        root.addView(View(c).bg(fade(Orientation.RIGHT_LEFT, 0xF6)), fr(u(560), MATCH, Gravity.END))
        root.addView(View(c).bg(fade(Orientation.BOTTOM_TOP, 0xC8)), fr(MATCH, u(140), Gravity.BOTTOM))
        root.addView(View(c).bg(radial(intArrayOf(0xF00B0D10.toInt(), 0xD00B0D10.toInt(), 0x000B0D10), 210)), fr(u(430), u(430), Gravity.START or Gravity.CENTER_VERTICAL, l = u(-50), t = u(10)))

        val colm = c.col().pad(26, 20, 26, 16)
        val main = c.row(Gravity.NO_GRAVITY)

        val left = c.col(Gravity.CENTER_HORIZONTAL)
        left.addView(logoView(c, 46, WHITE), lin(WRAP, u(46), g = Gravity.START))
        left.addView(GaugeView(c, GaugeStyle(
            track = 0x26FFFFFF, arc = intArrayOf(deep, acc, WHITE), tip = WHITE, text = WHITE, sub = GREY,
            tick = 0x55FFFFFF, tf = Fonts.light, labels = false,
        )).onTap { if (!Speed.allowed) h.askLocation() }, lin(MATCH, 0, 1f, t = u(6)))
        left.addView(MediaView(h, MediaStyle(
            bg = glass(22), title = WHITE, sub = GREY, btn = WHITE, accent = acc, track = 0x33FFFFFF,
            art = false, playBg = deep, playIcon = WHITE, titleSize = 14, pad = 10,
        )), lin(MATCH, u(84), t = u(8)))
        main.addView(left, lin(u(320), MATCH))

        main.addView(c.space(), lin(0, MATCH, 1f))

        val right = c.col()
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(ClockText(c).style(58, WHITE, Fonts.thin), lin(WRAP, WRAP))
        val dw = c.col(Gravity.END)
        dw.addView(DateText(c, "EEE, d 'de' MMM").style(15, GREY, Fonts.regular, Gravity.END), lin(WRAP, WRAP))
        dw.addView(WeatherView(c, WHITE, GREY, acc, 22), lin(WRAP, WRAP, t = u(4)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(dw, lin(WRAP, WRAP))
        right.addView(top, lin(MATCH, WRAP))
        val st = glassFuncs(acc, 40, 13)
        right.addView(grid(c, listOf(Func.RADIO, Func.PHONE, Func.CAMERA, Func.EQ, Func.CAR, Func.MIRROR).map { funcTile(h, it, st, showSub = false) }, 3, u(10)), lin(MATCH, 0, 1f, t = u(12)))
        val all = c.row(Gravity.CENTER).bg(glass(18, 0xC8)).pad(14, 0)
        all.addView(c.icon(R.drawable.ic_dashboard, acc), lin(u(22), u(22)))
        all.addView(c.label("Painel do carro", 15, WHITE, Fonts.medium), lin(WRAP, WRAP, l = u(10)))
        all.onTap { h.openPanel() }.pressable()
        right.addView(all, lin(MATCH, u(48), t = u(10)))
        main.addView(right, lin(u(410), MATCH))
        colm.addView(main, lin(MATCH, 0, 1f))

        colm.addView(dock(h, DockStyle(bg = glass(36), sys = WHITE, iconSize = 44, gap = 16, padH = 22, max = 6)), lin(WRAP, u(70), t = u(12), g = Gravity.CENTER_HORIZONTAL))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ SORENTO — o carro em destaque, emblema e mapa ═══════════════════════
object Sorento : Theme("sorento", "Sorento", "Seu Sorento em destaque, emblema Kia e mapa ao vivo") {
    override val baseAccent = 0xFFE53945.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = accent

        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF050608.toInt(), 0xFF0E1015.toInt(), 0xFF050608.toInt()), orient = Orientation.TOP_BOTTOM))
        root.addView(View(c).bg(radial(intArrayOf(alpha(acc, 0x30), alpha(acc, 0x0C), 0x00000000), 420)), fr(u(900), u(520), Gravity.START or Gravity.BOTTOM, l = u(-120), b = u(40)))

        val colm = c.col().pad(28, 20, 28, 16)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(logoView(c, 44, WHITE), lin(WRAP, u(44)))
        top.addView(c.label("SORENTO", 20, WHITE, Fonts.light).apply { letterSpacing = 0.55f }, lin(WRAP, WRAP, l = u(20)))
        top.addView(c.label("V6", 13, acc, Fonts.medium).bg(round(0x00000000, 8, acc, 1)).pad(8, 3), lin(WRAP, WRAP, l = u(12)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(WeatherView(c, WHITE, GREY, acc, 24), lin(WRAP, WRAP, r = u(24)))
        top.addView(ClockText(c).style(46, WHITE, Fonts.thin), lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))

        val main = c.row(Gravity.NO_GRAVITY)
        val left = c.col()
        left.addView(CarView(c, CarStyle(glow = acc, floor = alpha(acc, 0x60), tail = 0xFFFF3B3B.toInt())), lin(MATCH, 0, 1f, t = u(6)))
        val stats = c.row(Gravity.CENTER_VERTICAL)
        fun stat(v: View, label: String) = c.col().apply {
            addView(v, lin(WRAP, WRAP))
            addView(c.label(label, 13, GREY, Fonts.medium).apply { letterSpacing = 0.2f }, lin(WRAP, WRAP, t = u(2)))
        }
        val spd = stat(SpeedText(c).style(56, WHITE, Fonts.light), "KM/H")
        spd.onTap { if (!Speed.allowed) h.askLocation() }
        stats.addView(spd, lin(WRAP, WRAP))
        stats.addView(View(c).bg(round(0x33FFFFFF, 0)), lin(u(1), u(56), l = u(26), r = u(26)))
        stats.addView(stat(HeadingText(c).style(38, WHITE, Fonts.light), "RUMO"), lin(WRAP, WRAP))
        stats.addView(View(c).bg(round(0x33FFFFFF, 0)), lin(u(1), u(56), l = u(26), r = u(26)))
        stats.addView(SpeedBar(c, intArrayOf(shade(acc, 0.55f), acc), 0x22FFFFFF, 26), lin(0, u(22), 1f))
        left.addView(stats, lin(MATCH, WRAP, t = u(4), l = u(10)))
        main.addView(left, lin(0, MATCH, 1.25f))

        val rightCol = c.col()
        val mapBox = FrameLayout(c).bg(round(0xFF111318.toInt(), 28, 0x26FFFFFF, 1)).clip()
        val map = MapView(c, MapStyle(car = acc, carGlow = alpha(acc, 0x55), carY = 0.62f))
        mapTap(h, map)
        mapBox.addView(map, fr(MATCH, MATCH))
        val chip = c.row().bg(glass(18)).pad(14, 8)
        chip.addView(c.icon(R.drawable.ic_nav, acc), lin(u(20), u(20)))
        chip.addView(c.label(h.slotApp(Slot.NAV)?.let { "Abrir ${it.label}" } ?: "Navegação", 15, WHITE, Fonts.medium), lin(WRAP, WRAP, l = u(8)))
        chip.onTap { h.openSlot(Slot.NAV) }
        mapBox.addView(chip, fr(WRAP, WRAP, Gravity.TOP or Gravity.START, l = u(14), t = u(14)))
        rightCol.addView(mapBox, lin(MATCH, 0, 1f))
        rightCol.addView(MediaView(h, MediaStyle(
            bg = round(0xFF111318.toInt(), 22, 0x26FFFFFF, 1), title = WHITE, sub = GREY, btn = WHITE, accent = acc, track = 0x26FFFFFF,
            art = false, playBg = acc, playIcon = WHITE, titleSize = 17, pad = 10,
        )), lin(MATCH, u(84), t = u(12)))
        main.addView(rightCol, lin(0, MATCH, 1f, l = u(24)))
        colm.addView(main, lin(MATCH, 0, 1f, t = u(8)))

        colm.addView(dock(h, DockStyle(bg = round(0xFF111318.toInt(), 30, 0x26FFFFFF, 1), sys = WHITE, iconSize = 44, gap = 16, padH = 22, max = 6)), lin(MATCH, u(70), t = u(14)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ GRAN TURISMO — painel de instrumentos em champanhe ═══════════════════════
object GranTurismo : Theme("gt", "Gran Turismo", "Dois mostradores de luxo com o mapa no meio") {
    override val baseAccent = 0xFFD9B26F.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = accent; val soft = shade(accent, 0.55f)
        val bg = 0xFF09090B.toInt(); val card = 0xFF121215.toInt()

        val root = c.col().bg(grad(intArrayOf(0xFF0C0C0F.toInt(), bg), orient = Orientation.TOP_BOTTOM)).pad(26, 18, 26, 16)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(logoView(c, 40, WHITE), lin(WRAP, u(40)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(DateText(c).style(17, GREY, Fonts.regular), lin(WRAP, WRAP))
        top.addView(View(c).bg(round(alpha(acc, 0x66), 0)), lin(u(1), u(26), l = u(18), r = u(18)))
        top.addView(ClockText(c).style(34, acc, Fonts.light), lin(WRAP, WRAP))
        root.addView(top, lin(MATCH, WRAP))
        root.addView(View(c).bg(grad(intArrayOf(0x00000000, alpha(acc, 0x88), 0x00000000), orient = Orientation.LEFT_RIGHT)), lin(MATCH, u(1), t = u(12)))

        val main = c.row(Gravity.CENTER_VERTICAL)
        val dial = { v: View -> FrameLayout(c).apply { addView(v, fr(MATCH, MATCH)) } }
        main.addView(dial(GaugeView(c, GaugeStyle(
            track = 0xFF1E1E22.toInt(), arc = intArrayOf(soft, acc, 0xFFFFF1D6.toInt()), tip = WHITE, text = WHITE, sub = GREY,
            tick = alpha(acc, 0x99), tf = Fonts.light, face = card, ring = alpha(acc, 0x88),
        )).onTap { if (!Speed.allowed) h.askLocation() }), lin(0, MATCH, 1f))

        val mid = c.col()
        val mapBox = FrameLayout(c).bg(round(card, 34, alpha(acc, 0x77), 1)).clip()
        val map = MapView(c, MapStyle(car = acc, carGlow = alpha(acc, 0x55), carY = 0.62f))
        mapTap(h, map)
        mapBox.addView(map, fr(MATCH, MATCH))
        mid.addView(mapBox, lin(MATCH, 0, 1f))
        val info = c.row(Gravity.CENTER)
        info.addView(WeatherView(c, WHITE, GREY, acc, 22), lin(WRAP, WRAP))
        mid.addView(info, lin(MATCH, WRAP, t = u(10)))
        main.addView(mid, lin(0, MATCH, 1.35f, l = u(22), r = u(22), t = u(14), b = u(4)))

        main.addView(dial(CompassView(c, CompassStyle(
            ring = alpha(acc, 0x88), ticks = alpha(acc, 0x99), text = WHITE, north = acc, sub = GREY, face = card,
        ))), lin(0, MATCH, 1f))
        root.addView(main, lin(MATCH, 0, 1f, t = u(4)))

        val bottom = c.row(Gravity.NO_GRAVITY)
        bottom.addView(MediaView(h, MediaStyle(
            bg = round(card, 24, alpha(acc, 0x44), 1), title = WHITE, sub = GREY, btn = WHITE, accent = acc, track = 0xFF26262B.toInt(),
            art = false, playBg = acc, playIcon = 0xFF111111.toInt(), titleSize = 17, pad = 10,
        )), lin(0, MATCH, 1f))
        bottom.addView(dock(h, DockStyle(bg = round(card, 24, alpha(acc, 0x44), 1), sys = acc, iconSize = 44, gap = 14, padH = 18, max = 5)), lin(0, MATCH, 1.3f, l = u(14)))
        root.addView(bottom, lin(MATCH, u(80), t = u(12)))
        return root
    }
}
