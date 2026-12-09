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

    fun fn(f: Func): String? = sp.getString(f.prefKey, null)
    fun setFn(f: Func, key: String?) {
        sp.edit().putString(f.prefKey, key).apply(); bump()
    }

    fun slot(s: Slot): String? = sp.getString("slot_${s.name}", null)
    fun setSlot(s: Slot, key: String?) {
        sp.edit().putString("slot_${s.name}", key).apply(); bump()
    }
}
