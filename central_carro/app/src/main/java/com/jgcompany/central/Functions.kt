package com.jgcompany.central

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ScrollView
import java.text.Normalizer

/**
 * Funções da central (rádio, Bluetooth, câmera de ré, equalizador…). Cada central chinesa dá um nome e um
 * pacote diferente para o mesmo app, então a busca é por palavras no nome e por pedaços do pacote.
 * O usuário pode trocar o app de qualquer função (toque longo).
 */
enum class Func(
    val title: String,
    val icon: Int,
    val group: String,
    /** Palavras do nome do app (sem acento, minúsculas). */
    val words: List<String>,
    /** Pedaços do nome do pacote (separados por ponto ou "_"). */
    val pkgParts: List<String> = emptyList(),
    /** Pacotes exatos conhecidos (vencem tudo). */
    val exact: List<String> = emptyList(),
    /** Tela do Android usada quando a central não tem app próprio. */
    val sysAction: String? = null,
) {
    NAV("Navegação", R.drawable.ic_nav, "Estrada", listOf("waze", "maps", "navegacao", "navegador gps", "igo", "sygic"),
        exact = Slot.NAV.candidates),
    MIRROR("Espelhar celular", R.drawable.ic_cast, "Estrada",
        listOf("carplay", "android auto", "zlink", "carlink", "autokit", "easyconnection", "easy connection", "tlink", "carbit", "phonelink", "espelh", "mirror", "screen link"),
        listOf("zlink", "carlink", "autokit", "carbit", "easyconnect", "tlink", "mirror", "carplay", "phonelink")),
    CAMERA("Câmera de ré", R.drawable.ic_camera, "Estrada", listOf("camera de re", "re", "reverse", "avm", "360", "camera traseira", "marcha a re", "camera"),
        listOf("avm", "backcar", "reverse", "rearview", "camera360")),
    DVR("Gravador (DVR)", R.drawable.ic_dvr, "Estrada", listOf("dvr", "gravador", "dashcam", "dash cam"), listOf("dvr", "dashcam")),

    RADIO("Rádio", R.drawable.ic_radio, "Som", listOf("radio", "fm", "am/fm"), listOf("radio", "fmradio", "fm"), exact = Slot.RADIO.candidates),
    MUSIC("Música", R.drawable.ic_music, "Som", listOf("musica", "music", "player de musica", "audio"), listOf("music", "musicplayer"),
        exact = listOf("com.syu.music", "com.microntek.music", "com.fyt.music", "com.tw.music", "com.android.music")),
    VIDEO("Vídeo", R.drawable.ic_video, "Som", listOf("video", "videos", "filmes", "player de video"), listOf("video", "videoplayer"),
        exact = listOf("com.syu.video", "com.microntek.video", "com.fyt.video", "com.tw.video")),
    EQ("Equalizador", R.drawable.ic_eq, "Som", listOf("equaliz", "eq", "dsp", "som", "sound", "audio settings", "efeitos sonoros"),
        listOf("eq", "equalizer", "dsp", "soundeffect", "audioeffect"), sysAction = Settings.ACTION_SOUND_SETTINGS),
    AUX("AUX / USB", R.drawable.ic_aux, "Som", listOf("aux", "usb", "entrada auxiliar"), listOf("aux", "auxin")),

    PHONE("Telefone", R.drawable.ic_phone, "Celular", listOf("bluetooth", "telefone", "phone", "discador", "bt"), listOf("bt", "bluetooth", "dialer", "btphone"),
        exact = Slot.PHONE.candidates),
    BT_PAIR("Parear celular", R.drawable.ic_bluetooth, "Celular", emptyList(), sysAction = Settings.ACTION_BLUETOOTH_SETTINGS),
    GALLERY("Fotos", R.drawable.ic_image, "Celular", listOf("galeria", "gallery", "fotos", "photos", "imagens"), listOf("gallery", "gallery3d", "photos")),
    FILES("Arquivos", R.drawable.ic_folder, "Celular", listOf("arquivos", "files", "gerenciador de arquivos", "file manager", "explorer"),
        listOf("filemanager", "documentsui", "files", "fileexplorer")),

    CAR("Ajustes do carro", R.drawable.ic_car, "Carro", listOf("ajustes do carro", "carro", "veiculo", "car settings", "car info", "canbus", "vehicle", "informacoes do carro"),
        listOf("carinfo", "canbus", "carsettings", "vehicle", "carset", "can")),
    STEERING("Teclas do volante", R.drawable.ic_steering, "Carro", listOf("volante", "steering", "swc", "teclas do volante", "aprendizado de teclas"),
        listOf("steer", "swc", "keystudy", "steeringwheel")),
    CLIMATE("Ar-condicionado", R.drawable.ic_fan, "Carro", listOf("ar condicionado", "climatizador", "climatizacao", "ar-condicionado", "air conditioning", "a/c", "clima do carro", "hvac"),
        listOf("aircon", "climate", "hvac", "airconditioner", "ac")),
    WIFI("Wi-Fi", R.drawable.ic_wifi, "Carro", emptyList(), sysAction = Settings.ACTION_WIFI_SETTINGS),
    DISPLAY("Tela e brilho", R.drawable.ic_brightness, "Carro", emptyList(), sysAction = Settings.ACTION_DISPLAY_SETTINGS),
    STORE("Play Store", R.drawable.ic_store, "Carro", listOf("play store"), exact = listOf("com.android.vending")),
    SETTINGS("Configurações", R.drawable.ic_settings, "Carro", listOf("configuracoes", "settings", "definicoes", "ajustes"),
        exact = listOf("com.android.settings"), sysAction = Settings.ACTION_SETTINGS),
    ;

    val prefKey get() = "fn_$name"
}

