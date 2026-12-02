package com.lizcosmeticos.vendas

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val fundo = Executors.newSingleThreadExecutor()
    private val tela = Handler(Looper.getMainLooper())
    private val verde = Color.parseColor("#17524C")
    private val laranja = Color.parseColor("#E07A2E")
    private val escuro = Color.parseColor("#0A1D22")
    private val cinza = Color.parseColor("#5B6B6E")

    private val atualizarSozinho = object : Runnable {
        override fun run() {
            if (Api.codigo(this@MainActivity).isNotEmpty()) {
                carregar(false)
            }
            tela.postDelayed(this, 30_000L)
        }
    }

    private var status: TextView? = null
    private var conteudo: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SalesService.criarCanais(this)
        if (Api.codigo(this).isEmpty()) {
            telaCodigo(null)
        } else {
            telaPainel()
        }
    }

    override fun onResume() {
        super.onResume()
        tela.removeCallbacks(atualizarSozinho)
        tela.post(atualizarSozinho)
    }

    override fun onPause() {
        tela.removeCallbacks(atualizarSozinho)
        super.onPause()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun texto(t: String, tamanho: Float, cor: Int, negrito: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = tamanho
        v.setTextColor(cor)
        if (negrito) {
            v.setTypeface(Typeface.DEFAULT_BOLD)
        }
        return v
    }

    private fun caixa(cor: Int, raio: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(cor)
        g.cornerRadius = dp(raio).toFloat()
        return g
    }

    private fun botao(t: String, corFundo: Int, corTexto: Int, acao: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.isAllCaps = false
        b.textSize = 16f
        b.setTextColor(corTexto)
        b.background = caixa(corFundo, 12)
        b.setOnClickListener { acao() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        lp.topMargin = dp(10)
        b.layoutParams = lp
        return b
    }

    private fun raiz(): LinearLayout {
        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(18), dp(22), dp(18), dp(28))
        scroll.addView(col)
        setContentView(scroll)
        return col
    }

    /* ───── Tela do código ───── */

    private fun telaCodigo(erro: String?) {
        val col = raiz()
        col.addView(texto("Liz Vendas", 26f, verde, true))
        val sub = texto("No computador, abra o painel do site em\nPainel Liz › App no celular\ne digite aqui o código que aparece lá.", 15f, cinza)
        sub.setPadding(0, dp(8), 0, dp(18))
        col.addView(sub)

        val campo = EditText(this)
        campo.hint = "Código de 10 letras"
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        campo.textSize = 22f
        campo.gravity = Gravity.CENTER
        campo.setTextColor(escuro)
        campo.background = caixa(Color.WHITE, 12)
        campo.setPadding(dp(12), dp(14), dp(12), dp(14))
        col.addView(campo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val aviso = texto(erro ?: "", 14f, Color.parseColor("#B3261E"))
        aviso.setPadding(0, dp(8), 0, 0)
        col.addView(aviso)

        col.addView(botao("Entrar", verde, Color.WHITE) {
            val codigo = campo.text.toString().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
            if (codigo.length < 6) {
                aviso.text = "Digite o código completo."
            } else {
                aviso.setTextColor(cinza)
                aviso.text = "Conferindo…"
                fundo.execute {
                    try {
                        Api.buscar(codigo)
                        Api.salvarCodigo(this, codigo)
                        tela.post { telaPainel() }
                    } catch (e: CodigoInvalido) {
                        tela.post { telaCodigo("Código não aceito. Confira no painel do site.") }
                    } catch (e: Exception) {
                        tela.post { telaCodigo("Sem conexão com a loja. Tente de novo.") }
                    }
                }
            }
        })
    }

    /* ───── Painel ───── */

    private fun telaPainel() {
        pedirPermissoes()
        try {
            SalesService.ligar(this)
        } catch (_: Exception) {
        }

        val col = raiz()
        col.addView(texto("Liz Vendas", 24f, verde, true))
        val st = texto("Carregando…", 13f, cinza)
        st.setPadding(0, dp(2), 0, dp(12))
        col.addView(st)
        status = st

        val dentro = LinearLayout(this)
        dentro.orientation = LinearLayout.VERTICAL
        col.addView(dentro)
        conteudo = dentro

        val caixaUpd = LinearLayout(this)
        caixaUpd.orientation = LinearLayout.VERTICAL
        col.addView(caixaUpd)
        procurarVersao(caixaUpd)

        col.addView(botao("Atualizar agora", verde, Color.WHITE) { carregar(true) })
        col.addView(botao("Testar o som da venda", laranja, Color.WHITE) { SalesService.avisarTeste(this) })
        col.addView(botao("Som e avisos do celular", Color.WHITE, verde) { abrirAjustesDoAviso() })
        col.addView(botao("Trocar o código", Color.WHITE, cinza) {
            Api.salvarCodigo(this, "")
            stopService(Intent(this, SalesService::class.java))
            telaCodigo(null)
        })

        carregar(true)
    }

    private fun procurarVersao(caixaUpd: LinearLayout) {
        fundo.execute {
            val nova = try {
                Updater.procurar(this, true)
            } catch (_: Exception) {
                null
            }
            if (nova != null) {
                tela.post {
                    caixaUpd.removeAllViews()
                    val b = botao("Instalar versão nova do app (" + nova.numero + ")", laranja, Color.WHITE) {}
                    b.setOnClickListener {
                        b.isEnabled = false
                        b.text = "Baixando a versão nova…"
                        fundo.execute {
                            try {
                                Updater.baixarEInstalar(this, nova)
                                tela.post { b.text = "Confirme a instalação na tela" }
                            } catch (_: Exception) {
                                tela.post {
                                    b.isEnabled = true
                                    b.text = "Não baixou. Toque para tentar de novo"
                                }
                            }
                        }
                    }
                    caixaUpd.addView(b)
                }
            }
        }
    }

    private fun carregar(mostrarAviso: Boolean) {
        val codigo = Api.codigo(this)
        if (codigo.isEmpty()) {
            return
        }
        if (mostrarAviso) {
            status?.text = "Atualizando…"
        }
        fundo.execute {
            try {
                val r = Api.buscar(codigo)
                tela.post { mostrar(r) }
            } catch (e: CodigoInvalido) {
                tela.post {
                    Api.salvarCodigo(this, "")
                    stopService(Intent(this, SalesService::class.java))
                    telaCodigo("O código foi trocado no site. Digite o novo.")
                }
            } catch (e: Exception) {
                tela.post { status?.text = "Sem conexão. Tento de novo em 30 s." }
            }
        }
    }

    private fun cartao(titulo: String, valor: String, detalhe: String, destaque: Boolean): View {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = caixa(if (destaque) verde else Color.WHITE, 16)
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        c.addView(texto(titulo, 13f, if (destaque) Color.parseColor("#CFE5E1") else cinza))
        c.addView(texto(valor, if (destaque) 30f else 22f, if (destaque) Color.WHITE else escuro, true))
        c.addView(texto(detalhe, 13f, if (destaque) Color.parseColor("#CFE5E1") else cinza))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(10)
        c.layoutParams = lp
        return c
    }

    private fun plural(n: Int): String = if (n == 1) "1 venda" else "$n vendas"

    private fun mostrar(r: Resumo) {
        val dentro = conteudo ?: return
        dentro.removeAllViews()
        val hora = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
        status?.text = "Atualizado às $hora · avisos ligados"

        dentro.addView(cartao("Hoje", Api.reais(r.hojeTotal), plural(r.hojePedidos), true))
        dentro.addView(cartao("Últimos 7 dias", Api.reais(r.dias7Total), plural(r.dias7Pedidos), false))
        dentro.addView(cartao("Este mês", Api.reais(r.mesTotal), plural(r.mesPedidos), false))
        if (r.aguardando > 0) {
            dentro.addView(cartao("Aguardando pagamento (Pix)", r.aguardando.toString(), "Confira no banco e marque como pago no painel", false))
        }

        val t = texto("Últimas vendas aprovadas", 16f, escuro, true)
        t.setPadding(0, dp(10), 0, dp(8))
        dentro.addView(t)

        if (r.pedidos.isEmpty()) {
            dentro.addView(texto("Nenhuma venda aprovada ainda.", 14f, cinza))
        }
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
        for (p in r.pedidos) {
            val linha = LinearLayout(this)
            linha.orientation = LinearLayout.VERTICAL
            linha.background = caixa(Color.WHITE, 14)
            linha.setPadding(dp(14), dp(12), dp(14), dp(12))
            val quando = if (p.pagoTs > 0) fmt.format(Date(p.pagoTs * 1000L)) else ""
            linha.addView(texto(Api.reais(p.total) + "  ·  #" + p.numero, 16f, escuro, true))
            linha.addView(texto(listOf(p.cliente, p.cidade, quando).filter { it.isNotEmpty() }.joinToString(" · "), 13f, cinza))
            if (p.itens.isNotEmpty()) {
                linha.addView(texto(p.itens, 13f, escuro))
            }
            if (p.pagto.isNotEmpty()) {
                linha.addView(texto(p.pagto, 12f, verde))
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            dentro.addView(linha, lp)
        }
    }

    /* ───── Permissões ───── */

    private fun pedirPermissoes() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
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
