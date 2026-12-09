package com.jgcompany.central

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.widget.FrameLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test

/**
 * Prévia no PC: desenha as telas com o código real do app (gera PNG em app/src/test/snapshots/images).
 * "uso" = carro a 87 km/h, música tocando, apps na barra. "vazio" = primeira vez, sem permissões.
 */
open class TelasTest {
    open val w = 1024
    open val h = 600

    @get:Rule
    val paparazzi by lazy {
        Paparazzi(
            deviceConfig = DeviceConfig(
                screenWidth = w, screenHeight = h, xdpi = 160, ydpi = 160,
                density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
            ),
            theme = "android:Theme.DeviceDefault.NoActionBar",
            maxPercentDifference = 100.0,
        )
    }

    private val ctx: Context get() = paparazzi.context

    /** Ícone de mentira: quadrado arredondado colorido com a inicial do app. */
    private fun fakeIcon(color: Long, letter: String): BitmapDrawable {
        val s = 192
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color.toInt()
        c.drawRoundRect(RectF(8f, 8f, s - 8f, s - 8f), 44f, 44f, p)
        p.color = 0xFFFFFFFF.toInt(); p.textSize = 96f; p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        c.drawText(letter, s / 2f, s / 2f + 34f, p)
        return BitmapDrawable(ctx.resources, b)
    }

    private val apps by lazy {
        listOf(
            Triple("Waze", 0xFF33CCFF, "W"), Triple("Spotify", 0xFF1DB954, "S"), Triple("YouTube", 0xFFE53935, "Y"),
            Triple("WhatsApp", 0xFF25D366, "W"), Triple("Maps", 0xFF4285F4, "M"), Triple("Rádio FM", 0xFFFF9800, "R"),
            Triple("Bluetooth", 0xFF1565C0, "B"), Triple("Chrome", 0xFFFBC02D, "C"), Triple("Play Store", 0xFF00897B, "P"),
            Triple("Configurações", 0xFF607D8B, "C"), Triple("Galeria", 0xFFAB47BC, "G"), Triple("Netflix", 0xFFB71C1C, "N"),
            Triple("Deezer", 0xFF7E57C2, "D"), Triple("Câmera de ré", 0xFF455A64, "C"), Triple("Arquivos", 0xFF8D6E63, "A"),
            Triple("Uber Driver", 0xFF212121, "U"), Triple("99", 0xFFFFCA28, "9"), Triple("Calculadora", 0xFF546E7A, "C"),
        ).mapIndexed { i, (n, c, l) -> AppInfo(n, "pkg$i", "cls", fakeIcon(c, l)) }
    }

    private fun slotApp(s: Slot): AppInfo? = when (s) {
        Slot.NAV -> apps[0]; Slot.MUSIC -> apps[1]; Slot.VIDEO -> apps[2]; Slot.PHONE -> apps[6]; Slot.RADIO -> apps[5]
    }

    private fun host(withApps: Boolean) = object : Host {
        override val ctx: Context = this@TelasTest.ctx
        override fun openSlot(s: Slot) {}
        override fun chooseSlot(s: Slot) {}
        override fun openDrawer() {}
        override fun openThemes() {}
        override fun openSettings() {}
        override fun askLocation() {}
        override fun launch(a: AppInfo) {}
        override fun dockApps(): List<AppInfo> = if (withApps) listOf(apps[0], apps[1], apps[2], apps[3], apps[4], apps[5]) else emptyList()
        override fun slotApp(s: Slot): AppInfo? = if (withApps) this@TelasTest.slotApp(s) else null
    }

    /** Capa de álbum de mentira (degradê com um círculo). */
    private fun cover(): Bitmap {
        val s = 300
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), 0xFFFF5F6D.toInt(), 0xFF3A1C71.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p)
        p.shader = null; p.color = 0x55FFFFFF
        c.drawCircle(s * 0.62f, s * 0.42f, s * 0.26f, p)
        p.color = 0x33000000
        c.drawCircle(s * 0.3f, s * 0.75f, s * 0.18f, p)
        return b
    }

    private fun emUso() {
        Speed.demo(87f, 40f)
        MediaHub.demo(true)
    }

    private fun vazio() {
        Speed.demoReset()
        MediaHub.demoReset()
    }

    private fun shot(t: Theme, estado: String) {
        Prefs.init(ctx)
        Ui.init(w, h)
        if (estado == "uso") emUso() else vazio()
        paparazzi.snapshot(t.build(host(estado == "uso")), "${t.id}_${estado}_${w}x$h")
    }

    @Test fun cockpit() = shot(Cockpit, "uso")
    @Test fun neon() = shot(Neon, "uso")
    @Test fun minimal() = shot(Minimal, "uso")
    @Test fun luxo() = shot(Luxo, "uso")
    @Test fun cards() = shot(Cards, "uso")
    @Test fun hud() = shot(Hud, "uso")
    @Test fun dia() = shot(Dia, "uso")

    @Test fun cockpitVazio() = shot(Cockpit, "vazio")
    @Test fun cardsVazio() = shot(Cards, "vazio")

    /** Gaveta de apps aberta por cima do tema. */
    @Test fun gaveta() {
        Prefs.init(ctx)
        Ui.init(w, h)
        emUso()
        val hh = host(true)
        val root = FrameLayout(ctx)
        root.addView(Neon.build(hh))
        root.addView(AppDrawer(ctx, hh, apps) {})
        paparazzi.snapshot(root, "gaveta_${w}x$h")
    }
}

/** Central larga (tela "esticada" de 10–12 polegadas). */
class TelasLargaTest : TelasTest() {
    override val w = 1920
    override val h = 720
}
