package com.jgcompany.vendas

import android.animation.ValueAnimator
import android.content.Context
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Faixa de versão nova no topo do painel. progresso < 0 = sem barra. */
data class FaixaVersao(
    val titulo: String,
    val detalhe: String,
    val botao: String,
    val progresso: Int,
    val navegador: Boolean,
)

/**
 * A tela do app: quanto vendeu no período, o ritmo, em qual conta e o que mais sai.
 * Não guarda nada nem fala com a internet: só desenha o que recebe (por isso dá para fotografar no PC).
 */
class PainelView(ctx: Context, private val ui: Ui) : ScrollView(ctx) {

    var aoTrocarJanela: ((String) -> Unit)? = null
    var aoAbrirAjustes: (() -> Unit)? = null
    var aoRecarregar: (() -> Unit)? = null
    var aoAtualizarApp: (() -> Unit)? = null
    var aoAbrirNavegador: (() -> Unit)? = null

    private var janela = "hoje"
    private var valorMostrado = 0.0
    private var animador: ValueAnimator? = null
    private var pintou = false

    private val chips = ArrayList<TextView>()
    private val ponto = PontoVivo(ctx, ui)
    private val vStatus = ui.texto("Carregando…", 12.5f, R.color.ink3)
    private val vFaixa = ui.coluna()
    private val vRotulo = ui.texto("", 13f, R.color.hero_ink2)
    private val vChip = ui.texto("", 12.5f, R.color.hero_ink, ui.medio)
    private val vTotal = ui.texto("", 42f, R.color.hero_ink, ui.forte)
    private val vComp = ui.texto("", 13f, R.color.hero_ink2)
    private val vPedidos = ui.texto("", 17f, R.color.hero_ink, ui.medio)
    private val vTicket = ui.texto("", 17f, R.color.hero_ink, ui.medio)
    private val vTerceiroRotulo = ui.texto("", 12f, R.color.hero_ink2)
    private val vTerceiro = ui.texto("", 17f, R.color.hero_ink, ui.medio)
    private val vUltima = ui.linha()
    private val vGrafTitulo = ui.texto("", 16f, R.color.ink, ui.forte)
    private val grafico = GraficoView(ctx, ui)
    private val vContasResumo = ui.texto("", 12.5f, R.color.ink3)
    private val vContas = ui.coluna()
    private val vTop = ui.coluna()

    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        val col = ui.coluna()
        col.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(36))
        addView(col, LayoutParams(Ui.MATCH, Ui.WRAP))

        col.addView(topo(), ui.lp(Ui.MATCH, Ui.WRAP))
        col.addView(vFaixa, ui.lp(Ui.MATCH, Ui.WRAP))
        col.addView(periodos(), ui.lp(Ui.MATCH, Ui.WRAP, 14))
        col.addView(hero(), ui.lp(Ui.MATCH, Ui.WRAP, 14))

        vUltima.background = ui.caixa(ui.cor(R.color.surface), 20f, ui.cor(R.color.line))
        vUltima.setPadding(ui.dp(14), ui.dp(12), ui.dp(16), ui.dp(12))
        vUltima.visibility = View.GONE
        col.addView(vUltima, ui.lp(Ui.MATCH, Ui.WRAP, 12))

        val cartaoGrafico = ui.coluna()
        cartaoGrafico.background = ui.cartao()
        cartaoGrafico.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(12))
        cartaoGrafico.addView(vGrafTitulo)
        cartaoGrafico.addView(grafico, ui.lp(Ui.MATCH, ui.dp(156), 4))
        col.addView(cartaoGrafico, ui.lp(Ui.MATCH, Ui.WRAP, 12))

        val cartaoContas = ui.coluna()
        cartaoContas.background = ui.cartao()
        cartaoContas.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(6))
        val cabContas = ui.linha()
        cabContas.addView(ui.texto("Contas", 16f, R.color.ink, ui.forte), ui.lp(0, Ui.WRAP, 0, 1f))
        cabContas.addView(vContasResumo)
        cartaoContas.addView(cabContas)
        cartaoContas.addView(vContas, ui.lp(Ui.MATCH, Ui.WRAP, 6))
        col.addView(cartaoContas, ui.lp(Ui.MATCH, Ui.WRAP, 12))

        val cartaoTop = ui.coluna()
        cartaoTop.background = ui.cartao()
        cartaoTop.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(6))
        val cabTop = ui.linha()
        cabTop.addView(ui.texto("Mais vendidos", 16f, R.color.ink, ui.forte), ui.lp(0, Ui.WRAP, 0, 1f))
        cabTop.addView(ui.texto("em unidades", 12.5f, R.color.ink3))
        cartaoTop.addView(cabTop)
        cartaoTop.addView(vTop, ui.lp(Ui.MATCH, Ui.WRAP, 6))
        col.addView(cartaoTop, ui.lp(Ui.MATCH, Ui.WRAP, 12))

        // antes dos primeiros números chegarem
        vRotulo.text = "Faturamento de hoje"
        vTotal.text = "—"
        vPedidos.text = "—"
        vTicket.text = "—"
        vTerceiroRotulo.text = "Aguardando"
        vTerceiro.text = "—"
        vGrafTitulo.text = "Ritmo de hoje"

        val versao = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
        val rodape = ui.texto(("JG Vendas $versao").trim(), 12f, R.color.ink3)
        rodape.gravity = Gravity.CENTER
        col.addView(rodape, ui.lp(Ui.MATCH, Ui.WRAP, 22))
    }

    override fun onDetachedFromWindow() {
        animador?.cancel()
        super.onDetachedFromWindow()
    }

    /* ───── montagem ───── */

    private fun topo(): View {
        val l = ui.linha()
        l.minimumHeight = ui.dp(56)

        val selo = ui.texto("JG", 14f, R.color.hero_ink, ui.forte)
        selo.gravity = Gravity.CENTER
        selo.letterSpacing = 0.04f
        selo.background = ui.caixa(ui.cor(R.color.hero1), 13f, (ui.cor(R.color.latao) and 0x00FFFFFF) or 0x8C000000.toInt())
        l.addView(selo, LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)))

        val meio = ui.coluna()
        meio.setPadding(ui.dp(12), ui.dp(4), ui.dp(8), ui.dp(4))
        meio.addView(ui.texto("Vendas", 19f, R.color.ink, ui.forte))
        val st = ui.linha()
        st.addView(ponto, LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)))
        vStatus.setPadding(ui.dp(4), 0, 0, 0)
        st.addView(vStatus)
        meio.addView(st, ui.lp(Ui.WRAP, Ui.WRAP, 3))
        meio.contentDescription = "Atualizar agora"
        ui.toque(meio, true)
        meio.setOnClickListener { aoRecarregar?.invoke() }
        l.addView(meio, ui.lp(0, Ui.WRAP, 0, 1f))

        val ajustes = ImageView(context)
        ajustes.setImageResource(R.drawable.ic_ajustes)
        ajustes.setColorFilter(ui.cor(R.color.ink2))
        ajustes.setPadding(ui.dp(11), ui.dp(11), ui.dp(11), ui.dp(11))
        ajustes.background = ui.caixa(ui.cor(R.color.surface), 15f, ui.cor(R.color.line))
        ajustes.contentDescription = "Ajustes"
        ui.toque(ajustes)
        ajustes.setOnClickListener { aoAbrirAjustes?.invoke() }
        l.addView(ajustes, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
        return l
    }

    private fun periodos(): View {
        val seg = ui.linha()
        seg.background = ui.caixa(ui.cor(R.color.surface2), 16f)
        seg.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4))
        for ((id, nome) in JANELAS) {
            val c = ui.texto(nome, 13.5f, R.color.ink2)
            c.gravity = Gravity.CENTER
            c.maxLines = 1
            c.tag = id
            ui.toque(c)
            c.setOnClickListener {
                if (janela != id) {
                    aoTrocarJanela?.invoke(id)
                }
            }
            chips.add(c)
            seg.addView(c, LinearLayout.LayoutParams(0, ui.dp(40), 1f))
        }
        return seg
    }

    private fun hero(): View {
        val card = HeroCard(context, ui)
        val col = ui.coluna()
        col.setPadding(ui.dp(22), ui.dp(22), ui.dp(22), ui.dp(20))

        val l1 = ui.linha()
        l1.addView(vRotulo, ui.lp(0, Ui.WRAP, 0, 1f))
        vChip.background = ui.caixa(0x1FFFFFFF, 12f)
        vChip.setPadding(ui.dp(9), ui.dp(5), ui.dp(11), ui.dp(5))
        vChip.compoundDrawablePadding = ui.dp(5)
        vChip.gravity = Gravity.CENTER_VERTICAL
        vChip.visibility = View.GONE
        l1.addView(vChip)
        col.addView(l1)

        vTotal.maxLines = 1
        vTotal.letterSpacing = -0.015f
        vTotal.gravity = Gravity.CENTER_VERTICAL
        vTotal.setAutoSizeTextTypeUniformWithConfiguration(22, 42, 1, TypedValue.COMPLEX_UNIT_SP)
        col.addView(vTotal, ui.lp(Ui.MATCH, ui.sp(52f).roundToInt(), 8))
        col.addView(vComp, ui.lp(Ui.MATCH, Ui.WRAP, 4))

        val fio = View(context)
        fio.setBackgroundColor(0x24FFFFFF)
        col.addView(fio, ui.lp(Ui.MATCH, maxOf(1, ui.dp(1)), 18))

        val stats = LinearLayout(context)
        stats.orientation = LinearLayout.HORIZONTAL
        stats.addView(estatistica(ui.texto("Pedidos", 12f, R.color.hero_ink2), vPedidos), ui.lp(0, Ui.WRAP, 0, 0.8f))
        stats.addView(estatistica(ui.texto("Ticket médio", 12f, R.color.hero_ink2), vTicket), ui.lp(0, Ui.WRAP, 0, 1f))
        stats.addView(estatistica(vTerceiroRotulo, vTerceiro), ui.lp(0, Ui.WRAP, 0, 1f))
        col.addView(stats, ui.lp(Ui.MATCH, Ui.WRAP, 16))

        card.addView(col)
        return card
    }

    private fun estatistica(rotulo: TextView, valor: TextView): View {
        val c = ui.coluna()
        rotulo.maxLines = 1
        valor.maxLines = 1
        c.addView(rotulo)
        c.addView(valor, ui.lp(Ui.WRAP, Ui.WRAP, 5))
        return c
    }

    /* ───── estado ───── */

    fun situacao(texto: String, corId: Int, vivo: Boolean) {
        vStatus.text = texto
        ponto.estado(ui.cor(corId), vivo)
    }

    fun faixa(f: FaixaVersao?) {
        vFaixa.removeAllViews()
        if (f == null) {
            return
        }
        val card = ui.coluna()
        card.background = ui.caixa(ui.cor(R.color.accent_soft), 20f)
        card.setPadding(ui.dp(16), ui.dp(12), ui.dp(12), ui.dp(12))
        val l = ui.linha()
        val textos = ui.coluna()
        textos.addView(ui.texto(f.titulo, 15f, R.color.ink, ui.medio))
        if (f.detalhe.isNotEmpty()) {
            textos.addView(ui.texto(f.detalhe, 12.5f, R.color.ink2), ui.lp(Ui.WRAP, Ui.WRAP, 3))
        }
        textos.setPadding(0, 0, ui.dp(10), 0)
        l.addView(textos, ui.lp(0, Ui.WRAP, 0, 1f))
        if (f.botao.isNotEmpty()) {
            val b = ui.botao(f.botao)
            b.setOnClickListener { aoAtualizarApp?.invoke() }
            l.addView(b)
        }
        card.addView(l)
        if (f.progresso >= 0) {
            val barra = BarraView(context, ui)
            barra.valor(f.progresso / 100f, ui.cor(R.color.accent))
            card.addView(barra, ui.lp(Ui.MATCH, ui.dp(4), 12))
        }
        if (f.navegador) {
            val link = ui.texto("Não abriu? Baixar pelo navegador", 13f, R.color.accent, ui.medio)
            link.setPadding(0, ui.dp(12), 0, ui.dp(6))
            ui.toque(link)
            link.setOnClickListener { aoAbrirNavegador?.invoke() }
            card.addView(link)
        }
        vFaixa.addView(card, ui.lp(Ui.MATCH, Ui.WRAP, 8))
    }

    /* ───── pintar ───── */

    fun mostrar(r: Resumo, janela: String, animar: Boolean) {
        val trocou = janela != this.janela
        this.janela = janela
        for (c in chips) {
            val ativo = c.tag == janela
            c.background = if (ativo) ui.caixa(ui.cor(R.color.chip), 12f) else null
            c.setTextColor(ui.cor(if (ativo) R.color.ink else R.color.ink2))
            c.typeface = if (ativo) ui.forte else ui.regular
            c.isSelected = ativo
        }
        val jan = r.janelas[janela] ?: Janela(Soma(0.0, 0), Soma(0.0, 0), emptyMap(), emptyList())
        // o número corre quando muda; as colunas só sobem ao abrir a tela ou trocar de período
        pintarHero(r, jan, animar || trocou)
        pintarUltima(r)
        pintarGrafico(r, trocou || !pintou)
        pintou = true
        pintarContas(r, jan)
        pintarTop(jan)
    }

    /** Valor grande com o "R$" e os centavos menores e mais apagados: o olho vai direto no número. */
    private fun dinheiro(v: Double): CharSequence {
        val t = Api.reais(v)
        val s = SpannableString(t)
        val apagado = ui.cor(R.color.hero_ink2)
        val ini = t.indexOfFirst { it.isDigit() }
        if (ini > 0) {
            s.setSpan(RelativeSizeSpan(0.5f), 0, ini, 0)
            s.setSpan(ForegroundColorSpan(apagado), 0, ini, 0)
        }
        val virgula = t.lastIndexOf(',')
        if (virgula > ini) {
            s.setSpan(RelativeSizeSpan(0.58f), virgula, t.length, 0)
            s.setSpan(ForegroundColorSpan(apagado), virgula, t.length, 0)
        }
        return s
    }

    private fun mostrarTotal(alvo: Double, animar: Boolean) {
        animador?.cancel()
        val de = valorMostrado
        if (!animar || de == alvo || Movimento.desligado) {
            valorMostrado = alvo
            vTotal.text = dinheiro(alvo)
            return
        }
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 650L
        a.interpolator = DecelerateInterpolator(2.2f)
        a.addUpdateListener {
            val f = (it.animatedValue as Float).toDouble()
            valorMostrado = de + (alvo - de) * f
            vTotal.text = dinheiro(valorMostrado)
        }
        animador = a
        a.start()
    }

    private fun pintarHero(r: Resumo, jan: Janela, animar: Boolean) {
        vRotulo.text = when (janela) {
            "hoje" -> "Faturamento de hoje"
            "ontem" -> "Faturamento de ontem"
            "d7" -> "Faturamento em 7 dias"
            "d15" -> "Faturamento em 15 dias"
            else -> "Faturamento em 30 dias"
        }
        mostrarTotal(jan.total.valor, animar)

        val ant = jan.anterior.valor
        val base = when (janela) {
            "hoje" -> "Ontem até esta hora"
            "ontem" -> "Anteontem"
            "d7" -> "7 dias anteriores"
            "d15" -> "15 dias anteriores"
            else -> "30 dias anteriores"
        }
        if (ant > 0.0) {
            val pct = ((jan.total.valor - ant) / ant * 100.0).roundToInt()
            val sobe = pct >= 0
            val icone = context.getDrawable(if (sobe) R.drawable.ic_sobe else R.drawable.ic_desce)?.mutate()
            icone?.setTint(ui.cor(if (sobe) R.color.hero_pos else R.color.hero_neg))
            vChip.text = abs(pct).toString() + "%"
            vChip.setCompoundDrawablesRelativeWithIntrinsicBounds(if (pct == 0) null else icone, null, null, null)
            vChip.contentDescription = abs(pct).toString() + "% " + (if (sobe) "acima" else "abaixo")
            vChip.visibility = View.VISIBLE
            vComp.text = base + ": " + Api.reaisCurto(ant)
        } else {
            vChip.visibility = View.GONE
            vComp.text = "$base: sem vendas"
        }

        val n = jan.total.pedidos
        vPedidos.text = n.toString()
        vTicket.text = if (n > 0) Api.reaisCurto(jan.total.valor / n) else "—"
        when (janela) {
            "hoje" -> {
                vTerceiroRotulo.text = "Aguardando"
                vTerceiro.text = if (r.aguardando.pedidos > 0) r.aguardando.pedidos.toString() else "—"
            }
            "ontem" -> {
                vTerceiroRotulo.text = "Hora de pico"
                var pico = -1
                for (i in r.horasOntem.indices) {
                    if (r.horasOntem[i] > 0.0 && (pico < 0 || r.horasOntem[i] > r.horasOntem[pico])) {
                        pico = i
                    }
                }
                vTerceiro.text = if (pico >= 0) pico.toString() + "h" else "—"
            }
            else -> {
                val dias = when (janela) {
                    "d7" -> 7
                    "d15" -> 15
                    else -> 30
                }
                vTerceiroRotulo.text = "Média por dia"
                vTerceiro.text = Api.reaisCurto(jan.total.valor / dias)
            }
        }
    }

    private fun haQuanto(agora: String, quando: String): String {
        return try {
            val min = Duration.between(LocalDateTime.parse(quando), LocalDateTime.parse(agora)).toMinutes()
            when {
                min < 1 -> "agora"
                min < 60 -> "há $min min"
                min < 24 * 60 -> "há " + (min / 60) + " h"
                else -> diaMes(quando)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun pintarUltima(r: Resumo) {
        val v = r.ultima
        vUltima.removeAllViews()
        if (v == null) {
            vUltima.visibility = View.GONE
            return
        }
        val i = r.lojas.indexOfFirst { it.id == v.loja }
        val loja = r.lojas.getOrNull(i)
        if (loja != null) {
            vUltima.addView(avatar(loja, i), LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)))
        }
        val meio = ui.coluna()
        meio.setPadding(ui.dp(12), 0, ui.dp(10), 0)
        val tempo = haQuanto(r.agora, v.data)
        val l1 = "Última venda" + (if (tempo.isEmpty()) "" else " · $tempo") + (if (loja != null) " · " + nomeConta(loja) else "")
        val t1 = ui.texto(l1, 12f, R.color.ink3)
        t1.maxLines = 1
        t1.ellipsize = TextUtils.TruncateAt.END
        meio.addView(t1)
        val t2 = ui.texto(v.itens.ifEmpty { "Pedido " + v.id }, 14f, R.color.ink, ui.medio)
        t2.maxLines = 1
        t2.ellipsize = TextUtils.TruncateAt.END
        meio.addView(t2, ui.lp(Ui.MATCH, Ui.WRAP, 4))
        vUltima.addView(meio, ui.lp(0, Ui.WRAP, 0, 1f))
        vUltima.addView(ui.texto(Api.reais(v.valor), 15f, R.color.ink, ui.forte))
        vUltima.visibility = View.VISIBLE
    }

    private fun diaMes(iso: String): String = if (iso.length >= 10) iso.substring(8, 10) + "/" + iso.substring(5, 7) else iso

    private fun pintarGrafico(r: Resumo, animar: Boolean) {
        if (janela == "hoje" || janela == "ontem") {
            val hoje = janela == "hoje"
            val valores = if (hoje) r.horasHoje else r.horasOntem
            val horaAgora = if (r.agora.length >= 13) r.agora.substring(11, 13).toIntOrNull() ?: 23 else 23
            vGrafTitulo.text = if (hoje) "Ritmo de hoje" else "Ritmo de ontem"
            grafico.dados(
                valores,
                valores.mapIndexed { i, v -> i.toString() + "h · " + Api.reais(v) },
                listOf(0 to "0h", 6 to "6h", 12 to "12h", 18 to "18h"),
                if (hoje) horaAgora else -1,
                if (hoje) horaAgora else 23,
                animar,
            )
            grafico.contentDescription = "Vendas por hora, " + (if (hoje) "hoje" else "ontem") + ". Toque numa coluna para ver o valor."
        } else {
            val qtd = when (janela) {
                "d7" -> 7
                "d15" -> 15
                else -> 30
            }
            val dias = r.dias.takeLast(qtd)
            vGrafTitulo.text = "Dia a dia"
            val eixo = ArrayList<Pair<Int, String>>()
            if (dias.isNotEmpty()) {
                eixo.add(0 to diaMes(dias[0].data))
                if (dias.size > 8) {
                    eixo.add(dias.size / 2 to diaMes(dias[dias.size / 2].data))
                }
                eixo.add(dias.size - 1 to "hoje")
            }
            grafico.dados(
                DoubleArray(dias.size) { dias[it].valor },
                dias.map { diaMes(it.data) + " · " + Api.reais(it.valor) + " · " + Api.pedidos(it.pedidos) },
                eixo, dias.size - 1, dias.size - 1, animar,
            )
            grafico.contentDescription = "Vendas por dia, últimos $qtd dias. Toque numa coluna para ver o valor."
        }
    }

    private fun sigla(l: Loja): String {
        val base = l.curto.removePrefix("ML ").trim()
        val palavras = base.split(" ").filter { it.isNotEmpty() }
        return if (l.canal == "site" && palavras.size >= 2) {
            (palavras[0].take(1) + palavras[1].take(1)).uppercase()
        } else {
            base.take(2).uppercase()
        }
    }

    private fun nomeConta(l: Loja): String = l.curto

    private fun avatar(l: Loja, i: Int): TextView {
        val fundo = ui.cor(Ui.CONTAS[(if (i < 0) 0 else i) % Ui.CONTAS.size])
        val a = ui.texto(sigla(l), 13f, R.color.ink, ui.forte)
        a.setTextColor(ui.tintaSobre(fundo))
        a.gravity = Gravity.CENTER
        a.background = ui.caixa(fundo, 12f)
        a.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        return a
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
        vContas.removeAllViews()
        var maior = 0.0
        for (s in jan.porLoja.values) {
            maior = maxOf(maior, s.valor)
        }
        val total = jan.total.valor
        // quem vendeu primeiro, do maior para o menor; conta parada só aparece se estiver com problema
        val ordem = r.lojas.indices.sortedByDescending { jan.porLoja[r.lojas[it].id]?.valor ?: 0.0 }
        val paradas = ArrayList<String>()
        var mostradas = 0
        var vendendo = 0
        for (i in ordem) {
            val l = r.lojas[i]
            val s = jan.porLoja[l.id] ?: Soma(0.0, 0)
            val nota = atraso(l)
            if (s.valor > 0.0) {
                vendendo++
            }
            if (s.valor <= 0.0 && nota.isEmpty()) {
                paradas.add(nomeConta(l))
                continue
            }
            if (mostradas > 0) {
                vContas.addView(ui.fio())
            }
            mostradas++
            val corConta = ui.cor(Ui.CONTAS[i % Ui.CONTAS.size])
            val item = ui.linha()
            item.gravity = Gravity.TOP
            item.setPadding(0, ui.dp(14), 0, ui.dp(14))
            item.addView(avatar(l, i), LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)))

            val meio = ui.coluna()
            meio.setPadding(ui.dp(12), 0, 0, 0)
            val l1 = ui.linha()
            val nome = ui.texto(nomeConta(l), 15f, R.color.ink, ui.medio)
            nome.maxLines = 1
            nome.ellipsize = TextUtils.TruncateAt.END
            l1.addView(nome, ui.lp(0, Ui.WRAP, 0, 1f))
            l1.addView(ui.texto(Api.reais(s.valor), 15f, if (s.valor > 0.0) R.color.ink else R.color.ink3, ui.forte))
            meio.addView(l1)

            val l2 = ui.linha()
            val canal = if (l.canal == "ml") "Mercado Livre" else "Site"
            val sub = ui.texto(canal + " · " + Api.pedidos(s.pedidos), 12.5f, R.color.ink3)
            sub.maxLines = 1
            l2.addView(sub, ui.lp(0, Ui.WRAP, 0, 1f))
            if (total > 0.0 && s.valor > 0.0) {
                l2.addView(ui.texto((s.valor / total * 100.0).roundToInt().toString() + "%", 12.5f, R.color.ink3))
            }
            meio.addView(l2, ui.lp(Ui.MATCH, Ui.WRAP, 4))

            val barra = BarraView(context, ui)
            barra.valor(if (maior > 0.0) (s.valor / maior).toFloat() else 0f, corConta)
            meio.addView(barra, ui.lp(Ui.MATCH, ui.dp(4), 9))

            if (nota.isNotEmpty()) {
                meio.addView(ui.texto(nota, 12.5f, R.color.warn), ui.lp(Ui.MATCH, Ui.WRAP, 8))
            }
            item.addView(meio, ui.lp(0, Ui.WRAP, 0, 1f))
            item.contentDescription = l.nome + ": " + Api.reais(s.valor) + ", " + Api.pedidos(s.pedidos) + (if (nota.isEmpty()) "" else ". $nota")
            vContas.addView(item)
        }
        vContasResumo.text = vendendo.toString() + " de " + r.lojas.size + " vendendo"
        if (paradas.isNotEmpty()) {
            if (mostradas > 0) {
                vContas.addView(ui.fio())
            }
            val lista = if (paradas.size == 1) {
                paradas[0]
            } else {
                paradas.dropLast(1).joinToString(", ") + " e " + paradas.last()
            }
            val t = ui.texto("Sem vendas no período: $lista", 12.5f, R.color.ink3)
            t.setLineSpacing(ui.dpf(3f), 1f)
            t.setPadding(0, ui.dp(13), 0, ui.dp(13))
            vContas.addView(t)
        }
    }

    private fun pintarTop(jan: Janela) {
        vTop.removeAllViews()
        if (jan.top.isEmpty()) {
            val t = ui.texto("Os produtos aparecem aqui assim que entrar a primeira venda do período.", 13f, R.color.ink3)
            t.setLineSpacing(ui.dpf(3f), 1f)
            t.setPadding(0, ui.dp(10), 0, ui.dp(14))
            vTop.addView(t)
            return
        }
        jan.top.forEachIndexed { k, p ->
            if (k > 0) {
                vTop.addView(ui.fio())
            }
            val item = ui.linha()
            item.setPadding(0, ui.dp(12), 0, ui.dp(12))
            val posicao = ui.texto((k + 1).toString(), 13f, R.color.ink3, ui.forte)
            item.addView(posicao, LinearLayout.LayoutParams(ui.dp(22), Ui.WRAP))
            val nome = ui.texto(p.nome, 14f, R.color.ink)
            nome.maxLines = 2
            nome.ellipsize = TextUtils.TruncateAt.END
            nome.setLineSpacing(ui.dpf(2f), 1f)
            nome.setPadding(0, 0, ui.dp(12), 0)
            item.addView(nome, ui.lp(0, Ui.WRAP, 0, 1f))
            val direita = ui.coluna()
            val qtd = ui.texto(p.qtd.toString() + " un", 14f, R.color.ink, ui.forte)
            qtd.gravity = Gravity.RIGHT
            val valor = ui.texto(Api.reaisCurto(p.valor), 12f, R.color.ink3)
            valor.gravity = Gravity.RIGHT
            direita.addView(qtd, ui.lp(Ui.MATCH, Ui.WRAP))
            direita.addView(valor, ui.lp(Ui.MATCH, Ui.WRAP, 3))
            item.addView(direita)
            vTop.addView(item)
        }
    }

    companion object {
        val JANELAS = listOf("hoje" to "Hoje", "ontem" to "Ontem", "d7" to "7 dias", "d15" to "15 dias", "d30" to "30 dias")
    }
}
