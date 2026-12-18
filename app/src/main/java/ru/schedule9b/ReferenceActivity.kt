package ru.schedule9b

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Справочник: разделы, поиск, нажатие на карточку копирует формулы. */
class ReferenceActivity : Activity() {
    private lateinit var th: Theme
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var titleV: TextView
    private var section: Reference.Section? = null
    private var query = ""

    private val MUTED = Color.parseColor("#98A2C0")
    private val SOFT = Color.parseColor("#C9D0E6")
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun lp(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        th = Themes.current(this)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(th.top, th.bg))
        }
        // верхняя панель
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(14), dp(16), dp(6))
        }
        top.addView(ImageView(this).apply {
            setImageDrawable(IconDrawable("back", Color.WHITE))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onBackPressed() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        titleV = tv("Справочник", 22f, Color.WHITE, true)
        top.addView(titleV, LinearLayout.LayoutParams(0, WRAP, 1f))
        root.addView(top)

        // поиск
        val searchRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = shape(th.card, 16)
            setPadding(dp(14), dp(2), dp(14), dp(2))
        }
        searchRow.addView(ImageView(this).apply { setImageDrawable(IconDrawable("search", MUTED)) },
            LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) })
        val input = EditText(this).apply {
            hint = "Дискриминант, Виета, закон Ома…"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            setSingleLine(); background = null
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) { query = e.toString().trim(); draw() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        searchRow.addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
        root.addView(searchRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(6), dp(16), dp(8)) })

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(28))
        }
        scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        draw()
    }

    private fun draw() {
        content.removeAllViews()
        when {
            query.isNotEmpty() -> {
                titleV.text = "Поиск"
                val res = Reference.search(query)
                if (res.isEmpty()) content.addView(tv("Ничего не нашлось. Попробуй другое слово.", 15f, MUTED), lp(24))
                res.forEach { (s, en) -> content.addView(card(en, s.name), lp(10)) }
            }
            section == null -> {
                titleV.text = "Справочник"
                val all = Reference.sections
                for (i in all.indices step 2) {
                    val row = LinearLayout(this)
                    for (j in i until minOf(i + 2, all.size)) {
                        row.addView(sectionTile(all[j]), LinearLayout.LayoutParams(0, WRAP, 1f)
                            .apply { if (j == i) marginEnd = dp(10) })
                    }
                    if (i + 1 >= all.size) row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(10) })
                    content.addView(row, lp(10))
                }
                content.addView(tv("Нажми на карточку с формулами, чтобы скопировать их.", 13f, MUTED).apply {
                    gravity = Gravity.CENTER
                }, lp(22))
            }
            else -> {
                val s = section!!
                titleV.text = s.name
                s.entries.forEach { content.addView(card(it, null), lp(10)) }
            }
        }
        scroll.scrollTo(0, 0)
    }

    private fun sectionTile(s: Reference.Section) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.top, th.card)).apply {
            cornerRadius = dp(20).toFloat(); setStroke(dp(1), (th.accent and 0x00FFFFFF) or (0x55 shl 24))
        }
        setPadding(dp(16), dp(16), dp(16), dp(16))
        addView(ImageView(context).apply {
            setImageDrawable(IconDrawable(s.icon, th.accent))
            background = shape((th.accent and 0x00FFFFFF) or (0x2A shl 24), 14)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(tv(s.name, 18f, Color.WHITE, true), lp(12))
        addView(tv("${s.entries.size} карточек", 13f, MUTED), lp(2))
        setOnClickListener { section = s; draw() }
    }

    private fun card(en: Reference.Entry, from: String?): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(th.row, 18)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        if (from != null) c.addView(tv(from.uppercase(), 11f, MUTED, true))
        c.addView(tv(en.title, 17f, th.accent, true))
        en.lines.forEach { line ->
            c.addView(tv(line, 15f, Color.WHITE).apply {
                setLineSpacing(0f, 1.15f)
                setTextIsSelectable(false)
            }, lp(6))
        }
        c.setOnClickListener {
            val text = en.title + "\n" + en.lines.joinToString("\n")
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Справочник", text))
            Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show()
        }
        return c
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (query.isEmpty() && section != null) { section = null; draw() } else super.onBackPressed()
    }
}
