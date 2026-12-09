package com.jgcompany.central

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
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
            lastFix = SystemClock.elapsedRealtime()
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

    fun heading(): String {
        if (bearing < 0) return "--"
        val dirs = arrayOf("N", "NE", "L", "SE", "S", "SO", "O", "NO")
        return dirs[(((bearing + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)]
    }
}

/** Serviço vazio: só existe para o Android deixar a tela inicial ler o que está tocando. */
class MediaListener : NotificationListenerService()

/** Música tocando agora (qualquer app que use o controle de mídia do Android). */
object MediaHub : Signal() {
    var title: String? = null; private set
    var artist: String? = null; private set
    var art: Bitmap? = null; private set
    var playing = false; private set
    var duration = 0L; private set
    var permission = false; private set
    var appPkg: String? = null; private set

    private var position = 0L
    private var posTime = 0L
    private var speed = 1f
    private var msm: MediaSessionManager? = null
    private var ctrl: MediaController? = null
    private var comp: ComponentName? = null
    private val main = Handler(Looper.getMainLooper())

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = read()
        override fun onPlaybackStateChanged(state: PlaybackState?) = read()
        override fun onSessionDestroyed() = pick(null)
    }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    fun notifAllowed(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(ctx.packageName)
    }

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        permission = notifAllowed(app)
        if (!permission) { emit(); return }
        val c = ComponentName(app, MediaListener::class.java)
        comp = c
        val m = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm = m
        try {
            m.addOnActiveSessionsChangedListener(sessions, c, main)
            pick(m.getActiveSessions(c))
        } catch (_: SecurityException) {
            permission = false
            emit()
        }
    }

    fun stop() {
        try { msm?.removeOnActiveSessionsChangedListener(sessions) } catch (_: Exception) {}
        ctrl?.unregisterCallback(cb)
        ctrl = null
    }

    private fun pick(list: List<MediaController>?) {
        val l = list ?: try { comp?.let { msm?.getActiveSessions(it) } } catch (_: Exception) { null } ?: emptyList()
        val best = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull()
        if (best?.sessionToken != ctrl?.sessionToken) {
            ctrl?.unregisterCallback(cb)
            ctrl = best
            best?.registerCallback(cb, main)
        }
        read()
    }

    private fun read() {
        val c = ctrl
        val m = c?.metadata
        title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        duration = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val st = c?.playbackState
        playing = st?.state == PlaybackState.STATE_PLAYING
        position = st?.position ?: 0L
        posTime = st?.lastPositionUpdateTime ?: 0L
        speed = st?.playbackSpeed ?: 1f
        appPkg = c?.packageName
        emit()
    }

    fun currentPos(): Long =
        if (playing && posTime > 0) position + ((SystemClock.elapsedRealtime() - posTime) * speed).toLong() else position

    fun playPause(ctx: Context) {
        val c = ctrl
        if (c != null) {
            if (playing) c.transportControls.pause() else c.transportControls.play()
        } else key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun next(ctx: Context) {
        val c = ctrl
        if (c != null) c.transportControls.skipToNext() else key(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun prev(ctx: Context) {
        val c = ctrl
        if (c != null) c.transportControls.skipToPrevious() else key(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    /** Sem acesso à sessão: manda a tecla de mídia como o volante do carro mandaria. */
    private fun key(ctx: Context, code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
