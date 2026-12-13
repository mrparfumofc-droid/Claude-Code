package com.jgcompany.vendas

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Cartão principal. O fundo é desenhado à mão: verde-tinta em degradê e, no canto, as linhas
 * onduladas de cédula e livro-caixa (guilhochê), com um fio de latão a cada três.
 */
class HeroCard(ctx: Context, private val ui: Ui) : FrameLayout(ctx) {

    private val raio = ui.dpf(28f)
    private val fundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, ui.dpf(0.8f))
    }
    private val recorte = Path()
    private val curva = Path()
    private val corLatao = ui.cor(R.color.latao)

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fundo.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            ui.cor(R.color.hero1), ui.cor(R.color.hero2), Shader.TileMode.CLAMP
        )
        recorte.reset()
        recorte.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), raio, raio, Path.Direction.CW)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.save()
        c.clipPath(recorte)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fundo)
        // rosácea com centro fora do canto de cima, à direita
        val cx = width + ui.dpf(20f)
        val cy = -ui.dpf(26f)
        val amplitude = ui.dpf(4.5f)
        for (k in 0 until 11) {
            val raioBase = ui.dpf(56f) + k * ui.dpf(19f)
            // as linhas somem aos poucos ao se afastar do canto, para não brigar com o número
            val forca = 1f - k / 12f
            val alfa = if (k % 3 == 1) (0x40 * forca).toInt() else (0x18 * forca).toInt()
            traco.color = ((if (k % 3 == 1) corLatao else 0xFFFFFF) and 0x00FFFFFF) or (alfa shl 24)
            curva.reset()
            var grau = 82.0
            var primeiro = true
            while (grau <= 188.0) {
                val rad = Math.toRadians(grau)
                val r = raioBase + amplitude * sin(rad * 18.0 + k * 0.9).toFloat()
                val x = cx + r * cos(rad).toFloat()
                val y = cy + r * sin(rad).toFloat()
                if (primeiro) {
                    curva.moveTo(x, y)
                    primeiro = false
                } else {
                    curva.lineTo(x, y)
                }
                grau += 0.6
            }
            c.drawPath(curva, traco)
        }
        c.restore()
    }
}

/**
 * Colunas de vendas por hora ou por dia. Uma série só: colunas neutras, a de agora no verde.
 * Tocar ou arrastar o dedo abre a etiqueta da coluna; sem toque, a etiqueta discreta marca o pico.
 */
class GraficoView(ctx: Context, private val ui: Ui) : View(ctx) {

    private var valores = DoubleArray(0)
    private var rotulos: List<String> = emptyList()
    private var eixo: List<Pair<Int, String>> = emptyList()
    private var destaque = -1
    private var limite = -1
    private var sel = -1
    private var cresce = 1f
    private var animador: ValueAnimator? = null

