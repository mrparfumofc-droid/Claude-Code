package com.jgcompany.central

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

class MainActivity : Activity(), Host {
    companion object {
        /** A tela inicial, quando está na frente (o assistente usa para abrir gaveta, painel...). */
        var current: MainActivity? = null; private set
        /** A abertura do Sorento passa uma vez por vez que a central liga. */
        private var introDone = false
    }

    private var intro: IntroView? = null
    private var shade: QuickShade? = null
    private var pullY = -1f
    private var pulling = false

    private lateinit var root: FrameLayout
    private var drawer: AppDrawer? = null
    private var panel: CarPanel? = null
    private var askedMic = false
    private var builtRev = -1
    private var builtK = 0f
    private var lastW = 0
    private var lastH = 0

    override val ctx: Context get() = this

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            Apps.invalidate()
            build()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Rota.init()
        Screen.prepare(this)
        Tiles.cacheDir = java.io.File(cacheDir, "mapa")
        Tiles.trim()
        root = FrameLayout(this)
        setContentView(root)
        // O tamanho real da área só se sabe depois do primeiro layout (barras do sistema variam por central).
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = r - l; val h = b - t
            if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
                lastW = w; lastH = h
                Ui.init(w, h)
                if (Ui.k != builtK) root.post { build() }
            }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(pkgReceiver, f)
        build()
        extras(intent)
        if (Prefs.intro && !introDone) {
            introDone = true
            val iv = IntroView(this, Themes.byId(Prefs.theme).accent) { intro = null }
            intro = iv
            root.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
            root.post { iv.play() }
        }
    }

    // ───────── menu de cima (arrastar para baixo) ─────────

    private fun shadeH() = (shade?.panel?.height?.takeIf { it > 0 } ?: u(420)).toFloat()

    private fun openShade(): QuickShade {
        shade?.let { return it }
        val q = QuickShade(this, this, Themes.byId(Prefs.theme).accent) {
            shade?.let { root.removeView(it) }
            shade = null
            if (Prefs.rev != builtRev) root.postDelayed({ build() }, 60)
        }
        shade = q
        root.addView(q, FrameLayout.LayoutParams(MATCH, MATCH))
        q.follow(0f)
        return q
    }

    fun closeShade() { shade?.close() }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (shade == null || pulling) when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pulling = false
                pullY = if (e.y < uf(50) && drawer == null && panel == null && intro == null && !Voz.inActivity) e.y else -1f
            }
            MotionEvent.ACTION_MOVE -> if (pullY >= 0) {
                val dy = e.y - pullY
                if (!pulling && dy > uf(14)) {
                    pulling = true
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel); cancel.recycle()
                    openShade()
                }
                if (pulling) { shade?.follow(dy / shadeH()); return true }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    pulling = false
                    shade?.settle(e.y - pullY > shadeH() * 0.3f)
                    pullY = -1f
                    return true
                }
                pullY = -1f
            }
        }
        return super.dispatchTouchEvent(e)
    }

    override fun onDestroy() {
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        Screen.prepare(this)
        Speed.start(this)
        MediaHub.start(this)
        Eq.apply(this)
        Updater.verificar(this, false)
        if (Prefs.rev != builtRev) build()
        current = this
        kia()
    }

    /** Liga a escuta do "Kia" (pede o microfone uma vez e baixa a voz offline se faltar). */
    private fun kia() {
        if (!Prefs.wake) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (!askedMic) { askedMic = true; requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 9) }
            return
        }
        if (VoskModels.ready(this)) WakeService.start(this) else VoskModels.download(this)
    }

    fun voiceRoot(): FrameLayout = root

    fun refresh() { if (Prefs.rev != builtRev) root.postDelayed({ build() }, 160) }

    override fun onPause() {
        current = null
        if (Voz.inActivity) Voz.stop()
        Speed.stop()
        MediaHub.stop()
        super.onPause()
    }

    /** Apertar "Home" estando já na tela inicial fecha a gaveta. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (Voz.inActivity) Voz.stop()
        closeShade()
        closeDrawer()
        closePanel()
        extras(intent)
    }

    /** Pedidos do assistente quando ele estava por cima de outro app. */
    private fun extras(i: Intent?) {
        when (i?.getStringExtra("abrir")) {
            "gaveta" -> root.post { openDrawer() }
            "painel" -> root.post { openPanel() }
        }
        i?.getStringExtra("voz")?.let { said -> root.postDelayed({ Voz.start(this, said) }, 400) }
        i?.removeExtra("abrir"); i?.removeExtra("voz")
    }

    @Deprecated("Ainda é o jeito que funciona do Android 6 ao 14")
    override fun onBackPressed() {
        if (Voz.inActivity) { Voz.stop(); return }
        if (shade != null) { closeShade(); return }
        if (drawer != null) closeDrawer()
        if (panel != null) closePanel()
    }

    private fun build() {
        if (lastW > 0) Ui.init(lastW, lastH) else Screen.initUnits(this)
        builtK = Ui.k
        builtRev = Prefs.rev
        val wasOpen = drawer != null
        val panelOpen = panel != null
        root.removeAllViews()
        drawer = null; panel = null; shade = null; pulling = false
        root.addView(Themes.byId(Prefs.theme).build(this), FrameLayout.LayoutParams(MATCH, MATCH))
        intro?.let { root.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }
        if (wasOpen) openDrawer()
        if (panelOpen) openPanel()
    }

    // ───────── Host ─────────

    override fun openSlot(s: Slot) {
        val a = Apps.forSlot(this, s)
        when {
            a != null -> launch(a)
            Apps.genericSlot(this, s) -> {}
            else -> chooseSlot(s)
        }
    }

    override fun chooseSlot(s: Slot) {
        chooseApp(this, "App para ${s.title}") { Prefs.setSlot(s, it.key); build() }
    }

    override fun openDrawer() {
        if (drawer != null) return
        val d = AppDrawer(this, this, Apps.all(this)) { closeDrawer() }
        drawer = d
        d.alpha = 0f; d.translationY = uf(40)
        root.addView(d, FrameLayout.LayoutParams(MATCH, MATCH))
        d.animate().alpha(1f).translationY(0f).setDuration(180).start()
    }

    private fun closeDrawer() {
        val d = drawer ?: return
        drawer = null
        d.hideKeyboard()
        d.animate().alpha(0f).translationY(uf(30)).setDuration(140).withEndAction { root.removeView(d) }.start()
        if (Prefs.rev != builtRev) root.postDelayed({ build() }, 160)
    }

    override fun openPanel() {
        if (panel != null) return
        val p = CarPanel(this, Themes.byId(Prefs.theme).accent) { closePanel() }   // a cor segue o tema
        panel = p
        p.alpha = 0f; p.scaleX = 0.97f; p.scaleY = 0.97f
        root.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        p.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
    }

    private fun closePanel() {
        val p = panel ?: return
        panel = null
        p.animate().alpha(0f).setDuration(140).withEndAction { root.removeView(p) }.start()
    }

    override fun openFunc(f: Func) {
        if (f == Func.EQ && Prefs.fn(f) == null) { startActivity(Intent(this, EqActivity::class.java)); return }
        if (!Functions.open(this, f)) chooseFunc(f)
    }

    override fun chooseFunc(f: Func) {
        chooseApp(this, "App para ${f.title}") { Prefs.setFn(f, it.key); build() }
    }

    override fun openThemes() = startActivity(Intent(this, ThemesActivity::class.java))
    override fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    override fun askLocation() {
        if (Speed.permitted(this)) { Speed.start(this); return }
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 7)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7) Speed.start(this)
        if (requestCode == 8 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) openVoice()
        if (requestCode == 9 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) kia()
    }

    // ───────── Assistente de voz ─────────

    /** Botão de voz / pesquisa do volante abre o assistente. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == KeyEvent.KEYCODE_SEARCH || keyCode == KeyEvent.KEYCODE_ASSIST) {
            openVoice(); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun openVoice() {
        if (Voz.active) { Voz.stop(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 8); return
        }
        Voz.start(this)
    }

    override fun launch(a: AppInfo) = Apps.launch(this, a)
    override fun dockApps(): List<AppInfo> = Apps.dock(this)
    override fun slotApp(s: Slot): AppInfo? = Apps.forSlot(this, s)
}

/** Coisas de tela comuns às três telas do app. */
object Screen {
    fun initUnits(a: Activity) {
        val dm = a.resources.displayMetrics
        Ui.init(dm.widthPixels, dm.heightPixels)
    }

    @Suppress("DEPRECATION")
    fun prepare(a: Activity) {
        Prefs.init(a)
        initUnits(a)
        val w = a.window
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Prefs.hideStatus) {
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else {
            w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }
}
