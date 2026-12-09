package com.jgcompany.central

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Assistente de voz. Os comandos do carro (música, volume, cor, tema, rota, abrir apps) são
 * entendidos aqui mesmo, sem internet e sem custo. O que não for comando do carro vai para o
 * modo online ([Online]).
 */
sealed class Cmd {
    object Next : Cmd()
    object Prev : Cmd()
    object Pause : Cmd()
    object Play : Cmd()
    object VolUp : Cmd()
    object VolDown : Cmd()
    object Mute : Cmd()
    object Time : Cmd()
    object SpeedQ : Cmd()
    object Climate : Cmd()
    object Panel : Cmd()
    object Drawer : Cmd()
    object ThemesList : Cmd()
    object Home : Cmd()
    object RouteOff : Cmd()
    data class Color(val name: String, val color: Int?) : Cmd()
    data class SetTheme(val id: String, val name: String) : Cmd()
    data class EqPreset(val name: String) : Cmd()
    data class Nav(val dest: String) : Cmd()
    data class Open(val what: String) : Cmd()
    data class PlaySearch(val query: String) : Cmd()
    data class Online(val text: String) : Cmd()
    /** Brilho: soma [delta] ou põe em [value] (0–100). */
    data class Bright(val delta: Int?, val value: Int?) : Cmd()
    data class VolSet(val pct: Int) : Cmd()
    data class Mode(val mode: Int) : Cmd()
}

