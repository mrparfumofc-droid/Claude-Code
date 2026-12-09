package com.jgcompany.central

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/*
 * "Kia" sem apertar nada. Tudo offline, com o Vosk:
 *  - o modelo inglês pequeno conhece a palavra "Kia" (o português não tem) e só procura por ela;
 *  - o que foi dito logo depois ("Kia, abaixa o volume") é lido pelo modelo português.
 * Os dois modelos (~70 MB) são baixados uma vez e ficam na central.
 */

object VoskModels {
    const val EN = "vosk-model-small-en-us-0.15"
    const val PT = "vosk-model-small-pt-0.3"
    private const val URL_BASE = "https://alphacephei.com/vosk/models/"

    @Volatile var downloading = false; private set
    @Volatile var progress = ""; private set
    @Volatile private var en: Model? = null
    @Volatile private var pt: Model? = null
    private val main = Handler(Looper.getMainLooper())

    fun dir(c: Context, name: String) = File(c.filesDir, "vosk/$name")
    private fun done(c: Context, name: String) = File(dir(c, name), ".pronto").exists()
    fun ready(c: Context) = done(c, EN) && done(c, PT)

    /** Baixa o que faltar; [onChange] é chamado na tela (progresso e fim). */
    fun download(c: Context, onChange: (() -> Unit)? = null) {
        if (downloading || ready(c)) return
        downloading = true
        val app = c.applicationContext
        Thread {
            var ok = true
            for ((i, name) in listOf(EN, PT).withIndex()) {
                if (done(app, name)) continue
                ok = ok && fetch(app, name, i + 1) { main.post { onChange?.invoke() } }
            }
            downloading = false
            progress = if (ok) "" else "Não consegui baixar. Confira a internet e tente de novo."
            main.post {
                onChange?.invoke()
                if (ok && Prefs.wake) WakeService.start(app)
            }
        }.start()
    }

    private fun fetch(c: Context, name: String, part: Int, tick: () -> Unit): Boolean {
        val tmp = File(c.filesDir, "vosk/$name.tmp")
        return try {
            tmp.deleteRecursively(); tmp.mkdirs()
            val con = URL("$URL_BASE$name.zip").openConnection() as HttpURLConnection
            con.connectTimeout = 15000; con.readTimeout = 30000
            val total = con.contentLengthLong.coerceAtLeast(1)
            var read = 0L
            var shown = -1
            val counting = object : java.io.FilterInputStream(con.inputStream) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n > 0) {
                        read += n
                        val pct = (read * 100 / total).toInt()
                        if (pct != shown) { shown = pct; progress = "Baixando a voz do Kia ($part de 2): $pct%"; tick() }
                    }
                    return n
                }
            }
            ZipInputStream(counting.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val rel = e.name.substringAfter('/', "")          // tira a pasta de cima do zip
                    if (rel.isEmpty() || rel.contains("..")) continue
                    val out = File(tmp, rel)
                    if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); out.outputStream().use { z.copyTo(it) } }
                }
            }
            val dst = dir(c, name)
            dst.deleteRecursively()
            if (!tmp.renameTo(dst)) return false
            File(dst, ".pronto").writeText("ok")
            true
        } catch (_: Exception) {
            tmp.deleteRecursively(); false
        }
    }

    fun en(c: Context): Model? = en ?: synchronized(this) { en ?: load(c, EN).also { en = it } }
    fun pt(c: Context): Model? = pt ?: synchronized(this) { pt ?: load(c, PT).also { pt = it } }

    private fun load(c: Context, name: String): Model? = try {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        Model(dir(c, name).absolutePath)
    } catch (_: Throwable) { null }
}

/**
 * Fica ouvindo só a palavra "Kia" (serviço com o ícone do microfone na barra do Android).
 * Para enquanto o assistente conversa, para o microfone ficar livre.
 */