object Functions {
    /** Só para a prévia no PC: apps de mentira no lugar dos instalados. */
    var demoApps: List<AppInfo>? = null

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(BR), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private fun source(ctx: Context) = demoApps ?: Apps.all(ctx)

    /** O app que faz essa função (escolhido pelo usuário, ou achado pelo nome/pacote). */
    fun app(ctx: Context, f: Func): AppInfo? {
        val all = source(ctx)
        Prefs.fn(f)?.let { k -> all.firstOrNull { it.key == k }?.let { return it } }
        f.exact.forEach { p -> all.firstOrNull { it.pkg == p }?.let { return it } }
        var best: AppInfo? = null; var bestScore = 0
        for (a in all) {
            val s = score(a, f)
            if (s > bestScore) { best = a; bestScore = s }
        }
        return best
    }

    private fun score(a: AppInfo, f: Func): Int {
        val label = norm(a.label)
        val words = label.split(Regex("[^a-z0-9/]+")).filter { it.isNotBlank() }
        val parts = a.pkg.lowercase().split('.', '_')
        var s = 0
        for ((i, w) in f.words.withIndex()) {
            val bonus = (f.words.size - i)   // as primeiras palavras da lista valem mais
            when {
                label == w -> s = maxOf(s, 100 + bonus)
                w.contains(' ') && label.contains(w) -> s = maxOf(s, 80 + bonus)
                w.length >= 4 && label.startsWith(w) -> s = maxOf(s, 70 + bonus)
                words.contains(w) -> s = maxOf(s, 60 + bonus)
            }
        }
        for (p in f.pkgParts) if (parts.contains(p)) s = maxOf(s, 50)
        return s
    }

    /** Existe na central? (as que abrem uma tela do Android sempre existem). */
    fun available(ctx: Context, f: Func) = f.sysAction != null || app(ctx, f) != null

    fun subtitle(ctx: Context, f: Func): String = app(ctx, f)?.label ?: if (f.sysAction != null) "Do sistema" else "Toque e segure para escolher"

