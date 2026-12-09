package com.jgcompany.central

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout

/** Quem ouve uma frase: o reconhecedor do Google ou o Vosk offline. */
interface Ear {
    fun start()
    fun stop()
}

/**
 * Uma conversa por voz por vez. Começa no microfone, no botão do volante ou dizendo "Kia".
 * Depois de cada resposta volta a ouvir; 1 minuto sem falar (ou "tchau") encerra, e aí é só
 * chamar "Kia" de novo. A memória da conversa (Gemini) continua guardada.
 */
object Voz {
    const val SILENCIO_MS = 60_000L
    private var s: Sessao? = null
    private val main = Handler(Looper.getMainLooper())

    val active get() = s != null
    /** A conversa está desenhada dentro da tela inicial (sem permissão de ficar por cima dos apps). */
    val inActivity get() = s?.inActivity == true

    fun canOverlay(c: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)

    fun start(c: Context, first: String? = null) {
        if (s != null) return
        WakeService.pause()
        val ses = Sessao(c.applicationContext)
        if (!ses.show()) { WakeService.resume(); return }
        s = ses
        ses.begin(first?.takeIf { it.isNotBlank() })
    }

    /** O serviço ouviu "Kia" (e talvez o pedido junto). */
    fun wake(c: Context, said: String) {
        if (s != null) return
        if (MainActivity.current == null && !canOverlay(c)) {
            // sem a permissão de ficar por cima: traz a tela inicial com o pedido
            try {
                c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("voz", said))
            } catch (_: Exception) {}
            main.postDelayed({ if (s == null) WakeService.resume() }, 4000)
            return
        }
        start(c, said)
    }

    fun stop() { s?.close() }

    internal fun ended(x: Sessao) {
        if (s !== x) return
        s = null
        WakeService.resume()
        MainActivity.current?.refresh()
    }
}

class Sessao(private val app: Context) {
    private val h = AppHost(app)
    private val main = Handler(Looper.getMainLooper())
    var inActivity = false; private set
    private var v: VoiceOverlay? = null
    private var wm: WindowManager? = null
    private var ear: Ear? = null
    private var conversando = Prefs.conversa
    private var last = SystemClock.elapsedRealtime()
    private var started = 0L
    private var closed = false

    /** Mostra a bolinha: por cima de qualquer app se puder, senão dentro da tela inicial. */
    fun show(): Boolean {
        val acc = Themes.byId(Prefs.theme).accent
        val act = MainActivity.current
        if (Voz.canOverlay(app)) {
            if (act == null) app.resources.displayMetrics.let { Ui.init(it.widthPixels, it.heightPixels) }
            val view = VoiceOverlay(app, acc, compact = true) { Voz.stop() }
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(
                u(720), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = u(18) }
            val w = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            try {
                w.addView(view, lp)
                v = view; wm = w
                view.alpha = 0f; view.animate().alpha(1f).setDuration(160).start()
                return true
            } catch (_: Exception) {}
        }
        if (act == null) return false
        val view = VoiceOverlay(act, acc) { Voz.stop() }
        view.alpha = 0f
        act.voiceRoot().addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        view.animate().alpha(1f).setDuration(160).start()
        v = view; inActivity = true
        return true
    }

    fun begin(first: String?) { if (first != null) { v?.heard(first); answer(first) } else listen() }

    private fun now() = SystemClock.elapsedRealtime()

    private fun listen() {
        val vv = v ?: return
        if (closed) return
        vv.listening()
        val e: Ear = when {
            SpeechRecognizer.isRecognitionAvailable(app) -> Ouvido(app, vv) { heard(it) }
            VoskModels.ready(app) -> VoskOuvido(app, vv) { heard(it) }
            else -> { speak(null, "A central não tem reconhecimento de voz. Instale o app Google.", false); return }
        }
        ear = e; started = now()
        e.start()
    }

    private fun heard(t: String?) {
        ear = null
        if (closed) return
        if (t.isNullOrBlank()) {
            if (conversando && now() - last < Voz.SILENCIO_MS) {
                // ninguém falou ainda: continua ouvindo até completar 1 minuto
                val quick = now() - started < 1500
                main.postDelayed({ if (!closed && ear == null) listen() }, if (quick) 1500 else 150)
            } else if (conversando) close()
            else { v?.result(null, "Não ouvi nada."); closeLater(1800) }
            return
        }
        last = now()
        answer(t)
    }

