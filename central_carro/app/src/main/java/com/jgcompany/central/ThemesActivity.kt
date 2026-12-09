package com.jgcompany.central

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** Escolha de tema com a miniatura de verdade de cada interface. */
class ThemesActivity : Activity(), Host {
    override val ctx: Context get() = this
    private val bg = 0xFF0B0D10.toInt()
    private val card = 0xFF171A1F.toInt()
    private val white = 0xFFF2F4F7.toInt()
    private val grey = 0xFF8A919C.toInt()
    private val accent = 0xFFFF8A00.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Screen.prepare(this)
        val dm = resources.displayMetrics
        val sw = dm.widthPixels; val sh = dm.heightPixels

        val page = col().bg(round(bg, 0)).pad(28, 20, 28, 0)
        val top = row()
        top.addView(icon(R.drawable.ic_back, white).pad(10).onTap { finish() }.pressable(0.88f), lin(u(52), u(52)))
        top.addView(label("Escolha a interface", 30, white, Fonts.medium), lin(0, WRAP, 1f, l = u(14)))
        top.addView(label("toque para aplicar", 16, grey), lin(WRAP, WRAP))
        page.addView(top, lin(MATCH, WRAP))

        val grid = col()
        val cols = 3
        val current = Prefs.theme
        Themes.all.chunked(cols).forEach { rowThemes ->
            val r = row(Gravity.TOP)
            rowThemes.forEachIndexed { i, t ->
                r.addView(themeCard(t, t.id == current, sw, sh), lin(0, WRAP, 1f, l = if (i > 0) u(18) else 0))
            }
            repeat(cols - rowThemes.size) { r.addView(space(), lin(0, 1, 1f, l = u(18))) }
            grid.addView(r, lin(MATCH, WRAP, t = u(18)))
        }
        val sc = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(grid); clipToPadding = false; setPadding(0, 0, 0, u(24)) }
        page.addView(sc, lin(MATCH, 0, 1f))
        setContentView(page)
    }

    private fun themeCard(t: Theme, selected: Boolean, sw: Int, sh: Int): View {
        val box = col().bg(round(card, 20, if (selected) accent else 0xFF262B33.toInt(), if (selected) 3 else 1)).pad(12)
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            background = round(0xFF000000.toInt(), 12)
            clipToOutline = true
        }
        val frame = FrameLayout(this)
        frame.addView(img, FrameLayout.LayoutParams(MATCH, MATCH))
        if (selected) {
            val badge = row(Gravity.CENTER).bg(round(accent, 14)).pad(10, 4)
            badge.addView(icon(R.drawable.ic_check, 0xFF111111.toInt()), lin(u(16), u(16)))
            badge.addView(label("Em uso", 13, 0xFF111111.toInt(), Fonts.bold), lin(WRAP, WRAP, l = u(4)))
            frame.addView(badge, fr(WRAP, WRAP, Gravity.TOP or Gravity.END, t = u(8), r = u(8)))
        }
        box.addView(frame, lin(MATCH, WRAP))
        box.addView(label(t.name, 21, white, Fonts.medium), lin(MATCH, WRAP, t = u(12)))
        box.addView(label(t.desc, 14, grey), lin(MATCH, WRAP, t = u(4)))
        box.setOnClickListener {
            Prefs.theme = t.id
            finish()
        }
        box.pressable(0.97f)

        // miniatura: monta o tema no tamanho real da tela e fotografa
        frame.post {
            val w = frame.width
            if (w <= 0) return@post
            val hh = (w.toFloat() * sh / sw).toInt()
            frame.layoutParams = (frame.layoutParams as LinearLayout.LayoutParams).apply { height = hh }
            img.setImageBitmap(snapshot(t, sw, sh, w.toFloat() / sw))
        }
        return box
    }

    private fun snapshot(t: Theme, w: Int, h: Int, scale: Float): Bitmap? = try {
        Ui.init(w, h)
        val v = t.build(this)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(scale, scale)
        v.draw(cv)
        bmp
    } catch (e: Exception) {
        null
    }

    // A miniatura não reage a toques; o Host só precisa existir.
    override fun openSlot(s: Slot) {}
    override fun chooseSlot(s: Slot) {}
    override fun openDrawer() {}
    override fun openThemes() {}
    override fun openSettings() {}
    override fun askLocation() {}
    override fun askMedia() {}
    override fun launch(a: AppInfo) {}
    override fun dockApps(): List<AppInfo> = Apps.dock(this)
    override fun slotApp(s: Slot): AppInfo? = Apps.forSlot(this, s)
}