object VoiceCmd {
    fun norm(s: String): String = Normalizer.normalize(s.lowercase(BR), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun has(n: String, vararg ps: String) = ps.any { " $n ".contains(" $it ") }

    /** Nomes falados de cada cor (a primeira que bater vale; as compostas vêm antes). */
    private val colorWords: List<Pair<String, String>> = listOf(
        "azul claro" to "Gelo", "azul gelo" to "Gelo", "verde limao" to "Lima", "verde lima" to "Lima",
        "gelo" to "Gelo", "celeste" to "Gelo", "turquesa" to "Turquesa", "ciano" to "Turquesa",
        "azul" to "Azul", "verde" to "Verde", "lima" to "Lima", "champanhe" to "Champanhe", "dourado" to "Champanhe",
        "dourada" to "Champanhe", "ouro" to "Champanhe", "ambar" to "Âmbar", "amarelo" to "Âmbar", "amarela" to "Âmbar",
        "laranja" to "Laranja", "vermelho" to "Vermelho", "vermelha" to "Vermelho", "rosa" to "Rosa", "pink" to "Rosa",
        "roxo" to "Roxo", "roxa" to "Roxo", "violeta" to "Roxo", "lilas" to "Lilás", "prata" to "Prata", "cinza" to "Prata",
        "prateado" to "Prata", "branco" to "Branco", "branca" to "Branco",
    )

    private fun findColor(n: String): Pair<String, Int?>? {
        if (has(n, "padrao", "original", "de fabrica")) return "original" to null
        val w = colorWords.firstOrNull { has(n, it.first) } ?: return null
        return w.second to Themes.palette.first { it.first == w.second }.second
    }

    private fun findTheme(n: String): Theme? =
        Themes.all.sortedByDescending { it.name.length }.firstOrNull { has(n, norm(it.name)) }

    private val navRx = Regex("^(?:me leva|me leve|leva me|leve me|navegar|navega|navegue|rota|tracar rota|traca rota|ir|vamos|quero ir|como chego|como chegar|bora)(?: para| pra| pro| ate| ao| a| na| no| em)? (.+)$")
    private val openRx = Regex("^(?:abre|abrir|abra|abri|liga|ligar|entra|entrar|mostra|mostrar|vai|ir|coloca|bota)(?: no| na| o| a| os| as| para o| para a| pro| pra| para)? (.+)$")
    private val playRx = Regex("^(?:toca|tocar|toque|coloca|bota|quero ouvir|poe|solta)(?: a| o| uma| um| as| os| no| na)? (.+)$")

    /** Erros comuns do reconhecimento offline e o "Kia" dito no começo. */
    fun fix(raw: String): String = raw.trim()
        .replace(Regex("""^(ei |hey |oi )?kia[,.!]?\s*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\ba baixa\b""", RegexOption.IGNORE_CASE), "abaixa")
        .replace(Regex("""^abril\b""", RegexOption.IGNORE_CASE), "abre")
        .replace(Regex("""^a bre\b""", RegexOption.IGNORE_CASE), "abre")

    fun parse(text: String): Cmd? {
        val raw = fix(text)
        val n = norm(raw)
        if (n.isEmpty()) return null

        if (has(n, "rota", "navegacao") && has(n, "cancela", "cancelar", "cancele", "para", "parar", "pare", "tira", "tirar", "apaga", "apagar", "encerra", "encerrar", "desliga", "limpa", "remove"))
            return Cmd.RouteOff

        navRx.find(n)?.let { m ->
            val dest = m.groupValues[1]
            if (!has(dest, "musica", "faixa", "proxima", "anterior", "inicio", "tela inicial")) {
                // devolve o destino como foi falado (com acentos), tirando as palavras do comando
                val drop = n.split(" ").size - dest.split(" ").size
                val falado = raw.trim().split(Regex("\\s+")).drop(drop).joinToString(" ").ifBlank { dest }
                return Cmd.Nav(falado.replace(Regex("^(o|a|os|as)\\s+", RegexOption.IGNORE_CASE), ""))
            }
        }

        // ar-condicionado antes do volume ("aumenta o ar")
        if (has(n, "ar condicionado", "climatizador", "climatizacao") ||
            (has(n, "ar") && has(n, "aumenta", "aumentar", "diminui", "diminuir", "abaixa", "liga", "desliga", "esfria", "esquenta", "gelado", "frio", "quente")))
            return Cmd.Climate

        if (has(n, "anterior", "volta a musica", "voltar a musica", "musica de antes", "volta uma", "volta musica")) return Cmd.Prev
        if (has(n, "proxima", "pula", "pular", "pule", "avanca", "avancar", "passa a musica", "passa essa", "outra musica", "troca a musica", "troca de musica", "muda a musica", "muda de musica", "next")) return Cmd.Next
        if (has(n, "pausa", "pausar", "pause", "para a musica", "parar a musica", "para o som", "desliga o som", "desliga a musica", "para de tocar")) return Cmd.Pause

        if (has(n, "brilho", "claridade", "luminosidade") || has(n, "tela mais clara", "tela mais escura", "clareia a tela", "escurece a tela")) {
            val num = Regex("""\b(\d{1,3})\b""").find(n)?.groupValues?.get(1)?.toIntOrNull()
            when {
                num != null -> return Cmd.Bright(null, num.coerceIn(0, 100))
                has(n, "maximo", "maxima", "todo", "tudo", "total", "cem") -> return Cmd.Bright(null, 100)
                has(n, "minimo", "minima") -> return Cmd.Bright(null, 10)
                has(n, "metade", "meio") -> return Cmd.Bright(null, 50)
                has(n, "aumenta", "aumentar", "aumente", "sobe", "subir", "mais", "clara", "clareia", "aumentei") -> return Cmd.Bright(+25, null)
                has(n, "diminui", "diminuir", "diminua", "abaixa", "abaixar", "baixa", "menos", "escura", "escurece", "reduz", "reduzir") -> return Cmd.Bright(-25, null)
            }
        }

        if (has(n, "modo")) {
            if (has(n, "eco", "economico", "economia")) return Cmd.Mode(0)
            if (has(n, "sport", "esporte", "esportivo", "spot")) return Cmd.Mode(2)
            if (has(n, "conforto", "normal", "comfort")) return Cmd.Mode(1)
        }

        val vol = has(n, "volume", "som") || has(n, "mais alto", "mais baixo")
        if (vol && has(n, "aumenta", "aumentar", "aumente", "sobe", "subir", "mais alto", "alto")) return Cmd.VolUp
        if (vol && has(n, "abaixa", "abaixar", "abaixe", "diminui", "diminuir", "diminua", "baixa", "baixar", "mais baixo")) return Cmd.VolDown
        if (has(n, "mudo", "silencio", "muta", "mutar")) return Cmd.Mute

        if (has(n, "cor", "cores") || (has(n, "deixa", "deixe", "painel", "tela") && findColor(n) != null && findTheme(n) == null)) {
            findColor(n)?.let { return Cmd.Color(it.first, it.second) }
        }

        if (has(n, "tema", "temas", "interface", "visual")) {
            return findTheme(n)?.let { Cmd.SetTheme(it.id, it.name) } ?: Cmd.ThemesList
        }

        if (has(n, "equalizador", "equaliza", "modo", "som", "preset")) {
            Eq.presets.map { it.first }.firstOrNull { has(n, norm(it)) }?.let { return Cmd.EqPreset(it) }
        }

        if (has(n, "que horas", "horas sao", "que hora", "hora certa")) return Cmd.Time
        if (has(n, "velocidade") && has(n, "qual", "quanto", "que", "minha", "estou")) return Cmd.SpeedQ
        if (n in setOf("fechar", "fecha", "tela inicial", "inicio", "voltar", "cancela", "cancelar", "nada", "deixa")) return Cmd.Home

        playRx.find(n)?.let { m ->
            val q = m.groupValues[1]
            return when {
                q.startsWith("radio") -> Cmd.Open("radio")
                q in setOf("musica", "som", "play", "de novo", "novamente", "algo", "alguma coisa") -> Cmd.Play
                else -> Cmd.PlaySearch(q)
            }
        }
        if (has(n, "toca", "tocar", "play", "continua", "continuar", "solta o som", "liga o som", "volta a tocar", "despausa")) return Cmd.Play

        if (has(n, "painel do carro", "funcoes do carro", "funcoes da central")) return Cmd.Panel
        if (has(n, "todos os apps", "todos os aplicativos", "lista de apps", "aplicativos")) return Cmd.Drawer

        openRx.find(n)?.let { return Cmd.Open(it.groupValues[1]) }
        // falou só o nome de uma função ("rádio", "câmera de ré")
        if (Func.values().any { norm(it.title) == n }) return Cmd.Open(n)

        return Cmd.Online(raw.trim())
    }
}

/** Executa o comando e devolve o que responder. */
object Voice {
    fun run(h: Host, cmd: Cmd): String {
        val c = h.ctx
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (cmd) {
            Cmd.Next -> { MediaHub.next(c); "Próxima música." }
            Cmd.Prev -> { MediaHub.prev(c); "Música anterior." }
            Cmd.Pause -> { if (MediaHub.playing) MediaHub.playPause(c); "Pausado." }
            Cmd.Play -> { if (!MediaHub.playing) MediaHub.playPause(c); "Tocando." }
            Cmd.VolUp -> { repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }; "Volume mais alto." }
            Cmd.VolDown -> { repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }; "Volume mais baixo." }
            is Cmd.Bright -> Brilho.set(c, cmd.value ?: (Brilho.get(c) + (cmd.delta ?: 0)))
            is Cmd.VolSet -> {
                val mx = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (mx * cmd.pct.coerceIn(0, 100) / 100f).roundToInt(), AudioManager.FLAG_SHOW_UI)
                "Volume em ${cmd.pct} por cento."
            }
            is Cmd.Mode -> { Prefs.mode = cmd.mode.coerceIn(0, 2); "Modo ${DriveMode.now.sub}." }
            Cmd.Mute -> { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI); "Som no mudo." }
            Cmd.Time -> "São " + SimpleDateFormat(if (Prefs.h24) "HH:mm" else "h:mm", BR).format(Date()) + "."
            Cmd.SpeedQ -> "Você está a ${Speed.kmh.toInt()} quilômetros por hora."
            Cmd.Climate ->
                if (Functions.available(c, Func.CLIMATE)) { h.openFunc(Func.CLIMATE); "Abri o ar-condicionado. A temperatura se ajusta ali ou nos botões do painel." }
                else "O ar do Sorento não aceita comando de aplicativo. Use os botões do painel."
            Cmd.Panel -> { h.openPanel(); "Painel do carro." }
            Cmd.Drawer -> { h.openDrawer(); "Todos os aplicativos." }
            Cmd.ThemesList -> { h.openThemes(); "Escolha o tema." }
            Cmd.Home -> ""
            is Cmd.Color -> {
                Prefs.accent = cmd.color
                val t = Themes.byId(Prefs.theme)
                when {
                    cmd.color == null -> "Cor original."
                    t.customColor -> "Cor ${cmd.name.lowercase(BR)}."
                    else -> "Cor ${cmd.name.lowercase(BR)} guardada. Ela aparece nos temas de luxo; o ${t.name} tem cor fixa."
                }
            }
            is Cmd.SetTheme -> { Prefs.theme = cmd.id; "Tema ${cmd.name}." }
            is Cmd.EqPreset -> { Eq.usePreset(c, cmd.name); "Equalizador no modo ${cmd.name.lowercase(BR)}." }
            is Cmd.Nav -> {
                // traça no mapa do fundo e abre o app de mapa no mesmo ponto; se não achar o endereço, manda o texto
                Rota.go(c, cmd.dest, abrir = true) { err -> if (err != null && Rota.dest == null) navigate(c, cmd.dest) }
                "Traçando rota para ${cmd.dest}."
            }
            Cmd.RouteOff -> if (Rota.active) { Rota.cancel(); "Rota cancelada." } else "Não tem rota no mapa."
            is Cmd.Open -> open(h, cmd.what)
            is Cmd.PlaySearch -> if (playSearch(c, cmd.query)) "Procurando ${cmd.query}." else "Não achei um app de música que aceite busca por voz."
            is Cmd.Online -> "Para perguntas eu preciso da chave do Gemini em Ajustes."
        }
    }

    private fun navigate(c: Context, dest: String): Boolean {
        val q = Uri.encode(dest)
        val tries = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?q=$q&navigate=yes")).setPackage("com.waze"),
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$q")),
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")),
        )
        for (i in tries) {
            try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: Exception) {}
        }
        return false
    }

    /** "Toca Legião Urbana": pede para o player de música procurar e tocar (Spotify, YouTube Music, Deezer…). */
    private fun playSearch(c: Context, q: String): Boolean {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(SearchManager.QUERY, q)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        Apps.forSlot(c, Slot.MUSIC)?.let { a ->
            try { c.startActivity(Intent(i).setPackage(a.pkg)); return true } catch (_: Exception) {}
        }
        return try { c.startActivity(i); true } catch (_: Exception) { false }
    }

    private fun open(h: Host, what: String): String {
        val c = h.ctx
        val n = VoiceCmd.norm(what)
        when {
            n.startsWith("painel") -> { h.openPanel(); return "Painel do carro." }
            n in setOf("apps", "aplicativos", "gaveta") -> { h.openDrawer(); return "Todos os aplicativos." }
            n.startsWith("tema") -> { h.openThemes(); return "Escolha o tema." }
            n.startsWith("ajustes da central") || n.startsWith("ajustes do launcher") || n.startsWith("jg central") -> { h.openSettings(); return "Ajustes." }
        }
        val f = Func.values().firstOrNull { VoiceCmd.norm(it.title) == n }
            ?: Func.values().firstOrNull { f -> f.words.any { w -> w.length > 2 && (n == w || n.startsWith("$w ") || VoiceCmd.norm(f.title).startsWith(n)) } }
        if (f != null) { h.openFunc(f); return "Abrindo ${f.title.lowercase(BR)}." }
        val apps = Apps.all(c)
        val a = apps.firstOrNull { VoiceCmd.norm(it.label) == n }
            ?: apps.firstOrNull { VoiceCmd.norm(it.label).startsWith(n) }
            ?: apps.firstOrNull { n.length > 3 && VoiceCmd.norm(it.label).contains(n) }
            ?: apps.firstOrNull { VoiceCmd.norm(it.label).length > 3 && n.startsWith(VoiceCmd.norm(it.label)) }
        if (a != null) { h.launch(a); return "Abrindo ${a.label}." }
        return "Não achei o app $what."
    }
}

