package com.jgcompany.vendas

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock

/**
 * Fica ligado em segundo plano e avisa, com som, cada venda aprovada.
 *
 * Em vez de perguntar de tempos em tempos (o que para quando o celular dorme), mantém um pedido
 * aberto com o servidor: ele só responde quando entra venda nova (ou a cada ~100 s). A chegada
 * da resposta acorda o celular na hora.
 */
class SalesService : Service() {

    @Volatile
    private var ativo = false
    private var fio: Thread? = null
    private var textoFixo = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        criarCanais(this)
        val aviso = fixo("Avisando cada venda aprovada")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_FIXO, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_FIXO, aviso)
        }
        ativo = true
        iniciarFio()
        Vigia.armar(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // chamado também pelo vigia: se o laço estava em pausa por falta de internet, tenta já
        val t = fio
        if (t == null || !t.isAlive) {
            iniciarFio()
        } else {
            t.interrupt()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        ativo = false
        fio?.interrupt()
        super.onDestroy()
    }

    private fun iniciarFio() {
        val t = Thread({ laco() }, "jg-vendas")
        t.isDaemon = true
        fio = t
        t.start()
    }

    private fun fixo(texto: String): Notification =
        Notification.Builder(this, CANAL_FIXO)
            .setSmallIcon(R.drawable.ic_stat_venda)
            .setContentTitle("JG Vendas")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp(this))
            .build()

    private fun laco() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val trava = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jgvendas:aviso")
        trava.setReferenceCounted(false)
        while (ativo) {
            val codigo = Api.codigo(this)
            if (codigo.isEmpty()) {
                break
            }
            var pausaMs = 0L
            try {
                // acordado só o bastante para enviar o pedido; a espera pela resposta deixa o celular dormir
                trava.acquire(6000L)
                val prefs = Api.prefs(this)
                val primeira = !prefs.contains("ev")
                val desde = prefs.getLong("ev", 0L)
                val n = Api.novidades(codigo, desde, if (primeira) 0 else ESPERA_S)
                trava.acquire(15000L)
                if (!primeira && n.novos.isNotEmpty()) {
                    if (n.novos.size <= 3) {
                        for (v in n.novos) {
                            avisarVenda(this, v)
                        }
                    } else {
                        avisarVarias(this, n.novos)
                    }
                }
                if (primeira || n.ev != desde) {
                    prefs.edit().putLong("ev", n.ev).apply()
                }
                val texto = "Hoje: " + Api.reais(n.hoje.valor) + " · " + Api.pedidos(n.hoje.pedidos)
                if (texto != textoFixo) {
                    textoFixo = texto
                    getSystemService(NotificationManager::class.java).notify(ID_FIXO, fixo(texto))
                }
            } catch (_: CodigoInvalido) {
                break
            } catch (_: Exception) {
                // sem internet ou servidor fora: tenta de novo daqui a pouco
                pausaMs = 20000L
            }
            try {
                conferirVersao()
            } catch (_: Exception) {
            }
            if (pausaMs > 0L) {
                try {
                    Thread.sleep(pausaMs)
                } catch (_: InterruptedException) {
                }
            }
        }
        if (trava.isHeld) {
            trava.release()
        }
        if (ativo) {
            // código apagado ou recusado: não há o que avisar
            ativo = false
            stopSelf()
        }
    }

    private fun conferirVersao() {
        val nova = Updater.procurar(this, false) ?: return
        val prefs = Api.prefs(this)
        val agora = System.currentTimeMillis()
        if (prefs.getLong("upd_tentou", 0L) != nova.numero) {
            // primeira vez que vê esta versão: tenta instalar sozinho (uma vez só)
            prefs.edit().putLong("upd_tentou", nova.numero).putLong("upd_tentou_em", agora).apply()
            if (Build.VERSION.SDK_INT >= 31) {
                Updater.instalarSemTela(this, Updater.baixar(this, nova, null))
            }
            return
        }
        // se alguns minutos depois o app continua na versão antiga, a instalação sozinha não passou:
        // avisa uma vez para abrir o app e tocar em Atualizar
        if (prefs.getLong("upd_avisado", 0L) != nova.numero && agora - prefs.getLong("upd_tentou_em", 0L) > 3L * 60L * 1000L) {
            prefs.edit().putLong("upd_avisado", nova.numero).apply()
            Updater.avisar(this, nova)
        }
    }

    companion object {
        const val CANAL_FIXO = "jg_fixo"
        const val CANAL_VENDA = "jg_venda_v1"
        const val ID_FIXO = 1
        const val ESPERA_S = 100

        fun abrirApp(ctx: Context): PendingIntent =
            PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        fun criarCanais(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val fixo = NotificationChannel(CANAL_FIXO, "App ligado", NotificationManager.IMPORTANCE_LOW)
            fixo.setShowBadge(false)
            fixo.setSound(null, null)
            nm.createNotificationChannel(fixo)

            val som = Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + ctx.packageName + "/" + R.raw.venda)
            val venda = NotificationChannel(CANAL_VENDA, "Venda aprovada", NotificationManager.IMPORTANCE_HIGH)
            venda.description = "Toca o som de venda a cada pedido aprovado"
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

        fun avisarVenda(ctx: Context, v: Venda) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            // Título: canal da venda + valor. Linha de baixo: SKU e produto.
            // Um item só, quantidade 1: mostra o SKU sem o "1x" na frente.
            val sku = if (v.sku.startsWith("1x ") && !v.sku.contains(" + ")) v.sku.substring(3) else v.sku
            val linhas = listOf(
                v.itens,
                if (sku.isEmpty()) "" else "SKU: $sku",
                listOf(v.pagto, v.local).filter { it.isNotEmpty() }.joinToString(" · "),
            ).filter { it.isNotEmpty() }
            val n = Notification.Builder(ctx, CANAL_VENDA)
                .setSmallIcon(R.drawable.ic_stat_venda)
                .setContentTitle(v.lojaNome + " · " + Api.reais(v.valor))
                .setContentText(listOf(sku, v.itens).filter { it.isNotEmpty() }.joinToString(" · "))
                .setStyle(Notification.BigTextStyle().bigText(linhas.joinToString("\n")))
                .setColor(ctx.getColor(R.color.accent))
                .setAutoCancel(true)
                .setContentIntent(abrirApp(ctx))
                .build()
            nm.notify((v.ev % 100000L).toInt() + 100, n)
        }

        private fun avisarVarias(ctx: Context, vendas: List<Venda>) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val total = vendas.sumOf { it.valor }
            val porLoja = vendas.groupBy { it.lojaNome }
                .map { (nome, lista) -> nome + ": " + Api.reais(lista.sumOf { it.valor }) + " (" + lista.size + ")" }
            val n = Notification.Builder(ctx, CANAL_VENDA)
                .setSmallIcon(R.drawable.ic_stat_venda)
                .setContentTitle(vendas.size.toString() + " vendas aprovadas · " + Api.reais(total))
                .setContentText(porLoja.joinToString(" · "))
                .setStyle(Notification.BigTextStyle().bigText(porLoja.joinToString("\n")))
                .setColor(ctx.getColor(R.color.accent))
                .setAutoCancel(true)
                .setContentIntent(abrirApp(ctx))
                .build()
            nm.notify(99, n)
        }

        fun avisarTeste(ctx: Context) {
            avisarVenda(
                ctx,
                Venda(
                    "teste", "ML Sr Parfum (teste)", "0", 123.45, "", "", "",
                    "1x Perfume de teste Eau de Parfum 100ml", "1x PERFUME-TESTE-100ML", "Pix", 99_999L
                )
            )
        }

        fun ligar(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, SalesService::class.java))
        }
    }
}

/** A cada ~15 min confere se o aviso continua ligado (alguns celulares derrubam apps em segundo plano). */
object Vigia {
    private const val INTERVALO_MS = 15L * 60L * 1000L

    fun armar(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val i = Intent(ctx, BootReceiver::class.java).setAction("com.jgcompany.vendas.VIGIA")
        val pi = PendingIntent.getBroadcast(ctx, 7, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + INTERVALO_MS, pi)
    }
}

/** Religa o aviso quando o celular reinicia, o app é atualizado ou o vigia dispara. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Api.codigo(context).isEmpty()) {
            return
        }
        try {
            SalesService.ligar(context)
        } catch (_: Exception) {
            // o sistema pode barrar em alguns aparelhos; o app religa ao ser aberto
        }
        Vigia.armar(context)
    }
}
