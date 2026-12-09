package com.jgcompany.central

import android.graphics.drawable.GradientDrawable.Orientation
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

abstract class Theme(val id: String, val name: String, val desc: String) {
    abstract fun build(h: Host): View
    /** Cor original do tema. */
    open val baseAccent: Int = 0xFF6EC8FF.toInt()
    /** Temas de luxo aceitam a cor que o usuário escolher em Ajustes (os outros têm cores fixas). */
    open val customColor: Boolean = false
    /** Cor de destaque em uso (também no Painel do carro). */
    val accent: Int get() = if (customColor) Prefs.accent ?: baseAccent else baseAccent
}

object Themes {
    val all: List<Theme> = listOf(LiveCockpit, Technology, Comfort, Track, Classico, Nostalgia, Performance, AzulNoturno, VirtualCockpit, Grade, Executivo, ExecutivoPainel, Sorento, Showroom, Estrada, MSport, Ambiente, GranTurismo, Modular, Panorama, Widgets, Foto, Cockpit, Neon, Minimal, Luxo, Cards, Hud, Dia)

    /** Cores que o usuário pode escolher para os temas de luxo. */
    val palette: List<Pair<String, Int>> = listOf(
        "Gelo" to 0xFF6EC8FF.toInt(), "Azul" to 0xFF3D8BFF.toInt(), "Turquesa" to 0xFF2EE6D6.toInt(), "Verde" to 0xFF3DDC84.toInt(),
        "Lima" to 0xFFB6F23A.toInt(), "Champanhe" to 0xFFD9B26F.toInt(), "Âmbar" to 0xFFFFB547.toInt(), "Laranja" to 0xFFFF7A1A.toInt(),
        "Vermelho" to 0xFFE53945.toInt(), "Rosa" to 0xFFFF5C9A.toInt(), "Roxo" to 0xFFA77BFF.toInt(), "Lilás" to 0xFFD0B4FF.toInt(),
        "Prata" to 0xFFC9CED6.toInt(), "Branco" to 0xFFF4F7FB.toInt(),
    )
    fun byId(id: String): Theme = all.firstOrNull { it.id == id } ?: Cockpit
}

// ═══════════════════════ 1. COCKPIT — esportivo, preto e vermelho ═══════════════════════
object Cockpit : Theme("cockpit", "Cockpit", "Velocímetro esportivo, preto com vermelho") {
    override fun build(h: Host): View {
        val c = h.ctx
        val white = 0xFFF2F4F7.toInt(); val grey = 0xFF8A919C.toInt()
        val red = 0xFFFF3B30.toInt(); val orange = 0xFFFF8A00.toInt()
        val card = 0xFF181C22.toInt(); val line = 0xFF262B33.toInt()

        val root = c.col().bg(grad(intArrayOf(0xFF0A0C0F.toInt(), 0xFF15181E.toInt()))).pad(24, 18, 24, 14)
        val main = c.row(Gravity.NO_GRAVITY)
        root.addView(main, lin(MATCH, 0, 1f))

        val gauge = GaugeView(c, GaugeStyle(
            track = 0xFF232830.toInt(), arc = intArrayOf(orange, red), tip = white,
            text = white, sub = grey, tick = 0xFF4A515C.toInt(), tf = Fonts.condensedBold,
            face = 0xFF0F1216.toInt(), ring = line,
        )).onTap { if (!Speed.allowed) h.askLocation() }
        main.addView(gauge, lin(0, MATCH, 1.15f))

        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(ClockText(c).style(112, white, Fonts.condensedLight, Gravity.CENTER), lin(MATCH, WRAP, t = u(10)))
        mid.addView(DateText(c).style(20, grey, Fonts.condensed, Gravity.CENTER), lin(MATCH, WRAP, t = u(6)))
        mid.addView(c.label("", 1, 0).apply { setBackgroundColor(red) }, lin(u(56), u(3), t = u(16), g = Gravity.CENTER_HORIZONTAL))
        mid.addView(c.space(), lin(MATCH, 0, 1f))
        mid.addView(MediaView(h, MediaStyle(
            bg = round(card, 22, line, 1), title = white, sub = grey, btn = white, accent = red,
            track = line, playBg = red, playIcon = white, titleSize = 20, pad = 14, art = false,
        )), lin(MATCH, u(128)))
        main.addView(mid, lin(0, MATCH, 1.3f, l = u(20), r = u(20)))

        val ts = TileStyle(
            bg = { round(card, 22, line, 1) }, iconColor = { it }, text = white, tf = Fonts.condensedBold,
            iconSize = 50, textSize = 19, sub = grey,
        )
        main.addView(grid(c, listOf(
            slotTile(h, Slot.NAV, ts, orange), slotTile(h, Slot.MUSIC, ts, red),
            slotTile(h, Slot.PHONE, ts, 0xFF34C759.toInt()), appsTile(h, ts, white),
        ), 2, u(12)), lin(0, MATCH, 0.95f))

        root.addView(dock(h, DockStyle(bg = round(card, 22, line, 1), sys = grey)), lin(MATCH, u(78), t = u(14)))
        return root
    }
}

