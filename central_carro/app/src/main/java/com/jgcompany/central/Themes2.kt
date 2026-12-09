package com.jgcompany.central

import android.graphics.drawable.GradientDrawable.Orientation
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView

/** Vidro escuro: cartões que flutuam por cima do mapa ou da foto. */
internal fun glass(radius: Number = 24, alpha: Int = 0xB8) = round(alpha(0xFF0C0F14.toInt(), alpha), radius, 0x26FFFFFF, 1)

internal fun fade(o: Orientation, a: Int) = grad(intArrayOf(alpha(0xFF07090C.toInt(), a), alpha(0xFF07090C.toInt(), a / 2), 0x0007090C), orient = o)

internal fun mapTap(h: Host, v: View) {
    v.setOnClickListener { h.openSlot(Slot.NAV) }
    v.setOnLongClickListener { routeDialog(h.ctx, h); true }   // "Para onde?" (lá dentro também troca o app de mapa)
}

// ═══════════════════════ 8. EXECUTIVO — mapa ao vivo na tela toda, estilo painel premium ═══════════════════════
object Executivo : Theme("executivo", "Executivo", "Mapa ao vivo na tela toda, velocímetro e seu logo") {
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx
        val ice = accent; val blue = shade(accent, 0.62f); val white = 0xFFF4F7FB.toInt()
        val grey = 0xFF9AA4B2.toInt()

        val root = FrameLayout(c).bg(round(0xFF0B0D10.toInt(), 0))
        val map = MapView(c, MapStyle(car = ice, carGlow = alpha(ice, 0x55), carY = 0.6f))
        mapTap(h, map)
        root.addView(map, fr(MATCH, MATCH))
        root.addView(View(c).bg(fade(Orientation.LEFT_RIGHT, 0xF2)), fr(u(470), MATCH, Gravity.START))
        root.addView(View(c).bg(fade(Orientation.RIGHT_LEFT, 0xF2)), fr(u(470), MATCH, Gravity.END))
        root.addView(View(c).bg(fade(Orientation.TOP_BOTTOM, 0xB0)), fr(MATCH, u(120), Gravity.TOP))
        root.addView(View(c).bg(fade(Orientation.BOTTOM_TOP, 0xC8)), fr(MATCH, u(140), Gravity.BOTTOM))
        root.addView(View(c).bg(radial(intArrayOf(0xF00B0D10.toInt(), 0xD00B0D10.toInt(), 0x000B0D10), 210)), fr(u(430), u(430), Gravity.START or Gravity.CENTER_VERTICAL, l = u(-50), t = u(10)))

        val colm = c.col().pad(26, 20, 26, 16)
        val main = c.row(Gravity.NO_GRAVITY)

        // esquerda: logo + velocímetro
        val left = c.col(Gravity.CENTER_HORIZONTAL)
        left.addView(logoView(c, 50, white), lin(WRAP, u(50), g = Gravity.START))
        left.addView(GaugeView(c, GaugeStyle(
            track = 0x26FFFFFF, arc = intArrayOf(blue, ice, white), tip = white, text = white, sub = grey,
            tick = 0x55FFFFFF, tf = Fonts.light, labels = false,
        )).onTap { if (!Speed.allowed) h.askLocation() }, lin(MATCH, 0, 1f, t = u(6)))
        val head = c.row(Gravity.CENTER).apply {
            addView(c.label("RUMO  ", 14, grey, Fonts.medium), lin(WRAP, WRAP))
            addView(HeadingText(c).style(22, white, Fonts.medium), lin(WRAP, WRAP))
        }
        left.addView(head, lin(MATCH, WRAP, t = u(4)))
        main.addView(left, lin(u(290), MATCH))

        main.addView(c.space(), lin(0, MATCH, 1f))   // o meio fica livre para o mapa

