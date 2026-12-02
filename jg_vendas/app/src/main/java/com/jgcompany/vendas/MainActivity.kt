package com.jgcompany.vendas

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Uma tela só: quanto vendeu (hoje, ontem, 7, 15 e 30 dias), quando, em qual conta e as últimas vendas.
 */
class MainActivity : Activity() {

    companion object {
        @Volatile
        var visivel = false
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private val JANELAS = listOf("hoje" to "Hoje", "ontem" to "Ontem", "d7" to "7 dias", "d15" to "15 dias", "d30" to "30 dias")
        private val CORES = intArrayOf(R.color.conta1, R.color.conta2, R.color.conta3, R.color.conta4, R.color.conta5, R.color.conta6)
    }

    private val fundo = Executors.newSingleThreadExecutor()
    private val tela = Handler(Looper.getMainLooper())

    private var resumo: Resumo? = null
    private var janela = "hoje"
    private var carregando = false
    private var noPainel = false
    private var valorMostrado = 0.0
    private var animador: ValueAnimator? = null
    private var rotulosGrafico: List<String> = emptyList()

    private var vStatus: TextView? = null
    private var vPonto: View? = null
    private var vAviso: LinearLayout? = null
    private var vTotal: TextView? = null
    private var vSub: TextView? = null
    private var vDelta: TextView? = null
    private var vAguarda: TextView? = null
    private var vGrafTitulo: TextView? = null
    private var vGrafValor: TextView? = null
    private var vGrafico: GraficoView? = null
    private var vContas: LinearLayout? = null
    private var vUltimas: LinearLayout? = null
    private val chips = ArrayList<TextView>()

    private val atualizarSozinho = object : Runnable {
        override fun run() {
            if (noPainel) {
                carregar()
            }
            tela.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SalesService.criarCanais(this)
        janela = savedInstanceState?.getString("janela") ?: "hoje"
        if (Api.codigo(this).isEmpty()) {
            telaCodigo("")
        } else {
            telaPainel()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("janela", janela)
    }

    override fun onResume() {
        super.onResume()
        visivel = true
        tela.removeCallbacks(atualizarSozinho)
        tela.post(atualizarSozinho)
    }

    override fun onPause() {
        visivel = false
        tela.removeCallbacks(atualizarSozinho)
        super.onPause()
    }

    override fun onDestroy() {
        animador?.cancel()
        fundo.shutdown()
        super.onDestroy()
    }

    /* ───── peças ───── */

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    private fun cor(id: Int): Int = getColor(id)

    private fun texto(t: String, sp: Float, corId: Int, medio: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        v.setTextColor(cor(corId))
        v.typeface = Typeface.create(if (medio) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        v.includeFontPadding = false
        return v
    }

    private fun numero(v: TextView): TextView {
        v.fontFeatureSettings = "tnum"
        return v
    }

    private fun caixa(corId: Int, raioDp: Int, bordaId: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(cor(corId))
        g.cornerRadius = dp(raioDp).toFloat()
        if (bordaId != 0) {
            g.setStroke(dp(1), cor(bordaId))
        }
        return g
    }

    private fun toque(v: View, semBorda: Boolean) {
        val tv = TypedValue()
        val attr = if (semBorda) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground
        theme.resolveAttribute(attr, tv, true)
        v.foreground = getDrawable(tv.resourceId)
        v.isClickable = true
        v.isFocusable = true
    }

    private fun linha(): View {
        val v = View(this)
        v.setBackgroundColor(cor(R.color.line))
        v.layoutParams = LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1)))
        return v
    }