// ═══════════════════════ 2. NEON — azul-escuro com brilho ═══════════════════════
object Neon : Theme("neon", "Neon", "Noite urbana: ciano, magenta e brilho") {
    override fun build(h: Host): View {
        val c = h.ctx
        val cyan = 0xFF00E5FF.toInt(); val magenta = 0xFFFF2BD6.toInt(); val violet = 0xFF8B5CFF.toInt()
        val lime = 0xFF7CFF6B.toInt(); val amber = 0xFFFFC845.toInt(); val white = 0xFFFFFFFF.toInt()
        val soft = 0xFFB7C0E8.toInt()

        val root = c.col().bg(grad(intArrayOf(0xFF050817.toInt(), 0xFF0F0A2A.toInt(), 0xFF1E0832.toInt()), orient = Orientation.TL_BR)).pad(26, 16, 26, 18)

        val top = c.row()
        top.addView(ClockText(c).style(70, white, Fonts.thin).glow(cyan, 18), lin(WRAP, WRAP))
        val dt = c.col().apply {
            addView(DateText(c, "EEEE").style(20, cyan, Fonts.medium).glow(cyan, 10), lin(WRAP, WRAP))
            addView(DateText(c, "d 'de' MMMM").style(17, soft, Fonts.light), lin(WRAP, WRAP, t = u(4)))
        }
        top.addView(dt, lin(WRAP, WRAP, l = u(18)))
        top.addView(c.space(), lin(0, 1, 1f))
        val spd = c.col(Gravity.END).apply {
            addView(SpeedText(c).style(44, white, Fonts.condensedBold, Gravity.END).glow(magenta, 16), lin(WRAP, WRAP))
            addView(c.label("km/h", 15, magenta, Fonts.medium, Gravity.END), lin(WRAP, WRAP, t = u(2)))
        }.onTap { if (!Speed.allowed) h.askLocation() }
        top.addView(spd, lin(WRAP, WRAP))
        sysButtons(h, top, soft, 46, apps = false)
        root.addView(top, lin(MATCH, u(86)))

        val ts = TileStyle(
            bg = { grad(intArrayOf(alpha(it, 0x30), alpha(it, 0x08)), 26, stroke = alpha(it, 0xCC), strokeW = 2) },
            iconColor = { it }, text = white, tf = Fonts.medium, iconSize = 64, textSize = 20, glow = true,
            sub = soft,
        )
        val tiles = c.row(Gravity.NO_GRAVITY)
        val list = listOf(
            slotTile(h, Slot.NAV, ts, cyan), slotTile(h, Slot.MUSIC, ts, magenta), slotTile(h, Slot.PHONE, ts, lime),
            slotTile(h, Slot.VIDEO, ts, amber), appsTile(h, ts, violet),
        )
        list.forEachIndexed { i, v -> tiles.addView(v, lin(0, MATCH, 1f, l = if (i > 0) u(14) else 0)) }
        root.addView(tiles, lin(MATCH, 0, 1f, t = u(12)))

        val bottom = c.row(Gravity.NO_GRAVITY)
        bottom.addView(MediaView(h, MediaStyle(
            bg = round(alpha(0xFF0A0F2A.toInt(), 0xCC), 22, alpha(cyan, 0x99), 1.5f), title = white, sub = soft,
            btn = white, accent = cyan, track = alpha(cyan, 0x33), playBg = alpha(magenta, 0xDD), playIcon = white,
            titleSize = 19, pad = 12,
        )), lin(0, MATCH, 1.45f))
        bottom.addView(dock(h, DockStyle(
            bg = round(alpha(0xFF0A0F2A.toInt(), 0xCC), 22, alpha(violet, 0x99), 1.5f),
            sys = soft, iconSize = 46, gap = 16, padH = 18, max = 5, sysButtons = false,
        )), lin(0, MATCH, 1f, l = u(14)))
        root.addView(bottom, lin(MATCH, u(104), t = u(16)))
        return root
    }
}

