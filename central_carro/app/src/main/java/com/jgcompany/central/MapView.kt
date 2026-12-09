package com.jgcompany.central

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.tan

/**
 * Pedaços do mapa (OpenStreetMap: grátis e sem chave, com crédito na tela; o tema escuro escurece as cores aqui no app).
 * Ficam guardados no aparelho: rua já vista aparece mesmo sem internet.
 */
object Tiles : Signal() {
    private val mem = LruCache<String, Bitmap>(180)
    private val loading = HashSet<String>()
    private val pool = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())
    var cacheDir: File? = null
    @Volatile var offline = false; private set
    private var falhas = 0

    private fun url(z: Int, x: Int, y: Int) = "https://tile.openstreetmap.org/$z/$x/$y.png"
    private val decode = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }

    private fun file(style: String, z: Int, x: Int, y: Int) = cacheDir?.let { File(it, "$style-$z-$x-$y.png") }

    fun get(style: String, z: Int, x: Int, y: Int): Bitmap? {
        val k = "$style/$z/$x/$y"
        mem.get(k)?.let { return it }
        synchronized(loading) { if (!loading.add(k)) return null }
        pool.execute {
            try {
                val b = fetch(style, z, x, y)
                if (b != null) { mem.put(k, b); main.post { emit() } }
            } finally {
                synchronized(loading) { loading.remove(k) }
            }
        }
        return null
    }

    /** Disco primeiro; senão baixa e guarda. */
    private fun fetch(style: String, z: Int, x: Int, y: Int): Bitmap? {
        val f = file(style, z, x, y)
        try {
            if (f != null && f.exists()) return BitmapFactory.decodeFile(f.path, decode)
            val con = URL(url(z, x, y)).openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 12000
            con.setRequestProperty("User-Agent", "JGCentral/1.0 (launcher pessoal de carro)")
            val bytes = try {
                if (con.responseCode != 200) return null
                con.inputStream.use { it.readBytes() }
            } finally { con.disconnect() }
            f?.let { it.parentFile?.mkdirs(); it.writeBytes(bytes) }
            falhas = 0; offline = false
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decode)
        } catch (_: Exception) {
            if (++falhas > 6) offline = true
            return null
        }
    }

    /** Só para a prévia no PC: baixa na hora o que a tela vai mostrar. */
    fun preloadSync(style: String, z: Int, x0: Int, x1: Int, y0: Int, y1: Int) {
        for (x in x0..x1) for (y in y0..y1) fetch(style, z, x, y)?.let { mem.put("$style/$z/$x/$y", it) }
    }

    /** Apaga o mapa guardado mais antigo quando passa de ~150 MB. */
    fun trim() {
        val d = cacheDir ?: return
        pool.execute {
            val fs = d.listFiles()?.sortedBy { it.lastModified() } ?: return@execute
            var total = fs.sumOf { it.length() }
            for (f in fs) { if (total < 150L * 1024 * 1024) break; total -= f.length(); f.delete() }
        }
    }

    // conta de Mercator: latitude/longitude → posição em "pedaços" no zoom z
    fun tileX(lon: Double, z: Int) = (lon + 180.0) / 360.0 * (1 shl z)
    fun tileY(lat: Double, z: Int): Double {
        val r = Math.toRadians(lat)
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (1 shl z)
    }
}

class MapStyle(
    /** true = mapa escuro (cores invertidas, água continua azul); false = mapa claro normal. */
    val dark: Boolean = true,
    val bg: Int = 0xFF15171B.toInt(),
    val grid: Int = 0xFF1F2328.toInt(),
    val car: Int = 0xFF4FC3F7.toInt(),
    val carGlow: Int = 0x664FC3F7,
    val text: Int = 0xFF8A919C.toInt(),
    /** Onde fica o carro na altura da tela (0 = topo, 1 = base): mais para baixo mostra mais rua à frente. */
    val carY: Float = 0.62f,
    val radius: Number = 0,
)

/** Mapa que segue o GPS, girando conforme o rumo do carro (frente sempre para cima). */
private const val ROUTE = 0xFF3D9BFF.toInt()

