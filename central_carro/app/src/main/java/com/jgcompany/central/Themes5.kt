package com.jgcompany.central

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable.Orientation
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

/*
 * Temas no estilo dos painéis de instrumentos de luxo (referências que o Joabe mandou):
 * Live Cockpit, Technology, Comfort e Track (alemão azul/vermelho), Clássico, Nostalgia, Performance
 * e Azul Noturno (analógicos de sedã de luxo), Virtual Cockpit (mapa na tela toda) e Grade de widgets.
 * O ponteiro da direita é o VOLUME do som: a central não recebe o giro do motor.
 */

private val W = 0xFFF4F7FB.toInt()
private val G = 0xFF8F97A1.toInt()

private fun bar(h: Host, max: Int = 6, bg: android.graphics.drawable.Drawable? = round(0xCC0A0C0F.toInt(), 30, 0x22FFFFFF, 1)) =
    dock(h, DockStyle(bg = bg, sys = W, iconSize = 38, gap = 14, padH = 18, max = max))

/** Velocidade grande com a unidade ao lado. */
private fun bigSpeed(h: Host, size: Number, color: Int = W, unit: String = "km/h", italic: Boolean = false, unitColor: Int = G): View {
    val c = h.ctx
    val r = c.row(Gravity.BOTTOM)
    val tf = if (italic) Typeface.create(Fonts.medium, Typeface.ITALIC) else Fonts.light
    r.addView(SpeedText(c).style(size, color, tf).apply { includeFontPadding = false }, lin(WRAP, WRAP))
    r.addView(c.label(unit, size.toFloat() * 0.2f + 4, unitColor, Fonts.medium), lin(WRAP, WRAP, l = u(8), b = u(size.toFloat() * 0.14f)))
    r.onTap { if (!Speed.allowed) h.askLocation() }
    return r
}

/** Linha de baixo: hora, apps e clima. */
private fun bottomLine(h: Host, acc: Int): View {
    val c = h.ctx
    val r = c.row(Gravity.CENTER_VERTICAL)
    r.addView(ClockText(c).style(22, W, Fonts.medium), lin(WRAP, WRAP))
    r.addView(c.space(), lin(0, 1, 1f))
    r.addView(bar(h), lin(u(560), u(56)))
    r.addView(c.space(), lin(0, 1, 1f))
    r.addView(WeatherView(c, W, G, acc, 20), lin(WRAP, WRAP))
    return r
}

/** Menu do meio com o computador de bordo. */
private fun miniMedia(h: Host, acc: Int) = MediaView(h, MediaStyle(bg = round(0xCC0E1014.toInt(), 16, 0x22FFFFFF, 1), title = W, sub = G, btn = W,
    accent = acc, track = 0x33FFFFFF, art = false, playBg = acc, playIcon = W, titleSize = 14, pad = 8))

private fun tripMenu(h: Host, acc: Int, withMode: Boolean = true): View {
    val c = h.ctx
    fun v(kind: Int) = TripText(c, kind).style(14, W, Fonts.medium)
    val rows = mutableListOf<Pair<String, View>>()
    if (withMode) rows += "Modo de condução" to c.label(DriveMode.now.title, 14, acc, Fonts.bold).apply { setOnClickListener { Prefs.mode = (DriveMode.now.ordinal + 1) % 3 } }
    rows += "Após a partida" to v(TripText.KM)
    rows += "Tempo" to v(TripText.TEMPO)
    rows += "Média" to v(TripText.MEDIA)
    return infoMenu(c, acc, rows, highlight = 0)
}

