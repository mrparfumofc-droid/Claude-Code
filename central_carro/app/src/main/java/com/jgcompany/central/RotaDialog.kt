package com.jgcompany.central

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.Toast

/**
 * "Para onde?": digita o destino, a rota aparece no mapa do fundo e o app de mapa abre navegando.
 * Abre pelo toque longo no mapa e pelo menu de arrastar de cima.
 */
fun routeDialog(ctx: Context, h: Host) {
    val white = 0xFFF4F7FB.toInt(); val grey = 0xFF9AA4B2.toInt(); val blue = 0xFF3D9BFF.toInt()
    val box = ctx.col().pad(22, 6, 22, 0)
    val f = EditText(ctx).apply {
        hint = "Endereço, lugar ou cidade"
        textSize = 20f; setSingleLine(); setTextColor(white); setHintTextColor(grey)
        imeOptions = EditorInfo.IME_ACTION_GO
    }
    box.addView(f, lin(MATCH, WRAP))
    var dlg: AlertDialog? = null

    fun go(q: String) {
        if (q.isBlank()) return
        dlg?.dismiss()
        Toast.makeText(ctx, "Traçando rota para $q…", Toast.LENGTH_SHORT).show()
        Rota.go(ctx, q, abrir = true) { err -> if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_LONG).show() }
    }

    // atalhos: casa e últimos destinos
    val chips = mutableListOf<String>()
    if (Prefs.home != null) chips += "Casa"
    chips += Prefs.recent.filter { !it.equals("casa", true) }
    if (chips.isNotEmpty()) {
        val row = ctx.row(Gravity.CENTER_VERTICAL)
        chips.forEach { t ->
            row.addView(ctx.label(t, 15, white, Fonts.medium).apply { maxLines = 1 }.bg(round(0xFF1F2630.toInt(), 18, 0x33FFFFFF, 1)).pad(14, 8)
                .onTap { go(t) }.pressable(0.94f), lin(WRAP, WRAP, r = u(8)))
        }
        box.addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(row) }, lin(MATCH, WRAP, t = u(12)))
    }

    Rota.dest?.let { d ->
        box.addView(ctx.label("No mapa agora: ${d.name}" + Rota.info().let { if (it.isNotEmpty() && it != d.name) "  ·  $it" else "" }, 14, grey), lin(MATCH, WRAP, t = u(14)))
        if (d.name != "Casa") box.addView(ctx.label("Salvar “${d.name}” como Casa", 15, blue, Fonts.medium).onTap {
            Rota.saveHome(d); Toast.makeText(ctx, "Casa salva. Diga “Kia, me leva para casa”.", Toast.LENGTH_LONG).show(); dlg?.dismiss()
        }, lin(WRAP, WRAP, t = u(10)))
    }

    f.setOnEditorActionListener { _, id, ev ->
        if (id == EditorInfo.IME_ACTION_GO || ev?.keyCode == KeyEvent.KEYCODE_ENTER) { go(f.text.toString()); true } else false
    }

    val b = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("Para onde?")
        .setView(box)
        .setPositiveButton("Traçar rota") { _, _ -> go(f.text.toString()) }
        .setNegativeButton("Fechar", null)
    if (Rota.active) b.setNeutralButton("Cancelar rota") { _, _ -> Rota.cancel() }
    else b.setNeutralButton("App de mapa") { _, _ -> h.chooseSlot(Slot.NAV) }
    dlg = b.create()
    dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dlg.show()
    f.requestFocus()
}
