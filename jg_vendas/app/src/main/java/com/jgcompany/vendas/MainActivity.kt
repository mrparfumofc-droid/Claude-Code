package com.jgcompany.vendas

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Liga as telas (código, painel e ajustes) aos dados e à atualização do app.
 * O desenho de cada tela fica em PainelView e AjustesView.
 */
class MainActivity : Activity() {

    companion object {
        @Volatile
        var visivel = false
    }

    private lateinit var ui: Ui
    private val fundo = Executors.newSingleThreadExecutor()
    private val fundoApp = Executors.newSingleThreadExecutor()
    private val tela = Handler(Looper.getMainLooper())

    private var onde = "codigo"
    private var resumo: Resumo? = null
    private var janela = "hoje"
    private var carregando = false
    private var painel: PainelView? = null
    private var ajustes: AjustesView? = null

    private var nova: NovaVersao? = null
    private var baixando = false
    private var progresso = 0
    private var falhaBaixar = false
    private var tentouInstalar = false
    private var apk: File? = null

    private val atualizarSozinho = object : Runnable {
        override fun run() {
            if (onde == "painel") {
                carregar()
            }
            tela.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        SalesService.criarCanais(this)
        janela = savedInstanceState?.getString("janela") ?: "hoje"
        if (Api.codigo(this).isEmpty()) {
            telaCodigo("")
        } else {
            // abre já com os últimos números guardados; os novos chegam em seguida
            val guardado = Api.prefs(this).getString("cache_resumo", "") ?: ""
            if (guardado.isNotEmpty()) {
                resumo = try {
                    Api.lerResumo(guardado)
                } catch (_: Exception) {
                    null
                }
            }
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
        if (onde == "ajustes") {
            pintarAjustes()
        }
    }

    override fun onPause() {
        visivel = false
        tela.removeCallbacks(atualizarSozinho)
        super.onPause()
    }

    override fun onDestroy() {
        fundo.shutdown()
        fundoApp.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (onde == "ajustes") {
            telaPainel()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    /* ───── tela do código ───── */

    private fun telaCodigo(erro: String) {
        onde = "codigo"
        painel = null
        ajustes = null
        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        val col = ui.coluna()
        col.setPadding(ui.dp(24), ui.dp(56), ui.dp(24), ui.dp(36))
        scroll.addView(col)
        setContentView(scroll)

        val selo = ui.texto("JG", 20f, R.color.hero_ink, ui.forte)
        selo.gravity = Gravity.CENTER
        selo.letterSpacing = 0.04f
        selo.background = ui.caixa(ui.cor(R.color.hero1), 18f, (ui.cor(R.color.latao) and 0x00FFFFFF) or 0x8C000000.toInt())
        col.addView(selo, LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)))

        col.addView(ui.texto("JG Vendas", 30f, R.color.ink, ui.forte), ui.lp(Ui.MATCH, Ui.WRAP, 24))
        val sub = ui.texto(
            "Digite o código de acesso. Ele fica no computador, no arquivo codigo-do-app.txt (pasta jg-sistema › ponte-app).",
            15f, R.color.ink2
        )
        sub.setLineSpacing(ui.dpf(5f), 1f)
        col.addView(sub, ui.lp(Ui.MATCH, Ui.WRAP, 10))

        val campo = EditText(this)
        campo.hint = "Código"
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        campo.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(14))
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        campo.typeface = ui.medio
        campo.gravity = Gravity.CENTER
        campo.setTextColor(ui.cor(R.color.ink))
        campo.setHintTextColor(ui.cor(R.color.ink3))
        campo.background = ui.caixa(ui.cor(R.color.surface), 16f, ui.cor(R.color.line))
        campo.setPadding(ui.dp(12), ui.dp(18), ui.dp(12), ui.dp(18))
        campo.letterSpacing = 0.08f
        col.addView(campo, ui.lp(Ui.MATCH, Ui.WRAP, 28))

        val aviso = ui.texto(erro, 13.5f, R.color.neg)
        col.addView(aviso, ui.lp(Ui.MATCH, Ui.WRAP, 10))

        var enviando = false
        val entrar = ui.botao("Entrar")
        entrar.minHeight = ui.dp(54)
        entrar.setOnClickListener {
            val codigo = campo.text.toString().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
            if (enviando) {
                return@setOnClickListener
            }
            if (codigo.length < 8) {
                aviso.setTextColor(ui.cor(R.color.neg))
                aviso.text = "Digite o código completo (10 letras e números)."
                return@setOnClickListener
            }
            enviando = true
            aviso.setTextColor(ui.cor(R.color.ink3))
            aviso.text = "Conferindo…"
            fundo.execute {
                try {
                    val texto = Api.resumoTexto(codigo)
                    val r = Api.lerResumo(texto)
                    Api.salvarCodigo(this, codigo)
                    Api.prefs(this).edit().putString("cache_resumo", texto).apply()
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
        }
        col.addView(entrar, ui.lp(Ui.MATCH, Ui.WRAP, 14))
    }

    /* ───── painel ───── */

    private fun telaPainel() {
        val primeiraVez = onde == "codigo"
        onde = "painel"
        ajustes = null
        if (primeiraVez) {
            pedirPermissoes()
            try {
                SalesService.ligar(this)
            } catch (_: Exception) {
            }
        }
        val p = PainelView(this, ui)
        p.aoTrocarJanela = { id ->
            janela = id
            resumo?.let { p.mostrar(it, janela, false) }
        }
        p.aoAbrirAjustes = { telaAjustes() }
        p.aoRecarregar = {
            p.situacao("Atualizando…", R.color.ink3, false)
            carregar()
        }
        p.aoAtualizarApp = { atualizarApp() }
        p.aoAbrirNavegador = { abrirNoNavegador() }
        painel = p
        setContentView(p)

        val r = resumo
        if (r != null) {
            p.mostrar(r, janela, false)
            p.situacao("Atualizando…", R.color.ink3, false)
        }
        pintarFaixa()
        procurarVersao()
        carregar()
    }

    private fun hora(r: Resumo): String = if (r.agora.length >= 16) r.agora.substring(11, 16) else ""

    private fun carregar() {
        val codigo = Api.codigo(this)
        if (codigo.isEmpty() || carregando) {
            return
        }
        carregando = true
        fundo.execute {
            try {
                val texto = Api.resumoTexto(codigo)
                val r = Api.lerResumo(texto)
                Api.prefs(this).edit().putString("cache_resumo", texto).apply()
                tela.post {
                    carregando = false
                    val antes = resumo
                    resumo = r
                    painel?.mostrar(r, janela, antes != null)
                    painel?.situacao("Ao vivo · " + hora(r), R.color.accent, true)
                }
            } catch (_: CodigoInvalido) {
                tela.post {
                    carregando = false
                    sair("O código foi trocado. Digite o novo.")
                }
            } catch (_: Exception) {
                tela.post {
                    carregando = false
                    val r = resumo
                    painel?.situacao(
                        if (r != null) "Sem conexão · números das " + hora(r) else "Sem conexão",
                        R.color.warn, false
                    )
                }
            }
        }
    }

    private fun sair(motivo: String) {
        Api.salvarCodigo(this, "")
        Api.prefs(this).edit().remove("ev").remove("cache_resumo").apply()
        stopService(Intent(this, SalesService::class.java))
        resumo = null
        telaCodigo(motivo)
    }

    /* ───── versão nova ───── */

    private fun nomeVersao(v: NovaVersao): String = "1." + v.numero

    private fun procurarVersao() {
        fundoApp.execute {
            val achou = try {
                Updater.procurar(this, true)
            } catch (_: Exception) {
                null
            }
            tela.post {
                nova = achou
                pintarFaixa()
                if (onde == "ajustes") {
                    pintarAjustes()
                }
            }
        }
    }

    private fun pintarFaixa() {
        val p = painel ?: return
        val v = nova
        if (v == null) {
            p.faixa(null)
            return
        }
        val nome = nomeVersao(v)
        p.faixa(
            when {
                baixando -> FaixaVersao("Baixando a versão $nome", "$progresso%", "", progresso, false)
                falhaBaixar -> FaixaVersao("Não deu para baixar", "Confira a internet e tente de novo.", "Tentar", -1, true)
                tentouInstalar -> FaixaVersao("Versão $nome pronta", "Confirme na tela do Android.", "Instalar", -1, true)
                else -> FaixaVersao("Versão $nome disponível", "Leva alguns segundos.", "Atualizar", -1, false)
            }
        )
    }

    /**
     * Baixa o APK mostrando o andamento e abre o instalador do Android na tela.
     * (A instalação "invisível" ficou só para o serviço: em alguns celulares ela trava sem avisar.)
     */
    private fun atualizarApp() {
        val v = nova ?: return
        if (baixando) {
            return
        }
        val pronto = apk
        if (tentouInstalar && pronto != null && pronto.exists()) {
            abrirInstalador(pronto, v)
            return
        }
        baixando = true
        falhaBaixar = false
        progresso = 0
        pintarFaixa()
        fundoApp.execute {
            try {
                val f = Updater.baixar(this, v) { pct ->
                    tela.post {
                        if (pct != progresso) {
                            progresso = pct
                            pintarFaixa()
                        }
                    }
                }
                tela.post {
                    baixando = false
                    apk = f
                    tentouInstalar = true
                    pintarFaixa()
                    abrirInstalador(f, v)
                }
            } catch (_: Exception) {
                tela.post {
                    baixando = false
                    falhaBaixar = true
                    pintarFaixa()
                }
            }
        }
    }

    private fun abrirInstalador(f: File, v: NovaVersao) {
        try {
            Updater.instalarComTela(this, f)
        } catch (_: Exception) {
            abrirNoNavegador()
        }
    }

    private fun abrirNoNavegador() {
        val v = nova ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.url)))
        } catch (_: Exception) {
        }
    }

    /* ───── ajustes ───── */

    private fun telaAjustes() {
        onde = "ajustes"
        painel = null
        val a = AjustesView(this, ui)
        a.aoVoltar = { telaPainel() }
        ajustes = a
        setContentView(a)
        pintarAjustes()
    }

    private fun avisosLigados(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) {
            return false
        }
        val canal = nm.getNotificationChannel(SalesService.CANAL_VENDA)
        return canal == null || canal.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun pintarAjustes() {
        val a = ajustes ?: return
        val avisos = avisosLigados()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val bateria = pm.isIgnoringBatteryOptimizations(packageName)
        val v = nova
        val versao = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
        a.mostrar(
            listOf(
                ItemAjuste("Som da venda", "Mostra um aviso de exemplo com o som.", null, "Testar") {
                    SalesService.avisarTeste(this)
                },
                ItemAjuste(
                    "Avisos",
                    if (avisos) "Ligados." else "Desligados no celular: você não vai ouvir as vendas.",
                    avisos, if (avisos) "" else "Ligar"
                ) { abrirAvisosDoApp() },
                ItemAjuste(
                    "Bateria",
                    if (bateria) "Sem restrição." else "Com restrição: de tela apagada o aviso pode atrasar.",
                    bateria, if (bateria) "" else "Liberar"
                ) { liberarBateria() },
                ItemAjuste("Volume e vibração", "O som da venda segue o volume de notificações.", null, "Abrir") {
                    abrirCanalDeVenda()
                },
                ItemAjuste(
                    "Versão $versao",
                    if (v != null) "A " + nomeVersao(v) + " está disponível." else "Você está na mais nova.",
                    v == null, if (v != null) "Atualizar" else "Procurar"
                ) {
                    if (v != null) {
                        telaPainel()
                        atualizarApp()
                    } else {
                        procurarVersao()
                    }
                },
                ItemAjuste("Código de acesso", "Sair e digitar outro código.", null, "Trocar") { sair("") },
            )
        )
    }

    /* ───── permissões ───── */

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
            liberarBateria()
        }
    }

    private fun liberarBateria() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
        }
    }

    private fun abrirAvisosDoApp() {
        try {
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            i.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    private fun abrirCanalDeVenda() {
        try {
            val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            i.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            i.putExtra(Settings.EXTRA_CHANNEL_ID, SalesService.CANAL_VENDA)
            startActivity(i)
        } catch (_: Exception) {
        }
    }
}
