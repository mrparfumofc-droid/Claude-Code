package com.jgcompany.central

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable.Orientation
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

private val WHITE = 0xFFF4F7FB.toInt()
private val GREY = 0xFF9AA4B2.toInt()

private fun glassFuncs(accent: Int) = FuncStyle(
    card = { glass(20, 0xC8) }, ring = accent, icon = WHITE, title = WHITE, sub = GREY, iconSize = 36, titleSize = 13,
)

private fun media(h: Host, acc: Int, bg: android.graphics.drawable.Drawable = glass(22), size: Number = 15) = MediaView(h, MediaStyle(
    bg = bg, title = WHITE, sub = GREY, btn = WHITE, accent = acc, track = 0x33FFFFFF,
    art = false, playBg = acc, playIcon = 0xFF0A0B0E.toInt(), titleSize = size, pad = 10,
))

private fun smallDock(h: Host, bg: android.graphics.drawable.Drawable = glass(34)) =
    dock(h, DockStyle(bg = bg, sys = WHITE, iconSize = 42, gap = 16, padH = 20, max = 6))

// ═══════════════════════ SHOWROOM — o Sorento girando na luz, velocímetro de LEDs ═══════════════════════
object Showroom : Theme("showroom", "Showroom", "Seu Sorento no palco com faixa de luz passando e velocímetro de LEDs") {
    override val baseAccent = 0xFF4FA3FF.toInt()
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = DriveMode.now.color
        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF020304.toInt(), 0xFF0B0E13.toInt(), 0xFF020304.toInt()), orient = Orientation.TOP_BOTTOM))
        // holofote e piso
        root.addView(View(c).bg(radial(intArrayOf(alpha(acc, 0x38), alpha(acc, 0x0A), 0), 470)), fr(u(1000), u(560), Gravity.CENTER, l = u(180)))
        root.addView(View(c).bg(grad(intArrayOf(0x00000000, 0x22FFFFFF, 0x00000000), orient = Orientation.LEFT_RIGHT)), fr(MATCH, u(1), Gravity.BOTTOM, b = u(150)))

        val colm = c.col().pad(26, 18, 26, 14)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(logoView(c, 38, WHITE), lin(WRAP, u(38)))
        top.addView(c.label("SORENTO", 18, WHITE, Fonts.light).apply { letterSpacing = 0.6f }, lin(WRAP, WRAP, l = u(18)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(modeBar(c), lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(WeatherView(c, WHITE, GREY, acc, 22), lin(WRAP, WRAP, r = u(20)))
        top.addView(ClockText(c).style(42, WHITE, Fonts.thin), lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))

        val main = c.row(Gravity.CENTER_VERTICAL)
        main.addView(LedSpeedo(c, numSize = 72).onTap { if (!Speed.allowed) h.askLocation() }, lin(u(300), MATCH))
        val car = PhotoCar(c, acc, reflect = true, sweep = true)
        car.onTap { car.flash(2) }
        main.addView(car, lin(0, MATCH, 1f, l = u(10)))
        colm.addView(main, lin(MATCH, 0, 1f, t = u(6)))

        val bottom = c.row(Gravity.CENTER_VERTICAL)
        bottom.addView(media(h, acc), lin(u(380), u(70)))
        bottom.addView(smallDock(h), lin(0, u(70), 1f, l = u(14)))
        colm.addView(bottom, lin(MATCH, WRAP, t = u(10)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ ESTRADA — o Sorento andando na pista, junto com a velocidade ═══════════════════════
object Estrada : Theme("estrada", "Estrada", "O Sorento andando na pista: as faixas passam na sua velocidade") {
    override val baseAccent = 0xFF3DDC84.toInt()
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = DriveMode.now.color
        val root = FrameLayout(c).bg(round(0xFF050608.toInt(), 0))
        root.addView(RoadView(c), fr(MATCH, MATCH))
        root.addView(View(c).bg(fade(Orientation.TOP_BOTTOM, 0xD0)), fr(MATCH, u(150), Gravity.TOP))

        val colm = c.col().pad(28, 18, 28, 14)
        val top = c.row(Gravity.TOP)
        val spd = c.col()
        val num = c.row(Gravity.BOTTOM)
        num.addView(GlowSpeed(c, 96, Fonts.light), lin(WRAP, WRAP))
        num.addView(c.label("km/h", 18, GREY, Fonts.medium), lin(WRAP, WRAP, l = u(10), b = u(16)))
        spd.addView(num, lin(WRAP, WRAP))
        spd.addView(modeBar(c, size = 12), lin(WRAP, WRAP, t = u(2)))
        spd.onTap { if (!Speed.allowed) h.askLocation() }
        top.addView(spd, lin(WRAP, WRAP))
        top.addView(c.space(), lin(0, 1, 1f))
        val tr = c.col(Gravity.END)
        tr.addView(ClockText(c).style(54, WHITE, Fonts.thin), lin(WRAP, WRAP))
        tr.addView(DateText(c, "EEE, d 'de' MMM").style(15, GREY, Fonts.regular, Gravity.END), lin(WRAP, WRAP))
        tr.addView(WeatherView(c, WHITE, GREY, acc, 22), lin(WRAP, WRAP, t = u(6)))
        top.addView(tr, lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))
        colm.addView(c.space(), lin(MATCH, 0, 1f))

        val bottom = c.row(Gravity.BOTTOM)
        bottom.addView(smallDock(h), lin(0, u(70), 1f))
        bottom.addView(media(h, acc), lin(u(360), u(70), l = u(14)))
        colm.addView(bottom, lin(MATCH, WRAP))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ M SPORT — fibra de carbono, barra de LEDs inclinada e número itálico ═══════════════════════
object MSport : Theme("msport", "M Sport", "Painel esportivo: fibra de carbono, barra de luzes e número em itálico") {
    override val baseAccent = 0xFFFF3B30.toInt()
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = DriveMode.now.color
        val root = FrameLayout(c)
        root.addView(CarbonView(c, acc), fr(MATCH, MATCH))

        val colm = c.col().pad(28, 18, 28, 14)
        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(logoView(c, 34, WHITE), lin(WRAP, u(34)))
        top.addView(c.label("SORENTO V6", 16, WHITE, Typeface.create(Fonts.bold, Typeface.BOLD_ITALIC)).apply { letterSpacing = 0.3f }, lin(WRAP, WRAP, l = u(16)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(ClockText(c).style(40, WHITE, Typeface.create(Fonts.medium, Typeface.ITALIC)), lin(WRAP, WRAP))
        colm.addView(top, lin(MATCH, WRAP))

        val main = c.row(Gravity.NO_GRAVITY)
        val left = c.col()
        val num = c.row(Gravity.BOTTOM)
        num.addView(GlowSpeed(c, 130, Fonts.bold, italic = true), lin(WRAP, WRAP))
        num.addView(c.label("KM/H", 20, GREY, Typeface.create(Fonts.bold, Typeface.BOLD_ITALIC)), lin(WRAP, WRAP, l = u(12), b = u(24)))
        num.onTap { if (!Speed.allowed) h.askLocation() }
        left.addView(num, lin(WRAP, WRAP, t = u(4)))
        left.addView(SlantBar(c, 30), lin(MATCH, u(64), t = u(4)))
        left.addView(modeBar(c, slanted = true, size = 15), lin(WRAP, WRAP, t = u(16)))
        val car = PhotoCar(c, acc, reflect = false)
        left.addView(car, lin(MATCH, 0, 1f, t = u(6)))
        main.addView(left, lin(0, MATCH, 1.3f))

        val right = c.col()
        right.addView(grid(c, listOf(Func.RADIO, Func.CAMERA, Func.EQ, Func.CAR).map { funcTile(h, it, glassFuncs(acc), showSub = false) }, 2, u(10)), lin(MATCH, 0, 1f))
        right.addView(media(h, acc, glass(18)), lin(MATCH, u(78), t = u(10)))
        main.addView(right, lin(0, MATCH, 1f, l = u(22)))
        colm.addView(main, lin(MATCH, 0, 1f, t = u(4)))
        colm.addView(smallDock(h, round(0xCC0D0E11.toInt(), 10, alpha(acc, 0x66), 1)), lin(MATCH, u(66), t = u(12)))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}

// ═══════════════════════ AMBIENTE — luz ambiente de cabine de luxo, cartões flutuando ═══════════════════════
object Ambiente : Theme("ambiente", "Luz Ambiente", "Faixas de luz da cabine que respiram na cor do modo, estilo sedã de luxo") {
    override val baseAccent = 0xFFB98CFF.toInt()
    override fun build(h: Host): View {
        val c = h.ctx
        val acc = DriveMode.now.color
        val root = FrameLayout(c).bg(grad(intArrayOf(0xFF07060A.toInt(), shade(acc, 0.12f), 0xFF07060A.toInt()), orient = Orientation.TL_BR))
        root.addView(AmbientView(c), fr(MATCH, MATCH))

        val colm = c.col().pad(30, 46, 30, 40)
        val main = c.row(Gravity.CENTER_VERTICAL)
        // esquerda: velocímetro de LEDs no cartão redondo
        val sp = FrameLayout(c).bg(circle(0xCC0C0B10.toInt(), alpha(acc, 0x55), u(1)))
        sp.addView(LedSpeedo(c, segs = 40, ringW = 16, numSize = 62), fr(MATCH, MATCH))
        sp.onTap { if (!Speed.allowed) h.askLocation() }
        main.addView(sp, lin(u(290), u(290)))
        // meio: hora, carro e modo
        val mid = c.col(Gravity.CENTER_HORIZONTAL)
        mid.addView(ClockText(c).style(64, WHITE, Fonts.thin).apply { gravity = Gravity.CENTER }, lin(WRAP, WRAP))
        mid.addView(DateText(c, "EEEE, d 'de' MMMM").style(15, GREY, Fonts.regular, Gravity.CENTER), lin(WRAP, WRAP))
        mid.addView(PhotoCar(c, acc, reflect = true).apply { onTap { flash(1) } }, lin(MATCH, 0, 1f, t = u(4)))
        mid.addView(modeBar(c, size = 12), lin(WRAP, WRAP))
        main.addView(mid, lin(0, MATCH, 1f, l = u(14), r = u(14)))
        // direita: clima, música e funções
        val right = c.col()
        right.addView(WeatherView(c, WHITE, GREY, acc, 26).bg(glass(22, 0xB0)).pad(16, 12), lin(MATCH, WRAP))
        right.addView(media(h, acc, glass(22, 0xB0)), lin(MATCH, u(80), t = u(10)))
        val fr2 = c.row()
        for (f in listOf(Func.RADIO, Func.EQ, Func.CAMERA)) {
            val t = c.icon(f.icon, WHITE).bg(circle(0xB00C0B10.toInt(), alpha(acc, 0x66), u(1))).pad(14)
            t.onTap { h.openFunc(f) }.pressable(0.9f)
            fr2.addView(t, lin(0, u(60), 1f, l = u(4), r = u(4)))
        }
        right.addView(fr2, lin(MATCH, WRAP, t = u(10)))
        main.addView(right, lin(u(300), WRAP))
        colm.addView(main, lin(MATCH, 0, 1f))
        colm.addView(smallDock(h, glass(34, 0xB0)), lin(WRAP, u(64), t = u(8), g = Gravity.CENTER_HORIZONTAL))
        root.addView(colm, fr(MATCH, MATCH))
        return root
    }
}
