package com.jgcompany.central

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.roundToInt

/** Brilho da tela: o do sistema (precisa da liberação "Alterar config. do sistema" uma vez) e, na tela inicial, o da janela. */
object Brilho {
    fun can(c: Context) = Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(c)

    /** 0 a 100. */
    fun get(c: Context): Int = try {
        (Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100f / max(c)).roundToInt().coerceIn(0, 100)
    } catch (_: Exception) { 50 }

    /** Alguns Android guardam até 255, outros mais; a maioria das centrais usa 255. */
    private fun max(c: Context): Int = try {
        val id = c.resources.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
        if (id != 0) c.resources.getInteger(id).coerceAtLeast(1) else 255
    } catch (_: Exception) { 255 }

    /** Muda o brilho; devolve o texto para o assistente dizer. */
    fun set(c: Context, pct: Int): String {
        val v = pct.coerceIn(3, 100)
        // na tela inicial muda na hora, mesmo sem a liberação
        MainActivity.current?.let { a ->
            val lp = a.window.attributes; lp.screenBrightness = v / 100f; a.window.attributes = lp
        }
        if (can(c)) {
            try {
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * max(c) / 100f).roundToInt())
                return "Brilho em $v por cento."
            } catch (_: Exception) {}
        }
        askPermission(c)
        return "Brilho em $v por cento aqui na tela inicial. Para valer em todos os apps, ative “Alterar configurações do sistema” para a JG Central na tela que abri; é só uma vez."
    }

    fun change(c: Context, delta: Int) = set(c, get(c) + delta)

    fun askPermission(c: Context) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            c.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }
}

/** Barra de arrastar (brilho, volume). */
@SuppressLint("ViewConstructor")
class Slide(ctx: Context, private val acc: Int, private val icon: Int, start: Float, private val onChange: (Float) -> Unit) : View(ctx) {
    var value = start.coerceIn(0f, 1f); private set
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val ic = ctx.getDrawable(icon)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.color = 0x24FFFFFF; r.set(0f, 0f, w, h); c.drawRoundRect(r, h / 2, h / 2, p)
        p.color = acc; r.set(0f, 0f, h + (w - h) * value, h); c.drawRoundRect(r, h / 2, h / 2, p)
        ic?.let { val s = (h * 0.5f).toInt(); val o = ((h - s) / 2).toInt(); it.setBounds(o, o, o + s, o + s); it.setTint(0xFF0B0D11.toInt()); it.draw(c) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        value = ((e.x - height / 2f) / (width - height)).coerceIn(0f, 1f)
        invalidate()
        if (e.action == MotionEvent.ACTION_MOVE || e.action == MotionEvent.ACTION_UP) onChange(value)
        return true
    }
}

/**
 * Menu de cima, estilo Android: arrasta para baixo a partir do alto da tela.
 * Brilho, volume, Wi-Fi, Bluetooth, mudo, modo de condução, tema, equalizador e ajustes.
 */
@SuppressLint("ViewConstructor")
class QuickShade(private val a: Context, private val h: Host, private val acc: Int, private val onClose: () -> Unit) : FrameLayout(a) {
    val panel: LinearLayout
    private val dim = View(a).apply { setBackgroundColor(0x99000000.toInt()) }
    private val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun safeVol(f: () -> Int, def: Int) = try { f() } catch (_: Throwable) { def }

    init {
        addView(dim, LayoutParams(MATCH, MATCH))
        dim.setOnClickListener { close() }
        val c = a
        panel = c.col().bg(round(0xF20D1015.toInt(), 0)).pad(30, 20, 30, 10)
        panel.isClickable = true
        val white = 0xFFF4F7FB.toInt(); val grey = 0xFF9AA4B2.toInt()

        val top = c.row(Gravity.CENTER_VERTICAL)
        top.addView(ClockText(c).style(48, white, Fonts.thin), lin(WRAP, WRAP))
        val dt = c.col()
        dt.addView(DateText(c).style(16, white, Fonts.medium), lin(WRAP, WRAP))
        dt.addView(c.label("Modo ${DriveMode.now.sub}", 14, DriveMode.now.color, Fonts.medium), lin(WRAP, WRAP, t = u(2)))
        top.addView(dt, lin(WRAP, WRAP, l = u(18)))
        top.addView(c.space(), lin(0, 1, 1f))
        top.addView(WeatherView(c, white, grey, acc, 24), lin(WRAP, WRAP, r = u(18)))
        top.addView(c.icon(R.drawable.ic_settings, white).bg(circle(0xFF1C2026.toInt())).pad(12).onTap { close(); h.openSettings() }.pressable(0.88f), lin(u(52), u(52)))
        panel.addView(top, lin(MATCH, WRAP))

        val bri = Slide(c, acc, R.drawable.ic_brightness, Brilho.get(c) / 100f) { v -> Brilho.set(c, (v * 100).roundToInt()) }
        panel.addView(bri, lin(MATCH, u(54), t = u(18)))
        val mx = safeVol({ am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }, 15).coerceAtLeast(1)
        val vol = Slide(c, acc, R.drawable.ic_volume, safeVol({ am.getStreamVolume(AudioManager.STREAM_MUSIC) }, 9).toFloat() / mx) { v ->
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (v * mx).roundToInt(), 0)
        }
        panel.addView(vol, lin(MATCH, u(54), t = u(12)))

