package com.jgcompany.central

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Gaveta com todos os apps: busca, toque abre, toque longo dá opções. */
@SuppressLint("ViewConstructor")
class AppDrawer(
    private val act: Context,
    private val h: Host,
    private val source: List<AppInfo> = Apps.all(act),
    private val onClose: () -> Unit,
) : FrameLayout(act) {
    private var items: List<AppInfo> = source
    private val search = EditText(act)
    private val adapter = Adapter()

    init {
        setBackgroundColor(0xFF0B0D10.toInt())
        isClickable = true
        val colm = act.col().pad(28, 18, 28, 0)

        val top = act.row()
        val box = act.row().bg(round(0xFF1C2026.toInt(), 30)).pad(18, 0)
        box.addView(act.icon(R.drawable.ic_search, 0xFF8A919C.toInt()), lin(u(26), u(26)))
        search.apply {
            hint = "Buscar app"
            setHintTextColor(0xFF6B7280.toInt())
            setTextColor(0xFFF2F4F7.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(20))
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { filter(s?.toString() ?: "") }
            })
        }
        box.addView(search, lin(0, MATCH, 1f, l = u(12)))
        top.addView(box, lin(0, u(56), 1f))
        val close = act.icon(R.drawable.ic_close, 0xFFF2F4F7.toInt()).bg(circle(0xFF1C2026.toInt())).pad(14).onTap { onClose() }.pressable(0.88f)
        top.addView(close, lin(u(56), u(56), l = u(16)))
        colm.addView(top, lin(MATCH, WRAP))

        val hint = act.label("Toque e segure um app para fixar na barra ou usar num atalho", 14, 0xFF6B7280.toInt())
        colm.addView(hint, lin(MATCH, WRAP, t = u(10), b = u(6)))

        val gv = GridView(act).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = u(128)
            verticalSpacing = u(10)
            horizontalSpacing = u(6)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            this.adapter = this@AppDrawer.adapter
            selector = round(0x22FFFFFF, 18)
            setOnItemClickListener { _, v, pos, _ -> Apps.launch(act, items[pos], v); onClose() }
            layoutAnimation = android.view.animation.LayoutAnimationController(android.view.animation.AnimationSet(true).apply {
                addAnimation(android.view.animation.AlphaAnimation(0f, 1f))
                addAnimation(android.view.animation.TranslateAnimation(0f, 0f, uf(24), 0f))
                duration = 220
                interpolator = android.view.animation.DecelerateInterpolator()
            }, 0.06f)
            setOnItemLongClickListener { _, _, pos, _ -> options(items[pos]); true }
            setPadding(0, u(6), 0, u(20)); clipToPadding = false
        }
        colm.addView(gv, lin(MATCH, 0, 1f))
        addView(colm, fr(MATCH, MATCH))
    }

    private fun filter(q: String) {
        val all = source
        items = if (q.isBlank()) all else all.filter { it.label.contains(q.trim(), ignoreCase = true) }
        adapter.notifyDataSetChanged()
    }

    fun hideKeyboard() {
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun options(a: AppInfo) {
        val pinned = Apps.inDock(act, a)
        val opts = arrayListOf(if (pinned) "Tirar da barra" else "Fixar na barra")
        val slots = listOf(Slot.NAV, Slot.MUSIC, Slot.PHONE, Slot.VIDEO, Slot.RADIO)
        slots.forEach { opts += "Usar no atalho ${it.title}" }
        opts += "Informações do app"
        AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(a.label)
            .setItems(opts.toTypedArray()) { _, i ->
                when {
                    i == 0 -> Apps.toggleDock(act, a)
                    i <= slots.size -> Prefs.setSlot(slots[i - 1], a.key)
                    else -> Apps.openInfo(act, a)
                }
            }
            .show()
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            val v = (convert as? LinearLayout) ?: act.col(Gravity.CENTER_HORIZONTAL).apply {
                pad(6, 10)
                addView(ImageView(act).apply { scaleType = ImageView.ScaleType.FIT_CENTER }, lin(u(64), u(64)))
                addView(TextView(act).style(15, 0xFFE5E7EB.toInt(), Fonts.regular, Gravity.CENTER).apply { maxLines = 2; isSingleLine = false; maxLines = 2 }, lin(MATCH, WRAP, t = u(8)))
            }
            val a = items[p]
            (v.getChildAt(0) as ImageView).setImageDrawable(a.newIcon())
            (v.getChildAt(1) as TextView).text = a.label
            return v
        }
    }
}

/** Lista de apps para escolher o app de um atalho. */
fun chooseApp(act: Activity, title: String, onPick: (AppInfo) -> Unit) {
    val apps = Apps.all(act)
    val adapter = object : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(p: Int) = apps[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            val v = (convert as? LinearLayout) ?: act.row().apply {
                pad(18, 10)
                addView(ImageView(act), lin(u(44), u(44)))
                addView(TextView(act).style(19, 0xFFF2F4F7.toInt()), lin(0, WRAP, 1f, l = u(16)))
            }
            (v.getChildAt(0) as ImageView).setImageDrawable(apps[p].newIcon())
            (v.getChildAt(1) as TextView).text = apps[p].label
            return v
        }
    }
    AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle(title)
        .setAdapter(adapter) { _, i -> onPick(apps[i]) }
        .setNegativeButton("Cancelar", null)
        .show()
}
