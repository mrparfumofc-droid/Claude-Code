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
            Triple("Equalizador", 0xFF5E35B1, "E"), Triple("Ajustes do carro", 0xFF37474F, "A"), Triple("DVR", 0xFF263238, "D"),
            Triple("ZLink", 0xFF0277BD, "Z"), Triple("Música", 0xFFD81B60, "M"), Triple("Vídeo", 0xFF6D4C41, "V"),
            Triple("Ar-condicionado", 0xFF00838F, "A"), Triple("Teclas do volante", 0xFF424242, "T"),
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

    /** Foto de exemplo para o tema Foto: estrada ao pôr do sol desenhada. */
    private fun paisagem(): Bitmap {
        val W = 1600; val H = 960
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, H * 0.62f, intArrayOf(0xFF1B2A4A.toInt(), 0xFF6B3F69.toInt(), 0xFFF28C52.toInt(), 0xFFFFC37A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null; p.color = 0xFFFFE2A8.toInt()
        c.drawCircle(W * 0.68f, H * 0.56f, 70f, p)
        fun serra(base: Float, amp: Float, cor: Int, fase: Float) {
            val path = android.graphics.Path(); path.moveTo(0f, H.toFloat())
            var x = 0f
            while (x <= W) { path.lineTo(x, base - amp * (0.5f + 0.5f * kotlin.math.sin(x / 140f + fase) * kotlin.math.cos(x / 310f))); x += 20f }
            path.lineTo(W.toFloat(), H.toFloat()); path.close(); p.color = cor; c.drawPath(path, p)
        }
        serra(H * 0.6f, 160f, 0xFF5A3558.toInt(), 0f)
        serra(H * 0.66f, 110f, 0xFF3A2440.toInt(), 2f)
        p.color = 0xFF1A1220.toInt(); c.drawRect(0f, H * 0.66f, W.toFloat(), H.toFloat(), p)
        val road = android.graphics.Path()
        road.moveTo(W * 0.66f, H * 0.66f); road.lineTo(W * 0.70f, H * 0.66f); road.lineTo(W * 1.05f, H.toFloat()); road.lineTo(W * 0.25f, H.toFloat()); road.close()
        p.color = 0xFF2B2430.toInt(); c.drawPath(road, p)
        p.color = 0xFFFFD27A.toInt(); p.strokeWidth = 6f
        var t = 0.05f
        while (t < 1f) { val y = H * 0.66f + (H * 0.34f) * t; val x = W * 0.68f - W * 0.03f * t; c.drawLine(x, y, x - 4f * t, y + 28f * t, p); t += 0.14f }
        return b
    }

    /** Logo de exemplo (no app, o usuário escolhe a imagem do símbolo do carro em Ajustes). */
    private fun logoExemplo(): Bitmap {
        val b = Bitmap.createBitmap(360, 100, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFFFFF.toInt(); p.textSize = 86f; p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif", Typeface.BOLD); p.letterSpacing = 0.12f
        c.drawText("KIA", 180f, 82f, p)
        return b
    }

    private fun emUso() {
        Speed.demo(87f, 40f)
        MediaHub.demo(true)
        Weather.demo(27, 1)
        Photos.demoBg = paisagem()
        Photos.demoLogo = null   // sem logo escolhido: aparece o emblema da Kia desenhado pelo app
        Functions.demoApps = apps
        Prefs.demoAccent = null
        // baixa (ou lê do disco) os pedaços do mapa em volta do carro, para o mapa sair pronto na foto
        Tiles.cacheDir = java.io.File("D:/android-tools/tmp/mapa-previa")
        val z = 16
        val tx = Tiles.tileX(Speed.lon, z).toInt(); val ty = Tiles.tileY(Speed.lat, z).toInt()
        Tiles.preloadSync("osm", z, tx - 9, tx + 9, ty - 7, ty + 7)
    }

    private fun vazio() {
        Speed.demoReset()
        MediaHub.demoReset()
        Photos.demoBg = null; Photos.demoLogo = null
    }

    private fun shot(t: Theme, estado: String) {
        Anim.off = true
        Prefs.init(ctx)
        Ui.init(w, h)
        if (estado == "vazio") vazio() else { emUso(); Trip.demo(12.4, 35); Vol.demo = 0.45f }
        paparazzi.snapshot(t.build(host(estado != "vazio")), "${t.id}_${estado}_${w}x$h")
    }

    @Test fun executivo() = shot(Executivo, "uso")
    @Test fun executivoPainel() = shot(ExecutivoPainel, "uso")
    @Test fun sorento() = shot(Sorento, "uso")
    @Test fun gt() = shot(GranTurismo, "uso")
    @Test fun panorama() = shot(Panorama, "uso")
    @Test fun widgets() = shot(Widgets, "uso")
    @Test fun foto() = shot(Foto, "uso")
    @Test fun cockpit() = shot(Cockpit, "uso")
    @Test fun neon() = shot(Neon, "uso")
    @Test fun minimal() = shot(Minimal, "uso")
    @Test fun luxo() = shot(Luxo, "uso")
    @Test fun cards() = shot(Cards, "uso")
    @Test fun hud() = shot(Hud, "uso")
    @Test fun dia() = shot(Dia, "uso")

    /** Rota traçada no mapa do fundo (caminho real do OSRM, buscado na hora do teste). */
    @Test fun rota() {
        Anim.off = true; Prefs.init(ctx); Ui.init(w, h)
        emUso(); Speed.demo(52f, 200f)
        val u = "https://router.project-osrm.org/route/v1/driving/-46.6559,-23.5614;-46.6576,-23.5874?overview=full&geometries=geojson"
        val r = org.json.JSONObject(java.net.URL(u).openStream().bufferedReader().readText()).getJSONArray("routes").getJSONObject(0)
        val c = r.getJSONObject("geometry").getJSONArray("coordinates")
        val pts = DoubleArray(c.length() * 2)
        for (i in 0 until c.length()) { val p = c.getJSONArray(i); pts[i * 2] = p.getDouble(1); pts[i * 2 + 1] = p.getDouble(0) }
        Rota.demo(Rota.Dest("Parque Ibirapuera", -23.5874, -46.6576), pts, r.getDouble("distance") / 1000.0, (r.getDouble("duration") / 60).toInt())
        try { paparazzi.snapshot(Executivo.build(host(true)), "rota_${w}x$h") } finally { Rota.demo(null, DoubleArray(0), 0.0, 0) }
    }

    @Test fun liveCockpit() = shot(LiveCockpit, "uso")
    @Test fun technology() = shot(Technology, "uso")
    @Test fun comfort() = shot(Comfort, "uso")
    @Test fun track() = shot(Track, "uso")
    @Test fun classico() = shot(Classico, "uso")
    @Test fun nostalgia() = shot(Nostalgia, "uso")
    @Test fun performance() = shot(Performance, "uso")
    @Test fun azulNoturno() = shot(AzulNoturno, "uso")
    @Test fun virtualCockpit() = shot(VirtualCockpit, "uso")
    @Test fun grade() = shot(Grade, "uso")
    @Test fun showroom() = shot(Showroom, "uso")
    @Test fun estrada() = shot(Estrada, "uso")
    @Test fun msport() { Prefs.demoMode = 2; shot(MSport, "uso"); Prefs.demoMode = null }
    @Test fun ambiente() { Prefs.demoMode = 0; shot(Ambiente, "uso"); Prefs.demoMode = null }

    /** Menu de cima, aberto. */
    @Test fun menuDeCima() {
        Anim.off = true; Prefs.init(ctx); Ui.init(w, h); emUso()
        val hh = host(true)
        val root = FrameLayout(ctx)
        root.addView(Showroom.build(hh))
        root.addView(QuickShade(ctx, hh, 0xFF4FA3FF.toInt()) {})
        paparazzi.snapshot(root, "menu_de_cima_${w}x$h")
    }

    /** Abertura: o Sorento chegando. */
    @Test fun abertura() {
        Anim.off = true; Prefs.init(ctx); Ui.init(w, h)
        val iv = IntroView(ctx, 0xFFE53945.toInt()) {}
        for (i in 0 until iv.childCount) { iv.getChildAt(i).alpha = 1f; iv.getChildAt(i).translationX = 0f }
        paparazzi.snapshot(iv, "abertura_${w}x$h")
    }

    @Test fun cockpitVazio() = shot(Cockpit, "vazio")
    @Test fun cardsVazio() = shot(Cards, "vazio")

    /** Executivo com outra cor escolhida em Ajustes. */
    @Test fun executivoVerde() {
        Prefs.init(ctx); Ui.init(w, h); emUso()
        Prefs.demoAccent = 0xFF3DDC84.toInt()
        paparazzi.snapshot(Executivo.build(host(true)), "executivo_verde_${w}x$h")
        Prefs.demoAccent = null
    }

    /** Painel do carro: as funções da central com o visual do launcher. */
    @Test fun painel() {
        Prefs.init(ctx); Ui.init(w, h); emUso()
        val hh = host(true)
        val root = FrameLayout(ctx)
        root.addView(Executivo.build(hh))
        root.addView(CarPanel(hh, Executivo.accent) {})
        paparazzi.snapshot(root, "painel_${w}x$h")
    }

    /** Assistente de voz aberto por cima do tema, já com a resposta. */
    @Test fun voz() {
        Prefs.init(ctx); Ui.init(w, h); emUso()
        val root = FrameLayout(ctx)
        root.addView(Executivo.build(host(true)))
        root.addView(VoiceOverlay(ctx, Executivo.accent) {}.apply { result("me leva para o Shopping Iguatemi", "Indo para o Shopping Iguatemi.") })
        paparazzi.snapshot(root, "voz_${w}x$h")
    }

    /** Assistente chamado com "Kia" por cima de outro app: só o cartão embaixo. */
    @Test fun vozCompacta() {
        Prefs.init(ctx); Ui.init(w, h); emUso()
        val root = FrameLayout(ctx)
        root.addView(Sorento.build(host(true)))
        root.addView(VoiceOverlay(ctx, Sorento.accent, compact = true) {}.apply { result("qual a previsão do tempo em Ijuí amanhã", "Amanhã em Ijuí: sol entre nuvens, mínima de 17 e máxima de 29 graus.") },
            FrameLayout.LayoutParams(u(720), FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply { bottomMargin = u(18) })
        paparazzi.snapshot(root, "voz_compacta_${w}x$h")
    }

    /** Tema Modular, como vem e montado de outro jeito (fundo na cor do tema e fonte Montserrat). */
    @Test fun modular() = shot(Modular, "uso")
    @Test fun modularMontado() {
        Prefs.demoTint = true; Prefs.demoFont = "montserrat"
        Prefs.demoLayout = "A:CAR,B:MAP,C:FUNCS,D:SPEED,E:CLOCK,F:GPS"
        try { shot(Modular, "montado") } finally { Prefs.demoTint = null; Prefs.demoFont = null; Prefs.demoLayout = null; Fonts.family = "padrao" }
    }

    @Test fun equalizador() {
        Prefs.init(ctx); Ui.init(w, h); emUso()
        Eq.demo = true
        paparazzi.snapshot(eqScreen(ctx, Executivo.accent, {}, {}) {}, "eq_${w}x$h")
    }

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

/** Central de 11 polegadas (2000×1200, a mais comum nesse tamanho). */
class TelasOnzeTest : TelasTest() {
    override val w = 2000
    override val h = 1200
}
