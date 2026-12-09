package com.jgcompany.central

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.CountDownLatch
import kotlin.math.roundToInt

/**
 * Modo online do assistente, com o Gemini do Google. Conversa com memória (fica gravada na central),
 * pesquisa na internet quando precisa e mexe no carro pelas mesmas ações dos comandos offline.
 * A chave fica só na central (Ajustes), nunca no código.
 */
object Gemini {
    private val models = listOf("gemini-flash-lite-latest", "gemini-flash-latest")   // o Lite responde em ~2 s; o Flash é reserva
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
    private const val KEEP = 40          // mensagens guardadas na memória
    private val main = Handler(Looper.getMainLooper())

    fun ready() = Prefs.geminiKey.isNotBlank()

    class Reply(val text: String, val endConversation: Boolean = false)

    // ───────── memória da conversa ─────────

    private fun memFile(c: Context) = File(c.filesDir, "conversa.json")

    private fun load(c: Context): JSONArray = try { JSONArray(memFile(c).readText()) } catch (_: Exception) { JSONArray() }

    private fun save(c: Context, a: JSONArray) {
        // corta do começo, sempre começando numa fala do usuário (texto, não resposta de função)
        var from = maxOf(0, a.length() - KEEP)
        while (from < a.length() && !isUserText(a.getJSONObject(from))) from++
        val out = JSONArray()
        for (i in from until a.length()) out.put(a.get(i))
        try { memFile(c).writeText(out.toString()) } catch (_: Exception) {}
    }

    private fun isUserText(o: JSONObject): Boolean {
        if (o.optString("role") != "user") return false
        val p = o.optJSONArray("parts") ?: return false
        return p.length() > 0 && p.getJSONObject(0).has("text")
    }

    fun forget(c: Context) { memFile(c).delete() }

    // ───────── pergunta ─────────

    /** Roda fora da tela; [done] volta na tela principal. */
    fun ask(h: Host, text: String, done: (Reply) -> Unit) {
        Thread {
            val r = try { converse(h, text) } catch (e: Exception) { Reply(errorText(e)) }
            main.post { done(r) }
        }.start()
    }

    private fun errorText(e: Exception): String {
        val m = e.message ?: e.javaClass.simpleName
        return when {
            e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.NoRouteToHostException ->
                "Estou sem internet agora. Os comandos do carro continuam funcionando."
            e is java.net.SocketTimeoutException -> "O Google demorou demais para responder. Tente de novo."
            e is javax.net.ssl.SSLException -> "A conexão segura falhou. Confira se a data e a hora da central estão certas."
            m.startsWith("HTTP 400") || m.startsWith("HTTP 401") || m.startsWith("HTTP 403") -> "A chave do Gemini não foi aceita. Confira em Ajustes."
            m.startsWith("HTTP 429") -> "A cota grátis do Gemini acabou por agora. Tente daqui a pouco."
            else -> "Não consegui responder agora ($m). Tente de novo."
        }
    }

