package com.jgcompany.central

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = (ctx.applicationContext ?: ctx).getSharedPreferences("central", Context.MODE_PRIVATE)
        if (Fonts.assets == null) Fonts.assets = (ctx.applicationContext ?: ctx).assets
        Fonts.family = demoFont ?: font
    }

    /** Só para a prévia no PC. */
    var demoFont: String? = null

    /** Fonte de todos os temas (ids em Fonts.families). */
    var font: String
        get() = sp.getString("font", "padrao") ?: "padrao"
        set(v) { sp.edit().putString("font", v).apply(); Fonts.family = v; bump() }

    /** Fundo na cor do tema (um tom bem escuro dela), em vez de preto. */
    var tintBg: Boolean
        get() = demoTint ?: sp.getBoolean("tint_bg", false)
        set(v) { sp.edit().putBoolean("tint_bg", v).apply(); bump() }
    var demoTint: Boolean? = null

    /** Tema Modular: o que vai em cada área ("A:SPEED,B:MAP,..."). */
    var modLayout: String
        get() = demoLayout ?: sp.getString("mod_layout", "") ?: ""
        set(v) { sp.edit().putString("mod_layout", v).apply(); bump() }
    var demoLayout: String? = null

    /** Muda sempre que algo que aparece na tela inicial muda: a tela se remonta sozinha. */
    val rev: Int get() = sp.getInt("rev", 0)
    private fun bump() = sp.edit().putInt("rev", rev + 1).apply()

    /** Avisa a tela inicial que algo mudou fora das preferências (foto, logo). */
    fun touch() = bump()

    var theme: String
        get() = sp.getString("theme", "executivo") ?: "executivo"
        set(v) { sp.edit().putString("theme", v).apply(); bump() }

    var h24: Boolean
        get() = sp.getBoolean("h24", true)
        set(v) { sp.edit().putBoolean("h24", v).apply(); bump() }

    var hideStatus: Boolean
        get() = sp.getBoolean("hide_status", true)
        set(v) { sp.edit().putBoolean("hide_status", v).apply(); bump() }

    /** Velocidade máxima do velocímetro (km/h). */
    var maxSpeed: Int
        get() = sp.getInt("max_speed", 200)
        set(v) { sp.edit().putInt("max_speed", v).apply(); bump() }

    /** Apps fixados na barra, na ordem ("pacote/atividade"). Vazio = escolha automática. */
    var dock: List<String>
        get() = (sp.getString("dock", "") ?: "").split("|").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("dock", v.joinToString("|")).putBoolean("dock_set", true).apply(); bump() }

    val dockCustom: Boolean get() = sp.getBoolean("dock_set", false)

    /** Só para a prévia no PC (lá as preferências não gravam). */
    var demoAccent: Int? = null

    /** Cor de destaque escolhida (null = a original de cada tema). */
    var accent: Int?
        get() = demoAccent ?: if (sp.contains("accent")) sp.getInt("accent", 0) else null
        set(v) { sp.edit().apply { if (v == null) remove("accent") else putInt("accent", v) }.apply(); bump() }

    /** O assistente responde falando (além de escrever na tela). */
    var voiceReply: Boolean
        get() = sp.getBoolean("voice_reply", true)
        set(v) { sp.edit().putBoolean("voice_reply", v).apply() }

    /** Chave da API do Gemini (só na central; nunca vai para o GitHub). */
    var geminiKey: String
        get() = sp.getString("gemini_key", "") ?: ""
        set(v) { sp.edit().putString("gemini_key", v.trim()).apply() }

    /** Fica ouvindo a palavra "Kia" (offline) para abrir o assistente sem tocar em nada. */
    var wake: Boolean
        get() = sp.getBoolean("wake", true)
        set(v) { sp.edit().putBoolean("wake", v).apply() }

    /** Depois de responder, o assistente volta a ouvir (conversa contínua). */
    var conversa: Boolean
        get() = sp.getBoolean("conversa", true)
        set(v) { sp.edit().putBoolean("conversa", v).apply() }

    /** Perguntas vão para o app Gemini da central (sem chave). Desligado: Gemini pela chave da API. */
    var geminiApp: Boolean
        get() = sp.getBoolean("gemini_app", true)
        set(v) { sp.edit().putBoolean("gemini_app", v).apply() }

    /** Mostra na tela o que foi dito e a resposta. Desligado: só a bolinha; texto só quando pedir. */
    var voiceText: Boolean
        get() = sp.getBoolean("voice_text", true)
        set(v) { sp.edit().putBoolean("voice_text", v).apply() }

    /** Modo de condução do visual (DriveMode: 0 Eco, 1 Conforto, 2 Sport). */
    var mode: Int
        get() = demoMode ?: sp.getInt("drive_mode", 1)
        set(v) { sp.edit().putInt("drive_mode", v).apply(); bump() }
    var demoMode: Int? = null

    /** Animação do Sorento ao ligar a central. */
    var intro: Boolean
        get() = sp.getBoolean("intro", true)
        set(v) { sp.edit().putBoolean("intro", v).apply() }

    private fun dest(k: String): Rota.Dest? = try {
        sp.getString(k, null)?.split('|')?.takeIf { it.size == 3 }?.let { Rota.Dest(it[0], it[1].toDouble(), it[2].toDouble()) }
    } catch (_: Exception) { null }
    private fun setDest(k: String, d: Rota.Dest?) = try {
        sp.edit().putString(k, d?.let { "${it.name.replace('|', ' ')}|${it.lat}|${it.lon}" }).apply()
    } catch (_: Exception) {}

    /** Rota em andamento (volta depois de reiniciar a central). */
    var route: Rota.Dest?
        get() = dest("route")
        set(v) = setDest("route", v)

    /** Endereço de "casa" para "me leva para casa". */
    var home: Rota.Dest?
        get() = dest("home")
        set(v) = setDest("home", v)

    /** Últimos destinos digitados ou falados (mais novo primeiro). */
    var recent: List<String>
        get() = (sp.getString("recent", "") ?: "").split('|').filter { it.isNotBlank() }
        set(v) { try { sp.edit().putString("recent", v.take(6).joinToString("|") { it.replace('|', ' ') }).apply() } catch (_: Exception) {} }

    /** Última posição conhecida (para a previsão do tempo sem GPS). */
    var lastPos: Pair<Double, Double>?
        get() = if (sp.contains("lat")) sp.getFloat("lat", 0f).toDouble() to sp.getFloat("lon", 0f).toDouble() else null
        set(v) { if (v != null) try { sp.edit().apply { putFloat("lat", v.first.toFloat()); putFloat("lon", v.second.toFloat()) }.apply() } catch (_: Exception) {} }

    fun fn(f: Func): String? = sp.getString(f.prefKey, null)
    fun setFn(f: Func, key: String?) {
        sp.edit().putString(f.prefKey, key).apply(); bump()
    }

    fun slot(s: Slot): String? = sp.getString("slot_${s.name}", null)
    fun setSlot(s: Slot, key: String?) {
        sp.edit().putString("slot_${s.name}", key).apply(); bump()
    }
}
