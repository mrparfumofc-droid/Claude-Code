package com.jgcompany.central

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Clima de onde o carro está (Open-Meteo: grátis, sem cadastro). Atualiza a cada 20 min. */
object Weather : Signal() {
    var temp: Int? = null; private set
    var code = -1; private set
    private var last = 0L
    @Volatile private var busy = false
    private val main = Handler(Looper.getMainLooper())

    fun refresh() {
        val lat = Speed.lat; val lon = Speed.lon
        if (!lat.isNaN()) Prefs.lastPos = lat to lon
        if (lat.isNaN() || busy || System.currentTimeMillis() - last < 20 * 60_000L) return
        busy = true
        Thread {
            try {
                val u = "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code&timezone=auto"
                    .format(java.util.Locale.US, lat, lon)
                val con = URL(u).openConnection() as HttpURLConnection
                con.connectTimeout = 10000; con.readTimeout = 10000
                val txt = try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
                val cur = JSONObject(txt).getJSONObject("current")
                val t = Math.round(cur.getDouble("temperature_2m")).toInt()
                val c = cur.getInt("weather_code")
                last = System.currentTimeMillis()
                main.post { temp = t; code = c; emit() }
            } catch (_: Exception) {
            } finally { busy = false }
        }.start()
    }

    fun demo(t: Int, c: Int) { temp = t; code = c; last = System.currentTimeMillis(); emit() }

    fun desc(): String = when (code) {
        0 -> "Céu limpo"
        1, 2 -> "Poucas nuvens"
        3 -> "Nublado"
        45, 48 -> "Neblina"
        in 51..57 -> "Garoa"
        in 61..67, in 80..82 -> "Chuva"
        in 71..77, 85, 86 -> "Neve"
        in 95..99 -> "Tempestade"
        else -> "Clima"
    }

    fun icon(): Int = when (code) {
        0, 1 -> R.drawable.ic_sun
        2, 3, 45, 48 -> R.drawable.ic_cloud
        -1 -> R.drawable.ic_cloud
        else -> R.drawable.ic_rain
    }
}

/** Ícone + temperatura + descrição. */
class WeatherView(ctx: Context, color: Int, sub: Int, accent: Int, size: Number = 34, vertical: Boolean = false) : LinearLayout(ctx) {
    private val ic = ImageView(ctx)
    private val t = TextView(ctx).style(size, color, Fonts.light)
    private val d = TextView(ctx).style(size.toFloat() * 0.5f, sub, Fonts.regular)
    private val l: () -> Unit = { update() }

    init {
        ic.setColorFilter(accent)
        if (vertical) {
            orientation = VERTICAL; gravity = Gravity.CENTER
            t.gravity = Gravity.CENTER; d.gravity = Gravity.CENTER
            addView(ic, lin(u(size.toFloat() * 1.5f), u(size.toFloat() * 1.5f)))
            addView(t, lin(WRAP, WRAP, t = u(8)))
            addView(d, lin(WRAP, WRAP, t = u(4)))
        } else {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(ic, lin(u(size.toFloat() * 1.1f), u(size.toFloat() * 1.1f)))
            addView(t, lin(WRAP, WRAP, l = u(10)))
            addView(d, lin(WRAP, WRAP, l = u(10)))
        }
        update()
    }

    private fun update() {
        ic.setImageResource(Weather.icon())
        t.text = Weather.temp?.let { "$it°" } ?: "--°"
        d.text = if (Weather.temp == null) "sem internet" else Weather.desc()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Weather.listen(l); Weather.refresh(); update() }
    override fun onDetachedFromWindow() { Weather.unlisten(l); super.onDetachedFromWindow() }
}

/** Foto de fundo e logo do carro escolhidos pelo usuário (ficam dentro do app). */
object Photos {
    private var bgCache: Pair<Long, Bitmap>? = null
    private var logoCache: Pair<Long, Bitmap>? = null
    var demoBg: Bitmap? = null
    var demoLogo: Bitmap? = null

    private fun bgFile(ctx: Context) = File(ctx.filesDir, "fundo.jpg")
    private fun logoFile(ctx: Context) = File(ctx.filesDir, "logo.png")

    fun bg(ctx: Context): Bitmap? {
        demoBg?.let { return it }
        val f = try { bgFile(ctx) } catch (_: Exception) { return null }
        if (!f.exists()) return null
        bgCache?.let { if (it.first == f.lastModified()) return it.second }
        return BitmapFactory.decodeFile(f.path)?.also { bgCache = f.lastModified() to it }
    }

    fun logo(ctx: Context): Bitmap? {
        demoLogo?.let { return it }
        val f = try { logoFile(ctx) } catch (_: Exception) { return null }
        if (!f.exists()) return null
        logoCache?.let { if (it.first == f.lastModified()) return it.second }
        return BitmapFactory.decodeFile(f.path)?.also { logoCache = f.lastModified() to it }
    }

    fun hasBg(ctx: Context) = demoBg != null || bgFile(ctx).exists()
    fun hasLogo(ctx: Context) = demoLogo != null || logoFile(ctx).exists()

    fun removeBg(ctx: Context) { bgFile(ctx).delete(); bgCache = null; Prefs.touch() }
    fun removeLogo(ctx: Context) { logoFile(ctx).delete(); logoCache = null; Prefs.touch() }

    /** Copia a imagem escolhida, já reduzida (foto de celular tem 4000 px; a tela precisa de ~2000). */
    fun save(ctx: Context, uri: Uri, logo: Boolean): Boolean {
        val maxSide = if (logo) 600 else 2200
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return false
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return false
        val f = if (logo) logoFile(ctx) else bgFile(ctx)
        f.outputStream().use {
            if (logo) bmp.compress(Bitmap.CompressFormat.PNG, 100, it) else bmp.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        if (logo) logoCache = null else bgCache = null
        Prefs.touch()
        return true
    }
}

/** Logo do carro: a imagem que o usuário escolheu ou, sem ela, o emblema oval da Kia em cromado. */
@Suppress("UNUSED_PARAMETER")
fun logoView(c: Context, height: Number, color: Int, text: String = "KIA"): android.view.View {
    val b = Photos.logo(c)
    return if (b != null) ImageView(c).apply {
        setImageBitmap(b); scaleType = ImageView.ScaleType.FIT_CENTER
        adjustViewBounds = true; minimumHeight = u(height)
    } else EmblemView(c)
}
