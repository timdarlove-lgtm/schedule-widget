package ru.schedule9b

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Электронный дневник «Моя школа» (Госуслуги).
 *
 * Открывает официальный портал прямо в приложении. Вход выполняется на странице Госуслуг:
 * логин и пароль вводятся только там, приложение их не видит и не хранит.
 * Сессия (cookie) сохраняется в WebView, поэтому второй раз входить не нужно.
 */
class DiaryActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var bar: ProgressBar
    private lateinit var errorBox: LinearLayout
    private lateinit var errorText: TextView
    private lateinit var titleV: TextView

    private val th by lazy { Themes.current(this) }
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(th.bg)
        }

        // Верхняя панель: назад · название · меню
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(th.top, th.card))
        }
        val back = ImageView(this).apply {
            setImageDrawable(IconDrawable("back", Color.WHITE))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { onBackPressed() }
        }
        titleV = tv("Моя школа", 18f, Color.WHITE, true).apply { setPadding(dp(8), 0, 0, 0) }
        val menu = ImageView(this).apply {
            setImageDrawable(IconDrawable("more", th.accent))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { showMenu() }
        }
        top.addView(back, LinearLayout.LayoutParams(dp(44), dp(40)))
        top.addView(titleV, LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(menu, LinearLayout.LayoutParams(dp(44), dp(40)))
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(th.accent)
            progressBackgroundTintList = ColorStateList.valueOf(th.chip)
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, dp(3)))

        val frame = FrameLayout(this)
        web = WebView(this)
        frame.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))

        // Сообщение об ошибке поверх страницы
        errorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(th.bg)
            setPadding(dp(28), dp(28), dp(28), dp(28))
            visibility = View.GONE
        }
        errorBox.addView(ImageView(this).apply { setImageDrawable(IconDrawable("alert", th.accent)) },
            LinearLayout.LayoutParams(dp(56), dp(56)))
        errorBox.addView(tv("Не удалось открыть страницу", 20f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
        })
        errorText = tv("", 14f, Color.parseColor("#98A2C0")).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(20))
        }
        errorBox.addView(errorText)
        errorBox.addView(tv("Повторить", 16f, th.card, true).apply {
            gravity = Gravity.CENTER
            background = shape(th.accent, 14)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            setOnClickListener { errorBox.visibility = View.GONE; web.reload() }
        }, LinearLayout.LayoutParams(WRAP, WRAP))
        errorBox.addView(tv("Открыть в браузере", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = shape(th.chip, 14)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            setOnClickListener { openInBrowser() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(10) })
        frame.addView(errorBox, FrameLayout.LayoutParams(MATCH, MATCH))

        root.addView(frame, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)

        setupWeb()
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(Prefs(this).diaryUrl)
    }

    private fun setupWeb() {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        // Вход через Госуслуги идёт через несколько доменов, им нужны сторонние cookie
        cm.setAcceptThirdPartyCookies(web, true)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        web.setBackgroundColor(th.bg)
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                bar.progress = newProgress
                bar.visibility = if (newProgress >= 100) View.INVISIBLE else View.VISIBLE
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                val scheme = u.scheme ?: return false
                if (scheme == "http" || scheme == "https") return false
                // tel:, mailto:, приложения банков и т. п. отдаём системе
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: ActivityNotFoundException) {}
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                errorBox.visibility = View.GONE
            }

            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    showError("Проверь интернет и попробуй ещё раз.\n(${error.description})")
                }
            }

            // Ошибки сертификата НЕ обходим: это защита твоего входа в Госуслуги.
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                showError(
                    "Телефон не доверяет сертификату сайта. Госуслуги и школьные порталы " +
                        "используют сертификаты Минцифры. Установи их по инструкции на gosuslugi.ru " +
                        "(поиск: «сертификаты Минцифры») или открой портал в браузере."
                )
            }
        }
    }

    private fun showError(text: String) {
        errorText.text = text
        errorBox.visibility = View.VISIBLE
    }

    private fun openInBrowser() {
        val url = web.url ?: Prefs(this).diaryUrl
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) {}
    }

    private fun showMenu() {
        val items = arrayOf("Обновить страницу", "Сменить портал", "Открыть в браузере", "Выйти и забыть вход")
        AlertDialog.Builder(this).setItems(items) { _, i ->
            when (i) {
                0 -> web.reload()
                1 -> choosePortal()
                2 -> openInBrowser()
                3 -> logout()
            }
        }.show()
    }

    private fun choosePortal() {
        val names = arrayOf(
            "Госуслуги «Моя школа»  (myschool.gosuslugi.ru)",
            "МЭШ, Москва  (school.mos.ru)",
            "Своя ссылка…"
        )
        val urls = arrayOf("https://myschool.gosuslugi.ru", "https://school.mos.ru")
        AlertDialog.Builder(this).setTitle("Какой портал открыть?").setItems(names) { _, i ->
            if (i < urls.size) setPortal(urls[i]) else customPortal()
        }.show()
    }

    private fun customPortal() {
        val input = EditText(this).apply {
            setText(Prefs(this@DiaryActivity).diaryUrl)
            setSingleLine()
        }
        AlertDialog.Builder(this).setTitle("Адрес портала").setView(input)
            .setPositiveButton("Открыть") { _, _ -> setPortal(input.text.toString()) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun setPortal(raw: String) {
        var u = raw.trim()
        if (u.isEmpty()) return
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        // входить в Госуслуги по голому http нельзя: данные пойдут открытым текстом
        if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
        Prefs(this).diaryUrl = u
        web.loadUrl(u)
    }

    private fun logout() {
        AlertDialog.Builder(this)
            .setTitle("Выйти из дневника?")
            .setMessage("Сохранённый вход будет удалён. В следующий раз нужно будет снова войти через Госуслуги.")
            .setPositiveButton("Выйти") { _, _ ->
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                web.clearCache(true)
                web.clearHistory()
                web.loadUrl(Prefs(this).diaryUrl)
            }
            .setNegativeButton("Отмена", null).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (errorBox.visibility == View.VISIBLE) errorBox.visibility = View.GONE
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