class MapView(ctx: Context, private val st: MapStyle) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tp = Paint(Paint.FILTER_BITMAP_FLAG).apply { if (st.dark) colorFilter = ColorMatrixColorFilter(darkMatrix()) }
    private val rect = RectF()
    private val arrow = Path()
    private val route = Path()
    private var shownX = Double.NaN
    private var shownY = Double.NaN
    private var shownBearing = Float.NaN
    private var shownZ = 16
    private val l: () -> Unit = { invalidate() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Speed.listen(l); Tiles.listen(l); Rota.listen(l) }
    override fun onDetachedFromWindow() { Speed.unlisten(l); Tiles.unlisten(l); Rota.unlisten(l); super.onDetachedFromWindow() }

    private fun zoomFor(kmh: Float) = when {
        kmh > 100 -> 15
        kmh > 50 -> 16
        else -> 17
    }

    /** Inverte as cores e gira o tom 180° (como "modo escuro" de site): ruas escuras, água azul, texto claro. */
    private fun darkMatrix(): ColorMatrix {
        val inv = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ))
        val hue = ColorMatrix(floatArrayOf(
            -0.574f, 1.43f, 0.144f, 0f, 0f,
            0.426f, 0.43f, 0.144f, 0f, 0f,
            0.426f, 1.43f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
        val dim = ColorMatrix(floatArrayOf(
            0.78f, 0f, 0f, 0f, 4f,
            0f, 0.78f, 0f, 0f, 7f,
            0f, 0f, 0.78f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f,
        ))
        val calm = ColorMatrix().apply { setSaturation(0.45f) }   // menos cor = menos poluição de ícones
        inv.postConcat(hue); inv.postConcat(calm); inv.postConcat(dim)
        return inv
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        p.style = Paint.Style.FILL
        p.color = st.bg
        c.drawRect(0f, 0f, w, h, p)

        val hasPos = !Speed.lat.isNaN()
        val lat = if (hasPos) Speed.lat else -15.79
        val lon = if (hasPos) Speed.lon else -47.88
        val z = zoomFor(Speed.kmh)
        if (z != shownZ) { shownZ = z; shownX = Double.NaN }
        val tx = Tiles.tileX(lon, z); val ty = Tiles.tileY(lat, z)

        // desliza suave até a posição nova (o GPS só atualiza a cada meio segundo)
        var moving = false
        if (shownX.isNaN()) { shownX = tx; shownY = ty } else {
            shownX += (tx - shownX) * 0.2; shownY += (ty - shownY) * 0.2
            if (abs(tx - shownX) > 0.0005 || abs(ty - shownY) > 0.0005) moving = true
        }
        if (shownBearing.isNaN()) shownBearing = if (Speed.bearing >= 0) Speed.bearing else 0f
        val target = if (Speed.bearing >= 0) Speed.bearing else shownBearing
        var d = target - shownBearing
        if (d > 180) d -= 360; if (d < -180) d += 360
        shownBearing = (shownBearing + d * 0.15f + 360f) % 360f
        if (abs(d) > 0.5f) moving = true

        val cx = w / 2f; val cy = h * st.carY
        val tile = uf(150)
        val reach = hypot(max(cx, w - cx), max(cy, h - cy)) / tile + 1
        c.save()
        c.rotate(-shownBearing, cx, cy)
        val n = 1 shl z
        if (hasPos) {
            for (ix in floor(shownX - reach).toInt()..floor(shownX + reach).toInt()) {
                for (iy in floor(shownY - reach).toInt()..floor(shownY + reach).toInt()) {
                    if (iy < 0 || iy >= n) continue
                    val left = cx + ((ix - shownX) * tile).toFloat()
                    val top = cy + ((iy - shownY) * tile).toFloat()
                    rect.set(left, top, left + tile + 0.5f, top + tile + 0.5f)
                    val b = Tiles.get("osm", z, ((ix % n) + n) % n, iy)
                    if (b != null) c.drawBitmap(b, null, rect, tp) else drawEmpty(c)
                }
            }
        } else {
            rect.set(-w, -h, w * 2, h * 2); drawEmpty(c)
        }
        if (hasPos) drawRoute(c, z, cx, cy, tile)
        c.restore()

        // o carro
        if (hasPos) {
            val s = uf(18)
            p.color = st.carGlow
            c.drawCircle(cx, cy, s * 1.9f, p)
            arrow.reset()
            arrow.moveTo(cx, cy - s)
            arrow.lineTo(cx + s * 0.75f, cy + s * 0.8f)
            arrow.lineTo(cx, cy + s * 0.35f)
            arrow.lineTo(cx - s * 0.75f, cy + s * 0.8f)
            arrow.close()
            p.color = 0xFFFFFFFF.toInt()
            p.style = Paint.Style.STROKE; p.strokeWidth = uf(3); p.strokeJoin = Paint.Join.ROUND
            c.drawPath(arrow, p)
            p.style = Paint.Style.FILL; p.color = st.car
            c.drawPath(arrow, p)
        }

        // distância e tempo que faltam, logo acima do carro
        if (hasPos && Rota.active) {
            val t = Rota.info()
            if (t.isNotEmpty()) {
                p.textSize = uf(17); p.typeface = Fonts.bold; p.textAlign = Paint.Align.CENTER
                val tw = p.measureText(t) / 2f + uf(16)
                val ty = cy - uf(62)
                rect.set(cx - tw, ty - uf(17), cx + tw, ty + uf(17))
                p.color = 0xE6101820.toInt(); c.drawRoundRect(rect, uf(17), uf(17), p)
                p.style = Paint.Style.STROKE; p.strokeWidth = uf(1.5f); p.color = ROUTE
                c.drawRoundRect(rect, uf(17), uf(17), p); p.style = Paint.Style.FILL
                p.color = 0xFFFFFFFF.toInt(); c.drawText(t, cx, ty + uf(6), p)
            }
        }

        // avisos e crédito obrigatório do mapa
        p.textAlign = Paint.Align.CENTER; p.color = st.text; p.textSize = uf(17); p.typeface = Fonts.medium
        when {
            !Speed.allowed -> c.drawText("Toque no velocímetro para ligar o GPS", cx, h * 0.5f, p)
            !hasPos -> c.drawText("Procurando GPS…", cx, h * 0.5f, p)
            Tiles.offline -> c.drawText("Sem internet: mostrando só ruas já vistas", cx, uf(30), p)
        }
        p.textAlign = Paint.Align.RIGHT; p.textSize = uf(11); p.typeface = Fonts.regular
        p.color = st.text and 0x00FFFFFF or 0xAA000000.toInt()
        c.drawText("© OpenStreetMap", w - uf(10), h - uf(8), p)

        if (moving) postInvalidateOnAnimation()
    }

    /** Linha da rota (azul, como nos apps de mapa) e o pino do destino. Desenhado no mapa já girado. */
    private fun drawRoute(c: Canvas, z: Int, cx: Float, cy: Float, tile: Float) {
        val d = Rota.dest ?: return
        fun sx(lon: Double) = cx + ((Tiles.tileX(lon, z) - shownX) * tile).toFloat()
        fun sy(lat: Double) = cy + ((Tiles.tileY(lat, z) - shownY) * tile).toFloat()
        val pts = Rota.pts
        val n = pts.size / 2
        if (n >= 2) {
            route.reset()
            route.moveTo(cx, cy)
            for (i in Rota.next until n) route.lineTo(sx(pts[i * 2 + 1]), sy(pts[i * 2]))
            p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
            p.color = 0xFF0B3C8C.toInt(); p.strokeWidth = uf(13)
            c.drawPath(route, p)
            p.color = ROUTE; p.strokeWidth = uf(8.5f)
            c.drawPath(route, p)
            p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        }
        val x = sx(d.lon); val y = sy(d.lat)
        p.color = 0x55E53945; c.drawCircle(x, y, uf(20), p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(x, y, uf(11), p)
        p.color = 0xFFE53945.toInt(); c.drawCircle(x, y, uf(8), p)
    }

    private fun drawEmpty(c: Canvas) {
        p.color = st.bg; c.drawRect(rect, p)
        p.color = st.grid; p.style = Paint.Style.STROKE; p.strokeWidth = 1f
        c.drawRect(rect, p)
        p.style = Paint.Style.FILL
    }
}