    /** Testa a chave salva (botão em Ajustes). */
    fun test(done: (String) -> Unit) {
        Thread {
            val r = try {
                val req = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "Responda só: ok")))))
                call(req)
                val busca = try {
                    call(JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Qual a cotação do dólar hoje? Responda curto.")))))
                        .put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject()))))
                    "pesquisa no Google ok"
                } catch (e: Exception) { "pesquisa no Google bloqueada (${e.message})" }
                val tempo = try { Tempo.forecast(1, if (Speed.lat.isNaN() && Prefs.lastPos == null) "Brasília" else null); "previsão do tempo ok" } catch (e: Exception) { "previsão do tempo falhou (${e.message})" }
                "Gemini funcionando: $busca, $tempo."
            } catch (e: Exception) { errorText(e) }
            main.post { done(r) }
        }.start()
    }

    private fun converse(h: Host, text: String): Reply {
        val c = h.ctx
        val hist = load(c)
        hist.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        var end = false
        repeat(5) {
            val resp = call(body(c, hist, tools()))
            val content = resp.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                ?: return Reply("Não entendi. Pode repetir?").also { save(c, hist) }
            if (!content.has("role")) content.put("role", "model")
            hist.put(content)
            val parts = content.optJSONArray("parts") ?: JSONArray()
            val calls = (0 until parts.length()).map { parts.getJSONObject(it) }.filter { it.has("functionCall") }
            if (calls.isEmpty()) {
                save(c, hist)
                val t = (0 until parts.length()).mapNotNull { parts.getJSONObject(it).optString("text").takeIf { s -> s.isNotBlank() } }.joinToString(" ")
                return Reply(clean(t).ifBlank { "Feito." }, end)
            }
            val answers = JSONArray()
            for (p in calls) {
                val fc = p.getJSONObject("functionCall")
                val name = fc.optString("name")
                val args = fc.optJSONObject("args") ?: JSONObject()
                if (name == "encerrar_conversa") end = true
                val result = if (name == "pesquisar_na_internet") search(c, args.optString("pergunta"))
                    else if (name == "previsao_do_tempo") try { Tempo.forecast(args.optInt("dias", 1), args.optString("cidade")) } catch (e: Exception) { "A previsão do tempo falhou (${e.message})." }
                    else onMain { try { act(h, name, args) } catch (e: Exception) { "Falhou: ${e.message}" } }
                val fr = JSONObject().put("name", name).put("response", JSONObject().put("resultado", result))
                if (fc.has("id")) fr.put("id", fc.getString("id"))
                answers.put(JSONObject().put("functionResponse", fr))
            }
            hist.put(JSONObject().put("role", "user").put("parts", answers))
        }
        save(c, hist)
        return Reply("Feito.", end)
    }

    /** Pesquisa com o Google (busca do próprio Gemini). Sem essa liberação na chave, responde de memória. */
    private fun search(c: Context, q: String): String = try {
        val req = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                "Pesquise e responda em português do Brasil, em no máximo 3 frases, com números e datas exatos. Hoje é ${today()}."))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", q)))))
            .put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())))
        val r = call(req)
        val ps = r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        (0 until ps.length()).joinToString(" ") { ps.getJSONObject(it).optString("text") }.trim()
    } catch (e: Exception) {
        if ((e.message ?: "").startsWith("HTTP 429"))
            "A pesquisa no Google atingiu o limite grátis desta chave agora. Diga isso em uma frase e responda com o que você sabe, avisando que pode estar desatualizado."
        else "A pesquisa no Google falhou (${e.message}). Diga isso em uma frase e responda com o que você sabe."
    }

    private fun call(req: JSONObject): JSONObject {
        var last: Exception? = null
        for (m in models) {
            try {
                val con = URL("$BASE$m:generateContent").openConnection() as HttpURLConnection
                con.connectTimeout = 8000; con.readTimeout = 18000
                con.requestMethod = "POST"; con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                con.setRequestProperty("x-goog-api-key", Prefs.geminiKey.trim())
                con.outputStream.use { it.write(req.toString().toByteArray(Charsets.UTF_8)) }
                val code = con.responseCode
                val txt = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) return JSONObject(txt)
                last = Exception("HTTP $code")
                if (code != 429 && code != 503 && code != 500 && code != 404) break   // chave errada etc.: não adianta outro modelo
            } catch (e: Exception) {
                last = e
                if (e is java.net.UnknownHostException) break
            }
        }
        throw last ?: Exception("falhou")
    }

    private fun today() = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy, HH:mm", BR).format(Date())

    private fun body(c: Context, hist: JSONArray, tools: JSONArray): JSONObject {
        // manda só as últimas mensagens, começando numa fala do usuário
        var from = maxOf(0, hist.length() - 30)
        while (from < hist.length() - 1 && !isUserText(hist.getJSONObject(from))) from++
        val contents = JSONArray()
        for (i in from until hist.length()) contents.put(hist.get(i))
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(c)))))
            .put("contents", contents)
            .put("tools", tools)
    }

    private fun system(c: Context): String {
        val t = Themes.byId(Prefs.theme)
        val cor = Themes.palette.firstOrNull { it.second == t.accent }?.first ?: "original"
        val eqBands = Eq.freqs.joinToString(", ") { if (it >= 1000) "${it / 1000.0} kHz" else "$it Hz" }
        return """
Você é a Kia, assistente de voz da central multimídia JG Central, num Kia Sorento 2016 V6 (central TS18 Android 12, tela de 10" 1024x600).
O motorista fala com você pelo microfone enquanto dirige; o texto vem do reconhecimento de voz e pode ter palavras trocadas, entenda pelo sentido. Responda em português do Brasil, como fala, em 1 a 3 frases curtas.
Nada de markdown, listas, emojis ou links: o texto vira voz. Números e unidades por extenso quando ajudar a fala.
Você TEM internet e ferramentas. Quando pedirem algo que uma ferramenta faz (brilho, volume, música, tema, equalizador, abrir app, rota, modo de condução), EXECUTE com a ferramenta e só confirme em poucas palavras. Nunca ensine o caminho, nunca diga onde fica a configuração e nunca pergunte se pode fazer: faça.
Clima, temperatura, chuva ou previsão (até 16 dias): use previsao_do_tempo e responda com os números reais; para vários dias resuma (mínima e máxima do período, dias de chuva).
Outros fatos atuais (preços, notícias, trânsito, horários, resultados de jogos): use pesquisar_na_internet antes de responder.
Nunca diga que está sem internet ou offline. Se uma ferramenta falhar, diga exatamente o que falhou.
Se pedirem para ajustar o som "da melhor forma", escolha a curva pelo estilo de música e pelo carro (SUV grande, cabine com ruído de rodagem) e explique em uma frase.
O ar-condicionado e outras funções do CAN não são controláveis por app: diga isso com gentileza e ofereça abrir a tela do ar.
Use encerrar_conversa quando o motorista se despedir ou disser que não precisa de mais nada.
Estado agora: ${today()}. Brilho da tela ${Brilho.get(c)}%. Modo ${DriveMode.now.sub}. Tema ${t.name}, cor $cor. Velocidade ${Speed.kmh.roundToInt()} km/h. Música ${if (MediaHub.playing) "tocando" else "parada"}.
Equalizador: bandas $eqBands, de -${Eq.rangeDb} a +${Eq.rangeDb} dB; curvas prontas: ${Eq.presets.joinToString { it.first }}.
""".trim()
    }

    private fun fn(name: String, desc: String, props: JSONObject = JSONObject(), req: List<String> = emptyList()) =
        JSONObject().put("name", name).put("description", desc).put("parameters",
            JSONObject().put("type", "object").put("properties", props).apply { if (req.isNotEmpty()) put("required", JSONArray(req)) })

    private fun str(desc: String, options: List<String>? = null) = JSONObject().put("type", "string").put("description", desc)
        .apply { if (options != null) put("enum", JSONArray(options)) }

    private fun tools(): JSONArray {
        val f = JSONArray()
            .put(fn("musica", "Controla a música que está tocando.", JSONObject().put("acao", str("o que fazer", listOf("proxima", "anterior", "pausar", "tocar"))), listOf("acao")))
            .put(fn("tocar_musica", "Procura e toca uma música, artista, álbum ou playlist no app de música.", JSONObject().put("busca", str("o que tocar")), listOf("busca")))
            .put(fn("brilho_da_tela", "Muda o brilho da tela da central.",
                JSONObject().put("acao", str("o que fazer", listOf("aumentar", "diminuir", "maximo", "minimo", "definir")))
                    .put("porcentagem", JSONObject().put("type", "integer").put("description", "0 a 100, só com acao=definir")), listOf("acao")))
            .put(fn("previsao_do_tempo", "Previsão do tempo real (temperatura mínima e máxima, chuva) para hoje e até 16 dias, onde o carro está ou numa cidade.",
                JSONObject().put("dias", JSONObject().put("type", "integer").put("description", "quantos dias, de 1 a 16 (hoje = 1)"))
                    .put("cidade", str("cidade, se o motorista falou uma; vazio = onde o carro está")), listOf("dias")))
            .put(fn("volume_nivel", "Põe o volume num nível exato.", JSONObject().put("porcentagem", JSONObject().put("type", "integer").put("description", "0 a 100")), listOf("porcentagem")))
            .put(fn("modo_conducao", "Muda o modo de condução do painel (cores e luzes do velocímetro).", JSONObject().put("modo", str("modo", listOf("eco", "conforto", "sport"))), listOf("modo")))
            .put(fn("volume", "Muda o volume do som.", JSONObject().put("acao", str("o que fazer", listOf("aumentar", "diminuir", "mudo"))), listOf("acao")))
            .put(fn("ajustar_equalizador", "Ajusta o equalizador e o reforço de graves (vale para todos os apps de som).",
                JSONObject()
                    .put("bandas_db", JSONObject().put("type", "array").put("items", JSONObject().put("type", "integer"))
                        .put("description", "um valor em dB por banda, na ordem das bandas (${Eq.freqs.size} valores)"))
                    .put("reforco_graves", JSONObject().put("type", "integer").put("description", "porcentagem de 0 a 100 (0 = desligado, 50 = médio, 100 = máximo)")),
                listOf("bandas_db")))
            .put(fn("equalizador_pronto", "Aplica uma curva pronta do equalizador.", JSONObject().put("curva", str("curva", Eq.presets.map { it.first })), listOf("curva")))
            .put(fn("cor_do_painel", "Muda a cor de destaque da tela.", JSONObject().put("cor", str("cor", Themes.palette.map { it.first } + "original")), listOf("cor")))
            .put(fn("tema", "Troca o visual (tema) da tela inicial.", JSONObject().put("nome", str("tema", Themes.all.map { it.name })), listOf("nome")))
            .put(fn("navegar", "Traça a rota no mapa da tela e abre o app de mapa navegando até o destino.", JSONObject().put("destino", str("endereço ou lugar")), listOf("destino")))
            .put(fn("cancelar_rota", "Tira a rota do mapa da tela.", JSONObject(), listOf()))
            .put(fn("abrir", "Abre um app ou função da central (rádio, câmera de ré, YouTube, Spotify, ajustes do carro, painel do carro...).", JSONObject().put("nome", str("o que abrir")), listOf("nome")))
            .put(fn("ar_condicionado", "Abre a tela do ar-condicionado da central, se existir. Não liga nem muda a temperatura."))
            .put(fn("pesquisar_na_internet", "Pesquisa no Google informações atuais.", JSONObject().put("pergunta", str("o que pesquisar")), listOf("pergunta")))
            .put(fn("esquecer_conversa", "Apaga a memória da conversa quando o motorista pedir."))
            .put(fn("encerrar_conversa", "Termina a conversa por voz (o microfone para de ouvir)."))
        return JSONArray().put(JSONObject().put("functionDeclarations", f))
    }

    /** Executa a ação pedida pelo Gemini (na tela principal) e diz o resultado. */
    private fun act(h: Host, name: String, a: JSONObject): String {
        val c = h.ctx
        return when (name) {
            "musica" -> Voice.run(h, when (a.optString("acao")) { "proxima" -> Cmd.Next; "anterior" -> Cmd.Prev; "pausar" -> Cmd.Pause; else -> Cmd.Play })
            "tocar_musica" -> Voice.run(h, Cmd.PlaySearch(a.optString("busca")))
            "brilho_da_tela" -> Voice.run(h, when (a.optString("acao")) {
                "aumentar" -> Cmd.Bright(+25, null); "diminuir" -> Cmd.Bright(-25, null); "maximo" -> Cmd.Bright(null, 100); "minimo" -> Cmd.Bright(null, 10)
                else -> Cmd.Bright(null, a.optInt("porcentagem", 60))
            })
            "volume_nivel" -> Voice.run(h, Cmd.VolSet(a.optInt("porcentagem", 50)))
            "modo_conducao" -> Voice.run(h, Cmd.Mode(when (a.optString("modo")) { "eco" -> 0; "sport" -> 2; else -> 1 }))
            "volume" -> Voice.run(h, when (a.optString("acao")) { "aumentar" -> Cmd.VolUp; "diminuir" -> Cmd.VolDown; else -> Cmd.Mute })
            "ajustar_equalizador" -> {
                val arr = a.optJSONArray("bandas_db") ?: JSONArray()
                val vals = (0 until arr.length()).map { arr.optInt(it) }
                val n = Eq.freqs.size
                if (vals.isEmpty()) return "Nenhum valor recebido."
                Eq.setOn(c, true)
                for (i in 0 until n) {
                    val v = vals[((i.toFloat() / maxOf(1, n - 1)) * (vals.size - 1)).roundToInt().coerceIn(0, vals.size - 1)]
                    Eq.setLevel(c, i, v.coerceIn(-Eq.rangeDb, Eq.rangeDb))
                }
                if (a.has("reforco_graves")) Eq.setBass(c, a.optInt("reforco_graves").coerceIn(0, 100))
                "Equalizador ajustado."
            }
            "equalizador_pronto" -> Voice.run(h, Cmd.EqPreset(a.optString("curva")))
            "cor_do_painel" -> {
                val n = a.optString("cor")
                Voice.run(h, Cmd.Color(n, Themes.palette.firstOrNull { it.first.equals(n, true) }?.second))
            }
            "tema" -> Themes.all.firstOrNull { it.name.equals(a.optString("nome"), true) }?.let { Voice.run(h, Cmd.SetTheme(it.id, it.name)) } ?: "Tema não existe."
            "navegar" -> Voice.run(h, Cmd.Nav(a.optString("destino")))
            "cancelar_rota" -> Voice.run(h, Cmd.RouteOff)
            "abrir" -> Voice.run(h, Cmd.Open(a.optString("nome")))
            "ar_condicionado" -> Voice.run(h, Cmd.Climate)
            "esquecer_conversa" -> { forget(c); "Memória apagada." }
            "encerrar_conversa" -> "Conversa encerrada."
            else -> "Ação desconhecida."
        }
    }

    private fun <T> onMain(f: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return f()
        var r: T? = null
        val l = CountDownLatch(1)
        main.post { try { r = f() } finally { l.countDown() } }
        l.await()
        @Suppress("UNCHECKED_CAST")
        return r as T
    }

    /** Tira marcações que não fazem sentido em voz. */
    fun clean(s: String) = s.replace(Regex("[*_#`>]+"), "").replace(Regex("\\[(\\d+)]"), "").replace(Regex("\\s+"), " ").trim()
}
