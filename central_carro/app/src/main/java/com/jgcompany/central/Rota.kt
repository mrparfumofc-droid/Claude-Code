package com.jgcompany.central

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Rota desenhada no mapa do fundo. O Google Maps não deixa outro app ler a rota dele, então a rota
 * nasce aqui (voz "me leva para…" ou o campo de texto): o endereço vira coordenada (OpenStreetMap /
 * Nominatim, grátis), o caminho vem do OSRM (grátis, sem chave) e o mesmo destino abre no app de mapa.
 */
object Rota : Signal() {
    class Dest(val name: String, val lat: Double, val lon: Double)

    var dest: Dest? = null; private set
    /** Pontos do caminho: lat, lon, lat, lon… */
    var pts = DoubleArray(0); private set
    /** Primeiro ponto ainda à frente do carro. */
    var next = 0; private set
    var km = 0.0; private set
    var min = 0; private set
    var busy = false; private set
    var error: String? = null; private set

    private val main = Handler(Looper.getMainLooper())
    private var lastCalc = 0L
    private var offCount = 0

    val active get() = dest != null

    fun init() {
        if (dest != null) return
        Prefs.route?.let { dest = it; emit() }
    }

    /**
     * Procura o endereço, traça o caminho e (se [abrir]) abre o app de mapa com o mesmo destino.
     * [done] volta na thread principal com null (deu certo) ou a mensagem de erro.
     */
    fun go(ctx: Context, texto: String, abrir: Boolean, done: (String?) -> Unit = {}) {
        val q = texto.trim()
        if (q.isEmpty()) { done("Digite um destino."); return }
        val app = ctx.applicationContext
        busy = true; error = null; emit()
        Thread {
            val r = try {
                val d = (if (isHome(q)) Prefs.home else null) ?: geocode(q) ?: throw RuntimeException("Não achei \"$q\".")
                main.post {
                    dest = d; Prefs.route = d; pts = DoubleArray(0); next = 0; km = 0.0; min = 0; emit()
                    Prefs.recent = listOf(q) + Prefs.recent.filter { !it.equals(q, true) }
                }
                main.post { if (abrir) openMaps(app, d) }
                if (!Speed.lat.isNaN()) calc(d)
                null
            } catch (e: Exception) {
                e.message ?: "Sem internet."
            }
            main.post { busy = false; error = r; emit(); done(r) }
        }.start()
    }

    /** Para as fotos de teste. */
    fun demo(d: Dest?, path: DoubleArray, km: Double, min: Int) { dest = d; pts = path; next = 0; this.km = km; this.min = min; emit() }

    fun cancel() {
        dest = null; pts = DoubleArray(0); next = 0; km = 0.0; min = 0; error = null
        Prefs.route = null
        emit()
    }

    fun saveHome(d: Dest) { Prefs.home = Dest("Casa", d.lat, d.lon) }

    private fun isHome(q: String) = norm(q).let { it == "casa" || it == "minha casa" || it == "pra casa" }

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(BR), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").trim()

    // ───────── chamado a cada posição do GPS ─────────
    fun onFix(lat: Double, lon: Double) {
        val d = dest ?: return
        if (dist(lat, lon, d.lat, d.lon) < 0.06) { cancel(); return }      // chegou
        if (pts.isEmpty()) { recalc(d); return }
        // avança o ponteiro do caminho e mede se saiu da rota
        var best = next; var bd = Double.MAX_VALUE
        val end = minOf(pts.size / 2, next + 60)
        for (i in next until end) {
            val dd = dist(lat, lon, pts[i * 2], pts[i * 2 + 1])
            if (dd < bd) { bd = dd; best = i }
        }
        next = best
        if (bd > 0.12) { if (++offCount >= 4) recalc(d) } else offCount = 0
        remaining()
    }

    private fun recalc(d: Dest) {
        val now = SystemClock.elapsedRealtime()
        if (busy || now - lastCalc < 20_000) return
        lastCalc = now; offCount = 0
        busy = true
        Thread {
            try { calc(d) } catch (_: Exception) {}
            main.post { busy = false; emit() }
        }.start()
    }

