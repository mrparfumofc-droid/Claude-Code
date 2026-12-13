package com.jgcompany.vendas

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** Movimento desligado nas fotos de teste (o quadro precisa sair parado e completo). */
object Movimento {
    @Volatile
    var desligado = false
}

/**
 * Régua do app: medidas, cores, letras e formas. Uma família só (Outfit) em três pesos;
 * números sempre com algarismos de mesma largura.
 */
class Ui(val ctx: Context) {
    private val dm = ctx.resources.displayMetrics

    fun dp(v: Int): Int = (v * dm.density).roundToInt()
    fun dpf(v: Float): Float = v * dm.density
    fun sp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm)
    fun cor(id: Int): Int = ctx.getColor(id)

    private fun fonte(id: Int, reserva: Typeface): Typeface = try {
        ctx.resources.getFont(id)
    } catch (_: Exception) {
        reserva
    }

    val regular: Typeface by lazy { fonte(R.font.outfit_regular, Typeface.DEFAULT) }
    val medio: Typeface by lazy { fonte(R.font.outfit_medium, Typeface.create("sans-serif-medium", Typeface.NORMAL)) }
    val forte: Typeface by lazy { fonte(R.font.outfit_semibold, Typeface.DEFAULT_BOLD) }

    fun texto(t: String, tamanho: Float, corId: Int, fonte: Typeface = regular): TextView {
        val v = TextView(ctx)
        v.text = t
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, tamanho)
        v.setTextColor(cor(corId))
        v.typeface = fonte
        v.includeFontPadding = false
        v.fontFeatureSettings = "tnum"
        return v
    }

    fun caixa(corFundo: Int, raioDp: Float, corBorda: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(corFundo)
        g.cornerRadius = dpf(raioDp)
        if (corBorda != 0) {
            g.setStroke(maxOf(1, dp(1)), corBorda)
        }
        return g
    }

    /** Cartão padrão: superfície com contorno fino, sem sombra. */
    fun cartao(): GradientDrawable = caixa(cor(R.color.surface), 24f, cor(R.color.line))

    fun bolinha(cor: Int): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(cor)
        return g
    }

    fun toque(v: View, semBorda: Boolean = false) {
        val tv = TypedValue()
        val attr = if (semBorda) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground
        if (ctx.theme.resolveAttribute(attr, tv, true) && tv.resourceId != 0) {
            v.foreground = ctx.getDrawable(tv.resourceId)
        }
        v.isClickable = true
        v.isFocusable = true
    }

    fun lp(w: Int, h: Int, topo: Int = 0, peso: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, peso)
        p.topMargin = dp(topo)
        return p
    }

    fun coluna(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    fun linha(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = android.view.Gravity.CENTER_VERTICAL
        return l
    }

    fun fio(): View {
        val v = View(ctx)
        v.setBackgroundColor(cor(R.color.line))
        v.layoutParams = LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1)))
        return v
    }

    fun botao(t: String, cheio: Boolean = true): TextView {
        val b = texto(t, 15f, if (cheio) R.color.accent_ink else R.color.ink, medio)
        b.gravity = android.view.Gravity.CENTER
        b.background = if (cheio) caixa(cor(R.color.accent), 16f) else caixa(cor(R.color.surface), 16f, cor(R.color.line))
        b.setPadding(dp(18), 0, dp(18), 0)
        b.minHeight = dp(48)
        b.minWidth = dp(64)
        toque(b)
        return b
    }

    /** Tinta legível sobre uma cor de conta: clara ou escura conforme o brilho do fundo. */
    fun tintaSobre(fundo: Int): Int {
        val l = (0.299 * Color.red(fundo) + 0.587 * Color.green(fundo) + 0.114 * Color.blue(fundo)) / 255.0
        return if (l > 0.62) 0xFF14180F.toInt() else 0xFFFFFFFF.toInt()
    }

    companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        val CONTAS = intArrayOf(R.color.conta1, R.color.conta2, R.color.conta3, R.color.conta4, R.color.conta5, R.color.conta6)
    }
}
