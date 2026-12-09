package com.jgcompany.central

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

class SettingsActivity : Activity() {
    private val bg = 0xFF0B0D10.toInt()
    private val card = 0xFF171A1F.toInt()
    private val line = 0xFF262B33.toInt()
    private val white = 0xFFF2F4F7.toInt()
    private val grey = 0xFF8A919C.toInt()
    private val accent = 0xFFFF8A00.toInt()
    private val ok = 0xFF34C759.toInt()
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Screen.prepare(this)
        val page = col().bg(round(bg, 0)).pad(28, 20, 28, 0)
        val top = row()
        top.addView(icon(R.drawable.ic_back, white).pad(10).onTap { finish() }.pressable(0.88f), lin(u(52), u(52)))
        top.addView(label("Ajustes", 30, white, Fonts.medium), lin(0, WRAP, 1f, l = u(14)))
        page.addView(top, lin(MATCH, WRAP))
        body = col()
        val sc = ScrollView(this).apply { addView(body); isVerticalScrollBarEnabled = false }
        page.addView(sc, lin(MATCH, 0, 1f, t = u(10)))
        setContentView(page)
    }

    override fun onResume() {
        super.onResume()
        Screen.prepare(this)
        render()
    }

    private fun render() {
        body.removeAllViews()

        section("Tela inicial")
        item("Usar como tela inicial", "Faz a JG Central abrir ao ligar o carro e no botão Home", "Definir") { openHomeSettings() }
        item("Interface", Themes.byId(Prefs.theme).name, "Trocar") { startActivity(Intent(this, ThemesActivity::class.java)) }
        toggle("Relógio 24 horas", "Mostra 18:30 em vez de 6:30", Prefs.h24) { Prefs.h24 = it }
        toggle("Esconder a barra de status", "Tela cheia, sem a barra de cima do Android", Prefs.hideStatus) { Prefs.hideStatus = it; Screen.prepare(this) }
        item("Velocímetro até", "${Prefs.maxSpeed} km/h", "Mudar") {
            val opts = arrayOf(140, 160, 180, 200, 240, 260)
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Velocidade máxima do mostrador")
                .setItems(opts.map { "$it km/h" }.toTypedArray()) { _, i -> Prefs.maxSpeed = opts[i]; render() }
                .show()
        }

        section("Atalhos (qual app cada botão abre)")
        for (s in Slot.values()) {
            val a = Apps.forSlot(this, s)
            item(s.title, a?.label ?: "Nenhum app escolhido", "Escolher", a, s.icon) {
                chooseApp(this, "App para ${s.title}") { Prefs.setSlot(s, it.key); render() }
            }
        }

        section("Barra de apps")
        val dock = Apps.dock(this)
        if (dock.isEmpty()) body.addView(label("Nenhum app fixado", 16, grey), lin(MATCH, WRAP, t = u(6)))
        dock.forEachIndexed { i, a ->
            item(a.label, if (i == 0) "Primeiro da barra" else "Posição ${i + 1}", "Tirar", a) {
                Prefs.dock = dock.filter { it.key != a.key }.map { it.key }
                render()
            }
        }
        item("Adicionar app na barra", "Até 7 apps aparecem na tela inicial", "Adicionar") {
            chooseApp(this, "Fixar na barra") { app ->
                val cur = Apps.dock(this).map { it.key }
                if (!cur.contains(app.key)) Prefs.dock = cur + app.key
                render()
            }
        }

        section("Permissões")
        val gps = Speed.permitted(this)
        item(
            "GPS (velocímetro e rumo)", if (gps) "Liberado" else "Bloqueado — o velocímetro fica sem número",
            if (gps) "OK" else "Liberar", status = gps,
        ) {
            if (!gps) requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 7)
        }
        val media = MediaHub.notifAllowed(this)
        item(
            "Música tocando (nome, artista e capa)", if (media) "Liberado" else "Bloqueado — os botões tocar/pular funcionam, mas sem o nome da música",
            if (media) "Rever" else "Liberar", status = media,
        ) { Screen.openNotificationAccess(this) }

        section("Sobre")
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        item("JG Central", "Versão $v · apps instalados: ${Apps.all(this).size}", "Recarregar apps") {
            Apps.invalidate(); render()
            Toast.makeText(this, "Lista de apps atualizada", Toast.LENGTH_SHORT).show()
        }
        body.addView(space(), lin(MATCH, u(30)))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    private fun openHomeSettings() {
        val tries = listOf(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (i in tries) {
            try {
                if (i.action == Settings.ACTION_HOME_SETTINGS && Build.VERSION.SDK_INT < 21) continue
                startActivity(i)
                Toast.makeText(this, "Escolha \"JG Central\" como tela inicial", Toast.LENGTH_LONG).show()
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun section(t: String) {
        body.addView(label(t.uppercase(BR), 14, accent, Fonts.bold).apply { letterSpacing = 0.08f }, lin(MATCH, WRAP, t = u(26), b = u(10)))
    }

    private fun item(
        title: String, sub: String, action: String, app: AppInfo? = null, iconRes: Int = 0,
        status: Boolean? = null, onClick: () -> Unit,
    ) {
        val r = row().bg(round(card, 18, line, 1)).pad(18, 14)
        when {
            app != null -> r.addView(ImageView(this).apply { setImageDrawable(app.newIcon()) }, lin(u(44), u(44), r = u(16)))
            iconRes != 0 -> r.addView(icon(iconRes, white).pad(8).bg(circle(0xFF262B33.toInt())), lin(u(44), u(44), r = u(16)))
            status != null -> r.addView(View(this).bg(circle(if (status) ok else 0xFFFF3B30.toInt())), lin(u(14), u(14), l = u(6), r = u(20)))
        }
        val t = col()
        t.addView(label(title, 19, white, Fonts.medium), lin(MATCH, WRAP))
        t.addView(label(sub, 15, grey).apply { maxLines = 2; isSingleLine = false }, lin(MATCH, WRAP, t = u(4)))
        r.addView(t, lin(0, WRAP, 1f))
        r.addView(label(action, 16, white, Fonts.medium, Gravity.CENTER).bg(round(0xFF262B33.toInt(), 22)).pad(18, 10), lin(WRAP, WRAP, l = u(12)))
        r.setOnClickListener { onClick() }
        r.pressable(0.98f)
        body.addView(r, lin(MATCH, WRAP, t = u(8)))
    }

    private fun toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
        item(title, sub, if (value) "Ligado" else "Desligado") {
            onChange(!value)
            render()
        }
    }
}
