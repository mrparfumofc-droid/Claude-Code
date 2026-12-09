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
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

class MainActivity : Activity(), Host {
    private lateinit var root: FrameLayout
    private var drawer: AppDrawer? = null
    private var panel: CarPanel? = null
    private var voice: VoiceOverlay? = null
    private var ouvido: Ouvido? = null
    /** Conversa por voz em andamento: depois de cada resposta, volta a ouvir. */
    private var conversando = false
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
    }

    override fun onPause() {
        closeVoice()
        Speed.stop()
        MediaHub.stop()
        super.onPause()
    }

    /** Apertar "Home" estando já na tela inicial fecha a gaveta. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeVoice()
        closeDrawer()
        closePanel()
    }

    @Deprecated("Ainda é o jeito que funciona do Android 6 ao 14")
    override fun onBackPressed() {
        if (voice != null) { closeVoice(); return }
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
        drawer = null; panel = null
        root.addView(Themes.byId(Prefs.theme).build(this), FrameLayout.LayoutParams(MATCH, MATCH))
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
        if (voice != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 8); return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            // sem serviço de voz embutido: usa a tela de voz do Google, se houver
            try { startActivityForResult(Ouvido.intent(), 41) } catch (_: Exception) {
                showVoice().result(null, "A central não tem reconhecimento de voz. Instale o app Google.")
                closeVoiceLater(4000)
            }
            return
        }
        showVoice()
        listen()
    }

    private fun listen() {
        val v = voice ?: return
        v.listening()
        val o = Ouvido(this, v) { text -> answer(text) }
        ouvido = o
        o.start()
    }

    private fun showVoice(): VoiceOverlay {
        voice?.let { return it }
        val v = VoiceOverlay(this, Themes.byId(Prefs.theme).accent) { closeVoice() }
        voice = v
        v.alpha = 0f
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        v.animate().alpha(1f).setDuration(160).start()
        return v
    }

    private fun answer(text: String?) {
        val v = voice ?: showVoice()
        if (text.isNullOrBlank()) {
            if (conversando) { closeVoice(); return }
            v.result(null, "Não ouvi nada."); closeVoiceLater(1800); return
        }
        val n = VoiceCmd.norm(text)
        if (n in setOf("tchau", "obrigado", "obrigada", "valeu", "encerrar", "encerra", "pode parar", "so isso", "era so isso", "ate mais")) {
            v.result(text, "Até mais."); Fala.say(this, "Até mais."); closeVoiceLater(1200); return
        }
        if (n.contains("esquece") && n.contains("conversa") || n == "nova conversa") {
            Gemini.forget(this); speakAndGo(v, text, "Pronto, comecei uma conversa nova.", true); return
        }
        val cmd = VoiceCmd.parse(text) ?: Cmd.Home
        if (cmd == Cmd.Home) { closeVoice(); return }
        if (cmd is Cmd.Online && Gemini.ready()) {
            v.heard(text); v.thinking("Pensando…")
            Gemini.ask(this, text) { r ->
                if (voice !== v) return@ask
                conversando = Prefs.conversa && !r.endConversation
                speakAndGo(v, text, r.text, conversando)
            }
            return
        }
        speakAndGo(v, text, Voice.run(this, cmd), conversando)
    }

    /** Mostra e fala a resposta; numa conversa volta a ouvir, senão fecha. */
    private fun speakAndGo(v: VoiceOverlay, heard: String, reply: String, again: Boolean) {
        v.result(heard, reply)
        if (!again) { Fala.say(this, reply); closeVoiceLater(if (reply.length > 60) 5000 else 2200); return }
        Fala.say(this, reply) { if (voice === v) listen() }
    }

    private fun closeVoiceLater(ms: Long) {
        val v = voice ?: return
        root.postDelayed({ if (voice === v) closeVoice() }, ms)
    }

    private fun closeVoice() {
        ouvido?.stop(); ouvido = null
        conversando = false
        Fala.stop()
        val v = voice ?: return
        voice = null
        v.animate().alpha(0f).setDuration(140).withEndAction { root.removeView(v) }.start()
        if (Prefs.rev != builtRev) root.postDelayed({ build() }, 160)
    }

    @Deprecated("Jeito que funciona do Android 6 ao 14")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (t == null) return
            showVoice(); answer(t)
        }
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