    private fun answer(text: String) {
        val vv = v ?: return
        val n = VoiceCmd.norm(text)
        if (n in setOf("tchau", "obrigado", "obrigada", "valeu", "encerrar", "encerra", "pode parar", "so isso", "era so isso", "ate mais", "kia tchau", "tchau kia")) {
            vv.result(text, "Até mais."); Fala.say(app, "Até mais."); closeLater(1300); return
        }
        if (n.contains("esquece") && n.contains("conversa") || n == "nova conversa") {
            Gemini.forget(app); speak(text, "Pronto, comecei uma conversa nova.", conversando); return
        }
        val cmd = VoiceCmd.parse(text) ?: Cmd.Home
        if (cmd == Cmd.Home) { h.goHome(); close(); return }
        if (cmd is Cmd.Online) {
            if (!Gemini.ready()) {
                speak(text, "Para responder perguntas eu preciso da chave do Gemini. Abri o campo em Ajustes: cole a chave e toque em Salvar.", false)
                try { app.startActivity(Intent(app, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("chave", true)) } catch (_: Exception) {}
                return
            }
            vv.heard(text); vv.thinking("Pensando…")
            Gemini.ask(h, text) { r ->
                if (closed) return@ask
                if (r.endConversation) conversando = false
                speak(text, r.text, conversando)
            }
            return
        }
        speak(text, Voice.run(h, cmd), conversando)
    }

    /** Mostra e fala a resposta; na conversa volta a ouvir, senão fecha. */
    private fun speak(heard: String?, reply: String, again: Boolean) {
        val vv = v ?: return
        vv.result(heard, reply)
        if (!again) { Fala.say(app, reply); closeLater(if (reply.length > 60) 6000 else 2500); return }
        Fala.say(app, reply) { if (!closed) { last = now(); listen() } }
    }

    private fun closeLater(ms: Long) { main.postDelayed({ close() }, ms) }

    fun close() {
        if (closed) return
        closed = true
        ear?.stop(); ear = null
        Fala.stop()
        val vv = v
        v = null
        if (vv != null) {
            val w = wm
            vv.animate().alpha(0f).setDuration(140).withEndAction {
                try { if (w != null) w.removeView(vv) else (vv.parent as? FrameLayout)?.removeView(vv) } catch (_: Exception) {}
            }.start()
        }
        Voz.ended(this)
    }
}

/**
 * O assistente agindo de fora da tela inicial (por cima do Waze, por exemplo): se a tela inicial
 * está aberta usa ela; senão abre os apps direto.
 */
class AppHost(private val app: Context) : Host {
    private val a get() = MainActivity.current
    override val ctx: Context get() = a ?: app

    private fun start(i: Intent) { try { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    private fun home(what: String) = start(Intent(app, MainActivity::class.java).putExtra("abrir", what))
    fun goHome() { if (a == null) start(Intent(app, MainActivity::class.java)) }

    override fun openSlot(s: Slot) {
        val m = a
        if (m != null) { m.openSlot(s); return }
        val x = Apps.forSlot(app, s)
        if (x != null) Apps.launch(app, x) else Apps.genericSlot(app, s)
    }
    override fun chooseSlot(s: Slot) { a?.chooseSlot(s) }
    override fun openDrawer() { a?.openDrawer() ?: home("gaveta") }
    override fun openPanel() { a?.openPanel() ?: home("painel") }
    override fun openThemes() = start(Intent(app, ThemesActivity::class.java))
    override fun openSettings() = start(Intent(app, SettingsActivity::class.java))
    override fun askLocation() {}
    override fun launch(a: AppInfo) = Apps.launch(app, a)
    override fun dockApps(): List<AppInfo> = Apps.dock(app)
    override fun slotApp(s: Slot): AppInfo? = Apps.forSlot(app, s)
    override fun openFunc(f: Func) {
        val m = a
        when {
            m != null -> m.openFunc(f)
            f == Func.EQ && Prefs.fn(f) == null -> start(Intent(app, EqActivity::class.java))
            else -> Functions.open(app, f)
        }
    }
    override fun chooseFunc(f: Func) { a?.chooseFunc(f) }
}