class WakeService : Service() {
    companion object {
        private const val CH = "kia"
        private const val RATE = 16000
        /** "Kia" com menos certeza do que isso é ignorado ("o que é isso", "quiabo"...). */
        private const val MIN_CONF = 0.9
        @Volatile private var instance: WakeService? = null
        @Volatile private var held = false

        fun start(c: Context) {
            val i = Intent(c, WakeService::class.java)
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) } catch (_: Exception) {}
        }

        fun stop(c: Context) { try { c.stopService(Intent(c, WakeService::class.java)) } catch (_: Exception) {} }

        /** Solta o microfone (o assistente vai ouvir). */
        fun pause() { held = true; instance?.stopMic() }

        /** Volta a esperar o "Kia". */
        fun resume() { held = false; instance?.startMic() }

        val listening get() = instance?.th != null
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var run = false
    private var th: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        goForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (!Prefs.wake) { stopSelf(); return START_NOT_STICKY }
        startMic()
        return START_STICKY
    }

    override fun onDestroy() {
        stopMic()
        instance = null
        super.onDestroy()
    }

    private fun goForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, "Assistente Kia", NotificationManager.IMPORTANCE_MIN))
            Notification.Builder(this, CH)
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = b.setSmallIcon(R.drawable.ic_mic).setContentTitle("Diga “Kia” para falar com a central")
            .setContentText("Escuta offline, só a palavra Kia").setOngoing(true).setContentIntent(open).build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, n)
        } catch (_: Exception) {}
    }

    private fun startMic() {
        if (th != null || held || !Prefs.wake || !VoskModels.ready(this)) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        run = true
        th = Thread({ loop() }, "kia").apply { start() }
    }

    private fun stopMic() {
        run = false
        val t = th ?: return
        th = null
        if (t !== Thread.currentThread()) try { t.join(1500) } catch (_: Exception) {}
    }

    private fun loop() {
        val me = Thread.currentThread()
        var heard: String? = null
        var ar: AudioRecord? = null
        try {
            val en = VoskModels.en(this) ?: return
            val rec = Recognizer(en, RATE.toFloat(), "[\"kia\", \"hey kia\", \"[unk]\"]").apply { setWords(true) }
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            ar = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
            if (ar.state != AudioRecord.STATE_INITIALIZED) return
            ar.startRecording()
            val ring = ShortArray(RATE * 12)       // últimos 12 s, para ler o comando dito junto com o "Kia"
            val buf = ShortArray(RATE / 10)
            var total = 0L
            var floor = -1.0                    // ruído de fundo do carro (sobe devagar, desce rápido)
            fun read(): Double {
                val n = ar.read(buf, 0, buf.size)
                if (n <= 0) return -1.0
                var sum = 0.0
                for (i in 0 until n) { ring[((total + i) % ring.size).toInt()] = buf[i]; sum += buf[i] * buf[i].toDouble() }
                total += n
                val rms = Math.sqrt(sum / n)
                floor = if (floor < 0) rms else if (rms < floor) (floor + rms) / 2 else floor * 0.995 + rms * 0.005
                return rms
            }
            while (run) {
                if (read() < 0) break
                if (!rec.acceptWaveForm(buf, buf.size)) continue
                val end = kiaEnd(rec.result) ?: continue
                // achou o "Kia": espera o pedido terminar (0,8 s de silêncio) ou 1,2 s sem ninguém falar
                val from = (end * RATE).toLong() + RATE / 10
                val thr = floor * 2.5 + 150
                var spoke = false
                var j = from
                while (j + buf.size <= total) {                 // o que já tinha chegado depois do "Kia"
                    var s = 0.0
                    for (i in 0 until buf.size) { val x = ring[((j + i) % ring.size).toInt()].toDouble(); s += x * x }
                    if (Math.sqrt(s / buf.size) > thr) spoke = true
                    j += buf.size
                }
                var quiet = 0; var waited = 0
                while (run && waited < 80) {
                    val rms = read(); if (rms < 0) break
                    waited++
                    if (rms > thr) { spoke = true; quiet = 0 } else quiet++
                    if ((spoke && quiet >= 8) || (!spoke && waited >= 12)) break
                }
                val len = total - from
                heard = if (spoke && len > RATE * 7 / 10 && len < ring.size) {
                    val tail = ShortArray(len.toInt()) { ring[((from + it) % ring.size).toInt()] }
                    readPt(tail)
                } else ""
                break
            }
            rec.close()
        } catch (_: Throwable) {
        } finally {
            try { ar?.stop() } catch (_: Exception) {}
            ar?.release()
        }
        val said = heard ?: return
        main.post {
            if (th === me) th = null
            if (held) return@post
            held = true
            Voz.wake(this, said)
        }
    }

    /** Fim (em segundos) do "Kia" dito com certeza, ou nulo. */
    private fun kiaEnd(json: String): Double? {
        val ws = JSONObject(json).optJSONArray("result") ?: return null
        for (i in 0 until ws.length()) {
            val w = ws.getJSONObject(i)
            if (w.optString("word") == "kia" && w.optDouble("conf") >= MIN_CONF) return w.optDouble("end")
        }
        return null
    }

    private fun readPt(pcm: ShortArray): String = try {
        val pt = VoskModels.pt(this)
        if (pt == null) "" else Recognizer(pt, RATE.toFloat()).use { r ->
            r.acceptWaveForm(pcm, pcm.size)
            JSONObject(r.finalResult).optString("text").trim()
        }
    } catch (_: Throwable) { "" }
}

/** Ouve uma frase com o Vosk em português (para centrais sem o reconhecimento do Google). */
class VoskOuvido(private val c: Context, private val ui: VoiceOverlay, private val done: (String?) -> Unit) : Ear {
    @Volatile private var run = false
    private val main = Handler(Looper.getMainLooper())

    override fun start() {
        run = true
        Thread {
            var text: String? = null
            var ar: AudioRecord? = null
            try {
                val pt = VoskModels.pt(c) ?: return@Thread finish(null)
                val rate = 16000
                Recognizer(pt, rate.toFloat()).use { rec ->
                    val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                    ar = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate))
                    ar!!.startRecording()
                    val buf = ShortArray(rate / 10)
                    val t0 = System.currentTimeMillis()
                    var spoke = false
                    while (run) {
                        val n = ar!!.read(buf, 0, buf.size)
                        if (n <= 0) break
                        var sum = 0.0
                        for (i in 0 until n) sum += buf[i] * buf[i].toDouble()
                        val db = (10 * kotlin.math.log10(sum / n + 1) - 40).toFloat() / 3f
                        main.post { ui.level(db) }
                        if (rec.acceptWaveForm(buf, n)) {
                            val t = JSONObject(rec.result).optString("text").trim()
                            if (t.isNotEmpty()) { text = t; break }
                        } else {
                            val p = JSONObject(rec.partialResult).optString("partial").trim()
                            if (p.isNotEmpty()) { spoke = true; main.post { ui.heard(p) } }
                        }
                        if (!spoke && System.currentTimeMillis() - t0 > 8000) break
                    }
                    if (text == null && run) text = JSONObject(rec.finalResult).optString("text").trim().ifEmpty { null }
                }
            } catch (_: Throwable) {
            } finally {
                try { ar?.stop() } catch (_: Exception) {}
                ar?.release()
            }
            finish(text)
        }.start()
    }

    private fun finish(t: String?) { main.post { if (run) { run = false; done(t) } } }

    override fun stop() { run = false }
}
