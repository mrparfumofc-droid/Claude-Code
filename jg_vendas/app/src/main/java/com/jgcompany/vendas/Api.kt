package com.jgcompany.vendas

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class Loja(
    val id: String,
    val nome: String,
    val curto: String,
    val canal: String,
    val ok: Boolean,
    val ligada: Boolean,
    val atrasoS: Int,
)

data class Soma(val valor: Double, val pedidos: Int)

data class TopItem(val nome: String, val qtd: Int, val valor: Double)

data class Janela(val total: Soma, val anterior: Soma, val porLoja: Map<String, Soma>, val top: List<TopItem>)

data class Dia(val data: String, val valor: Double, val pedidos: Int)

data class Venda(
    val loja: String,
    val lojaNome: String,
    val id: String,
    val valor: Double,
    val data: String,
    val cliente: String,
    val local: String,
    val itens: String,
    val sku: String,
    val pagto: String,
    val ev: Long,
)

class Resumo(
    val agora: String,
    val ev: Long,
    val lojas: List<Loja>,
    val janelas: Map<String, Janela>,
    val horasHoje: DoubleArray,
    val horasOntem: DoubleArray,
    val dias: List<Dia>,
    val aguardando: Soma,
    val ultima: Venda?,
)

data class Novidades(val ev: Long, val hoje: Soma, val novos: List<Venda>)

class CodigoInvalido : Exception("Código inválido")

object Api {
    private const val URL_VENDAS = "https://ukkxijkcetyoznkopctk.supabase.co/functions/v1/vendas"
    private const val PREFS = "jgvendas"
    private val BR = Locale("pt", "BR")

    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun codigo(ctx: Context): String = prefs(ctx).getString("codigo", "") ?: ""

    fun salvarCodigo(ctx: Context, codigo: String) {
        prefs(ctx).edit().putString("codigo", codigo).apply()
    }

    fun reais(v: Double): String = NumberFormat.getCurrencyInstance(BR).format(v)

    /** R$ 1.234 (sem centavos), para lugares apertados. */
    fun reaisCurto(v: Double): String {
        val f = NumberFormat.getCurrencyInstance(BR)
        f.maximumFractionDigits = 0
        return f.format(v)
    }

    fun pedidos(n: Int): String = if (n == 1) "1 pedido" else "$n pedidos"

    // org.json devolve o texto "null" para valor nulo: aqui vira vazio
    private fun s(o: JSONObject, k: String): String = if (o.isNull(k)) "" else o.optString(k)

    private fun soma(o: JSONObject?): Soma =
        if (o == null) Soma(0.0, 0) else Soma(o.optDouble("valor", 0.0), o.optInt("pedidos", 0))

    private fun venda(o: JSONObject): Venda = Venda(
        loja = s(o, "loja"),
        lojaNome = s(o, "loja_nome"),
        id = s(o, "id"),
        valor = o.optDouble("valor", 0.0),
        data = s(o, "data"),
        cliente = s(o, "cliente"),
        local = s(o, "local"),
        itens = s(o, "itens"),
        sku = s(o, "sku"),
        pagto = s(o, "pagto"),
        ev = if (o.isNull("ev")) 0L else o.optLong("ev", 0L),
    )

    private fun vendas(a: JSONArray?): List<Venda> {
        val lista = ArrayList<Venda>()
        if (a != null) {
            for (i in 0 until a.length()) {
                lista.add(venda(a.getJSONObject(i)))
            }
        }
        return lista
    }

    private fun numeros(a: JSONArray?): DoubleArray {
        val r = DoubleArray(24)
        if (a != null) {
            for (i in 0 until minOf(24, a.length())) {
                r[i] = a.optDouble(i, 0.0)
            }
        }
        return r
    }

    private fun pedir(codigo: String, consulta: String, esperaMs: Int): String {
        val con = URL(URL_VENDAS + consulta).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000
            con.readTimeout = esperaMs
            con.setRequestProperty("x-app-code", codigo)
            con.setRequestProperty("Accept", "application/json")
            con.setRequestProperty("User-Agent", "JGVendas (Android)")
            val status = con.responseCode
            if (status == 401 || status == 403) {
                throw CodigoInvalido()
            }
            if (status != 200) {
                throw RuntimeException("Erro $status")
            }
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    /** Painel completo, como texto (para guardar e abrir o app já com os últimos números). */
    fun resumoTexto(codigo: String): String = pedir(codigo, "", 25000)

    /** Lê o texto do painel. Lança exceção se o texto estiver quebrado. */
    fun lerResumo(texto: String): Resumo {
        val j = JSONObject(texto)
        val lojas = ArrayList<Loja>()
        val la = j.optJSONArray("lojas")
        if (la != null) {
            for (i in 0 until la.length()) {
                val o = la.getJSONObject(i)
                lojas.add(
                    Loja(
                        id = s(o, "id"),
                        nome = s(o, "nome"),
                        curto = s(o, "curto"),
                        canal = s(o, "canal"),
                        ok = o.optBoolean("ok", false),
                        ligada = o.optBoolean("ligada", false),
                        atrasoS = if (o.isNull("atraso_s")) -1 else o.optInt("atraso_s", -1),
                    )
                )
            }
        }
        val janelas = HashMap<String, Janela>()
        val jj = j.optJSONObject("janelas")
        if (jj != null) {
            for (k in jj.keys()) {
                val o = jj.getJSONObject(k)
                val porLoja = HashMap<String, Soma>()
                val pl = o.optJSONObject("lojas")
                if (pl != null) {
                    for (id in pl.keys()) {
                        porLoja[id] = soma(pl.optJSONObject(id))
                    }
                }
                val top = ArrayList<TopItem>()
                val ta = o.optJSONArray("top")
                if (ta != null) {
                    for (i in 0 until ta.length()) {
                        val t = ta.getJSONObject(i)
                        top.add(TopItem(s(t, "nome"), t.optInt("qtd", 0), t.optDouble("valor", 0.0)))
                    }
                }
                janelas[k] = Janela(soma(o), soma(o.optJSONObject("ant")), porLoja, top)
            }
        }
        val dias = ArrayList<Dia>()
        val da = j.optJSONArray("dias")
        if (da != null) {
            for (i in 0 until da.length()) {
                val o = da.getJSONObject(i)
                dias.add(Dia(s(o, "d"), o.optDouble("v", 0.0), o.optInt("n", 0)))
            }
        }
        val horas = j.optJSONObject("horas")
        return Resumo(
            agora = s(j, "agora"),
            ev = j.optLong("ev", 0L),
            lojas = lojas,
            janelas = janelas,
            horasHoje = numeros(horas?.optJSONArray("hoje")),
            horasOntem = numeros(horas?.optJSONArray("ontem")),
            dias = dias,
            aguardando = soma(j.optJSONObject("aguardando")),
            ultima = vendas(j.optJSONArray("ultimas")).firstOrNull(),
        )
    }

    /**
     * Vendas novas depois do aviso [desde]. Com [esperaS] > 0 o servidor segura a resposta
     * até aparecer venda nova (ou o tempo acabar): é isso que acorda o celular na hora.
     */
    fun novidades(codigo: String, desde: Long, esperaS: Int): Novidades {
        val j = JSONObject(pedir(codigo, "?desde=$desde&espera=$esperaS", (esperaS + 25) * 1000))
        return Novidades(j.optLong("ev", 0L), soma(j.optJSONObject("hoje")), vendas(j.optJSONArray("novos")))
    }
}
