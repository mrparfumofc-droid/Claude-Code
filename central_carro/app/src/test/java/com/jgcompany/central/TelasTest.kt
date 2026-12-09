package com.jgcompany.central

import android.content.Context
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test

/** Fotografa cada tema numa central 1024x600 (gera PNG em app/src/test/snapshots). */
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

    /** Apps de mentira na barra, só para ver o espaço que ocupam. */
    private fun fakeApps() = listOf(0xFF33CCFF, 0xFF1DB954, 0xFFFF0000, 0xFF25D366, 0xFF4285F4, 0xFFFFB300)
        .mapIndexed { i, c -> AppInfo("App $i", "pkg$i", "cls", circle(c.toInt())) }

    private fun host(c: Context) = object : Host {
        override val ctx: Context = c
        override fun openSlot(s: Slot) {}
        override fun chooseSlot(s: Slot) {}
        override fun openDrawer() {}
        override fun openThemes() {}
        override fun openSettings() {}
        override fun askLocation() {}
        override fun askMedia() {}
        override fun launch(a: AppInfo) {}
        override fun dockApps(): List<AppInfo> = fakeApps()
        override fun slotApp(s: Slot): AppInfo? = null
    }

    private fun shot(t: Theme) {
        Prefs.init(paparazzi.context)
        Ui.init(w, h)
        paparazzi.snapshot(t.build(host(paparazzi.context)), "${t.id}_${w}x$h")
    }

    @Test fun cockpit() = shot(Cockpit)
    @Test fun neon() = shot(Neon)
    @Test fun minimal() = shot(Minimal)
    @Test fun luxo() = shot(Luxo)
    @Test fun cards() = shot(Cards)
    @Test fun hud() = shot(Hud)
    @Test fun dia() = shot(Dia)
}

/** Central larga (tela "esticada" de 10–12 polegadas). */
class TelasLargaTest : TelasTest() {
    override val w = 1920
    override val h = 720
}