        // direita: hora, clima, música
        val right = c.col(Gravity.END)
        right.addView(ClockText(c).style(80, white, Fonts.thin, Gravity.END), lin(MATCH, WRAP))
        right.addView(DateText(c).style(18, grey, Fonts.regular, Gravity.END), lin(MATCH, WRAP, t = u(4)))
        right.addView(WeatherView(c, white, grey, ice, 30), lin(WRAP, WRAP, t = u(16), g = Gravity.END))
        right.addView(c.space(), lin(MATCH, 0, 1f))
        right.addView(MediaView(h, MediaStyle(
            bg = glass(22), title = white, sub = grey, btn = white, accent = ice, track = 0x33FFFFFF,
            art = false, playBg = blue, playIcon = white, titleSize = 18, pad = 12,
        )), lin(MATCH, u(96)))
        main.addView(right, lin(u(330), MATCH))
        colm.addView(main, lin(MATCH, 0, 1f))

        // embaixo: barra de apps flutuante no meio
        val dk = dock(h, DockStyle(bg = glass(36), sys = white, iconSize = 44, gap = 16, padH = 22, max = 6))
        colm.addView(dk, lin(WRAP, u(70), t = u(12), g = Gravity.CENTER_HORIZONTAL))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ 9. PANORAMA — três painéis com o mapa no meio ═══════════════════════
object Panorama : Theme("panorama", "Panorama", "Velocímetro, mapa ao vivo no meio e música") {
    override val baseAccent = 0xFFFFB547.toInt()
    override val customColor = true
    override fun build(h: Host): View {
        val c = h.ctx
        val bg = 0xFF0D0E11.toInt(); val card = 0xFF17191E.toInt(); val line = 0xFF24272D.toInt()
        val amber = accent; val orange = shade(accent, 0.75f); val white = 0xFFF3F4F6.toInt()
        val grey = 0xFF9CA3AF.toInt()

        val root = c.col().bg(round(bg, 0)).pad(18, 16, 18, 14)
        val main = c.row(Gravity.NO_GRAVITY)

        val left = c.col(Gravity.CENTER_HORIZONTAL).bg(round(card, 26, line, 1)).pad(16)
        left.addView(logoView(c, 40, white), lin(WRAP, u(40)))
        left.addView(GaugeView(c, GaugeStyle(
            track = 0xFF262A31.toInt(), arc = intArrayOf(amber, orange), tip = white, text = white, sub = grey,
            tick = 0xFF4B5160.toInt(), tf = Fonts.condensedBold,
        )).onTap { if (!Speed.allowed) h.askLocation() }, lin(MATCH, 0, 1f))
        main.addView(left, lin(0, MATCH, 0.85f))

        val mapBox = FrameLayout(c).bg(round(card, 26, line, 1)).clip()
        val map = MapView(c, MapStyle(car = amber, carGlow = alpha(amber, 0x55), carY = 0.64f))
        mapTap(h, map)
        mapBox.addView(map, fr(MATCH, MATCH))
        val chip = c.row().bg(glass(18)).pad(14, 8)
        chip.addView(c.icon(R.drawable.ic_nav, amber), lin(u(20), u(20)))
        chip.addView(c.label(h.slotApp(Slot.NAV)?.let { "Abrir ${it.label}" } ?: "Navegação", 15, white, Fonts.medium), lin(WRAP, WRAP, l = u(8)))
        chip.onTap { h.openSlot(Slot.NAV) }
        mapBox.addView(chip, fr(WRAP, WRAP, Gravity.TOP or Gravity.START, l = u(14), t = u(14)))
        main.addView(mapBox, lin(0, MATCH, 1.6f, l = u(14), r = u(14)))

        val right = c.col().bg(round(card, 26, line, 1)).pad(20, 18)
        right.addView(ClockText(c).style(72, white, Fonts.light), lin(MATCH, WRAP))
        right.addView(DateText(c).style(17, grey), lin(MATCH, WRAP, t = u(4)))
        right.addView(WeatherView(c, white, grey, amber, 28), lin(WRAP, WRAP, t = u(16)))
        right.addView(MediaView(h, MediaStyle(
            bg = round(0xFF1F2228.toInt(), 18), title = white, sub = grey, btn = white, accent = amber,
            track = 0xFF2C3038.toInt(), vertical = true, art = false, playBg = amber, playIcon = 0xFF111111.toInt(), titleSize = 19, pad = 14,
        )), lin(MATCH, 0, 1f, t = u(16)))
        main.addView(right, lin(0, MATCH, 0.95f))
        root.addView(main, lin(MATCH, 0, 1f))

        root.addView(dock(h, DockStyle(bg = round(card, 22, line, 1), sys = grey, iconSize = 46)), lin(MATCH, u(74), t = u(14)))
        return root
    }
}

// ═══════════════════════ 10. WIDGETS — cartões de mapa, relógio, clima e música ═══════════════════════
object Widgets : Theme("widgets", "Widgets", "Cartões de mapa, relógio, clima e música") {
    override fun build(h: Host): View {
        val c = h.ctx
        val bg = 0xFF101318.toInt(); val card = 0xFF1C2027.toInt(); val white = 0xFFE6E9EF.toInt()
        val grey = 0xFF9AA3AF.toInt(); val accent = 0xFFA8C7FA.toInt(); val rose = 0xFFF2B8B5.toInt()

        val root = c.row(Gravity.NO_GRAVITY).bg(round(bg, 0)).pad(18)

        val mapBox = FrameLayout(c).bg(round(card, 30)).clip()
        val map = MapView(c, MapStyle(car = accent, carGlow = alpha(accent, 0x55), carY = 0.6f))
        mapTap(h, map)
        mapBox.addView(map, fr(MATCH, MATCH))
        val spd = c.row(Gravity.CENTER_VERTICAL).bg(glass(20)).pad(16, 8)
        spd.addView(SpeedText(c).style(34, white, Fonts.medium), lin(WRAP, WRAP))
        spd.addView(c.label(" km/h", 15, grey), lin(WRAP, WRAP))
        spd.onTap { if (!Speed.allowed) h.askLocation() }
        mapBox.addView(spd, fr(WRAP, WRAP, Gravity.BOTTOM or Gravity.START, l = u(16), b = u(16)))
        root.addView(mapBox, lin(0, MATCH, 1.35f))

        val mid = c.col()
        val clockCard = c.col(Gravity.CENTER).bg(round(card, 30)).pad(14)
        clockCard.addView(AnalogClock(c, AnalogStyle(
            face = 0xFF242933.toInt(), ring = 0xFF2E3440.toInt(), marks = grey, hour = white, minute = white, second = rose,
        )), lin(MATCH, 0, 1f))
        clockCard.addView(DateText(c, "EEE, d 'de' MMM").style(16, grey, Fonts.medium, Gravity.CENTER), lin(MATCH, WRAP, t = u(6)))
        mid.addView(clockCard, lin(MATCH, 0, 1.15f))
        mid.addView(WeatherView(c, white, grey, accent, 34, vertical = true).bg(round(card, 30)), lin(MATCH, 0, 0.85f, t = u(14)))
        root.addView(mid, lin(0, MATCH, 0.8f, l = u(14)))

        val right = c.col()
        right.addView(MediaView(h, MediaStyle(
            bg = round(card, 30), title = white, sub = grey, btn = white, accent = accent, track = 0xFF2C313A.toInt(),
            vertical = true, art = false, playBg = accent, playIcon = 0xFF101318.toInt(), titleSize = 20, pad = 18,
        )), lin(MATCH, 0, 1f))
        val ts = TileStyle(
            bg = { round(card, 26) }, iconColor = { 0xFF101318.toInt() }, text = white, tf = Fonts.medium,
            iconSize = 46, textSize = 15, iconBg = { circle(it) },
        )
        right.addView(grid(c, listOf(
            slotTile(h, Slot.PHONE, TileStyle(ts.bg, ts.iconColor, ts.text, ts.tf, 46, 15, ts.iconBg), 0xFF81C995.toInt()),
            tile(h, R.drawable.ic_apps, "Apps", ts, accent) { h.openDrawer() },
            tile(h, R.drawable.ic_palette, "Tema", ts, rose) { h.openThemes() },
            tile(h, R.drawable.ic_tune, "Ajustes", ts, 0xFFFDD663.toInt()) { h.openSettings() },
        ), 2, u(14)), lin(MATCH, 0, 1.1f, t = u(14)))
        root.addView(right, lin(0, MATCH, 0.95f, l = u(14)))
        return root
    }
}

// ═══════════════════════ 11. FOTO — sua foto de fundo ═══════════════════════
object Foto : Theme("foto", "Foto", "Sua foto de fundo com relógio grande") {
    override fun build(h: Host): View {
        val c = h.ctx
        val white = 0xFFFFFFFF.toInt(); val soft = 0xDDFFFFFF.toInt(); val accent = 0xFFFFD27A.toInt()

        val root = FrameLayout(c)
        val photo = Photos.bg(c)
        if (photo != null) {
            root.addView(ImageView(c).apply { setImageBitmap(photo); scaleType = ImageView.ScaleType.CENTER_CROP }, fr(MATCH, MATCH))
        } else {
            root.background = grad(intArrayOf(0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt()), orient = Orientation.TL_BR)
        }
        root.addView(View(c).bg(fade(Orientation.LEFT_RIGHT, 0xB0)), fr(u(620), MATCH, Gravity.START))
        root.addView(View(c).bg(fade(Orientation.BOTTOM_TOP, 0xE0)), fr(MATCH, u(220), Gravity.BOTTOM))

        val colm = c.col().pad(34, 24, 30, 18)
        val top = c.row()
        top.addView(logoView(c, 44, white), lin(WRAP, u(44)))
        top.addView(c.space(), lin(0, 1, 1f))
        val spd = c.row(Gravity.CENTER).bg(glass(28, 0x88)).pad(20, 8)
        spd.addView(SpeedText(c).style(30, white, Fonts.medium), lin(WRAP, WRAP))
        spd.addView(c.label(" km/h", 15, soft), lin(WRAP, WRAP))
        spd.onTap { if (!Speed.allowed) h.askLocation() }
        top.addView(spd, lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))