// ═══════════════════════ LIVE COCKPIT — arcos azuis abraçando as bordas ═══════════════════════
object LiveCockpit : Theme("live_cockpit", "Live Cockpit", "Painel digital alemão: arcos de luz nas bordas, velocidade e computador de bordo no meio") {
    override val baseAccent = 0xFF2F8CFF.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(round(0xFF020304.toInt(), 0))
        root.addView(View(c).bg(radial(intArrayOf(alpha(acc, 0x20), 0), 380)), fr(u(760), u(500), Gravity.CENTER))
        val colm = c.col().pad(10, 12, 10, 10)
        val main = c.row(Gravity.NO_GRAVITY)
        main.addView(EdgeArc(c, acc, right = false), lin(0, MATCH, 1f))
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(GlowLine(c, acc), lin(MATCH, u(10), t = u(6)))
        mid.addView(bigSpeed(h, 84), lin(WRAP, WRAP, t = u(10)))
        mid.addView(tripMenu(h, acc), lin(MATCH, WRAP, t = u(16)))
        mid.addView(c.space(), lin(1, 0, 1f))
        mid.addView(miniMedia(h, acc), lin(MATCH, u(62), b = u(6)))
        main.addView(mid, lin(u(320), MATCH))
        main.addView(EdgeArc(c, acc, right = true, src = Src.VOLUME, label = "volume"), lin(0, MATCH, 1f))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(bottomLine(h, acc), lin(MATCH, u(60), l = u(16), r = u(16)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ TECHNOLOGY — chevrons vermelhos com contorno prata ═══════════════════════
object Technology : Theme("technology", "Technology", "Mostradores em chevron vermelho e prata, estilo modo esportivo alemão") {
    override val baseAccent = 0xFFE3202C.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF07080A.toInt(), 0xFF000000.toInt()), orient = Orientation.TOP_BOTTOM))
        val colm = c.col().pad(16, 14, 16, 10)
        val main = c.row(Gravity.NO_GRAVITY)
        main.addView(ChevronGauge(c, acc, right = false), lin(0, MATCH, 1f))
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(bigSpeed(h, 80), lin(WRAP, WRAP, t = u(14)))
        mid.addView(View(c).bg(round(alpha(acc, 0xAA), 2)), lin(u(220), u(2), t = u(6)))
        mid.addView(tripMenu(h, acc), lin(MATCH, WRAP, t = u(14)))
        mid.addView(c.space(), lin(1, 0, 1f))
        mid.addView(miniMedia(h, acc), lin(MATCH, u(62), b = u(6)))
        main.addView(mid, lin(u(330), MATCH))
        main.addView(ChevronGauge(c, acc, right = true, src = Src.VOLUME), lin(0, MATCH, 1f))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(bottomLine(h, acc), lin(MATCH, u(60), t = u(6)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ COMFORT — arcos âmbar e o Sorento no meio ═══════════════════════
object Comfort : Theme("comfort", "Comfort", "Arcos âmbar nas bordas e o seu Sorento no centro do painel") {
    override val baseAccent = 0xFFFF7A1A.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(round(0xFF030304.toInt(), 0))
        val colm = c.col().pad(10, 12, 10, 10)
        val main = c.row(Gravity.NO_GRAVITY)
        main.addView(EdgeArc(c, acc, right = false), lin(0, MATCH, 0.85f))
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(bigSpeed(h, 70), lin(WRAP, WRAP, t = u(8)))
        mid.addView(PhotoCar(c, acc, reflect = true).apply { onTap { flash(2) } }, lin(MATCH, 0, 1f, t = u(4)))
        val trip = c.row(Gravity.CENTER)
        trip.addView(c.label("Após a partida  ", 13, G), lin(WRAP, WRAP))
        trip.addView(TripText(c, TripText.KM).style(14, W, Fonts.medium), lin(WRAP, WRAP))
        trip.addView(c.label("   ·   ", 13, G), lin(WRAP, WRAP))
        trip.addView(TripText(c, TripText.TEMPO).style(14, W, Fonts.medium), lin(WRAP, WRAP))
        mid.addView(trip, lin(WRAP, WRAP, b = u(4)))
        main.addView(mid, lin(u(420), MATCH))
        main.addView(EdgeArc(c, acc, right = true, src = Src.VOLUME, label = "volume"), lin(0, MATCH, 0.85f))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(bottomLine(h, acc), lin(MATCH, u(60), l = u(16), r = u(16)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ TRACK — velocidade gigante entre duas escalas ═══════════════════════
object Track : Theme("track", "Track", "Modo pista: velocidade gigante entre escalas de luz, carro ao lado") {
    override val baseAccent = 0xFFFF6A00.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF0A0B0D.toInt(), 0xFF020203.toInt()), orient = Orientation.TOP_BOTTOM))
        val colm = c.col().pad(14, 12, 14, 10)
        val main = c.row(Gravity.CENTER_VERTICAL)
        val left = c.col(Gravity.CENTER_HORIZONTAL)
        left.addView(c.label("SORENTO V6", 13, G, Fonts.medium).apply { letterSpacing = 0.3f }, lin(WRAP, WRAP))
        left.addView(PhotoCar(c, acc, reflect = false), lin(MATCH, u(150), t = u(6)))
        left.addView(c.label("Rumo", 12, G), lin(WRAP, WRAP, t = u(8)))
        left.addView(HeadingText(c).style(28, W, Fonts.light), lin(WRAP, WRAP))
        main.addView(left, lin(u(230), WRAP))
        main.addView(TrackScale(c, acc, right = false), lin(0, MATCH, 1f))
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(bigSpeed(h, 110, unit = "KM/H", italic = false), lin(WRAP, WRAP))
        mid.addView(View(c).bg(grad(intArrayOf(0, 0xAAFFFFFF.toInt(), 0), orient = Orientation.LEFT_RIGHT)), lin(MATCH, u(2), t = u(8), b = u(8)))
        mid.addView(ClockText(c).style(58, W, Fonts.medium).apply { gravity = Gravity.CENTER }, lin(WRAP, WRAP))
        mid.addView(modeBar(c, size = 12), lin(WRAP, WRAP, t = u(10)))
        main.addView(mid, lin(u(300), WRAP))
        main.addView(TrackScale(c, acc, right = true, src = Src.VOLUME), lin(0, MATCH, 1f))
        val right = c.col()
        fun kv(k: String, v: View) = c.row(Gravity.CENTER_VERTICAL).apply {
            addView(c.label(k, 13, G, Fonts.medium), lin(u(70), WRAP)); addView(v, lin(WRAP, WRAP))
        }
        right.addView(kv("Trecho", TripText(c, TripText.KM).style(16, W, Fonts.medium)), lin(MATCH, WRAP))
        right.addView(kv("Tempo", TripText(c, TripText.TEMPO).style(16, W, Fonts.medium)), lin(MATCH, WRAP, t = u(8)))
        right.addView(kv("Média", TripText(c, TripText.MEDIA).style(16, W, Fonts.medium)), lin(MATCH, WRAP, t = u(8)))
        right.addView(WeatherView(c, W, G, acc, 20), lin(WRAP, WRAP, t = u(14)))
        main.addView(right, lin(u(200), WRAP, l = u(10)))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(bar(h), lin(WRAP, u(56), t = u(6), g = Gravity.CENTER_HORIZONTAL))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ analógicos de sedã de luxo ═══════════════════════

private fun twinDials(h: Host, acc: Int, left: DialStyle, right: DialStyle, bg: View, center: View, txt: Int = W): View {
    val c = h.ctx
    val root = FrameLayout(c)
    root.addView(bg, fr(MATCH, MATCH))
    val colm = c.col().pad(18, 12, 18, 10)
    val top = c.row(Gravity.CENTER_VERTICAL)
    top.addView(WeatherView(c, txt, alpha(txt, 0x99), acc, 18), lin(WRAP, WRAP))
    top.addView(c.space(), lin(0, 1, 1f))
    top.addView(ClockText(c).style(20, txt, Fonts.medium), lin(WRAP, WRAP))
    colm.addView(top, lin(MATCH, WRAP, l = u(30), r = u(30)))
    val main = c.row(Gravity.CENTER_VERTICAL)
    main.addView(Dial(c, left).onTap { if (!Speed.allowed) h.askLocation() }, lin(u(370), u(370)))
    main.addView(center, lin(0, MATCH, 1f))
    main.addView(Dial(c, right, Src.VOLUME), lin(u(370), u(370)))
    colm.addView(main, lin(MATCH, 0, 1f))
    colm.addView(bar(h), lin(WRAP, u(56), t = u(4), g = Gravity.CENTER_HORIZONTAL))
    root.addView(colm, fr(MATCH, MATCH))
    return root
}

/** Meio dos analógicos: velocidade digital, "Após a partida" na bolha e a média. */
private fun afterStart(h: Host, acc: Int, txt: Int = W, sub: Int = G, bubble: Int = 0x55FFFFFF, car: Boolean = false): View {
    val c = h.ctx
    val m = c.col(Gravity.CENTER_HORIZONTAL)
    m.addView(bigSpeed(h, 46, txt, unitColor = sub), lin(WRAP, WRAP))
    m.addView(View(c).bg(grad(intArrayOf(0, alpha(acc, 0xCC), 0), orient = Orientation.LEFT_RIGHT)), lin(MATCH, u(2), t = u(2)))
    if (car) {
        val fr = FrameLayout(c)
        fr.addView(LaneView(c, acc), FrameLayout.LayoutParams(MATCH, MATCH))
        fr.addView(PhotoCar(c, acc, reflect = false), FrameLayout.LayoutParams(MATCH, MATCH).apply { topMargin = u(30) })
        m.addView(fr, lin(MATCH, 0, 1f, t = u(4)))
    } else {
        m.addView(c.label("Após a partida", 15, txt, Fonts.regular, Gravity.CENTER), lin(WRAP, WRAP, t = u(8)))
        val b = c.col(Gravity.CENTER).bg(circle(alpha(acc, 0x30), bubble, u(2)))
        b.addView(TripText(c, TripText.KM).style(15, txt, Fonts.medium, Gravity.CENTER), lin(WRAP, WRAP))
        b.addView(TripText(c, TripText.TEMPO).style(15, txt, Fonts.medium, Gravity.CENTER), lin(WRAP, WRAP))
        m.addView(b, lin(u(120), u(120), t = u(8)))
        m.addView(c.space(), lin(1, 0, 1f))
    }
    val avg = c.row(Gravity.CENTER)
    avg.addView(c.label("média  ", 13, sub), lin(WRAP, WRAP))
    avg.addView(TripText(c, TripText.MEDIA).style(15, txt, Fonts.medium), lin(WRAP, WRAP))
    m.addView(avg, lin(WRAP, WRAP, t = u(6)))
    return m
}

object Classico : Theme("classico", "Clássico", "Dois mostradores analógicos com aro cromado, números dourados e ponteiro laranja") {
    override val baseAccent = 0xFF33C2D6.toInt()
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val st = DialStyle(
            face = intArrayOf(0xFF1D3B45.toInt(), 0xFF0A1418.toInt()), num = 0xFFF0C64A.toInt(), tick = 0xFFF0C64A.toInt(),
            tickMinor = 0x88F0C64A.toInt(), needle = 0xFFFF8A1C.toInt(), glow = 0x5533C2D6,
        )
        return twinDials(h, acc, st, DialStyle(face = st.face, num = st.num, tick = st.tick, tickMinor = st.tickMinor, needle = st.needle, glow = st.glow, label = "volume"),
            HorizonBg(c, 0xFF0B2A33.toInt(), 0xFF061317.toInt(), acc), afterStart(h, acc))
    }
}

object Nostalgia : Theme("nostalgia", "Nostalgia", "Mostradores brancos com aro prata, como os relógios clássicos de sedã de luxo") {
    override val baseAccent = 0xFF3AA0FF.toInt()
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val ink = 0xFF2A2F36.toInt()
        val st = DialStyle(
            face = intArrayOf(0xFFFFFFFF.toInt(), 0xFFD9DEE4.toInt()), num = ink, tick = ink, tickMinor = 0x882A2F36.toInt(),
            needle = 0xFF55606C.toInt(), labelColor = 0xAA2A2F36.toInt(), numTf = Fonts.light, numSize = 18f,
        )
        val bg = View(c).bg(grad(intArrayOf(0xFF9AA6B2.toInt(), 0xFF56616D.toInt(), 0xFF2B3138.toInt()), orient = Orientation.TOP_BOTTOM))
        return twinDials(h, acc, st, DialStyle(face = st.face, num = ink, tick = ink, tickMinor = st.tickMinor, needle = st.needle, labelColor = st.labelColor, numTf = st.numTf, numSize = 18f, label = "volume"),
            bg, afterStart(h, acc, W, 0xFFE3E8EE.toInt(), 0xAAFFFFFF.toInt()))
    }
}

object Performance : Theme("performance", "Performance", "Um mostrador central com anel vermelho, velocidade no meio e o Sorento ao lado") {
    override val baseAccent = 0xFFE0242F.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF101214.toInt(), 0xFF030304.toInt()), orient = Orientation.TOP_BOTTOM))
        val colm = c.col().pad(24, 12, 24, 10)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(WeatherView(c, W, G, acc, 18), lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(ClockText(c).style(20, W, Fonts.medium), lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))
        val main = c.row(Gravity.CENTER_VERTICAL)
        val left = c.col()
        left.addView(c.label("Após a partida", 15, W), lin(WRAP, WRAP))
        fun kv(k: String, kind: Int) = c.row().apply {
            addView(c.label(k, 14, G), lin(u(90), WRAP)); addView(TripText(c, kind).style(15, W, Fonts.medium), lin(WRAP, WRAP))
        }
        left.addView(kv("Distância", TripText.KM), lin(WRAP, WRAP, t = u(10)))
        left.addView(kv("Tempo", TripText.TEMPO), lin(WRAP, WRAP, t = u(6)))
        left.addView(kv("Média", TripText.MEDIA), lin(WRAP, WRAP, t = u(6)))
        left.addView(modeBar(c, size = 11), lin(WRAP, WRAP, t = u(18)))
        main.addView(left, lin(0, WRAP, 1f))
        main.addView(Dial(c, DialStyle(
            face = intArrayOf(0xFF1A1C1F.toInt(), 0xFF060607.toInt()), ring = acc, ringW = 14f, bezel = intArrayOf(0xFF8A9098.toInt(), 0xFF2A2E33.toInt(), 0xFF8A9098.toInt()), bezelW = 3f,
            needle = 0xFFFFB020.toInt(), digital = true, digitalSize = 64f, glow = alpha(acc, 0x40),
        )).onTap { if (!Speed.allowed) h.askLocation() }, lin(u(420), u(420)))
        main.addView(PhotoCar(c, acc, reflect = true).apply { onTap { flash(2) } }, lin(0, u(220), 1f, l = u(10)))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(bar(h), lin(WRAP, u(56), t = u(4), g = Gravity.CENTER_HORIZONTAL))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