/** Respostas faladas, com a voz em português da central. */
object Fala {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var after: (() -> Unit)? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Fala o texto; [done] roda quando termina de falar (ou logo, se a voz estiver desligada). */
    fun say(c: Context, text: String, done: (() -> Unit)? = null) {
        if (text.isBlank() || !Prefs.voiceReply) { done?.let { main.postDelayed(it, 1200) }; return }
        after = done
        val t = tts
        if (t == null) {
            pending = text
            tts = TextToSpeech(c.applicationContext) { st ->
                ready = st == TextToSpeech.SUCCESS
                if (ready) {
                    tts?.language = BR
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) { finished() }
                        @Deprecated("API antiga") override fun onError(id: String?) { finished() }
                    })
                    pending?.let { speak(it) }
                } else finished()
                pending = null
            }
            return
        }
        if (ready) speak(text) else pending = text
    }

    private fun speak(text: String) { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jg") }

    private fun finished() {
        val f = after ?: return
        after = null
        main.post(f)
    }

    fun stop() { after = null; try { tts?.stop() } catch (_: Exception) {} }
}

/** Ouve uma frase pelo reconhecedor de voz da central (Google) e devolve o texto. */
class Ouvido(private val c: Context, private val ui: VoiceOverlay, private val done: (String?) -> Unit) : Ear {
    private var sr: SpeechRecognizer? = null