        fun open(vararg actions: String) {
            for (act in actions) try { c.startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
        val muted = try { am.isStreamMute(AudioManager.STREAM_MUSIC) } catch (_: Throwable) { false }
        val tiles = listOf(
            Triple(R.drawable.ic_nav, if (Rota.active) "Rota ativa" else "Rota", { routeDialog(c, h) }),
            Triple(R.drawable.ic_wifi, "Wi-Fi", { open(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIFI_SETTINGS) }),
            Triple(R.drawable.ic_bluetooth, "Bluetooth", { open(Settings.ACTION_BLUETOOTH_SETTINGS) }),
            Triple(R.drawable.ic_volume, if (muted) "Som: mudo" else "Mudo", { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0) }),
            Triple(R.drawable.ic_speed, "Modo ${DriveMode.now.title.lowercase(BR).replaceFirstChar { it.uppercase() }}", { Prefs.mode = (DriveMode.now.ordinal + 1) % 3 }),
            Triple(R.drawable.ic_palette, "Tema", { h.openThemes() }),
            Triple(R.drawable.ic_eq, "Equalizador", { h.openFunc(Func.EQ) }),
            Triple(R.drawable.ic_dashboard, "Painel do carro", { h.openPanel() }),
            Triple(R.drawable.ic_mic, "Assistente", { h.openVoice() }),
            Triple(R.drawable.ic_apps, "Apps", { h.openDrawer() }),
            Triple(R.drawable.ic_tune, "Android", { open(Settings.ACTION_SETTINGS) }),
        )
        val grid = c.col()
        tiles.chunked(6).forEach { rowT ->
            val r = c.row()
            rowT.forEach { (ic, t, f) ->
                val on = (t.startsWith("Som") || t.startsWith("Modo"))
                val tile = c.col(Gravity.CENTER).bg(round(if (on) alpha(acc, 0x40) else 0xFF1A1E25.toInt(), 18, if (on) acc else 0x1FFFFFFF, 1)).pad(6, 10)
                tile.addView(c.icon(ic, if (on) acc else white), lin(u(28), u(28)))
                tile.addView(c.label(t, 13, white, Fonts.medium, Gravity.CENTER).apply { maxLines = 1 }, lin(MATCH, WRAP, t = u(6)))
                tile.onTap { f(); close() }.pressable(0.95f)
                r.addView(tile, lin(0, u(84), 1f, l = u(5), r = u(5)))
            }
            grid.addView(r, lin(MATCH, WRAP, t = u(10)))
        }
        panel.addView(grid, lin(MATCH, WRAP, t = u(8)))
        panel.addView(View(c).bg(round(0x55FFFFFF, 4)), lin(u(70), u(6), t = u(14), b = u(4), g = Gravity.CENTER_HORIZONTAL))
        addView(panel, LayoutParams(MATCH, WRAP, Gravity.TOP))
    }

    /** Posição enquanto o dedo arrasta (0 = escondido, 1 = aberto). */
    fun follow(f: Float) {
        val ph = panel.height.takeIf { it > 0 } ?: u(420)
        panel.translationY = -ph * (1f - f.coerceIn(0f, 1f))
        dim.alpha = f.coerceIn(0f, 1f)
    }

    fun settle(open: Boolean) {
        val ph = (panel.height.takeIf { it > 0 } ?: u(420)).toFloat()
        dim.animate().alpha(if (open) 1f else 0f).setDuration(180).start()
        panel.animate().translationY(if (open) 0f else -ph).setDuration(200).withEndAction { if (!open) onClose() }.start()
    }

    fun close() = settle(false)

    // arrastar para cima fecha
    private var y0 = -1f
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> y0 = e.rawY
            MotionEvent.ACTION_MOVE -> if (y0 >= 0 && y0 - e.rawY > uf(30)) return true
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val ph = (panel.height.takeIf { it > 0 } ?: u(420)).toFloat()
        when (e.action) {
            MotionEvent.ACTION_MOVE -> if (y0 >= 0) follow(1f - ((y0 - e.rawY) / ph).coerceIn(0f, 1f))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { settle(y0 - e.rawY < ph * 0.3f); y0 = -1f }
        }
        return true
    }
}