    private val corBarra = ui.cor(R.color.barra)
    private val corDestaque = ui.cor(R.color.accent)
    private val corTinta = ui.cor(R.color.ink)
    private val corPapel = ui.cor(R.color.surface)
    private val pBarra = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pLinha = Paint().apply {
        strokeWidth = max(1f, ui.dpf(1f))
        color = ui.cor(R.color.line)
    }
    private val pEixo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = ui.sp(11f)
        color = ui.cor(R.color.ink3)
        typeface = ui.regular
        fontFeatureSettings = "tnum"
    }
    private val pPico = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = ui.sp(11f)
        color = ui.cor(R.color.ink2)
        typeface = ui.medio
        fontFeatureSettings = "tnum"
    }
    private val pEtiqueta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = ui.sp(12f)
        color = corPapel
        typeface = ui.medio
        fontFeatureSettings = "tnum"
    }
    private val pBolha = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corTinta }
    private val caminho = Path()
    private val limpar = Runnable { selecionar(-1) }
    private var toqueX = 0f
    private var toqueY = 0f

    fun dados(
        valores: DoubleArray, rotulos: List<String>, eixo: List<Pair<Int, String>>,
        destaque: Int, limite: Int, animar: Boolean,
    ) {
        this.valores = valores
        this.rotulos = rotulos
        this.eixo = eixo
        this.destaque = destaque
        this.limite = limite
        removeCallbacks(limpar)
        sel = -1
        animador?.cancel()
        if (animar && !Movimento.desligado) {
            cresce = 0f
            val a = ValueAnimator.ofFloat(0f, 1f)
            a.duration = 420L
            a.interpolator = DecelerateInterpolator(2.2f)
            a.addUpdateListener {
                cresce = it.animatedValue as Float
                invalidate()
            }
            animador = a
            a.start()
        } else {
            cresce = 1f
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        animador?.cancel()
        removeCallbacks(limpar)
        super.onDetachedFromWindow()
    }

    private fun ultimo(): Int = if (limite >= 0) min(limite, valores.size - 1) else valores.size - 1

    private fun maximo(): Double {
        var m = 0.0
        for (i in 0..ultimo()) {
            m = max(m, valores[i])
        }
        return m
    }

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
            val decimo = Math.round(mil * 10.0)
            return if (decimo % 10L == 0L) (decimo / 10L).toString() + " mil" else (decimo / 10L).toString() + "," + (decimo % 10L) + " mil"
        }
        return if (v == floor(v)) v.toInt().toString() else String.format("%.1f", v).replace('.', ',')
    }

    private fun margemEsq(tetoV: Double): Float =
        max(pEixo.measureText(compacto(tetoV)), pEixo.measureText(compacto(tetoV / 2))) + ui.dpf(10f)

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val n = valores.size
        if (n == 0) {
            return
        }
        val w = width.toFloat()
        val base = height - ui.dpf(24f)
        val topo = ui.dpf(34f)
        val maximoV = maximo()
        val tetoV = teto(maximoV)
        val x0 = margemEsq(tetoV)

        for (f in floatArrayOf(1f, 0.5f)) {
            val y = base - (base - topo) * f
            c.drawLine(x0, y, w, y, pLinha)
            if (maximoV > 0.0) {
                c.drawText(compacto(tetoV * f), 0f, y + pEixo.textSize * 0.35f, pEixo)
            }
        }
        c.drawLine(x0, base, w, base, pLinha)

        val slot = (w - x0) / n
        val larg = min(ui.dpf(22f), max(ui.dpf(2f), slot - ui.dpf(3f)))
        var pico = -1
        for (i in 0..ultimo()) {
            val v = valores[i]
            if (v <= 0.0) {
                continue
            }
            if (pico < 0 || v > valores[pico]) {
                pico = i
            }
            val h = max(ui.dpf(3f), ((base - topo) * (v / tetoV)).toFloat()) * cresce
            val x = x0 + slot * i + (slot - larg) / 2
            val r = min(min(ui.dpf(5f), larg / 2), h)
            pBarra.color = if (i == sel) corTinta else if (i == destaque) corDestaque else corBarra
            caminho.reset()
            caminho.addRoundRect(x, base - h, x + larg, base, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
            c.drawPath(caminho, pBarra)
        }

        for ((i, t) in eixo) {
            val cx = x0 + slot * i + slot / 2
            val tw = pEixo.measureText(t)
            val x = min(max(cx - tw / 2, x0), w - tw)
            c.drawText(t, x, height - ui.dpf(6f), pEixo)
        }

        if (maximoV <= 0.0) {
            val t = "Sem vendas neste período"
            c.drawText(t, x0 + (w - x0 - pEixo.measureText(t)) / 2, topo + (base - topo) / 2 - ui.dpf(6f), pEixo)
            return
        }
        if (cresce < 1f) {
            return
        }
        if (sel in 0..ultimo() && sel < rotulos.size) {
            // etiqueta da coluna tocada
            val t = rotulos[sel]
            val tw = pEtiqueta.measureText(t)
            val bw = tw + ui.dpf(20f)
            val bh = ui.dpf(26f)
            val cx = x0 + slot * sel + slot / 2
            val bx = min(max(cx - bw / 2, 0f), w - bw)
            val alturaBarra = max(ui.dpf(3f), ((base - topo) * (valores[sel] / tetoV)).toFloat())
            val by = max(0f, base - (if (valores[sel] > 0.0) alturaBarra else 0f) - bh - ui.dpf(6f))
            c.drawRoundRect(bx, by, bx + bw, by + bh, ui.dpf(9f), ui.dpf(9f), pBolha)
            c.drawText(t, bx + ui.dpf(10f), by + bh / 2 + pEtiqueta.textSize * 0.35f, pEtiqueta)
        } else if (pico >= 0) {
            // sem toque: só o pico leva o valor
            val t = "R$ " + compacto(valores[pico])
            val tw = pPico.measureText(t)
            val cx = x0 + slot * pico + slot / 2
            val h = max(ui.dpf(3f), ((base - topo) * (valores[pico] / tetoV)).toFloat())
            val x = min(max(cx - tw / 2, x0), w - tw)
            c.drawText(t, x, base - h - ui.dpf(7f), pPico)
        }
    }

    private fun indice(x: Float): Int {
        val n = valores.size
        if (n == 0) {
            return -1
        }
        val x0 = margemEsq(teto(maximo()))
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
                postDelayed(limpar, 3500L)
            }
            MotionEvent.ACTION_CANCEL -> postDelayed(limpar, 3500L)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Barra fina de proporção (quanto cada conta vendeu em relação à que mais vendeu). */
class BarraView(ctx: Context, ui: Ui) : View(ctx) {

    private val pTrilho = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ui.cor(R.color.line) }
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

/** Ponto "ao vivo": pulsa devagar enquanto a conexão está boa; parado quando não está. */
class PontoVivo(ctx: Context, private val ui: Ui) : View(ctx) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cor = ui.cor(R.color.ink3)
    private var vivo = false
    private var fase = 0f
    private var animador: ValueAnimator? = null

    fun estado(cor: Int, vivo: Boolean) {
        this.cor = cor
        this.vivo = vivo
        ligar()
        invalidate()
    }

    private fun ligar() {
        animador?.cancel()
        animador = null
        fase = 0f
        if (!vivo || Movimento.desligado || !isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled()) {
            return
        }
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1800L
        a.repeatCount = ValueAnimator.INFINITE
        a.addUpdateListener {
            fase = it.animatedValue as Float
            invalidate()
        }
        animador = a
        a.start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ligar()
    }

    override fun onDetachedFromWindow() {
        animador?.cancel()
        animador = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val cx = width / 2f
        val cy = height / 2f
        val nucleo = ui.dpf(3.5f)
        if (animador != null) {
            p.color = (cor and 0x00FFFFFF) or (((1f - fase) * 90).toInt() shl 24)
            c.drawCircle(cx, cy, nucleo + (min(cx, cy) - nucleo) * fase, p)
        }
        p.color = cor
        c.drawCircle(cx, cy, nucleo, p)
    }
}