// ═══════════════════════ 3. MINIMAL — preto total, relógio gigante ═══════════════════════
object Minimal : Theme("minimal", "Minimal", "Preto total, relógio gigante — ideal à noite") {
    override fun build(h: Host): View {
        val c = h.ctx
        val white = 0xFFF5F5F5.toInt(); val grey = 0xFF8C8C8C.toInt(); val dim = 0xFF4D4D4D.toInt()

        val root = FrameLayout(c).bg(round(0xFF000000.toInt(), 0))
        val colm = c.col(Gravity.CENTER_HORIZONTAL).pad(30, 20, 30, 18)
        colm.addView(c.space(), lin(MATCH, 0, 0.8f))
        colm.addView(ClockText(c).style(210, white, Fonts.thin, Gravity.CENTER), lin(MATCH, WRAP))
        colm.addView(DateText(c, "EEEE  ·  d 'de' MMMM", upper = true).style(20, grey, Fonts.light, Gravity.CENTER).apply { letterSpacing = 0.18f }, lin(MATCH, WRAP, t = u(8)))
        colm.addView(c.space(), lin(MATCH, 0, 1f))
        colm.addView(MediaView(h, MediaStyle(
            bg = null, title = white, sub = grey, btn = white, accent = white, track = 0xFF262626.toInt(),
            art = false, titleSize = 19, pad = 0, tfTitle = Fonts.regular, tfSub = Fonts.light,
        )), lin(u(560), u(72), g = Gravity.CENTER_HORIZONTAL))

        val icons = c.row(Gravity.CENTER)
        fun item(res: Int, name: String, long: (() -> Unit)? = null, f: () -> Unit) {
            val v = c.col(Gravity.CENTER).apply {
                addView(c.icon(res, 0xFFD9D9D9.toInt()), lin(u(34), u(34)))
                addView(c.label(name, 13, dim, Fonts.regular, Gravity.CENTER), lin(WRAP, WRAP, t = u(8)))
                setOnClickListener { f() }
                if (long != null) setOnLongClickListener { long(); true }
                pressable(0.88f)
            }
            icons.addView(v, lin(u(104), u(76)))
        }
        for (s in listOf(Slot.NAV, Slot.MUSIC, Slot.PHONE, Slot.VIDEO)) item(s.icon, s.title, { h.chooseSlot(s) }) { h.openSlot(s) }
        item(R.drawable.ic_apps, "Apps") { h.openDrawer() }
        item(R.drawable.ic_palette, "Tema") { h.openThemes() }
        item(R.drawable.ic_tune, "Ajustes") { h.openSettings() }
        colm.addView(icons, lin(MATCH, WRAP, t = u(18)))
        root.addView(colm, fr(MATCH, MATCH))

        val spd = c.row(Gravity.END or Gravity.CENTER_VERTICAL).apply {
            addView(SpeedText(c).style(26, white, Fonts.light), lin(WRAP, WRAP))
            addView(c.label(" km/h", 14, dim, Fonts.light), lin(WRAP, WRAP))
        }.onTap { if (!Speed.allowed) h.askLocation() }
        root.addView(spd, fr(WRAP, WRAP, Gravity.TOP or Gravity.END, t = u(22), r = u(30)))
        return root
    }
}

