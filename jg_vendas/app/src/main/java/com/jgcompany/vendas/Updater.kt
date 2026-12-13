package com.jgcompany.vendas

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL

data class NovaVersao(val numero: Long, val url: String)

/**
 * Atualização pelo GitHub. Cada build publicado fica num endereço fixo
 * (releases/download/jg-vendas-N/jg-vendas-N.apk): o app testa os próximos números e pega o mais alto.
 *
 * Dois jeitos de instalar:
 *  - com tela (botão "Atualizar"): baixa o APK e abre o instalador do próprio Android. Funciona em
 *    qualquer celular, porque quem instala é o sistema, na frente do usuário.
 *  - sem tela (serviço em segundo plano, Android 12 ou mais novo): tenta instalar sozinho. Alguns
 *    celulares seguram esse pedido sem avisar; por isso ele é só uma tentativa, nunca o único caminho.
 */
object Updater {
    private const val BASE = "https://github.com/mrparfumofc-droid/Claude-Code/releases/download/jg-vendas-"
    private const val MEIA_HORA = 30L * 60L * 1000L
    private const val ADIANTE = 6L // builds que falham não publicam: olha alguns números à frente
    const val AUTORIDADE = "com.jgcompany.vendas.apk"
    private const val TIPO_APK = "application/vnd.android.package-archive"

    fun versaoAtual(ctx: Context): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun endereco(n: Long): String = BASE + n + "/jg-vendas-" + n + ".apk"

    private fun existe(n: Long): Boolean {
        val con = URL(endereco(n)).openConnection() as HttpURLConnection
        try {
            con.requestMethod = "HEAD"
            con.connectTimeout = 15000
            con.readTimeout = 15000
            con.instanceFollowRedirects = true
            con.setRequestProperty("User-Agent", "JGVendas")
            return con.responseCode == 200
        } finally {
            con.disconnect()
        }
    }

    /** Procura versão nova (no máximo a cada 30 min, salvo se forçar). Devolve a versão nova ou null. */
    fun procurar(ctx: Context, forcar: Boolean): NovaVersao? {
        val prefs = Api.prefs(ctx)
        val agora = System.currentTimeMillis()
        val atual = versaoAtual(ctx)
        if (!forcar && agora - prefs.getLong("upd_quando", 0L) < MEIA_HORA) {
            val n = prefs.getLong("upd_numero", 0L)
            return if (n > atual) NovaVersao(n, endereco(n)) else null
        }
        var melhor = 0L
        for (n in (atual + 1L)..(atual + ADIANTE)) {
            if (existe(n)) {
                melhor = n
            }
        }
        prefs.edit().putLong("upd_quando", agora).putLong("upd_numero", melhor).apply()
        return if (melhor > atual) NovaVersao(melhor, endereco(melhor)) else null
    }

    fun pasta(ctx: Context): File = File(ctx.cacheDir, "atualizacao")

    /**
     * Baixa o APK para a pasta de atualização do app. [andamento] recebe de 0 a 100.
     * Um download por vez (a tela e o serviço podem pedir juntos); o que já está completo é reaproveitado.
     */
    @Synchronized
    fun baixar(ctx: Context, v: NovaVersao, andamento: ((Int) -> Unit)?): File {
        val dir = pasta(ctx)
        dir.mkdirs()
        val destino = File(dir, "jg-vendas-" + v.numero + ".apk")
        val completo = File(dir, destino.name + ".ok")
        if (destino.isFile && completo.isFile) {
            andamento?.invoke(100)
            return destino
        }
        dir.listFiles()?.forEach { it.delete() }
        val con = URL(v.url).openConnection() as HttpURLConnection
        con.connectTimeout = 20000
        con.readTimeout = 60000
        con.instanceFollowRedirects = true
        con.setRequestProperty("User-Agent", "JGVendas")
        try {
            if (con.responseCode != 200) {
                throw RuntimeException("Erro " + con.responseCode + " ao baixar")
            }
            val total = con.contentLengthLong
            var lido = 0L
            var ultimo = -1
            con.inputStream.use { entrada ->
                destino.outputStream().use { saida ->
                    val bloco = ByteArray(16 * 1024)
                    while (true) {
                        val n = entrada.read(bloco)
                        if (n < 0) {
                            break
                        }
                        saida.write(bloco, 0, n)
                        lido += n
                        if (total > 0 && andamento != null) {
                            val pct = (lido * 100 / total).toInt()
                            if (pct != ultimo) {
                                ultimo = pct
                                andamento(pct)
                            }
                        }
                    }
                }
            }
            if (lido < 50_000L || (total > 0 && lido != total)) {
                destino.delete()
                throw RuntimeException("Arquivo incompleto")
            }
            completo.writeText(lido.toString())
            return destino
        } finally {
            con.disconnect()
        }
    }

    /** Abre o instalador do Android na tela, com o APK já baixado. */
    fun instalarComTela(activity: Activity, apk: File) {
        val uri = Uri.Builder().scheme("content").authority(AUTORIDADE).appendPath(apk.name).build()
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, TIPO_APK)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(i)
    }

    /** Tenta instalar sem tela (só adianta no Android 12 ou mais novo). */
    fun instalarSemTela(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        params.setSize(apk.length())
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        val sessao = installer.openSession(id)
        try {
            sessao.openWrite("jg-vendas.apk", 0, apk.length()).use { saida ->
                apk.inputStream().use { entrada -> entrada.copyTo(saida) }
                sessao.fsync(saida)
            }
            val flags = if (Build.VERSION.SDK_INT >= 31) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallReceiver::class.java), flags)
            sessao.commit(pi.intentSender)
        } finally {
            sessao.close()
        }
    }

    fun avisar(ctx: Context, v: NovaVersao) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val n = Notification.Builder(ctx, SalesService.CANAL_FIXO)
            .setSmallIcon(R.drawable.ic_stat_venda)
            .setContentTitle("JG Vendas 1." + v.numero + " disponível")
            .setContentText("Toque para abrir o app e atualizar")
            .setAutoCancel(true)
            .setContentIntent(SalesService.abrirApp(ctx))
            .build()
        nm.notify(2, n)
    }
}

/**
 * Resposta da instalação sem tela. Se o Android pedir confirmação e o app estiver aberto, mostra a tela
 * dele; nos outros casos o serviço avisa por notificação e o botão "Atualizar" do app resolve.
 */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION || !MainActivity.visivel) {
            return
        }
        @Suppress("DEPRECATION")
        val confirmar = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(confirmar)
        } catch (_: Exception) {
        }
    }
}

/**
 * Entrega ao instalador do Android o APK baixado (pasta de atualização do app, só leitura).
 * Só responde a quem recebeu a permissão junto com o pedido de instalação.
 */
class ApkProvider : ContentProvider() {

    private fun arquivo(uri: Uri): File {
        val ctx = context ?: throw FileNotFoundException()
        val nome = uri.lastPathSegment ?: throw FileNotFoundException()
        if (!nome.endsWith(".apk") || nome.contains('/') || nome.contains("..")) {
            throw FileNotFoundException()
        }
        val f = File(Updater.pasta(ctx), nome)
        if (!f.isFile) {
            throw FileNotFoundException()
        }
        return f
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(arquivo(uri), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val f = arquivo(uri)
        val colunas = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val c = MatrixCursor(colunas, 1)
        val linha = arrayOfNulls<Any>(colunas.size)
        for (i in colunas.indices) {
            linha[i] = when (colunas[i]) {
                OpenableColumns.DISPLAY_NAME -> f.name
                OpenableColumns.SIZE -> f.length()
                else -> null
            }
        }
        c.addRow(linha)
        return c
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
