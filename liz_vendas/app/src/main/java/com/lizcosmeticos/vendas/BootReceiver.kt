package com.lizcosmeticos.vendas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Religa o aviso de vendas quando o celular reinicia ou o app é atualizado. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Api.codigo(context).isNotEmpty()) {
            try {
                SalesService.ligar(context)
            } catch (_: Exception) {
                // o sistema pode barrar em alguns aparelhos; o app religa ao ser aberto
            }
        }
    }
}