// ═══════════════════════ 4. LUXO — preto e dourado ═══════════════════════
object Luxo : Theme("luxo", "Luxo", "Preto e dourado, relógio de ponteiros") {
    override fun build(h: Host): View {
        val c = h.ctx
        val gold = 0xFFC9A45C.toInt(); val champ = 0xFFEBD9AE.toInt(); val dark = 0xFF0B0A08.toInt()
        val card = 0xFF15120D.toInt(); val muted = 0xFF8C7A57.toInt()

        val root = c.row(Gravity.NO_GRAVITY).bg(radial(intArrayOf(0xFF2A2216.toInt(), dark), 760)).pad(28, 22, 28, 20)

        val left = c.col(Gravity.CENTER_HORIZONTAL)
        left.addView(AnalogClock(c, AnalogStyle(
            face = 0xFF0E0C09.toInt(), ring = gold, marks = champ, hour = champ, minute = champ,
            second = gold, numerals = gold, tf = Fonts.serif,
        )), lin(MATCH, 0, 1f))
        val spd = c.row(Gravity.CENTER).apply {
            addView(SpeedText(c).style(34, champ, Fonts.serif), lin(WRAP, WRAP))
            addView(c.label("  km/h", 16, muted, Fonts.serif), lin(WRAP, WRAP))
        }.onTap { if (!Speed.allowed) h.askLocation() }
        left.addView(spd, lin(MATCH, WRAP, t = u(8)))
        root.addView(left, lin(0, MATCH, 0.95f))

        val right = c.col()
        right.addView(DateText(c, "EEEE").style(48, champ, Fonts.serif), lin(MATCH, WRAP, t = u(10)))
        right.addView(DateText(c, "d 'de' MMMM 'de' yyyy").style(20, gold, Fonts.serif), lin(MATCH, WRAP, t = u(6)))
        right.addView(c.label("", 1, 0).apply { setBackgroundColor(alpha(gold, 0x88)) }, lin(MATCH, u(1), t = u(18)))

        val ts = TileStyle(
            bg = { round(card, 18, alpha(gold, 0xAA), 1.2f) }, iconColor = { gold }, text = champ, tf = Fonts.serif,
            iconSize = 44, textSize = 17,
        )
        val tiles = c.row(Gravity.NO_GRAVITY)
        listOf(
            slotTile(h, Slot.NAV, ts, gold), slotTile(h, Slot.MUSIC, ts, gold),
            slotTile(h, Slot.PHONE, ts, gold), appsTile(h, ts, gold),
        ).forEachIndexed { i, v -> tiles.addView(v, lin(0, MATCH, 1f, l = if (i > 0) u(12) else 0)) }
        right.addView(tiles, lin(MATCH, 0, 1f, t = u(18)))

        right.addView(MediaView(h, MediaStyle(
            bg = round(card, 18, alpha(gold, 0xAA), 1.2f), title = champ, sub = muted, btn = champ, accent = gold,
            track = 0xFF2A2419.toInt(), tfTitle = Fonts.serif, tfSub = Fonts.serif, artBg = 0xFF221D14.toInt(),
            playBg = gold, playIcon = dark, titleSize = 19, pad = 12,
        )), lin(MATCH, u(110), t = u(14)))

        right.addView(dock(h, DockStyle(bg = null, sys = gold, iconSize = 44, gap = 18, padH = 4)), lin(MATCH, u(62), t = u(10)))
        root.addView(right, lin(0, MATCH, 1.35f, l = u(30)))
        return root
    }
}

