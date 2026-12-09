package com.jgcompany.central

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent

/** Lista simples de quem quer ser avisado quando um dado muda. */
open class Signal {
    private val listeners = LinkedHashSet<() -> Unit>()
    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }
    protected fun emit() { for (l in listeners.toList()) l() }
}

/** Velocidade e rumo pelo GPS da central. */
object Speed : Signal() {
    var kmh = 0f; private set
    var bearing = -1f; private set
    var hasFix = false; private set
    var allowed = false; private set
    /** Última posição conhecida (o mapa usa). NaN = ainda nenhuma. */
    var lat = Double.NaN; private set
    var lon = Double.NaN; private set

    private var lm: LocationManager? = null
    private var running = false
    private var lastFix = 0L
    private val main = Handler(Looper.getMainLooper())

    private val ll = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            kmh = if (loc.hasSpeed()) (loc.speed * 3.6f).coerceAtLeast(0f) else 0f
            if (kmh < 2f) kmh = 0f
            if (loc.hasBearing() && kmh > 4f) bearing = loc.bearing
            hasFix = true
            lat = loc.latitude; lon = loc.longitude
            lastFix = SystemClock.elapsedRealtime()
            Trip.onFix(lat, lon, kmh)
            Rota.onFix(lat, lon)
            emit()
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("API antiga")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    /** GPS sem resposta por 4 s = carro parado ou sinal perdido: zera o ponteiro. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (hasFix && SystemClock.elapsedRealtime() - lastFix > 4000 && kmh != 0f) {
                kmh = 0f; emit()
            }
            if (running) main.postDelayed(this, 2000)
        }
    }

    fun permitted(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start(ctx: Context) {
        allowed = permitted(ctx)
        if (!allowed || running) { emit(); return }
        val m = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = m
        try {
            // começa o mapa na última posição que o Android lembra, até o GPS responder
            if (lat.isNaN()) {
                val last = m.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: m.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (last != null) { lat = last.latitude; lon = last.longitude }
            }
            if (m.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, ll, Looper.getMainLooper())
                running = true
                main.postDelayed(watchdog, 2000)
            }
        } catch (_: Exception) {
        }
        emit()
    }

    fun stop() {
        try { lm?.removeUpdates(ll) } catch (_: Exception) {}
        running = false
        main.removeCallbacks(watchdog)
    }

    /** Só para a prévia no PC: finge o carro andando. */
    fun demo(kmh: Float, bearing: Float, lat: Double = -23.5614, lon: Double = -46.6559) {
        this.kmh = kmh; this.bearing = bearing; this.lat = lat; this.lon = lon; hasFix = true; allowed = true; emit()
    }

    fun demoReset() {
        kmh = 0f; bearing = -1f; hasFix = false; allowed = false; lat = Double.NaN; lon = Double.NaN; emit()
    }

    fun heading(): String {
        if (bearing < 0) return "--"
        val dirs = arrayOf("N", "NE", "L", "SE", "S", "SO", "O", "NO")
        return dirs[(((bearing + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)]
    }
}

/**
 * Música: sem "acesso às notificações" (o Play Protect bloqueia APK de fora da loja que pede isso),
 * então não dá para ler nome/capa da faixa. O que dá: saber se tem som tocando e mandar as teclas
 * de mídia (tocar, pausar, pular) — igual aos botões do volante.
 */
object MediaHub : Signal() {
    var title: String? = null; private set
    var artist: String? = null; private set
    var art: Bitmap? = null; private set
    var playing = false; private set
    var duration = 0L; private set
    var appPkg: String? = null; private set

    private var position = 0L
    private var am: AudioManager? = null
    private var running = false
    private val main = Handler(Looper.getMainLooper())

    private val poll = object : Runnable {
        override fun run() {
            val now = am?.isMusicActive == true
            if (now != playing) { playing = now; emit() }
            if (running) main.postDelayed(this, 1500)
        }
    }

    fun start(ctx: Context) {
        am = ctx.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!running) { running = true; main.post(poll) }
    }

    fun stop() {
        running = false
        main.removeCallbacks(poll)
    }

    /** Só para a prévia no PC: finge uma música tocando. */
    fun demo(tocando: Boolean) {
        playing = tocando; emit()
    }

    fun demoReset() {
        title = null; artist = null; art = null; playing = false; duration = 0L; position = 0L; emit()
    }

    fun currentPos(): Long = position

    fun playPause(ctx: Context) {
        key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        playing = !playing; emit()
        main.postDelayed(poll, 800)
    }

    fun next(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun prev(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    /** Manda a tecla de mídia como o volante do carro mandaria: vale para o player que estiver tocando. */
    private fun key(ctx: Context, code: Int) {
        val a = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