    private fun lp(w: Int, h: Int, topo: Int = 0, peso: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, peso)
        p.topMargin = dp(topo)
        return p
    }

    private fun botaoCheio(t: String, acao: () -> Unit): TextView {
        val b = texto(t, 15f, R.color.accent_ink, true)
        b.gravity = Gravity.CENTER
        b.background = caixa(R.color.accent, 24)
        b.setPadding(dp(20), 0, dp(20), 0)
        b.minHeight = dp(48)
        toque(b, false)
        b.setOnClickListener { acao() }
        return b
    }

    private fun raiz(): LinearLayout {
        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(12), dp(20), dp(40))
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        setContentView(scroll)
        return col
    }

    /* ───── tela do código ───── */

    private fun telaCodigo(erro: String) {
        noPainel = false
        val col = raiz()
        col.addView(texto("JG Vendas", 28f, R.color.ink, true), lp(MATCH, WRAP, 40))
        val sub = texto(
            "Digite o código de acesso. Ele fica no computador, no arquivo codigo-do-app.txt da pasta jg-sistema › ponte-app.",
            16f, R.color.ink2
        )
        sub.setLineSpacing(dp(4).toFloat(), 1f)
        col.addView(sub, lp(MATCH, WRAP, 12))

        val campo = EditText(this)
        campo.hint = "Código"
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        campo.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(14))
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        campo.gravity = Gravity.CENTER
        campo.setTextColor(cor(R.color.ink))
        campo.setHintTextColor(cor(R.color.ink3))
        campo.background = caixa(R.color.surface, 12, R.color.line)
        campo.setPadding(dp(12), dp(16), dp(12), dp(16))
        campo.letterSpacing = 0.08f
        col.addView(campo, lp(MATCH, WRAP, 28))

        val aviso = texto(erro, 14f, R.color.neg)
        col.addView(aviso, lp(MATCH, WRAP, 10))

        var enviando = false
        col.addView(botaoCheio("Entrar") {
            val codigo = campo.text.toString().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
            if (enviando) {
                return@botaoCheio
            }
            if (codigo.length < 8) {
                aviso.setTextColor(cor(R.color.neg))
                aviso.text = "Digite o código completo (10 letras e números)."
                return@botaoCheio
            }
            enviando = true
            aviso.setTextColor(cor(R.color.ink3))
            aviso.text = "Conferindo…"
            fundo.execute {
                try {
                    val r = Api.resumo(codigo)
                    Api.salvarCodigo(this, codigo)
                    tela.post {
                        resumo = r
                        telaPainel()
                    }
                } catch (_: CodigoInvalido) {
                    tela.post { telaCodigo("Código não aceito. Confira no arquivo e tente de novo.") }
                } catch (_: Exception) {
                    tela.post { telaCodigo("Sem conexão agora. Confira a internet e tente de novo.") }
                }
            }
        }, lp(MATCH, WRAP, 14))
    }

    /* ───── painel ───── */

    private fun telaPainel() {
        noPainel = true
        pedirPermissoes()
        try {
            SalesService.ligar(this)
        } catch (_: Exception) {
        }

        val col = raiz()

        // cabeçalho: nome, situação da conexão e menu
        val topo = LinearLayout(this)
        topo.orientation = LinearLayout.HORIZONTAL
        topo.gravity = Gravity.CENTER_VERTICAL
        topo.addView(texto("Vendas", 22f, R.color.ink, true), lp(0, WRAP, 0, 1f))
        val ponto = View(this)
        val pg = GradientDrawable()
        pg.shape = GradientDrawable.OVAL
        pg.setColor(cor(R.color.ink3))
        ponto.background = pg
        vPonto = ponto
        topo.addView(ponto, LinearLayout.LayoutParams(dp(8), dp(8)))
        val st = numero(texto("Carregando…", 13f, R.color.ink3))
        st.setPadding(dp(6), 0, 0, 0)
        vStatus = st
        topo.addView(st)
        val menu = ImageView(this)
        menu.setImageResource(R.drawable.ic_mais)
        menu.setColorFilter(cor(R.color.ink2))
        menu.setPadding(dp(12), dp(12), dp(12), dp(12))
        menu.contentDescription = "Mais opções"
        toque(menu, true)
        menu.setOnClickListener { abrirMenu(menu) }
        val lpMenu = LinearLayout.LayoutParams(dp(48), dp(48))
        lpMenu.marginEnd = -dp(12)
        topo.addView(menu, lpMenu)
        col.addView(topo, lp(MATCH, WRAP))

        // aviso de versão nova (aparece só quando existe)
        val aviso = LinearLayout(this)
        aviso.orientation = LinearLayout.VERTICAL
        vAviso = aviso
        col.addView(aviso, lp(MATCH, WRAP))

        // períodos
        val seg = LinearLayout(this)
        seg.orientation = LinearLayout.HORIZONTAL
        seg.background = caixa(R.color.surface2, 14)
        seg.setPadding(dp(4), dp(4), dp(4), dp(4))
        chips.clear()
        for ((id, nome) in JANELAS) {
            val c = texto(nome, 14f, R.color.ink2)
            c.gravity = Gravity.CENTER
            c.maxLines = 1
            c.tag = id
            toque(c, false)
            c.setOnClickListener {
                if (janela != id) {
                    janela = id
                    pintarChips()
                    resumo?.let { pintar(it, false) }
                }
            }
            chips.add(c)
            seg.addView(c, LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        col.addView(seg, lp(MATCH, WRAP, 8))
        pintarChips()

        // o número
        val total = numero(texto("", 38f, R.color.ink, true))
        total.maxLines = 1
        total.letterSpacing = -0.01f
        total.setAutoSizeTextTypeUniformWithConfiguration(20, 38, 1, TypedValue.COMPLEX_UNIT_SP)
        vTotal = total
        val altoTotal = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 46f, resources.displayMetrics).roundToInt()
        col.addView(total, lp(MATCH, altoTotal, 28))
        val sub = numero(texto("", 15f, R.color.ink2))
        vSub = sub
        col.addView(sub, lp(MATCH, WRAP, 6))
        val delta = numero(texto("", 14f, R.color.ink2))
        delta.compoundDrawablePadding = dp(6)
        delta.gravity = Gravity.CENTER_VERTICAL
        delta.visibility = View.GONE
        vDelta = delta
        col.addView(delta, lp(MATCH, WRAP, 8))
        val aguarda = numero(texto("", 14f, R.color.ink3))
        aguarda.visibility = View.GONE
        vAguarda = aguarda
        col.addView(aguarda, lp(MATCH, WRAP, 6))

        // quando vendeu
        val cab = LinearLayout(this)
        cab.orientation = LinearLayout.HORIZONTAL
        cab.gravity = Gravity.BOTTOM
        val gt = texto("Por hora", 16f, R.color.ink, true)
        vGrafTitulo = gt
        cab.addView(gt, lp(0, WRAP, 0, 1f))
        val gv = numero(texto("", 14f, R.color.ink2))
        vGrafValor = gv
        cab.addView(gv)
        col.addView(cab, lp(MATCH, WRAP, 36))
        val grafico = GraficoView(this)
        grafico.aoSelecionar = { i -> vGrafValor?.text = if (i >= 0 && i < rotulosGrafico.size) rotulosGrafico[i] else "" }
        vGrafico = grafico
        col.addView(grafico, lp(MATCH, dp(148), 10))

        // em qual conta
        col.addView(texto("Por conta", 16f, R.color.ink, true), lp(MATCH, WRAP, 36))
        val contas = LinearLayout(this)
        contas.orientation = LinearLayout.VERTICAL
        vContas = contas
        col.addView(contas, lp(MATCH, WRAP, 4))

        // o que acabou de vender
        col.addView(texto("Últimas vendas", 16f, R.color.ink, true), lp(MATCH, WRAP, 36))
        val ultimas = LinearLayout(this)
        ultimas.orientation = LinearLayout.VERTICAL
        vUltimas = ultimas
        col.addView(ultimas, lp(MATCH, WRAP, 4))

        val versao = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
        col.addView(texto("JG Vendas $versao", 12f, R.color.ink3), lp(MATCH, WRAP, 32))

        resumo?.let { pintar(it, false) }
        procurarVersao(false)
    }

    private fun pintarChips() {
        for (c in chips) {
            val ativo = c.tag == janela
            c.background = if (ativo) caixa(R.color.accent_soft, 10) else null
            c.setTextColor(cor(if (ativo) R.color.accent else R.color.ink2))
            c.typeface = Typeface.create(if (ativo) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            c.isSelected = ativo
        }
    }

    private fun carregar() {
        val codigo = Api.codigo(this)
        if (codigo.isEmpty() || carregando) {
            return
        }
        carregando = true
        fundo.execute {
            try {
                val r = Api.resumo(codigo)
                tela.post {
                    carregando = false
                    if (noPainel) {
                        val antes = resumo
                        resumo = r
                        pintar(r, antes != null)
                    }
                }
            } catch (_: CodigoInvalido) {
                tela.post {
                    carregando = false
                    sair("O código foi trocado. Digite o novo.")
                }
            } catch (_: Exception) {
                tela.post {
                    carregando = false
                    situacao("Sem conexão", R.color.warn)
                }
            }
        }
    }

    private fun situacao(t: String, corId: Int) {
        vStatus?.text = t
        (vPonto?.background as? GradientDrawable)?.setColor(cor(corId))
    }

    private fun sair(motivo: String) {
        Api.salvarCodigo(this, "")
        Api.prefs(this).edit().remove("ev").apply()
        stopService(Intent(this, SalesService::class.java))
        resumo = null
        telaCodigo(motivo)
    }

    /* ───── pintar os dados ───── */

    private fun pintar(r: Resumo, animar: Boolean) {
        val jan = r.janelas[janela] ?: Janela(Soma(0.0, 0), Soma(0.0, 0), emptyMap())
        situacao(if (r.agora.length >= 16) "Atualizado " + r.agora.substring(11, 16) else "Atualizado", R.color.accent)

        mostrarTotal(jan.total.valor, animar)
        val n = jan.total.pedidos
        vSub?.text = if (n == 0) {
            if (janela == "hoje") "Nenhuma venda aprovada hoje ainda" else "Nenhuma venda aprovada no período"
        } else {
            Api.pedidos(n) + " · ticket médio " + Api.reaisCurto(jan.total.valor / n)
        }
        pintarDelta(jan)

        val ag = r.aguardando
        vAguarda?.let {
            if (ag.pedidos > 0 && janela == "hoje") {
                it.text = (if (ag.pedidos == 1) "1 pedido aguardando" else ag.pedidos.toString() + " pedidos aguardando") +
                    " pagamento · " + Api.reaisCurto(ag.valor)
                it.visibility = View.VISIBLE
            } else {
                it.visibility = View.GONE
            }
        }

        pintarGrafico(r)
        pintarContas(r, jan)
        pintarUltimas(r)
    }

    private fun mostrarTotal(alvo: Double, animar: Boolean) {
        val v = vTotal ?: return
        animador?.cancel()
        val de = valorMostrado
        if (!animar || de == alvo) {
            valorMostrado = alvo
            v.text = Api.reais(alvo)
            return
        }
        // o número "corre" até o valor novo: é o único movimento da tela
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 600L
        a.interpolator = DecelerateInterpolator(2f)
        a.addUpdateListener {
            val f = (it.animatedValue as Float).toDouble()
            valorMostrado = de + (alvo - de) * f
            v.text = Api.reais(valorMostrado)
        }
        animador = a
        a.start()
    }

    private fun pintarDelta(jan: Janela) {
        val v = vDelta ?: return
        val ant = jan.anterior.valor
        if (ant <= 0.0) {
            v.visibility = View.GONE
            return
        }
        val ref = when (janela) {
            "hoje" -> "de ontem até esta hora"
            "ontem" -> "de anteontem"
            "d7" -> "dos 7 dias anteriores"
            "d15" -> "dos 15 dias anteriores"
            else -> "dos 30 dias anteriores"
        }
        val pct = ((jan.total.valor - ant) / ant * 100.0).roundToInt()
        val sobe = pct >= 0
        v.text = if (pct == 0) "Igual ao $ref".replace("ao de ", "a ").replace("ao dos ", "aos ") else abs(pct).toString() + "% " + (if (sobe) "acima " else "abaixo ") + ref
        val icone = getDrawable(if (sobe) R.drawable.ic_sobe else R.drawable.ic_desce)?.mutate()
        icone?.setTint(cor(if (sobe) R.color.accent else R.color.neg))
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(if (pct == 0) null else icone, null, null, null)
        v.visibility = View.VISIBLE
    }

    private fun diaMes(iso: String): String = if (iso.length >= 10) iso.substring(8, 10) + "/" + iso.substring(5, 7) else iso

    private fun pintarGrafico(r: Resumo) {
        val g = vGrafico ?: return
        vGrafValor?.text = ""
        if (janela == "hoje" || janela == "ontem") {
            val hoje = janela == "hoje"
            val valores = if (hoje) r.horasHoje else r.horasOntem
            val horaAgora = if (r.agora.length >= 13) r.agora.substring(11, 13).toIntOrNull() ?: 23 else 23
            vGrafTitulo?.text = "Por hora"
            rotulosGrafico = valores.mapIndexed { i, v -> i.toString() + "h · " + Api.reais(v) }
            g.dados(
                valores,
                listOf(0 to "0h", 6 to "6h", 12 to "12h", 18 to "18h"),
                if (hoje) horaAgora else -1,
                if (hoje) horaAgora else 23
            )
            g.contentDescription = "Vendas por hora, " + (if (hoje) "hoje" else "ontem") + ". Toque numa coluna para ver o valor."
        } else {
            val qtd = when (janela) {
                "d7" -> 7
                "d15" -> 15
                else -> 30
            }
            val dias = r.dias.takeLast(qtd)
            vGrafTitulo?.text = "Por dia"
            rotulosGrafico = dias.map { diaMes(it.data) + " · " + Api.reais(it.valor) + " · " + Api.pedidos(it.pedidos) }
            val eixo = ArrayList<Pair<Int, String>>()
            if (dias.isNotEmpty()) {
                eixo.add(0 to diaMes(dias[0].data))
                if (dias.size > 8) {
                    eixo.add(dias.size / 2 to diaMes(dias[dias.size / 2].data))
                }
                eixo.add(dias.size - 1 to "hoje")
            }
            g.dados(DoubleArray(dias.size) { dias[it].valor }, eixo, dias.size - 1, dias.size - 1)
            g.contentDescription = "Vendas por dia, últimos $qtd dias. Toque numa coluna para ver o valor."
        }
    }

    private fun atraso(l: Loja): String {
        if (!l.ligada) {
            return "Aguardando o computador conectar esta conta"
        }
        if (l.atrasoS < 0) {
            return "Ainda sem a primeira leitura"
        }
        if (l.atrasoS < 900) {
            return ""
        }
        val min = l.atrasoS / 60
        return "Sem atualizar há " + (if (min < 120) "$min min" else (min / 60).toString() + " h")
    }

    private fun pintarContas(r: Resumo, jan: Janela) {
        val caixaContas = vContas ?: return
        caixaContas.removeAllViews()
        var maior = 0.0
        for (s in jan.porLoja.values) {
            maior = maxOf(maior, s.valor)
        }
        r.lojas.forEachIndexed { i, l ->
            val s = jan.porLoja[l.id] ?: Soma(0.0, 0)
            val corConta = cor(CORES[i % CORES.size])
            if (i > 0) {
                caixaContas.addView(linha())
            }
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.setPadding(0, dp(14), 0, dp(14))

            val l1 = LinearLayout(this)
            l1.orientation = LinearLayout.HORIZONTAL
            l1.gravity = Gravity.CENTER_VERTICAL
            val bolinha = View(this)
            val bg = GradientDrawable()
            bg.shape = GradientDrawable.OVAL
            bg.setColor(corConta)
            bolinha.background = bg
            l1.addView(bolinha, LinearLayout.LayoutParams(dp(10), dp(10)))
            val nome = texto(l.curto, 15f, R.color.ink)
            nome.maxLines = 1
            nome.ellipsize = TextUtils.TruncateAt.END
            nome.setPadding(dp(10), 0, dp(8), 0)
            l1.addView(nome, lp(0, WRAP, 0, 1f))
            l1.addView(numero(texto(Api.reais(s.valor), 15f, if (s.valor > 0.0) R.color.ink else R.color.ink3, true)))
            item.addView(l1)

            val l2 = LinearLayout(this)
            l2.orientation = LinearLayout.HORIZONTAL
            l2.gravity = Gravity.CENTER_VERTICAL
            val barra = BarraView(this)
            barra.valor(if (maior > 0.0) (s.valor / maior).toFloat() else 0f, corConta)
            val lpBarra = LinearLayout.LayoutParams(0, dp(6), 1f)
            lpBarra.marginStart = dp(20)
            l2.addView(barra, lpBarra)
            val qtd = numero(texto(Api.pedidos(s.pedidos), 13f, R.color.ink3))
            qtd.gravity = Gravity.END
            l2.addView(qtd, LinearLayout.LayoutParams(dp(92), WRAP))
            item.addView(l2, lp(MATCH, WRAP, 8))

            val nota = atraso(l)
            if (nota.isNotEmpty()) {
                val tn = texto(nota, 13f, R.color.warn)
                tn.setPadding(dp(20), 0, 0, 0)
                item.addView(tn, lp(MATCH, WRAP, 8))
            }
            item.contentDescription = l.nome + ": " + Api.reais(s.valor) + ", " + Api.pedidos(s.pedidos) + (if (nota.isEmpty()) "" else ". $nota")
            caixaContas.addView(item)
        }
    }

    private fun quando(iso: String, hoje: String, ontem: String): String {
        if (iso.length < 16) {
            return ""
        }
        val dia = iso.substring(0, 10)
        val hora = iso.substring(11, 16)
        return when (dia) {
            hoje -> hora
            ontem -> "ontem $hora"
            else -> diaMes(iso) + " " + hora
        }
    }

    private fun pintarUltimas(r: Resumo) {
        val caixaUltimas = vUltimas ?: return
        caixaUltimas.removeAllViews()
        if (r.ultimas.isEmpty()) {
            caixaUltimas.addView(texto("As vendas aprovadas aparecem aqui assim que entrarem.", 14f, R.color.ink3), lp(MATCH, WRAP, 12))
            return
        }
        val hoje = if (r.agora.length >= 10) r.agora.substring(0, 10) else ""
        val ontem = try {
            LocalDate.parse(hoje).minusDays(1).toString()
        } catch (_: Exception) {
            ""
        }
        val indice = HashMap<String, Int>()
        r.lojas.forEachIndexed { i, l -> indice[l.id] = i }
        r.ultimas.take(20).forEachIndexed { k, v ->
            if (k > 0) {
                caixaUltimas.addView(linha())
            }
            val i = indice[v.loja] ?: 0
            val loja = r.lojas.getOrNull(i)
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.setPadding(0, dp(12), 0, dp(12))

            val l1 = LinearLayout(this)
            l1.orientation = LinearLayout.HORIZONTAL
            l1.gravity = Gravity.CENTER_VERTICAL
            val bolinha = View(this)
            val bg = GradientDrawable()
            bg.shape = GradientDrawable.OVAL
            bg.setColor(cor(CORES[i % CORES.size]))
            bolinha.background = bg
            l1.addView(bolinha, LinearLayout.LayoutParams(dp(10), dp(10)))
            val onde = numero(texto((loja?.curto ?: "") + " · " + quando(v.data, hoje, ontem), 13f, R.color.ink2))
            onde.maxLines = 1
            onde.ellipsize = TextUtils.TruncateAt.END
            onde.setPadding(dp(10), 0, dp(8), 0)
            l1.addView(onde, lp(0, WRAP, 0, 1f))
            l1.addView(numero(texto(Api.reais(v.valor), 15f, R.color.ink, true)))
            item.addView(l1)

            if (v.itens.isNotEmpty()) {
                val it2 = texto(v.itens, 14f, R.color.ink)
                it2.maxLines = 2
                it2.ellipsize = TextUtils.TruncateAt.END
                it2.setPadding(dp(20), 0, 0, 0)
                it2.setLineSpacing(dp(2).toFloat(), 1f)
                item.addView(it2, lp(MATCH, WRAP, 6))
            }
            caixaUltimas.addView(item)
        }
    }

    /* ───── menu, versão nova, permissões ───── */

    private fun abrirMenu(ancora: View) {
        val m = PopupMenu(this, ancora)
        m.menu.add(0, 1, 0, "Testar o som da venda")
        m.menu.add(0, 2, 1, "Som e avisos do celular")
        m.menu.add(0, 3, 2, "Procurar versão nova")
        m.menu.add(0, 4, 3, "Trocar o código")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> SalesService.avisarTeste(this)
                2 -> abrirAjustesDoAviso()
                3 -> procurarVersao(true)
                4 -> sair("")
            }
            true
        }
        m.show()
    }

    private fun procurarVersao(avisarSeNaoTem: Boolean) {
        fundo.execute {
            val nova = try {
                Updater.procurar(this, true)
            } catch (_: Exception) {
                null
            }
            tela.post {
                val box = vAviso
                if (box != null && noPainel) {
                    box.removeAllViews()
                    if (nova != null) {
                        box.addView(faixaVersao(nova), lp(MATCH, WRAP, 4))
                    } else if (avisarSeNaoTem) {
                        val t = texto("Você já está na versão mais nova.", 14f, R.color.ink2)
                        box.addView(t, lp(MATCH, WRAP, 4))
                        tela.postDelayed({ if (t.parent === box) box.removeView(t) }, 4000L)
                    }
                }
            }
        }
    }

    private fun faixaVersao(nova: NovaVersao): View {
        val f = LinearLayout(this)
        f.orientation = LinearLayout.HORIZONTAL
        f.gravity = Gravity.CENTER_VERTICAL
        f.background = caixa(R.color.accent_soft, 14)
        f.setPadding(dp(16), dp(8), dp(8), dp(8))
        val t = texto("Versão nova disponível", 15f, R.color.ink)
        f.addView(t, lp(0, WRAP, 0, 1f))
        var baixando = false
        val b = botaoCheio("Atualizar") {}
        b.setOnClickListener {
            if (!baixando) {
                baixando = true
                b.text = "Baixando…"
                fundo.execute {
                    try {
                        Updater.baixarEInstalar(this, nova)
                        tela.post { b.text = "Instalando…" }
                    } catch (_: Exception) {
                        tela.post {
                            baixando = false
                            b.text = "Tentar de novo"
                        }
                    }
                }
            }
        }
        f.addView(b)
        return f
    }

    private fun pedirPermissoes() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        // sem isto o Android corta a internet do app com a tela apagada e o aviso atrasa
        val prefs = Api.prefs(this)
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName) && !prefs.getBoolean("pediu_bateria", false)) {
            prefs.edit().putBoolean("pediu_bateria", true).apply()
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
            }
        }
    }

    private fun abrirAjustesDoAviso() {
        try {
            val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            i.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            i.putExtra(Settings.EXTRA_CHANNEL_ID, SalesService.CANAL_VENDA)
            startActivity(i)
        } catch (_: Exception) {
        }
    }
}