// ═══════════════════════ 5. CARDS — cartões grandes, estilo painel moderno ═══════════════════════
object Cards : Theme("cards", "Cartões", "Cartões grandes: mapa, música e atalhos") {
    override fun build(h: Host): View {
        val c = h.ctx
        val bg = 0xFF0E1012.toInt(); val card = 0xFF1C2024.toInt(); val white = 0xFFF1F3F4.toInt()
        val grey = 0xFF9AA0A6.toInt(); val blue = 0xFF8AB4F8.toInt(); val green = 0xFF81C995.toInt()
        val orange = 0xFFFCAD70.toInt(); val pink = 0xFFF28B82.toInt()

        val root = c.row(Gravity.NO_GRAVITY).bg(round(bg, 0)).pad(18)

        // cartão de navegação
        val nav = FrameLayout(c).bg(grad(intArrayOf(0xFF1E2A38.toInt(), 0xFF16191D.toInt()), 28)).pad(26)
        val head = c.col().apply {
            addView(ClockText(c).style(76, white, Fonts.light), lin(WRAP, WRAP))
            addView(DateText(c).style(19, grey, Fonts.regular), lin(WRAP, WRAP, t = u(4)))
        }
        nav.addView(head, fr(WRAP, WRAP, Gravity.TOP or Gravity.START))
        val ring = FrameLayout(c).bg(circle(alpha(blue, 0x22), alpha(blue, 0x66), 2))
        ring.addView(c.icon(R.drawable.ic_nav, blue), fr(u(80), u(80), Gravity.CENTER))
        nav.addView(ring, fr(u(170), u(170), Gravity.CENTER, t = u(40)))
        val navLbl = c.col().apply {
            addView(c.label("Navegação", 24, white, Fonts.medium), lin(WRAP, WRAP))
            addView(c.label(h.slotApp(Slot.NAV)?.let { "Abrir ${it.label}" } ?: "Toque e segure para escolher o app", 16, grey), lin(WRAP, WRAP, t = u(4)))
        }
        nav.addView(navLbl, fr(WRAP, WRAP, Gravity.BOTTOM or Gravity.START))
        val spd = c.col(Gravity.END).apply {
            addView(SpeedText(c).style(40, white, Fonts.medium, Gravity.END), lin(WRAP, WRAP))
            addView(c.label("km/h", 14, grey, Fonts.regular, Gravity.END), lin(WRAP, WRAP))
        }
        nav.addView(spd, fr(WRAP, WRAP, Gravity.BOTTOM or Gravity.END))
        nav.setOnClickListener { h.openSlot(Slot.NAV) }
        nav.setOnLongClickListener { h.chooseSlot(Slot.NAV); true }
        root.addView(nav, lin(0, MATCH, 1.3f))

        // cartão de música
        root.addView(MediaView(h, MediaStyle(
            bg = round(card, 28), title = white, sub = grey, btn = white, accent = blue, track = 0xFF30353B.toInt(),
            vertical = true, titleSize = 22, playBg = blue, playIcon = 0xFF0E1012.toInt(), artBg = 0xFF262B31.toInt(),
            pad = 22,
        )), lin(0, MATCH, 1f, l = u(16)))

        // atalhos
        val ts = TileStyle(
            bg = { round(card, 24) }, iconColor = { 0xFF0E1012.toInt() }, text = white, tf = Fonts.medium,
            iconSize = 52, textSize = 19, iconBg = { circle(it) }, sub = grey, horizontal = true,
        )
        val side = c.col()
        side.addView(slotTile(h, Slot.PHONE, ts, green), lin(MATCH, 0, 1f))
        side.addView(slotTile(h, Slot.MUSIC, ts, orange), lin(MATCH, 0, 1f, t = u(14)))
        side.addView(appsTile(h, ts, pink), lin(MATCH, 0, 1f, t = u(14)))
        val sys = c.row(Gravity.CENTER).bg(round(card, 24))
        sysButtons(h, sys, grey, 50, apps = false)
        side.addView(sys, lin(MATCH, u(76), t = u(14)))
        root.addView(side, lin(0, MATCH, 0.85f, l = u(16)))
        return root
    }
}