    /** Abre a função. Devolve false quando não há app nem tela do sistema (aí quem chamou pede para escolher). */
    fun open(ctx: Context, f: Func): Boolean {
        val a = app(ctx, f)
        if (a != null) { Apps.launch(ctx, a); return true }
        val act = f.sysAction ?: return false
        return try {
            ctx.startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (_: Exception) { false }
    }
}

/** Visual dos cartões de função: cada tema passa as suas cores. */
class FuncStyle(
    val card: () -> android.graphics.drawable.Drawable,
    val ring: Int,
    val icon: Int,
    val title: Int,
    val sub: Int,
    val iconSize: Number = 34,
    val titleSize: Number = 17,
    val horizontal: Boolean = false,
)

fun funcTile(h: Host, f: Func, st: FuncStyle, showSub: Boolean = true): View {
    val c = h.ctx
    val ic = c.icon(f.icon, st.icon)
    val ringBox = FrameLayout(c).apply {
        background = round(alpha(st.ring, 0x22), 999, alpha(st.ring, 0xAA), 1)
        addView(ic, fr(u(st.iconSize.toFloat() * 0.62f), u(st.iconSize.toFloat() * 0.62f), Gravity.CENTER))
    }
    val t = c.label(f.title, st.titleSize, st.title, Fonts.medium)
    val v = if (st.horizontal) c.row().apply {
        pad(14, 0)
        addView(ringBox, lin(u(st.iconSize), u(st.iconSize)))
        val txt = c.col()
        txt.addView(t, lin(MATCH, WRAP))
        if (showSub) txt.addView(c.label(Functions.subtitle(c, f), st.titleSize.toFloat() * 0.7f, st.sub, Fonts.regular), lin(MATCH, WRAP, t = u(2)))
        addView(txt, lin(0, WRAP, 1f, l = u(12)))
    } else c.col(Gravity.CENTER).apply {
        pad(8)
        t.gravity = Gravity.CENTER
        addView(ringBox, lin(u(st.iconSize), u(st.iconSize)))
        addView(t, lin(MATCH, WRAP, t = u(10)))
        if (showSub) addView(c.label(Functions.subtitle(c, f), st.titleSize.toFloat() * 0.68f, st.sub, Fonts.regular, Gravity.CENTER), lin(MATCH, WRAP, t = u(3)))
    }
    v.background = st.card()
    v.setOnClickListener { h.openFunc(f) }
    v.setOnLongClickListener { h.chooseFunc(f); true }
    v.pressable()
    return v
}

/** Painel do carro: todas as funções da central num lugar só, com a cara do launcher. */
@SuppressLint("ViewConstructor")
class CarPanel(private val h: Host, accent: Int, private val onClose: () -> Unit) : FrameLayout(h.ctx) {
    init {
        val c = h.ctx
        val white = 0xFFF2F4F7.toInt(); val grey = 0xFF8D96A3.toInt()
        background = grad(intArrayOf(0xFF0A0C10.toInt(), 0xFF10141B.toInt(), 0xFF0A0C10.toInt()), orient = android.graphics.drawable.GradientDrawable.Orientation.TL_BR)
        isClickable = true
        val colm = c.col().pad(28, 18, 28, 16)

        val top = c.row()
        top.addView(logoView(c, 40, white), lin(WRAP, u(40)))
        top.addView(c.label("Painel do carro", 26, white, Fonts.light), lin(0, WRAP, 1f, l = u(22)))
        top.addView(c.label("Toque e segure para trocar o app", 14, grey), lin(WRAP, WRAP, r = u(16)))
        val close = c.icon(R.drawable.ic_close, white).bg(circle(0xFF1C2026.toInt())).pad(14).onTap { onClose() }.pressable(0.88f)
        top.addView(close, lin(u(54), u(54)))
        colm.addView(top, lin(MATCH, WRAP))

        val st = FuncStyle(
            card = { round(0xCC151920.toInt(), 22, 0x1FFFFFFF, 1) }, ring = accent, icon = white, title = white, sub = grey,
            iconSize = 52, titleSize = 17,
        )
        val groups = Func.values().filter { Functions.available(c, it) }.groupBy { it.group }
        val body = c.col()
        for ((g, fs) in groups) {
            body.addView(c.label(g.uppercase(BR), 13, accent, Fonts.medium).apply { letterSpacing = 0.25f }, lin(MATCH, WRAP, t = u(16), b = u(8)))
            val cols = 5
            val rows = grid(c, fs.map { funcTile(h, it, st) }, cols, u(12))
            body.addView(rows, lin(MATCH, u(132) * ((fs.size + cols - 1) / cols) + u(12) * ((fs.size - 1) / cols)))
        }
        val more = c.row(Gravity.CENTER).bg(round(0x14FFFFFF, 22, 0x1FFFFFFF, 1)).pad(18, 0)
        more.addView(c.icon(R.drawable.ic_apps, white), lin(u(26), u(26)))
        more.addView(c.label("Todos os apps", 17, white, Fonts.medium), lin(WRAP, WRAP, l = u(10)))
        more.onTap { onClose(); h.openDrawer() }.pressable()
        body.addView(more, lin(WRAP, u(58), t = u(18), g = Gravity.CENTER_HORIZONTAL))

        val scroll = ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(body, android.view.ViewGroup.LayoutParams(MATCH, WRAP)) }
        colm.addView(scroll, lin(MATCH, 0, 1f, t = u(6)))
        addView(colm, fr(MATCH, MATCH))
    }
}