        colm.addView(ClockText(c).style(150, white, Fonts.thin).glow(0x88000000.toInt(), 18), lin(MATCH, WRAP, t = u(10)))
        colm.addView(DateText(c).style(24, soft, Fonts.light).glow(0x88000000.toInt(), 10), lin(MATCH, WRAP))
        colm.addView(WeatherView(c, white, soft, accent, 28), lin(WRAP, WRAP, t = u(14)))
        if (photo == null) {
            colm.addView(c.label("Ajustes › Foto de fundo para pôr a sua foto aqui", 15, soft).bg(glass(16, 0x88)).pad(14, 8)
                .onTap { h.openSettings() }, lin(WRAP, WRAP, t = u(14)))
        }
        colm.addView(c.space(), lin(MATCH, 0, 1f))

        val bottom = c.row(Gravity.NO_GRAVITY)
        bottom.addView(MediaView(h, MediaStyle(
            bg = glass(26, 0x99), title = white, sub = soft, btn = white, accent = accent, track = 0x33FFFFFF,
            art = false, playBg = 0x33FFFFFF, playIcon = white, titleSize = 18, pad = 12,
        )), lin(0, MATCH, 1f))
        bottom.addView(dock(h, DockStyle(bg = glass(26, 0x99), sys = white, iconSize = 46, gap = 16, padH = 18, max = 5)), lin(0, MATCH, 1.25f, l = u(14)))
        colm.addView(bottom, lin(MATCH, u(92)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}
