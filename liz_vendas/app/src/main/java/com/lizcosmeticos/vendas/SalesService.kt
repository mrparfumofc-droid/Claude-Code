package com.lizcosmeticos.vendas

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder

/** Fica ligado em segundo plano e avisa (com som) cada venda aprovada. */
class SalesService : Service() {

    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    private val tarefa = object : Runnable {
        override fun run() {
            try {
                val nova = Updater.procurar(this@SalesService, false)
                val prefs = Api.prefs(this@SalesService)
                if (nova != null && prefs.getLong("upd_avisado", 0L) != nova.numero) {
                    prefs.edit().putLong("upd_avisado", nova.numero).apply()
                    Updater.avisar(this@SalesService, nova)
                }
            } catch (_: Exception) {
            }
            try {
                conferir()
            } catch (_: Exception) {
                // sem internet ou loja fora do ar: tenta de novo na próxima volta
            }
            handler?.postDelayed(this, INTERVALO_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        criarCanais(this)
        val aviso = Notification.Builder(this, CANAL_FIXO)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Liz Vendas ligado")
            .setContentText("Avisando cada venda aprovada")
            .setOngoing(true)
            .setContentIntent(abrirApp(this))
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_FIXO, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_FIXO, aviso)
        }
        val t = HandlerThread("liz-vendas")
        t.start()
        thread = t
        handler = Handler(t.looper)
        handler?.post(tarefa)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler?.removeCallbacksAndMessages(null)
        thread?.quitSafely()
        super.onDestroy()
    }

    private fun conferir() {
        val codigo = Api.codigo(this)
        if (codigo.isEmpty()) {
            return
        }
        val resumo = Api.buscar(codigo)
        val prefs = Api.prefs(this)
        val vistos = HashSet(prefs.getStringSet("vistos", emptySet()) ?: emptySet())
        val primeiraVez = !prefs.getBoolean("iniciado", false)
        val novos = resumo.pedidos.filter { !vistos.contains(it.id.toString()) }
        if (!primeiraVez) {
            for (p in novos.sortedBy { it.pagoTs }) {
                avisarVenda(this, p)
            }
        }
        if (novos.isNotEmpty() || primeiraVez) {
            for (p in resumo.pedidos) {
                vistos.add(p.id.toString())
            }
            // guarda só os mais recentes para a lista não crescer para sempre
            val guardar = vistos.sortedByDescending { it.toLongOrNull() ?: 0L }.take(300).toSet()
            prefs.edit().putStringSet("vistos", guardar).putBoolean("iniciado", true).apply()
        }
    }

    companion object {
        const val CANAL_FIXO = "liz_fixo"
        const val CANAL_VENDA = "liz_venda_v2"
        const val ID_FIXO = 1
        const val INTERVALO_MS = 30_000L

        fun abrirApp(ctx: Context): PendingIntent =
            PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        fun criarCanais(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val fixo = NotificationChannel(CANAL_FIXO, "App ligado", NotificationManager.IMPORTANCE_MIN)
            fixo.setShowBadge(false)
            nm.createNotificationChannel(fixo)

            // o som de um canal nao muda depois de criado: apaga o canal antigo
            nm.deleteNotificationChannel("liz_venda_v1")

            val som = Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + ctx.packageName + "/" + R.raw.venda)
            val venda = NotificationChannel(CANAL_VENDA, "Venda aprovada", NotificationManager.IMPORTANCE_HIGH)
            venda.description = "Toca o som de dinheiro a cada venda aprovada"
            venda.enableVibration(true)
            venda.setSound(
                som,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            nm.createNotificationChannel(venda)
        }

        fun avisarVenda(ctx: Context, p: Pedido) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val titulo = "Venda aprovada: " + Api.reais(p.total)
            val linhas = listOf(
                "Pedido #" + p.numero + (if (p.cliente.isNotEmpty()) " · " + p.cliente else ""),
                p.itens,
                listOf(p.pagto, p.cidade).filter { it.isNotEmpty() }.joinToString(" · "),
            ).filter { it.isNotEmpty() }
            val n = Notification.Builder(ctx, CANAL_VENDA)
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle(titulo)
                .setContentText(linhas.firstOrNull() ?: "")
                .setStyle(Notification.BigTextStyle().bigText(linhas.joinToString("\n")))
                .setAutoCancel(true)
                .setContentIntent(abrirApp(ctx))
                .build()
            nm.notify((p.id % Int.MAX_VALUE).toInt() + 100, n)
        }

        fun avisarTeste(ctx: Context) {
            avisarVenda(ctx, Pedido(999_999L, "TESTE", 123.45, "Cliente teste", "Cascavel/PR", "Pix", 0L, "1x Produto de teste"))
        }

        fun ligar(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, SalesService::class.java))
        }
    }
}