    override fun start() {
        val r = SpeechRecognizer.createSpeechRecognizer(c)
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = ui.listening()
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) = ui.level(rmsdB)
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() = ui.thinking()
            override fun onError(error: Int) { finish(null) }
            override fun onResults(results: Bundle?) =
                finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            override fun onPartialResults(partial: Bundle?) {
                partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { ui.heard(it) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(intent())
    }

    private fun finish(text: String?) {
        stop()
        done(text)
    }

    override fun stop() {
        sr?.let { try { it.cancel(); it.destroy() } catch (_: Exception) {} }
        sr = null
    }

    companion object {
        fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale um comando")
        }
    }
}

/** Bola do microfone: pulsa com o volume da voz. */
class MicOrb(ctx: Context, private val accent: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lvl = 0f
    private var shown = 0f
    var active = true
        set(v) { field = v; invalidate() }

    fun level(db: Float) { lvl = ((db + 2f) / 12f).coerceIn(0f, 1f); invalidate() }

    override fun onDraw(c: Canvas) {
        shown += (lvl - shown) * 0.3f
        if (kotlin.math.abs(lvl - shown) > 0.01f) postInvalidateOnAnimation()
        val cx = width / 2f; val cy = height / 2f
        val r = min(width, height) / 2f
        val base = r * 0.56f
        p.style = Paint.Style.FILL
        if (active) {
            p.color = alpha(accent, 0x22); c.drawCircle(cx, cy, base + (r - base) * (0.55f + 0.45f * shown), p)
            p.color = alpha(accent, 0x44); c.drawCircle(cx, cy, base + (r - base) * (0.25f + 0.5f * shown), p)
        }
        p.color = if (active) accent else 0x33FFFFFF
        c.drawCircle(cx, cy, base, p)
        val ic = context.getDrawable(R.drawable.ic_mic) ?: return
        val s = (base * 0.95f).toInt()
        ic.setBounds((cx - s / 2).toInt(), (cy - s / 2).toInt(), (cx + s / 2).toInt(), (cy + s / 2).toInt())
        ic.setTint(if (active) 0xFF0B0E13.toInt() else 0xFFFFFFFF.toInt())
        ic.draw(c)
    }
}

