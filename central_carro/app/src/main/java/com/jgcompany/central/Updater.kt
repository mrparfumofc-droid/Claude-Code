package com.jgcompany.central

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL

/**
 * Atualização pelo GitHub (mesmo esquema do JG Vendas). Cada build publicado fica num endereço fixo
 * (releases/download/jg-central-N/jg-central-N.apk): o app testa os próximos números e pega o mais alto.
 * Não usa a API do GitHub, que tem limite de consultas por rede.
 *
 * Android 12 ou mais novo: depois da primeira atualização o sistema deixa o app se atualizar sem toque.
 * Antes disso (ou em Android antigo) aparece a tela "Atualizar?" do próprio Android.
 */
object Updater {
    private const val BASE = "https://github.com/mrparfumofc-droid/Claude-Code/releases/download/jg-central-"
    private const val INTERVALO = 5L * 60L * 1000L
    private const val ADIANTE = 6L // builds que falham não publicam: olha alguns números à frente

    @Volatile private var ocupado = false
    private val main = Handler(Looper.getMainLooper())

    fun versaoAtual(ctx: Context): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun endereco(n: Long) = "$BASE$n/jg-central-$n.apk"

    private fun existe(n: Long): Boolean {
        val con = URL(endereco(n)).openConnection() as HttpURLConnection
        return try {
            con.requestMethod = "HEAD"
            con.connectTimeout = 15000
            con.readTimeout = 15000
            con.instanceFollowRedirects = true
            con.setRequestProperty("User-Agent", "JGCentral")
            con.responseCode == 200
        } catch (_: Exception) {
            false
        } finally {
            con.disconnect()
        }
    }

    private fun procurar(ctx: Context, forcar: Boolean): Long {
        val sp = ctx.getSharedPreferences("central", Context.MODE_PRIVATE)
        val agora = System.currentTimeMillis()
        val atual = versaoAtual(ctx)
        if (!forcar && agora - sp.getLong("upd_quando", 0L) < INTERVALO) return 0L
        var melhor = 0L
        for (n in (atual + 1L)..(atual + ADIANTE)) if (existe(n)) melhor = n
        sp.edit().putLong("upd_quando", agora).apply()
        return if (melhor > atual) melhor else 0L
    }

    /**
     * Procura versão nova em segundo plano e instala. Chamado ao voltar para a tela inicial
     * (no máximo a cada 5 min) e pelo botão em Ajustes ([forcar] = true, mostra o resultado).
     */
    fun verificar(ctx: Context, forcar: Boolean) {
        if (ocupado) return
        ocupado = true
        val app = ctx.applicationContext
        Thread {
            try {
                val n = procurar(app, forcar)
                if (n > 0) {
                    if (forcar) toast(app, "Baixando a versão $n…")
                    instalar(app, n)
                } else if (forcar) {
                    toast(app, "Você já está na versão mais nova (${versaoAtual(app)})")
                }
            } catch (e: Exception) {
                if (forcar) toast(app, "Não consegui atualizar: ${e.message}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    private fun toast(ctx: Context, msg: String) = main.post { Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show() }

    private fun instalar(ctx: Context, n: Long) {
        val con = URL(endereco(n)).openConnection() as HttpURLConnection
        con.connectTimeout = 20000
        con.readTimeout = 60000
        con.instanceFollowRedirects = true
        con.setRequestProperty("User-Agent", "JGCentral")
        try {
            if (con.responseCode != 200) throw RuntimeException("erro ${con.responseCode} ao baixar")
            val installer = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { sessao ->
                sessao.openWrite("jg-central.apk", 0, -1).use { saida ->
                    con.inputStream.use { it.copyTo(saida) }
                    sessao.fsync(saida)
                }
                val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                else PendingIntent.FLAG_UPDATE_CURRENT
                val pi = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallReceiver::class.java), flags)
                sessao.commit(pi.intentSender)
            }
        } finally {
            con.disconnect()
        }
    }
}

/** Se o Android pedir confirmação, abre a tela dele (a tela inicial está sempre à vista na central). */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_SUCCESS) return
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "erro $status"
            Toast.makeText(context, "JG Central: não consegui instalar a atualização ($msg)", Toast.LENGTH_LONG).show()
            return
        }
        @Suppress("DEPRECATION")
        val confirmar = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(confirmar) } catch (_: Exception) {}
    }
}