// ═══════════════════════ 6. HUD — velocidade gigante em verde ═══════════════════════
object Hud : Theme("hud", "HUD", "Velocidade gigante em verde, estilo painel de avião") {
    override fun build(h: Host): View {
        val c = h.ctx
        val green = 0xFF3DFF8F.toInt(); val dim = 0xFF1E7A48.toInt(); val dark = 0xFF0C2A1A.toInt()
        val amber = 0xFFFFC233.toInt(); val red = 0xFFFF4D4D.toInt()

        val root = c.col().bg(round(0xFF020604.toInt(), 0)).pad(28, 18, 28, 14)

        val top = c.row()
        top.addView(ClockText(c, withSec = true).style(36, green, Fonts.mono).glow(green, 8), lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        val head = c.col(Gravity.CENTER).apply {
            addView(c.label("RUMO", 13, dim, Fonts.mono, Gravity.CENTER), lin(WRAP, WRAP))
            addView(HeadingText(c).style(30, green, Fonts.mono, Gravity.CENTER).glow(green, 8), lin(WRAP, WRAP, t = u(2)))
        }
        top.addView(head, lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(DateText(c, "EEE dd/MM", upper = true).style(26, green, Fonts.mono, Gravity.END).glow(green, 8), lin(WRAP, WRAP))
        root.addView(top, lin(MATCH, u(58)))

        val center = c.col(Gravity.CENTER).onTap { if (!Speed.allowed) h.askLocation() }
        center.addView(SpeedText(c).style(230, green, Fonts.condensedBold, Gravity.CENTER).glow(green, 26), lin(MATCH, WRAP))
        center.addView(c.label("KM/H", 24, dim, Fonts.mono, Gravity.CENTER).apply { letterSpacing = 0.4f }, lin(MATCH, WRAP))
        root.addView(center, lin(MATCH, 0, 1f))

        root.addView(SpeedBar(c, intArrayOf(green, amber, red), dark), lin(MATCH, u(22), b = u(14)))

        val bottom = c.row(Gravity.NO_GRAVITY)
        bottom.addView(MediaView(h, MediaStyle(
            bg = round(0xFF041009.toInt(), 16, dim, 1), title = green, sub = dim, btn = green, accent = green,
            track = dark, tfTitle = Fonts.mono, tfSub = Fonts.mono, art = false, titleSize = 17, pad = 10,
        )), lin(0, MATCH, 1f))
        bottom.addView(dock(h, DockStyle(bg = round(0xFF041009.toInt(), 16, dim, 1), sys = green, iconSize = 42, gap = 14, padH = 14, max = 5)), lin(0, MATCH, 1.1f, l = u(12)))
        root.addView(bottom, lin(MATCH, u(76)))
        return root
    }
}

// ═══════════════════════ 7. DIA — claro, para usar de dia ═══════════════════════
object Dia : Theme("dia", "Dia", "Claro e colorido, boa leitura com sol") {
    override fun build(h: Host): View {
        val c = h.ctx
        val ink = 0xFF111827.toInt(); val grey = 0xFF6B7280.toInt(); val white = 0xFFFFFFFF.toInt()
        val stroke = 0xFFDCE1E8.toInt()
        val blue = 0xFF2563EB.toInt(); val orange = 0xFFF97316.toInt(); val green = 0xFF16A34A.toInt()
        val red = 0xFFDC2626.toInt(); val violet = 0xFF7C3AED.toInt()

        val root = c.col().bg(grad(intArrayOf(0xFFF3F5F8.toInt(), 0xFFE4E9F0.toInt()))).pad(26, 18, 26, 18)

        val top = c.row()
        top.addView(ClockText(c).style(74, ink, Fonts.light), lin(WRAP, WRAP))
        top.addView(DateText(c).style(21, grey, Fonts.regular), lin(WRAP, WRAP, l = u(20)))
        top.addView(c.space(), lin(0, 1, 1f))
        val chip = c.row(Gravity.CENTER).bg(round(white, 30, stroke, 1)).pad(22, 10)
        chip.addView(SpeedText(c).style(30, ink, Fonts.medium), lin(WRAP, WRAP))
        chip.addView(c.label(" km/h", 15, grey), lin(WRAP, WRAP))
        chip.onTap { if (!Speed.allowed) h.askLocation() }
        top.addView(chip, lin(WRAP, WRAP))
        root.addView(top, lin(MATCH, u(88)))

        val ts = TileStyle(
            bg = { round(white, 28, stroke, 1) }, iconColor = { white }, text = ink, tf = Fonts.medium,
            iconSize = 76, textSize = 19, iconBg = { circle(it) }, sub = grey,
        )
        val tiles = c.row(Gravity.NO_GRAVITY)
        listOf(
            slotTile(h, Slot.NAV, ts, blue), slotTile(h, Slot.MUSIC, ts, orange), slotTile(h, Slot.PHONE, ts, green),
            slotTile(h, Slot.VIDEO, ts, red), appsTile(h, ts, violet),
        ).forEachIndexed { i, v -> tiles.addView(v, lin(0, MATCH, 1f, l = if (i > 0) u(14) else 0)) }
        root.addView(tiles, lin(MATCH, 0, 1f, t = u(10)))

        val bottom = c.row(Gravity.NO_GRAVITY)
        bottom.addView(MediaView(h, MediaStyle(
            bg = round(white, 24, stroke, 1), title = ink, sub = grey, btn = ink, accent = blue, track = 0xFFE5E7EB.toInt(),
            artBg = 0xFFEFF3FF.toInt(), playBg = blue, playIcon = white, titleSize = 19, pad = 12,
        )), lin(0, MATCH, 1.3f))
        bottom.addView(dock(h, DockStyle(bg = round(white, 24, stroke, 1), sys = grey, iconSize = 46, gap = 16, padH = 18, max = 5)), lin(0, MATCH, 1.2f, l = u(14)))
        root.addView(bottom, lin(MATCH, u(104), t = u(16)))
        return root
    }
}
