package com.jgcompany.central

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Unidade de medida da tela: tudo é desenhado pensando numa tela de 1000 x 600 "u".
 * Numa central 1024x600 1u ≈ 1px; numa 1280x720 1u = 1,2px; e assim por diante.
 * Assim o mesmo layout preenche qualquer central, seja qual for a densidade que o fabricante pôs.
 */
object Ui {
    var k = 1f
    fun init(w: Int, h: Int) {
        k = minOf(h / 600f, w / 1000f).coerceAtLeast(0.4f)
    }
}

fun u(v: Number): Int = (v.toFloat() * Ui.k).roundToInt()
fun uf(v: Number): Float = v.toFloat() * Ui.k

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

val BR: Locale = Locale("pt", "BR")

object Fonts {
    /** Fontes escolhíveis em Ajustes (arquivos em assets/fonts, licença OFL — as mesmas do GDM Launcher). */
    val families = listOf("padrao" to "Padrão do Android", "exo2" to "Exo 2", "rajdhani" to "Rajdhani", "montserrat" to "Montserrat", "outfit" to "Outfit")
    private val files = mapOf("exo2" to "Exo2", "rajdhani" to "Rajdhani", "montserrat" to "Montserrat", "outfit" to "Outfit")
    var assets: android.content.res.AssetManager? = null
    /** Família em uso (vem de Prefs.font). */
    var family = "padrao"
    private val cache = HashMap<String, Typeface>()

    private fun pick(w: Int, sys: Typeface): Typeface {
        val f = files[family] ?: return sys
        val am = assets ?: return sys
        return cache.getOrPut("$f-$w") { try { Typeface.createFromAsset(am, "fonts/$f-$w.ttf") } catch (_: Exception) { sys } }
    }

    private val sThin: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    private val sLight: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val sRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sMedium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val sBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    val thin: Typeface get() = pick(400, sThin)
    val light: Typeface get() = pick(400, sLight)
    val regular: Typeface get() = pick(400, sRegular)
    val medium: Typeface get() = pick(500, sMedium)
    val bold: Typeface get() = pick(600, sBold)
    val condensed: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    val condensedBold: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    val condensedLight: Typeface = Typeface.create("sans-serif-condensed-light", Typeface.NORMAL)
    val serif: Typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    val serifBold: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    val mono: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
}

fun round(fill: Int, radius: Number, stroke: Int = 0, strokeW: Number = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(fill)
        cornerRadius = uf(radius)
        if (strokeW.toFloat() > 0f) setStroke(uf(strokeW).roundToInt().coerceAtLeast(1), stroke)
    }

fun grad(
    colors: IntArray,
    radius: Number = 0,
    orient: GradientDrawable.Orientation = GradientDrawable.Orientation.TOP_BOTTOM,
    stroke: Int = 0,
    strokeW: Number = 0,
): GradientDrawable = GradientDrawable(orient, colors).apply {
    cornerRadius = uf(radius)
    if (strokeW.toFloat() > 0f) setStroke(uf(strokeW).roundToInt().coerceAtLeast(1), stroke)
}

fun radial(colors: IntArray, radiusU: Number): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
    gradientType = GradientDrawable.RADIAL_GRADIENT
    gradientRadius = uf(radiusU)
    setGradientCenter(0.5f, 0.45f)
}

fun circle(fill: Int, stroke: Int = 0, strokeW: Number = 0): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(fill)
    if (strokeW.toFloat() > 0f) setStroke(uf(strokeW).roundToInt().coerceAtLeast(1), stroke)
}

/** Cor com transparência (0..255). */
fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

fun <T : TextView> T.style(size: Number, color: Int, tf: Typeface = Fonts.regular, gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL): T {
    setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(size))
    setTextColor(color)
    typeface = tf
    this.gravity = gravity
    includeFontPadding = false
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    return this
}

fun <T : TextView> T.glow(color: Int, radius: Number = 14): T {
    setShadowLayer(uf(radius), 0f, 0f, color)
    return this
}

fun Context.label(s: String, size: Number, color: Int, tf: Typeface = Fonts.regular, gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL): TextView =
    TextView(this).style(size, color, tf, gravity).apply { text = s }

fun Context.icon(res: Int, color: Int): ImageView = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(color)
    scaleType = ImageView.ScaleType.FIT_CENTER
}

fun lin(w: Int, h: Int, weight: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0, g: Int = -1) =
    LinearLayout.LayoutParams(w, h, weight).apply {
        setMargins(l, t, r, b)
        if (g != -1) gravity = g
    }

fun fr(w: Int, h: Int, g: Int = Gravity.NO_GRAVITY, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
    FrameLayout.LayoutParams(w, h, g).apply { setMargins(l, t, r, b) }

fun Context.row(gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    this.gravity = gravity
}

fun Context.col(gravity: Int = Gravity.NO_GRAVITY): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    this.gravity = gravity
}

fun Context.space(): View = View(this)

/** Encolhe um pouco ao tocar — resposta imediata ao dedo, sem atrapalhar o clique. */
@SuppressLint("ClickableViewAccessibility")
fun <T : View> T.pressable(scale: Float = 0.95f): T {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(scale).scaleY(scale).setDuration(80).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }
    return this
}

fun <T : View> T.onTap(f: () -> Unit): T {
    setOnClickListener { f() }
    return this
}

fun <T : View> T.bg(d: Drawable?): T {
    background = d
    return this
}

fun <T : View> T.pad(l: Number, t: Number = l, r: Number = l, b: Number = t): T {
    setPadding(u(l), u(t), u(r), u(b))
    return this
}

/** Recorta o conteúdo no formato do fundo (cantos arredondados de capas de álbum etc.). */
fun <T : View> T.clip(): T {
    clipToOutline = true
    return this
}

fun String.capitalizeBr(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(BR) else it.toString() }

/** Mesma cor, mais escura ([f] < 1) ou mais clara (> 1). */
fun shade(color: Int, f: Float): Int {
    fun ch(x: Int) = (x * f).toInt().coerceIn(0, 255)
    return (color and 0xFF000000.toInt()) or (ch(color shr 16 and 0xFF) shl 16) or (ch(color shr 8 and 0xFF) shl 8) or ch(color and 0xFF)
}
