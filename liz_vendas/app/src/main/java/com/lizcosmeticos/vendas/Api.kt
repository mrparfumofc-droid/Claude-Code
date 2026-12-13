package com.lizcosmeticos.vendas

import android.content.Context
import org.json.JSONObject
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

data class Pedido(
    val id: Long,
    val numero: String,
    val total: Double,
    val cliente: String,
    val cidade: String,
    val pagto: String,
    val pagoTs: Long,
    val itens: String,
)

data class Resumo(
    val hojeTotal: Double,
    val hojePedidos: Int,
    val dias7Total: Double,
    val dias7Pedidos: Int,
    val mesTotal: Double,
    val mesPedidos: Int,
    val aguardando: Int,
    val pedidos: List<Pedido>,
)

class CodigoInvalido : Exception("Código inválido")

object Api {
    private const val URL_VENDAS = "https://lizcosmeticos.com/wp-json/lizp/v1/app/vendas"
    private const val PREFS = "liz"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun codigo(ctx: Context): String = prefs(ctx).getString("codigo", "") ?: ""

    fun salvarCodigo(ctx: Context, codigo: String) {
        prefs(ctx).edit().putString("codigo", codigo).apply()
    }

    /* ───── API 2.0 (app completo): chave do aparelho trocada pelo código ───── */
    private const val BASE2 = "https://lizcosmeticos.com/wp-json/lizp/v1/app2/"

    fun token(ctx: Context): String = prefs(ctx).getString("token", "") ?: ""

    fun salvarToken(ctx: Context, t: String) {
        prefs(ctx).edit().putString("token", t).apply()
    }

    /** Faz uma chamada à API 2.0. Devolve (status HTTP, corpo). Status 0 = sem internet. */
    fun chamar(token: String, metodo: String, caminho: String, corpo: String): Pair<Int, String> {
        val sep = if (caminho.contains("?")) "&" else "?"
        val url = BASE2 + caminho + (if (metodo == "GET") sep + "_t=" + System.currentTimeMillis() else "")
        return enviar(url, metodo, corpo, token)
    }

    /** Troca o código de 10 letras por uma chave só deste celular. */
    fun parear(codigo: String): Pair<Int, String> {
        val corpo = JSONObject().put("codigo", codigo).put("aparelho", Build.MANUFACTURER + " " + Build.MODEL).toString()
        return enviar(BASE2 + "parear", "POST", corpo, "")
    }

    private fun enviar(url: String, metodo: String, corpo: String, token: String): Pair<Int, String> {
        var con: HttpURLConnection? = null
        return try {
            con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 15000
            con.readTimeout = 30000
            con.requestMethod = metodo
            con.setRequestProperty("Accept", "application/json")
            con.setRequestProperty("Cache-Control", "no-cache")
            con.setRequestProperty("User-Agent", "LizVendas/2 (Android)")
            if (token.isNotEmpty()) {
                con.setRequestProperty("X-Liz-Token", token)
            }
            if (metodo == "POST") {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                con.outputStream.use { it.write((if (corpo.isEmpty()) "{}" else corpo).toByteArray(Charsets.UTF_8)) }
            }
            val st = con.responseCode
            val stream = if (st >= 400) con.errorStream else con.inputStream
            val txt = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            Pair(st, txt)
        } catch (e: Exception) {
            Pair(0, "")
        } finally {
            con?.disconnect()
        }
    }

    fun reais(v: Double): String = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(v)

    /** Busca o resumo das vendas. Lança CodigoInvalido se o código não for aceito. */
    fun buscar(codigo: String): Resumo {
        val con = URL(URL_VENDAS + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000
            con.readTimeout = 20000
            con.setRequestProperty("X-Liz-Code", codigo)
            con.setRequestProperty("Accept", "application/json")
            con.setRequestProperty("User-Agent", "LizVendas/1.0 (Android)")
            val status = con.responseCode
            if (status == 401 || status == 403) {
                throw CodigoInvalido()
            }
            if (status != 200) {
                throw RuntimeException("Erro $status ao falar com a loja")
            }
            val texto = con.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(texto)
            val lista = ArrayList<Pedido>()
            val arr = j.optJSONArray("pedidos")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    lista.add(
                        Pedido(
                            id = p.optLong("id"),
                            numero = p.optString("numero"),
                            total = p.optDouble("total", 0.0),
                            cliente = p.optString("cliente"),
                            cidade = p.optString("cidade"),
                            pagto = p.optString("pagto"),
                            pagoTs = p.optLong("pago_ts"),
                            itens = p.optString("itens"),
                        )
                    )
                }
            }
            val hoje = j.optJSONObject("hoje")
            val d7 = j.optJSONObject("dias7")
            val mes = j.optJSONObject("mes")
            return Resumo(
                hojeTotal = hoje?.optDouble("total", 0.0) ?: 0.0,
                hojePedidos = hoje?.optInt("pedidos") ?: 0,
                dias7Total = d7?.optDouble("total", 0.0) ?: 0.0,
                dias7Pedidos = d7?.optInt("pedidos") ?: 0,
                mesTotal = mes?.optDouble("total", 0.0) ?: 0.0,
                mesPedidos = mes?.optInt("pedidos") ?: 0,
                aguardando = j.optInt("aguardando"),
                pedidos = lista,
            )
        } finally {
            con.disconnect()
        }
    }
}
