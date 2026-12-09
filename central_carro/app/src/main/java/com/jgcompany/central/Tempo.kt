package com.jgcompany.central

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Previsão do tempo de verdade (Open-Meteo, grátis e sem chave): até 16 dias, na posição do
 * carro ou numa cidade. Usada pela Kia quando perguntam do clima.
 */
object Tempo {
    private fun get(u: String): JSONObject {
        val con = URL(u).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 10000
        return try { JSONObject(con.inputStream.bufferedReader().readText()) } finally { con.disconnect() }
    }

    /** Cidade → (lat, lon, nome). */
    private fun city(name: String): Triple<Double, Double, String>? {
        val r = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=pt&name=" + URLEncoder.encode(name, "UTF-8"))
        val a = r.optJSONArray("results") ?: return null
        if (a.length() == 0) return null
        val o = a.getJSONObject(0)
        val nome = listOfNotNull(o.optString("name").takeIf { it.isNotBlank() }, o.optString("admin1").takeIf { it.isNotBlank() }).joinToString(", ")
        return Triple(o.getDouble("latitude"), o.getDouble("longitude"), nome)
    }

    /** Texto com a previsão dia a dia (roda fora da tela). */
    fun forecast(dias: Int, cidade: String?): String {
        var lat = Speed.lat; var lon = Speed.lon; var onde = "onde o carro está"
        if (!cidade.isNullOrBlank()) {
            val c = city(cidade) ?: return "Não achei a cidade \"$cidade\"."
            lat = c.first; lon = c.second; onde = c.third
        } else if (lat.isNaN()) {
            val p = Prefs.lastPos ?: return "Ainda não sei onde o carro está (sem GPS). Pergunte de qual cidade."
            lat = p.first; lon = p.second
        }
        val n = dias.coerceIn(1, 16)
        val j = get(String.format(Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&timezone=auto&forecast_days=%d" +
                "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code",
            lat, lon, n))
        val cur = j.optJSONObject("current")
        val d = j.getJSONObject("daily")
        val time = d.getJSONArray("time"); val mx = d.getJSONArray("temperature_2m_max"); val mn = d.getJSONArray("temperature_2m_min")
        val pr = d.optJSONArray("precipitation_probability_max"); val wc = d.getJSONArray("weather_code")
        val inF = SimpleDateFormat("yyyy-MM-dd", Locale.US); val outF = SimpleDateFormat("EEE d/M", BR)
        val sb = StringBuilder("Previsão $onde (fonte Open-Meteo, atualizada agora).")
        if (cur != null) sb.append(" Agora: ${cur.optDouble("temperature_2m").roundToInt()} graus, ${desc(cur.optInt("weather_code"))}.")
        for (i in 0 until time.length()) {
            val dia = try { outF.format(inF.parse(time.getString(i))!!) } catch (_: Exception) { time.getString(i) }
            sb.append(" $dia: ${mn.optDouble(i).roundToInt()} a ${mx.optDouble(i).roundToInt()} graus, ${desc(wc.optInt(i))}")
            if (pr != null && !pr.isNull(i)) sb.append(", chuva ${pr.optInt(i)}%")
            sb.append(".")
        }
        return sb.toString()
    }

    fun desc(code: Int): String = when (code) {
        0 -> "céu limpo"
        1, 2 -> "poucas nuvens"
        3 -> "nublado"
        45, 48 -> "neblina"
        in 51..57 -> "garoa"
        in 61..67, in 80..82 -> "chuva"
        in 71..77, 85, 86 -> "neve"
        in 95..99 -> "tempestade"
        else -> "tempo variável"
    }
}
