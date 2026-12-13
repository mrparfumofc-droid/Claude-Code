package com.jgcompany.vendas

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** Uma linha dos ajustes. ok = null quando a linha não é uma conferência (só uma ação). */
class ItemAjuste(
    val titulo: String,
    val detalhe: String,
    val ok: Boolean?,
    val botao: String,
    val acao: () -> Unit,
)

/**
 * Ajustes: além das ações, confere o que faz o aviso de venda falhar em silêncio
 * (avisos desligados, bateria restringindo o app) e mostra o conserto de cada um.
 */
class AjustesView(ctx: Context, private val ui: Ui) : ScrollView(ctx) {

    var aoVoltar: (() -> Unit)? = null
    private val lista = ui.coluna()

    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        val col = ui.coluna()
        col.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(36))
        addView(col, LayoutParams(Ui.MATCH, Ui.WRAP))

        val topo = ui.linha()
        topo.minimumHeight = ui.dp(56)
        val voltar = ImageView(ctx)
        voltar.setImageResource(R.drawable.ic_voltar)
        voltar.setColorFilter(ui.cor(R.color.ink2))
        voltar.setPadding(ui.dp(11), ui.dp(11), ui.dp(11), ui.dp(11))
        voltar.background = ui.caixa(ui.cor(R.color.surface), 15f, ui.cor(R.color.line))
        voltar.contentDescription = "Voltar"
        ui.toque(voltar)
        voltar.setOnClickListener { aoVoltar?.invoke() }
        topo.addView(voltar, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
        val titulo = ui.texto("Ajustes", 19f, R.color.ink, ui.forte)
        titulo.setPadding(ui.dp(14), 0, 0, 0)
        topo.addView(titulo)
        col.addView(topo)

        lista.background = ui.cartao()
        lista.setPadding(ui.dp(18), ui.dp(4), ui.dp(14), ui.dp(4))
        col.addView(lista, ui.lp(Ui.MATCH, Ui.WRAP, 14))
    }

    fun mostrar(itens: List<ItemAjuste>) {
        lista.removeAllViews()
        itens.forEachIndexed { i, it ->
            if (i > 0) {
                lista.addView(ui.fio())
            }
            val linha = ui.linha()
            linha.setPadding(0, ui.dp(14), 0, ui.dp(14))

            val textos = ui.coluna()
            val l1 = ui.linha()
            if (it.ok != null) {
                val sinal = ImageView(context)
                sinal.setImageResource(if (it.ok) R.drawable.ic_ok else R.drawable.ic_alerta)
                sinal.setColorFilter(ui.cor(if (it.ok) R.color.accent else R.color.warn))
                sinal.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                val lpSinal = LinearLayout.LayoutParams(ui.dp(18), ui.dp(18))
                lpSinal.marginEnd = ui.dp(8)
                l1.addView(sinal, lpSinal)
            }
            l1.addView(ui.texto(it.titulo, 15f, R.color.ink, ui.medio))
            textos.addView(l1)
            if (it.detalhe.isNotEmpty()) {
                val d = ui.texto(it.detalhe, 12.5f, if (it.ok == false) R.color.warn else R.color.ink2)
                d.setLineSpacing(ui.dpf(3f), 1f)
                textos.addView(d, ui.lp(Ui.WRAP, Ui.WRAP, 5))
            }
            textos.setPadding(0, 0, ui.dp(12), 0)
            linha.addView(textos, ui.lp(0, Ui.WRAP, 0, 1f))

            if (it.botao.isNotEmpty()) {
                val b = ui.botao(it.botao, it.ok == false)
                b.gravity = Gravity.CENTER
                b.setOnClickListener { _ -> it.acao() }
                linha.addView(b)
            }
            lista.addView(linha)
        }
    }
}