/** Tela do assistente, por cima do tema: microfone, o que foi ouvido e a resposta. */
@SuppressLint("ViewConstructor")
class VoiceOverlay(ctx: Context, accent: Int, compact: Boolean = false, onClose: () -> Unit) : FrameLayout(ctx) {
    private val orb = MicOrb(ctx, accent)
    private val status: TextView = ctx.label("Ouvindo…", 15, 0x99FFFFFF.toInt(), Fonts.medium, Gravity.CENTER)
    private val said: TextView = ctx.label("", if (compact) 22 else 28, 0xFFFFFFFF.toInt(), Fonts.light, Gravity.CENTER).apply { maxLines = 2 }
    private val reply: TextView = ctx.label("", if (compact) 17 else 19, accent, Fonts.medium, Gravity.CENTER).apply { maxLines = 3 }
    private var texts: List<View> = emptyList()

    /** Liga/desliga o texto (no modo discreto só a bolinha aparece). */
    fun showText(on: Boolean) { texts.forEach { it.visibility = if (on) View.VISIBLE else View.GONE } }

    init {
        if (compact) {
            // por cima de outro app (Waze, música): só o cartão, embaixo; toque nele fecha
            val card = ctx.row(Gravity.CENTER_VERTICAL).bg(glass(28, 0xF0)).pad(18, 14)
            card.addView(orb, lin(u(92), u(92)))
            val t = ctx.col()
            status.gravity = Gravity.START; said.gravity = Gravity.START; reply.gravity = Gravity.START
            t.addView(status, lin(MATCH, WRAP))
            t.addView(said, lin(MATCH, WRAP, t = u(2)))
            t.addView(reply, lin(MATCH, WRAP, t = u(4)))
            card.addView(t, lin(0, WRAP, 1f, l = u(16)))
            texts = listOf(t)
            card.setOnClickListener { onClose() }
            addView(card, fr(MATCH, WRAP))
        } else {
            setBackgroundColor(0xC8000000.toInt())
            isClickable = true
            setOnClickListener { onClose() }
            val card = ctx.col(Gravity.CENTER_HORIZONTAL).bg(glass(28, 0xE6)).pad(36, 30)
            card.isClickable = true
            card.addView(orb, lin(u(150), u(150), b = u(10)))
            card.addView(status, lin(MATCH, WRAP, b = u(14)))
            card.addView(said, lin(MATCH, WRAP, b = u(12)))
            card.addView(reply, lin(MATCH, WRAP, b = u(18)))
            texts = listOf(status, said, reply)
            card.addView(ctx.label("Diga “Kia” a qualquer hora  ·  “próxima música”  ·  “me leva para casa”  ·  “tchau” encerra",
                13, 0x66FFFFFF, Fonts.regular, Gravity.CENTER), lin(MATCH, WRAP))
            addView(card, fr(u(640), WRAP, Gravity.CENTER))
        }
    }

    fun listening() { orb.active = true; status.text = "Ouvindo…" }
    fun level(db: Float) = orb.level(db)
    fun heard(t: String) { said.text = "“${t.capitalizeBr()}”" }
    fun thinking(t: String = "Entendendo…") { orb.active = false; status.text = t }
    fun result(heardText: String?, answer: String) {
        orb.active = false
        status.text = if (heardText == null) "" else "Você disse"
        if (heardText != null) heard(heardText)
        reply.text = answer
    }
}
