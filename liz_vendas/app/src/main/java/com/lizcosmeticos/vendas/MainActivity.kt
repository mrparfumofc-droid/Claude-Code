package com.lizcosmeticos.vendas

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * App Liz Vendas 2: a tela é feita em HTML (assets/ui) e roda num WebView.
 * Esta classe só faz a ponte: rede, chave do aparelho, links, área de transferência,
 * aviso de venda e atualização automática do app.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private val fundo = Executors.newFixedThreadPool(4)
    private val tela = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SalesService.criarCanais(this)

        window.statusBarColor = Color.parseColor("#F3F1EC")
        window.navigationBarColor = Color.WHITE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#F3F1EC"))
        web.overScrollMode = View.OVER_SCROLL_NEVER
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.textZoom = 100
        s.allowFileAccess = true
        s.mediaPlaybackRequiresUserGesture = true
        web.addJavascriptInterface(Ponte(), "LizNative")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url.toString()
                if (u.startsWith("file:///android_asset/")) {
                    return false
                }
                abrirFora(u)
                return true
            }
        }
        setContentView(web)
        web.loadUrl("file:///android_asset/ui/index.html")

        if (Api.codigo(this).isNotEmpty()) {
            ligarAviso()
        }
        procurarVersao(forcar = true, avisarNada = false)
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) {
            web.evaluateJavascript("window.__voltouAoApp && window.__voltouAoApp()", null)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("(window.__voltar && window.__voltar()) ? 'sim' : 'nao'") { r ->
            if (r == null || !r.contains("sim")) {
                moveTaskToBack(true)
            }
        }
    }

    override fun onDestroy() {
        fundo.shutdown()
        super.onDestroy()
    }

    private fun js(codigo: String) {
        tela.post { if (::web.isInitialized) web.evaluateJavascript(codigo, null) }
    }

    private fun responder(id: Int, r: Pair<Int, String>) {
        js("window.__res($id, ${r.first}, ${JSONObject.quote(r.second)})")
    }

    private fun abrirFora(url: String) {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (_: Exception) {
            js("window.__aviso && window.__aviso('Nenhum app do celular abre este link', true)")
        }
    }

    private fun ligarAviso() {
        try {
            SalesService.ligar(this)
        } catch (_: Exception) {
        }
        pedirPermissoes()
    }

    /** Procura versão nova no GitHub; se achar, baixa e abre a confirmação de instalação do Android. */
    private fun procurarVersao(forcar: Boolean, avisarNada: Boolean) {
        fundo.execute {
            val nova = try {
                Updater.procurar(this, forcar)
            } catch (_: Exception) {
                null
            }
            if (nova == null) {
                if (avisarNada) js("window.__versao && window.__versao(0, 'nada')")
                return@execute
            }
            js("window.__versao && window.__versao(${nova.numero}, 'baixando')")
            try {
                Updater.baixarEInstalar(this, nova)
                js("window.__versao && window.__versao(${nova.numero}, 'pronta')")
            } catch (_: Exception) {
                js("window.__versao && window.__versao(${nova.numero}, 'erro')")
            }
        }
    }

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
            pedirBateria()
        }
    }

    @SuppressLint("BatteryLife")
    private fun pedirBateria() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
        }
    }

    /** Métodos que a tela (JavaScript) pode chamar. */
    inner class Ponte {
        private val ctx: Context get() = this@MainActivity

        @JavascriptInterface
        fun req(id: Int, metodo: String, caminho: String, corpo: String) {
            val token = Api.token(ctx)
            fundo.execute { responder(id, Api.chamar(token, metodo, caminho, corpo)) }
        }

        @JavascriptInterface
        fun parear(id: Int, codigo: String) {
            fundo.execute {
                val r = Api.parear(codigo)
                if (r.first == 200) {
                    val tok = try {
                        JSONObject(r.second).optString("token")
                    } catch (_: Exception) {
                        ""
                    }
                    if (tok.isNotEmpty()) {
                        Api.salvarToken(ctx, tok)
                        Api.salvarCodigo(ctx, codigo)
                        tela.post { ligarAviso() }
                    }
                }
                responder(id, r)
            }
        }

        @JavascriptInterface
        fun temToken(): Boolean = Api.token(ctx).isNotEmpty()

        @JavascriptInterface
        fun codigoSalvo(): String = Api.codigo(ctx)

        @JavascriptInterface
        fun sair() {
            Api.salvarToken(ctx, "")
            Api.salvarCodigo(ctx, "")
            tela.post { stopService(Intent(ctx, SalesService::class.java)) }
        }

        @JavascriptInterface
        fun abrir(url: String) {
            tela.post { abrirFora(url) }
        }

        @JavascriptInterface
        fun copiar(texto: String) {
            tela.post {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Liz", texto))
            }
        }

        @JavascriptInterface
        fun versao(): String {
            val info = packageManager.getPackageInfo(packageName, 0)
            return (info.versionName ?: "") + " (" + Updater.versaoAtual(ctx) + ")"
        }

        @JavascriptInterface
        fun somTeste() {
            tela.post { SalesService.avisarTeste(ctx) }
        }

        @JavascriptInterface
        fun ajustesAviso() {
            tela.post {
                try {
                    val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    i.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    i.putExtra(Settings.EXTRA_CHANNEL_ID, SalesService.CANAL_VENDA)
                    startActivity(i)
                } catch (_: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun bateria() {
            tela.post { pedirBateria() }
        }

        @JavascriptInterface
        fun atualizar() {
            procurarVersao(forcar = true, avisarNada = true)
        }
    }
}
