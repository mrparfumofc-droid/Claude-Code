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
        if (intent.getBooleanExtra("chave", false)) body.post { askKey() }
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

        section("Assistente de voz")
        val pronto = VoskModels.ready(this)
        val kiaSub = when {
            VoskModels.downloading -> VoskModels.progress.ifBlank { "Baixando a voz do Kia…" }
            VoskModels.progress.isNotBlank() -> VoskModels.progress
            !pronto -> "Baixa a voz offline uma vez (70 MB). Depois funciona sem internet"
            WakeService.listening -> "Ouvindo. Diga “Kia” e o pedido, ex.: “Kia, abaixa o volume”"
            else -> "Pronto. Diga “Kia” e o pedido"
        }
        toggle("Chamar dizendo “Kia”", kiaSub, Prefs.wake) { on ->
            Prefs.wake = on
            if (!on) WakeService.stop(this)
            else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 9)
            else if (VoskModels.ready(this)) WakeService.start(this)
            else VoskModels.download(this) { if (!isFinishing) render() }
            render()
        }
        if (Prefs.wake && !pronto && !VoskModels.downloading) VoskModels.download(this) { if (!isFinishing) render() }
        val over = Voz.canOverlay(this)
        item("Assistente por cima dos apps", if (over) "Liberado: funciona até com o Waze aberto"
            else "Libere “Sobrepor a outros apps” para o Kia responder com o Waze ou a música na frente", if (over) "OK" else "Liberar", status = over) {
            if (!over) try {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
            } catch (_: Exception) { Toast.makeText(this, "Esta central não tem essa tela de permissão.", Toast.LENGTH_LONG).show() }
        }
        toggle("Assistente responde falando", "A resposta sai na voz da central", Prefs.voiceReply) { Prefs.voiceReply = it }
        toggle("Mostrar o texto da conversa", if (Prefs.voiceText) "O que você disse e a resposta aparecem na tela"
            else "Desligado: só a bolinha aparece. Diga “mostra na tela” quando quiser ver", Prefs.voiceText) { Prefs.voiceText = it; render() }
        toggle("Conversa contínua", "Depois de responder, continua ouvindo. Para com 1 minuto sem falar ou com “tchau”", Prefs.conversa) { Prefs.conversa = it }
        val gApp = GeminiApp.available(this)
        toggle("Perguntas no app Gemini", if (!gApp) "O app Gemini não está instalado na central (instale pela Play Store)"
            else "Sem chave: o Kia faz os comandos do carro e as perguntas abrem o app Gemini já ouvindo", Prefs.geminiApp) { Prefs.geminiApp = it; render() }
        val k = Prefs.geminiKey
        if (!Prefs.geminiApp) item("Inteligência online (Gemini)", if (k.isBlank()) "Falta a chave: sem ela o Kia só faz os comandos do carro. Toque para colar ou digitar"
            else "Chave ligada (termina em ${k.takeLast(4)})", if (k.isBlank()) "Colocar" else "Trocar", status = k.isNotBlank()) { askKey() }
        if (!Prefs.geminiApp && k.isNotBlank()) item("Testar o Gemini", "Confere se a chave e a internet estão funcionando", "Testar") {
            Toast.makeText(this, "Testando…", Toast.LENGTH_SHORT).show()
            Gemini.test { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        }

        section("Tela")
        val bri = Brilho.can(this)
        item("Brilho pela voz", if (bri) "Liberado: diga “Kia, aumenta o brilho” ou “brilho no máximo”"
            else "Libere “Alterar configurações do sistema” para o Kia mudar o brilho em todos os apps", if (bri) "OK" else "Liberar", status = bri) {
            if (!bri) Brilho.askPermission(this)
        }
        item("Modo de condução", "${DriveMode.now.sub}: muda as cores e as luzes do velocímetro", "Trocar") {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Modo de condução")
                .setItems(DriveMode.values().map { it.sub }.toTypedArray()) { _, i -> Prefs.mode = i; render() }
                .show()
        }
        toggle("Abertura animada", "O Sorento aparece e pisca os faróis ao ligar a central", Prefs.intro) { Prefs.intro = it }
        toggle("Relógio 24 horas", "Mostra 18:30 em vez de 6:30", Prefs.h24) { Prefs.h24 = it }
        toggle("Esconder a barra de status", "Tela cheia, sem a barra de cima do Android", Prefs.hideStatus) { Prefs.hideStatus = it; Screen.prepare(this) }
        item("Velocímetro até", "${Prefs.maxSpeed} km/h", "Mudar") {
            val opts = arrayOf(140, 160, 180, 200, 240, 260)
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Velocidade máxima do mostrador")
                .setItems(opts.map { "$it km/h" }.toTypedArray()) { _, i -> Prefs.maxSpeed = opts[i]; render() }
                .show()
        }

        section("Cor dos temas de luxo")
        colorRow()
        toggle("Fundo na cor do tema", "Um tom bem escuro da cor escolhida no lugar do preto (tema Modular)", Prefs.tintBg) { Prefs.tintBg = it }
        item("Fonte", Fonts.families.firstOrNull { it.first == Prefs.font }?.second ?: "Padrão do Android", "Trocar") {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Fonte da tela")
                .setItems(Fonts.families.map { it.second }.toTypedArray()) { _, i -> Prefs.font = Fonts.families[i].first; recreate() }
                .show()
        }
        item("Montar a tela (tema Modular)", "Escolha o que vai em cada área: velocímetro, mapa, música, relógio, clima, volume, GPS…", "Montar", iconRes = R.drawable.ic_dashboard) {
            startActivity(Intent(this, LayoutActivity::class.java))
        }
        item("Equalizador", "Graves, agudos e curvas prontas para o som de todos os apps", "Abrir", iconRes = R.drawable.ic_eq) {
            startActivity(Intent(this, EqActivity::class.java))
        }

        section("Personalizar")
        val temFoto = Photos.hasBg(this)
        item("Foto de fundo", if (temFoto) "Aparece no tema Foto" else "Use uma foto sua ou do seu carro (tema Foto)",
            if (temFoto) "Trocar" else "Escolher", iconRes = R.drawable.ic_image) { pick(REQ_FOTO) }
        if (temFoto) item("Tirar a foto de fundo", "Volta para o fundo padrão", "Tirar") { Photos.removeBg(this); render() }
        val temLogo = Photos.hasLogo(this)
        item("Logo do carro", if (temLogo) "Aparece nos temas Executivo, Panorama e Foto" else "Imagem do símbolo da marca do seu carro (PNG de fundo transparente fica melhor)",
            if (temLogo) "Trocar" else "Escolher", iconRes = R.drawable.ic_image) { pick(REQ_LOGO) }
        if (temLogo) item("Tirar o logo", "Volta ao emblema da Kia", "Tirar") { Photos.removeLogo(this); render() }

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

        section("Sobre")
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        item("Atualização automática", "Versão $v · procura sozinha a cada 30 min no GitHub", "Procurar agora") {
            Updater.verificar(this, true)
        }
        item("Lista de apps", "${Apps.all(this).size} apps instalados", "Recarregar") {
            Apps.invalidate(); render()
            Toast.makeText(this, "Lista de apps atualizada", Toast.LENGTH_SHORT).show()
        }
        body.addView(space(), lin(MATCH, u(30)))
    }

    private fun pick(req: Int) {
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        try {
            startActivityForResult(Intent.createChooser(i, if (req == REQ_LOGO) "Escolha o logo" else "Escolha a foto"), req)
        } catch (_: Exception) {
            Toast.makeText(this, "Nenhum app de fotos encontrado", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Ainda é o jeito que funciona do Android 6 ao 14")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK || (requestCode != REQ_FOTO && requestCode != REQ_LOGO)) return
        Toast.makeText(this, "Salvando imagem…", Toast.LENGTH_SHORT).show()
        Thread {
            val ok = try { Photos.save(this, uri, requestCode == REQ_LOGO) } catch (_: Exception) { false }
            runOnUiThread {
                Toast.makeText(this, if (ok) "Pronto! Volte à tela inicial para ver" else "Não consegui abrir essa imagem", Toast.LENGTH_LONG).show()
                render()
            }
        }.start()
    }

    companion object {
        const val REQ_FOTO = 31
        const val REQ_LOGO = 32
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 9 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (VoskModels.ready(this)) WakeService.start(this) else VoskModels.download(this) { if (!isFinishing) render() }
        }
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

    /** As 14 cores: tocar troca a cor de Executivo, Painel, Sorento, Gran Turismo e Panorama. */
    private fun colorRow() {
        val cur = Prefs.accent
        val wrap = col()
        Themes.palette.chunked(7).forEach { line ->
            val r = row()
            line.forEach { (name, color) ->
                val sel = cur == color
                val cell = col(Gravity.CENTER_HORIZONTAL)
                val dot = View(this).bg(round(color, 999, if (sel) 0xFFFFFFFF.toInt() else 0x33FFFFFF, if (sel) 3 else 1))
                cell.addView(dot, lin(u(46), u(46)))
                cell.addView(label(name, 13, if (sel) 0xFFFFFFFF.toInt() else 0xFF9AA4B2.toInt(), Fonts.regular, Gravity.CENTER), lin(MATCH, WRAP, t = u(6)))
                cell.onTap { Prefs.accent = color; render() }.pressable()
                r.addView(cell, lin(0, WRAP, 1f))
            }
            wrap.addView(r, lin(MATCH, WRAP, t = u(8)))
        }
        val reset = label(if (cur == null) "Usando a cor original de cada tema" else "Voltar à cor original de cada tema", 14,
            if (cur == null) 0xFF9AA4B2.toInt() else accent, Fonts.medium)
        if (cur != null) reset.onTap { Prefs.accent = null; render() }
        wrap.addView(reset, lin(MATCH, WRAP, t = u(12)))
        body.addView(wrap.bg(round(0xFF15181E.toInt(), 18)).pad(16, 12), lin(MATCH, WRAP))
    }

    private fun askKey() {
        val f = android.widget.EditText(this).apply {
            setText(Prefs.geminiKey); hint = "Chave da API do Gemini"
            textSize = 18f; setSingleLine(); setTextColor(white); setHintTextColor(grey)
            typeface = Fonts.mono
        }
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Chave do Gemini")
            .setMessage("Fica guardada só nesta central.")
            .setView(f)
            .setPositiveButton("Salvar") { _, _ -> Prefs.geminiKey = f.text.toString().trim(); render(); testKey() }
            .setNeutralButton("Colar") { _, _ ->
                cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.let { Prefs.geminiKey = it.toString().trim() }; render(); testKey()
            }
            .setNegativeButton("Apagar") { _, _ -> Prefs.geminiKey = ""; render() }
            .show()
    }

    private fun testKey() {
        if (Prefs.geminiKey.isBlank()) return
        Gemini.test { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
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
