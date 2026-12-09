package com.jgcompany.central

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.Toast

class AppInfo(val label: String, val pkg: String, val cls: String, private val icon: Drawable) {
    val key: String get() = "$pkg/$cls"

    /** Cada tela precisa da sua cópia do ícone (o mesmo Drawable em duas telas se embaralha). */
    fun newIcon(): Drawable = icon.constantState?.newDrawable()?.mutate() ?: icon
}

/** Atalhos fixos da tela inicial. O app de cada um pode ser trocado (toque longo no botão). */
enum class Slot(val title: String, val icon: Int, val candidates: List<String>) {
    NAV(
        "Navegação", R.drawable.ic_nav,
        listOf("com.waze", "com.google.android.apps.maps", "com.sygic.aura", "com.here.app.maps", "ru.yandex.yandexnavi", "cz.aponia.bor3", "com.mapfactor.navigator"),
    ),
    MUSIC(
        "Música", R.drawable.ic_music,
        listOf(
            "com.spotify.music", "com.google.android.apps.youtube.music", "deezer.android.app", "com.amazon.mp3",
            "com.apple.android.music", "com.syu.music", "com.microntek.music", "com.fyt.music", "com.android.music",
        ),
    ),
    PHONE(
        "Telefone", R.drawable.ic_phone,
        listOf(
            "com.syu.bt", "com.microntek.bluetooth", "com.fyt.bt", "com.ts.bt", "com.android.bluetooth.phone",
            "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer",
        ),
    ),
    VIDEO(
        "Vídeo", R.drawable.ic_video,
        listOf("com.google.android.youtube", "com.netflix.mediaclient", "com.syu.video", "com.microntek.video", "com.fyt.video"),
    ),
    RADIO(
        "Rádio", R.drawable.ic_radio,
        listOf("com.syu.radio", "com.microntek.radio", "com.fyt.radio", "com.android.fmradio", "com.ts.radio", "com.globo.cbn"),
    ),
}

object Apps {
    private var cache: List<AppInfo>? = null

    fun all(ctx: Context): List<AppInfo> {
        cache?.let { return it }
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map {
                AppInfo(
                    it.loadLabel(pm)?.toString() ?: it.activityInfo.packageName,
                    it.activityInfo.packageName,
                    it.activityInfo.name,
                    it.loadIcon(pm),
                )
            }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase(BR) }
        cache = list
        return list
    }

    fun invalidate() {
        cache = null
    }

    fun find(ctx: Context, key: String?): AppInfo? {
        if (key.isNullOrBlank()) return null
        val all = all(ctx)
        return all.firstOrNull { it.key == key } ?: all.firstOrNull { it.pkg == key.substringBefore('/') }
    }

    fun launch(ctx: Context, app: AppInfo, from: android.view.View? = null) {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app.pkg, app.cls))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            // o app "cresce" a partir do ícone tocado
            val opts = from?.let { android.app.ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }
            ctx.startActivity(i, opts)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Não consegui abrir ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchPkg(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (e: Exception) {
            false
        }
    }

    /** Qual app abre cada atalho: o escolhido pelo usuário, senão o primeiro conhecido que estiver instalado. */
    fun forSlot(ctx: Context, s: Slot): AppInfo? {
        find(ctx, Prefs.slot(s))?.let { return it }
        val all = all(ctx)
        for (p in s.candidates) all.firstOrNull { it.pkg == p }?.let { return it }
        if (s == Slot.MUSIC) {
            val ri = ctx.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), 0,
            ).firstOrNull()
            if (ri != null) all.firstOrNull { it.pkg == ri.activityInfo.packageName }?.let { return it }
        }
        return null
    }

    /** Sem app definido: tenta a forma genérica do Android (mapa, discador). */
    fun genericSlot(ctx: Context, s: Slot): Boolean {
        val i = when (s) {
            Slot.NAV -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
            Slot.PHONE -> Intent(Intent.ACTION_DIAL)
            Slot.MUSIC -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
            else -> return false
        }
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    /** Apps da barra inferior: os fixados pelo usuário ou uma sugestão com o que estiver instalado. */
    fun dock(ctx: Context): List<AppInfo> {
        if (Prefs.dockCustom) return Prefs.dock.mapNotNull { find(ctx, it) }
        val out = ArrayList<AppInfo>()
        for (s in listOf(Slot.NAV, Slot.MUSIC, Slot.VIDEO, Slot.PHONE, Slot.RADIO)) forSlot(ctx, s)?.let { if (out.none { o -> o.pkg == it.pkg }) out += it }
        val extra = listOf("com.google.android.apps.maps", "com.waze", "com.android.chrome", "com.android.vending", "com.whatsapp")
        for (p in extra) all(ctx).firstOrNull { it.pkg == p }?.let { if (out.none { o -> o.pkg == it.pkg }) out += it }
        return out.take(7)
    }

    fun toggleDock(ctx: Context, app: AppInfo) {
        val cur = dock(ctx).map { it.key }.toMutableList()
        if (cur.contains(app.key)) cur.remove(app.key) else cur.add(app.key)
        Prefs.dock = cur
    }

    fun inDock(ctx: Context, app: AppInfo) = dock(ctx).any { it.key == app.key }

    fun openInfo(ctx: Context, app: AppInfo) {
        try {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}