    /** Caminho de onde o carro está até o destino (OSRM). Roda fora da thread principal. */
    private fun calc(d: Dest) {
        val lat = Speed.lat; val lon = Speed.lon
        if (lat.isNaN()) return
        lastCalc = SystemClock.elapsedRealtime()
        val u = String.format(java.util.Locale.US,
            "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson", lon, lat, d.lon, d.lat)
        val r = JSONObject(get(u))
        val route = r.optJSONArray("routes")?.optJSONObject(0) ?: throw RuntimeException("Não achei caminho até lá.")
        val c = route.getJSONObject("geometry").getJSONArray("coordinates")
        val out = DoubleArray(c.length() * 2)
        for (i in 0 until c.length()) { val p = c.getJSONArray(i); out[i * 2] = p.getDouble(1); out[i * 2 + 1] = p.getDouble(0) }
        val dur = route.optDouble("duration", 0.0)
        main.post {
            if (dest !== d) return@post
            pts = out; next = 0
            km = route.optDouble("distance", 0.0) / 1000.0
            min = (dur / 60.0).roundToInt()
            emit()
        }
    }

    private fun remaining() {
        var s = 0.0
        val n = pts.size / 2
        for (i in next until n - 1) s += dist(pts[i * 2], pts[i * 2 + 1], pts[i * 2 + 2], pts[i * 2 + 3])
        if (km > 0 && min > 0) min = (min * (s / km)).roundToInt().coerceAtLeast(1)
        km = s
        emit()
    }

    fun info(): String = when {
        busy && pts.isEmpty() -> "Traçando rota…"
        km <= 0.0 -> dest?.name ?: ""
        else -> (if (km < 1) "${(km * 1000).roundToInt()} m" else String.format(BR, "%.1f km", km)) + " · " + tempo(min)
    }

    private fun tempo(m: Int) = if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"

    // ───────── endereço → coordenada ─────────
    private fun geocode(q: String): Dest? {
        val near = if (!Speed.lat.isNaN()) Speed.lat to Speed.lon else Prefs.lastPos
        val box = near?.let { (la, lo) -> "&viewbox=${lo - 1.5},${la + 1.5},${lo + 1.5},${la - 1.5}" } ?: ""
        val u = "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=br&accept-language=pt-BR&q=" +
            URLEncoder.encode(q, "UTF-8") + box
        val a = JSONArray(get(u))
        if (a.length() == 0) return null
        val o = a.getJSONObject(0)
        val nome = o.optString("name").ifBlank { o.optString("display_name").substringBefore(",") }.ifBlank { q }
        return Dest(nome, o.getString("lat").toDouble(), o.getString("lon").toDouble())
    }

    private fun get(u: String): String {
        val con = URL(u).openConnection() as HttpURLConnection
        con.connectTimeout = 10000; con.readTimeout = 15000
        con.setRequestProperty("User-Agent", "JGCentral/1.0 (launcher de carro)")
        return try {
            if (con.responseCode != 200) throw RuntimeException("Serviço de rotas fora do ar (${con.responseCode}).")
            con.inputStream.bufferedReader().readText()
        } catch (e: java.io.IOException) {
            throw RuntimeException("Sem internet.")
        } finally { con.disconnect() }
    }

    /** Abre o app de mapa escolhido na tela inicial (ou Waze/Google Maps) navegando até o destino. */
    fun openMaps(c: Context, d: Dest): Boolean {
        val ll = String.format(java.util.Locale.US, "%.6f,%.6f", d.lat, d.lon)
        val chosen = Apps.forSlot(c, Slot.NAV)?.pkg
        val google = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$ll"))
        val waze = Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?ll=$ll&navigate=yes")).setPackage("com.waze")
        val tries = mutableListOf<Intent>()
        if (chosen != null && chosen != "com.waze") tries += Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$ll")).setPackage(chosen)
        if (chosen == "com.waze") tries += waze
        tries += google.setPackage("com.google.android.apps.maps")
        tries += Intent(Intent.ACTION_VIEW, Uri.parse("geo:$ll?q=$ll(${Uri.encode(d.name)})"))
        for (i in tries) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: Exception) {}
        return false
    }

    /** Distância em km (aproximação plana, ótima para distâncias curtas). */
    fun dist(a: Double, b: Double, c: Double, d: Double): Double {
        val x = (d - b) * cos(Math.toRadians((a + c) / 2)) * 111.32
        val y = (c - a) * 110.57
        return sqrt(x * x + y * y)
    }
}