object AzulNoturno : Theme("azul_noturno", "Azul Noturno", "Mostradores azuis com ponteiro vermelho e o Sorento na estrada entre eles") {
    override val baseAccent = 0xFF2E7BFF.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val st = DialStyle(
            face = intArrayOf(shade(acc, 0.32f), 0xFF050A14.toInt()), bezel = intArrayOf(alpha(acc, 0xFF), shade(acc, 0.4f), alpha(acc, 0xFF)), bezelW = 3f,
            num = W, tick = 0xCCFFFFFF.toInt(), needle = 0xFFFF2B2B.toInt(), arc = 0xFFFF2B2B.toInt(), arcW = 6f, glow = alpha(acc, 0x50),
        )
        return twinDials(h, acc, st, DialStyle(face = st.face, bezel = st.bezel, bezelW = 3f, num = W, tick = st.tick, needle = st.needle, arc = st.arc, arcW = 6f, glow = st.glow, label = "volume"),
            HorizonBg(c, shade(acc, 0.18f), 0xFF03060C.toInt(), acc), afterStart(h, acc, car = true))
    }
}

// ═══════════════════════ VIRTUAL COCKPIT — mapa na tela toda, mostradores nos cantos ═══════════════════════
object VirtualCockpit : Theme("virtual_cockpit", "Virtual Cockpit", "Mapa ao vivo na tela inteira com dois mostradores pequenos nos cantos") {
    override val baseAccent = 0xFFE53945.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val root = FrameLayout(c).bg(round(0xFF000000.toInt(), 0))
        val map = MapView(c, MapStyle(dark = true, car = acc, carGlow = alpha(acc, 0x66), carY = 0.55f))
        mapTap(h, map)
        root.addView(map, fr(MATCH, MATCH))
        root.addView(View(c).bg(fade(Orientation.TOP_BOTTOM, 0xF0)), fr(MATCH, u(70), Gravity.TOP))
        root.addView(View(c).bg(fade(Orientation.BOTTOM_TOP, 0xFF)), fr(MATCH, u(230), Gravity.BOTTOM))
        // faixa de cima
        val top = c.row(Gravity.CENTER_VERTICAL).bg(round(0xCC000000.toInt(), 0)).pad(20, 8)
        top.addView(TripText(c, TripText.KM).style(15, W, Fonts.medium), lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(c.icon(R.drawable.ic_nav, acc), lin(u(20), u(20)))
        top.addView(c.label(h.slotApp(Slot.NAV)?.let { "  ${it.label}" } ?: "  Navegação", 15, W, Fonts.medium).apply { setOnClickListener { h.openSlot(Slot.NAV) } }, lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(HeadingText(c).style(15, W, Fonts.medium), lin(WRAP, WRAP))
        root.addView(top, fr(MATCH, WRAP, Gravity.TOP))
        // mostradores nos cantos
        val dark = DialStyle(face = intArrayOf(0xEE15181C.toInt(), 0xEE050607.toInt()), bezel = intArrayOf(0xFF6B727B.toInt(), 0xFF22262B.toInt(), 0xFF6B727B.toInt()), bezelW = 3f,
            needle = acc, numSize = 13f, tick = 0xCCFFFFFF.toInt())
        root.addView(Dial(c, DialStyle(face = dark.face, bezel = dark.bezel, bezelW = 3f, needle = acc, numSize = 13f, label = "volume"), Src.VOLUME),
            fr(u(210), u(210), Gravity.BOTTOM or Gravity.START, l = u(16), b = u(16)))
        root.addView(Dial(c, DialStyle(face = dark.face, bezel = dark.bezel, bezelW = 3f, needle = acc, numSize = 13f, digital = true, digitalSize = 40f))
            .onTap { if (!Speed.allowed) h.askLocation() }, fr(u(210), u(210), Gravity.BOTTOM or Gravity.END, r = u(16), b = u(16)))
        // meio de baixo: mídia, hora e apps
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        val info = c.row(Gravity.CENTER_VERTICAL)
        info.addView(ClockText(c).style(22, W, Fonts.medium), lin(WRAP, WRAP))
        info.addView(c.label("   ", 14, G), lin(WRAP, WRAP))
        info.addView(WeatherView(c, W, G, acc, 20), lin(WRAP, WRAP))
        mid.addView(info, lin(WRAP, WRAP))
        mid.addView(MediaView(h, MediaStyle(bg = round(0xCC0A0C0F.toInt(), 18, 0x22FFFFFF, 1), title = W, sub = G, btn = W, accent = acc, track = 0x33FFFFFF,
            art = false, playBg = acc, playIcon = W, titleSize = 14, pad = 8)), lin(u(420), u(64), t = u(8)))
        mid.addView(bar(h, max = 3), lin(WRAP, u(54), t = u(8)))
        root.addView(mid, fr(u(540), WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, b = u(10)))
        return root
    }
}

// ═══════════════════════ GRADE — cartões estilo central de fábrica moderna ═══════════════════════
object Grade : Theme("grade", "Grade de widgets", "Barra de ícones à esquerda e cartões: Sorento na estrada, bússola, relógio e rádio/música") {
    override val baseAccent = 0xFF4FA3FF.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx; val acc = accent
        val card = { round(0xFF151A22.toInt(), 22, 0x1FFFFFFF, 1) }
        val root = c.row(Gravity.NO_GRAVITY).bg(grad(intArrayOf(0xFF0C1016.toInt(), 0xFF05070A.toInt()), orient = Orientation.TL_BR))
        // barra de ícones
        val rail = c.col(Gravity.CENTER_HORIZONTAL).pad(0, 18)
        listOf(
            R.drawable.ic_dashboard to { h.openPanel() }, R.drawable.ic_nav to { h.openSlot(Slot.NAV) }, R.drawable.ic_music to { h.openSlot(Slot.MUSIC) },
            R.drawable.ic_phone to { h.openSlot(Slot.PHONE) }, R.drawable.ic_apps to { h.openDrawer() }, R.drawable.ic_settings to { h.openSettings() },
        ).forEach { (ic, f) ->
            rail.addView(c.icon(ic, 0xFFC9D2DD.toInt()).pad(13).onTap { f() }.pressable(0.88f), lin(u(58), u(58), b = u(14)))
        }
        root.addView(rail, lin(u(76), MATCH))
        val grid = c.row(Gravity.NO_GRAVITY).pad(0, 18, 18, 18)
        // cartão grande: Sorento na estrada
        val big = FrameLayout(c).bg(card()).clip()
        big.addView(RoadView(c), FrameLayout.LayoutParams(MATCH, MATCH))
        val tag = c.col().pad(18, 14)
        tag.addView(c.label("SORENTO", 15, W, Fonts.medium).apply { letterSpacing = 0.4f }, lin(WRAP, WRAP))
        tag.addView(bigSpeed(h, 34), lin(WRAP, WRAP))
        big.addView(tag, FrameLayout.LayoutParams(WRAP, WRAP))
        grid.addView(big, lin(0, MATCH, 1.35f))
        // meio: bússola e funções
        val mid = c.col()
        val comp = FrameLayout(c).bg(card())
        comp.addView(CompassView(c, CompassStyle(ring = 0x55FFFFFF, ticks = 0xAAFFFFFF.toInt(), text = W, north = acc, sub = G)), FrameLayout.LayoutParams(MATCH, MATCH).apply { setMargins(u(16), u(16), u(16), u(16)) })
        mid.addView(comp, lin(MATCH, 0, 1f))
        val fn = c.row(Gravity.CENTER).bg(card()).pad(8)
        for (f in listOf(Func.EQ, Func.CAMERA, Func.RADIO)) {
            fn.addView(c.icon(f.icon, W).bg(circle(0xFF222A35.toInt())).pad(13).onTap { h.openFunc(f) }.pressable(0.9f), lin(u(54), u(54), l = u(6), r = u(6)))
        }
        mid.addView(fn, lin(MATCH, u(82), t = u(14)))
        grid.addView(mid, lin(0, MATCH, 0.8f, l = u(14)))
        // direita: relógio e música
        val right = c.col()
        val clk = c.col(Gravity.CENTER).bg(card())
        clk.addView(ClockText(c).style(56, W, Fonts.light).apply { gravity = Gravity.CENTER }, lin(WRAP, WRAP))
        clk.addView(DateText(c, "d 'de' MMMM · EEEE").style(14, G, Fonts.regular, Gravity.CENTER), lin(WRAP, WRAP))
        clk.addView(WeatherView(c, W, G, acc, 20), lin(WRAP, WRAP, t = u(8)))
        right.addView(clk, lin(MATCH, 0, 1f))
        right.addView(MediaView(h, MediaStyle(bg = card(), title = W, sub = G, btn = W, accent = acc, track = 0x33FFFFFF, art = false,
            playBg = acc, playIcon = W, titleSize = 15, pad = 12, vertical = true)), lin(MATCH, 0, 1f, t = u(14)))
        grid.addView(right, lin(0, MATCH, 0.95f, l = u(14)))
        root.addView(grid, lin(0, MATCH, 1f))
        return root
    }
}

