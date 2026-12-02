package com.jgcompany.vendas

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class NovaVersao(val numero: Long, val url: String)

/**
 * Atualização pelo GitHub: procura nas Releases a tag jg-vendas-N mais alta e instala.
 * No Android 12 ou mais novo o sistema deixa o app atualizar a si mesmo sem toque
 * (depois da primeira instalação); nos outros casos pede uma confirmação na tela.
 */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/mrparfumofc-droid/Claude-Code/releases?per_page=40"
    private const val PREFIXO = "jg-vendas-"
    private const val MEIA_HORA = 30L * 60L * 1000L

    fun versaoAtual(ctx: Context): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    /** Consulta o GitHub (no máximo a cada 30 min, salvo se forçar). Devolve a versão nova ou null. */
    fun procurar(ctx: Context, forcar: Boolean): NovaVersao? {
        val prefs = Api.prefs(ctx)
        val agora = System.currentTimeMillis()
        if (!forcar && agora - prefs.getLong("upd_quando", 0L) < MEIA_HORA) {
            val n = prefs.getLong("upd_numero", 0L)
            val u = prefs.getString("upd_url", "") ?: ""
            return if (n > versaoAtual(ctx) && u.isNotEmpty()) NovaVersao(n, u) else null
        }
        val con = URL(RELEASES).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15000
            con.readTimeout = 20000
            con.setRequestProperty("Accept", "application/vnd.github+json")
            con.setRequestProperty("User-Agent", "JGVendas")
            if (con.responseCode != 200) {
                // GitHub recusou (limite de consultas, por exemplo): só tenta de novo daqui a 10 min
                prefs.edit().putLong("upd_quando", agora - MEIA_HORA + 10L * 60L * 1000L).apply()
                return null
            }
            val arr = JSONArray(con.inputStream.bufferedReader().use { it.readText() })
            var melhor: NovaVersao? = null
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val tag = r.optString("tag_name")
                if (!tag.startsWith(PREFIXO) || r.optBoolean("draft")) {
                    continue
                }
                val n = tag.removePrefix(PREFIXO).toLongOrNull() ?: continue
                val assets = r.optJSONArray("assets") ?: continue
                var url = ""
                for (k in 0 until assets.length()) {
                    val a = assets.getJSONObject(k)
                    if (a.optString("name").endsWith(".apk")) {
                        url = a.optString("browser_download_url")
                    }
                }
                val atual = melhor
                if (url.isNotEmpty() && (atual == null || n > atual.numero)) {
                    melhor = NovaVersao(n, url)
                }
            }
            val achou = melhor
            prefs.edit()
                .putLong("upd_quando", agora)
                .putLong("upd_numero", achou?.numero ?: 0L)
                .putString("upd_url", achou?.url ?: "")
                .apply()
            return if (achou != null && achou.numero > versaoAtual(ctx)) achou else null
        } finally {
            con.disconnect()
        }
    }

    /** Baixa o APK e entrega ao instalador do Android. */
    fun baixarEInstalar(ctx: Context, v: NovaVersao) {
        val con = URL(v.url).openConnection() as HttpURLConnection
        con.connectTimeout = 20000
        con.readTimeout = 60000
        con.instanceFollowRedirects = true
        con.setRequestProperty("User-Agent", "JGVendas")
        try {
            if (con.responseCode != 200) {
                throw RuntimeException("Erro " + con.responseCode + " ao baixar")
            }
            val installer = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                // atualiza sozinho quando o Android permitir; senão ele mesmo pede a confirmação
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            val sessao = installer.openSession(id)
            try {
                sessao.openWrite("jg-vendas.apk", 0, -1).use { saida ->
                    con.inputStream.use { entrada -> entrada.copyTo(saida) }
                    sessao.fsync(saida)
                }
                val flags = if (Build.VERSION.SDK_INT >= 31) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val aviso = Intent(ctx, InstallReceiver::class.java)
                val pi = PendingIntent.getBroadcast(ctx, id, aviso, flags)
                sessao.commit(pi.intentSender)
            } finally {
                sessao.close()
            }
        } finally {
            con.disconnect()
        }
    }

    fun avisar(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val n = Notification.Builder(ctx, SalesService.CANAL_FIXO)
            .setSmallIcon(R.drawable.ic_stat_venda)
            .setContentTitle("JG Vendas: versão nova")
            .setContentText("Toque para abrir o app e atualizar")
            .setAutoCancel(true)
            .setContentIntent(SalesService.abrirApp(ctx))
            .build()
        nm.notify(2, n)
    }
}

/** Resposta do instalador: se o Android pedir confirmação, abre a tela dele (ou avisa). */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            return
        }
        if (!MainActivity.visivel) {
            // em segundo plano o Android não deixa abrir a tela: fica o aviso para tocar
            Updater.avisar(context)
            return
        }
        @Suppress("DEPRECATION")
        val confirmar = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        if (confirmar != null) {
            confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(confirmar)
            } catch (_: Exception) {
                Updater.avisar(context)
            }
        }
    }
}
