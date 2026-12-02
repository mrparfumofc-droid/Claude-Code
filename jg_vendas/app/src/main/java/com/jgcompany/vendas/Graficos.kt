package com.jgcompany.vendas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Colunas de vendas por hora ou por dia. Uma série só: colunas neutras, a de agora no verde.
 * Tocar ou arrastar o dedo mostra o valor da coluna.
 */
class GraficoView(ctx: Context) : View(ctx) {

    private var valores = DoubleArray(0)
    private var eixo: List<Pair<Int, String>> = emptyList()
    private var destaque = -1
    private var limite = -1
    private var sel = -1

    var aoSelecionar: ((Int) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val corBarra = ctx.getColor(R.color.barra)
    private val corDestaque = ctx.getColor(R.color.accent)
    private val corSel = ctx.getColor(R.color.ink)
    private val pBarra = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pLinha = Paint().apply {
        strokeWidth = max(1f, d)
        color = ctx.getColor(R.color.line)
    }
    private val pTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        color = ctx.getColor(R.color.ink3)
    }
    private val caminho = Path()
    private val limpar = Runnable { selecionar(-1) }
    private var toqueX = 0f
    private var toqueY = 0f

    fun dados(valores: DoubleArray, eixo: List<Pair<Int, String>>, destaque: Int, limite: Int) {
        this.valores = valores
        this.eixo = eixo
        this.destaque = destaque
        this.limite = limite
        removeCallbacks(limpar)
        sel = -1
        invalidate()
    }

    private fun ultimo(): Int = if (limite >= 0) min(limite, valores.size - 1) else valores.size - 1

    /** Teto "redondo" cuja metade também é um número limpo. */
    private fun teto(maximo: Double): Double {
        if (maximo <= 0.0) {
            return 1.0
        }
        val base = 10.0.pow(floor(log10(maximo)))
        val m = maximo / base
        val passo = doubleArrayOf(1.0, 2.0, 4.0, 6.0, 8.0, 10.0).first { it >= m - 1e-9 }
        return passo * base
    }

    private fun compacto(v: Double): String {
        if (v >= 1000.0) {
            val mil = v / 1000.0
            return if (mil == floor(mil)) mil.toInt().toString() + " mil" else String.format("%.1f mil", mil).replace('.', ',')
        }
        return if (v == floor(v)) v.toInt().toString() else String.format("%.1f", v).replace('.', ',')
    }

    private fun margemEsq(tetoV: Double): Float =
        max(pTexto.measureText(compacto(tetoV)), pTexto.measureText(compacto(tetoV / 2))) + 8 * d

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val n = valores.size
        if (n == 0) {
            return
        }
        val w = width.toFloat()
        val base = height - 22 * d
        val topo = 10 * d
        var maximo = 0.0
        for (i in 0..ultimo()) {
            maximo = max(maximo, valores[i])
        }
        val tetoV = teto(maximo)
        val x0 = margemEsq(tetoV)

        // grade: teto, metade e a linha de base
        for (f in floatArrayOf(1f, 0.5f)) {
            val y = base - (base - topo) * f
            c.drawLine(x0, y, w, y, pLinha)
            if (maximo > 0.0) {
                c.drawText(compacto(tetoV * f), 0f, y + pTexto.textSize * 0.35f, pTexto)
            }
        }
        c.drawLine(x0, base, w, base, pLinha)

        val slot = (w - x0) / n
        val larg = min(24 * d, max(2 * d, slot - 2 * d))
        for (i in 0..ultimo()) {
            val v = valores[i]
            if (v <= 0.0) {
                continue
            }
            val h = max(2 * d, ((base - topo) * (v / tetoV)).toFloat())
            val x = x0 + slot * i + (slot - larg) / 2
            val r = min(min(4 * d, larg / 2), h)
            pBarra.color = if (i == sel) corSel else if (i == destaque) corDestaque else corBarra
            caminho.reset()
            caminho.addRoundRect(x, base - h, x + larg, base, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
            c.drawPath(caminho, pBarra)
        }

        for ((i, t) in eixo) {
            val cx = x0 + slot * i + slot / 2
            val tw = pTexto.measureText(t)
            val x = min(max(cx - tw / 2, x0), w - tw)
            c.drawText(t, x, height - 6 * d, pTexto)
        }
    }

    private fun indice(x: Float): Int {
        val n = valores.size
        if (n == 0) {
            return -1
        }
        var maximo = 0.0
        for (i in 0..ultimo()) {
            maximo = max(maximo, valores[i])
        }
        val x0 = margemEsq(teto(maximo))
        val slot = (width - x0) / n
        if (slot <= 0f) {
            return -1
        }
        val i = floor((x - x0) / slot).toInt()
        return min(max(i, 0), ultimo())
    }

    private fun selecionar(i: Int) {
        if (i != sel) {
            sel = i
            invalidate()
            aoSelecionar?.invoke(i)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                toqueX = e.x
                toqueY = e.y
                removeCallbacks(limpar)
                selecionar(indice(e.x))
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.x - toqueX) > abs(e.y - toqueY)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                selecionar(indice(e.x))
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                postDelayed(limpar, 3000L)
            }
            MotionEvent.ACTION_CANCEL -> postDelayed(limpar, 3000L)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Barra fina de proporção (quanto cada conta vendeu em relação à que mais vendeu). */
class BarraView(ctx: Context) : View(ctx) {

    private val d = resources.displayMetrics.density
    private val pTrilho = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ctx.getColor(R.color.line) }
    private val pCheio = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fracao = 0f

    fun valor(fracao: Float, cor: Int) {
        this.fracao = min(max(fracao, 0f), 1f)
        pCheio.color = cor
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2
        c.drawRoundRect(0f, 0f, w, h, r, r, pTrilho)
        if (fracao > 0f) {
            c.drawRoundRect(0f, 0f, max(h, w * fracao), h, r, r, pCheio)
        }
    }
}
