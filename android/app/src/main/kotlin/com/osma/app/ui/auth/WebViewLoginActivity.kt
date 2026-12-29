package com.osma.app.ui.auth

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.osma.app.R

/**
 * WebView guiado para conectar Google/YouTube Music sin pasos confusos: muestra progreso,
 * detecta cookies en youtube.com o music.youtube.com y ofrece boton manual "Conectar".
 */
class WebViewLoginActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var statusView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var connectButton: Button? = null
    private var detectedCookie: String? = null
    private var redirectedToMusicOnce = false
    private var completed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A0A0E"))
            fitsSystemWindows = true
        }

        val header = buildHeader()
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 6)
            max = 100
        }
        val loginWebView = createConfiguredWebView()

        root.addView(header)
        root.addView(bar)
        root.addView(loginWebView)
        progressBar = bar
        webView = loginWebView
        setContentView(root)
        loginWebView.loadUrl(START_URL)
    }

    private fun buildHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 16, 16, 16)
            setBackgroundColor(Color.parseColor("#13131B"))
        }
        val closeButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setBackgroundColor(Color.TRANSPARENT)
            setColorFilter(Color.WHITE)
            setOnClickListener { finish() }
        }
        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(16, 0, 12, 0)
        }
        val titleView = TextView(this).apply {
            text = getString(R.string.sign_in_title)
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        }
        val hintView = TextView(this).apply {
            text = getString(R.string.sign_in_hint)
            setTextColor(Color.parseColor("#B8B8CE"))
            textSize = 12f
        }
        textColumn.addView(titleView)
        textColumn.addView(hintView)
        statusView = hintView

        val action = Button(this).apply {
            text = getString(R.string.sign_in_connect)
            visibility = View.GONE
            setOnClickListener {
                val cookie = detectedCookie
                if (!cookie.isNullOrBlank()) completeWithCookie(cookie)
            }
        }
        connectButton = action

        header.addView(closeButton)
        header.addView(textColumn)
        header.addView(action)
        return header
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(): WebView {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        return WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#0A0A0E"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Google bloquea logins cuando el User-Agent incluye "; wv)".
            settings.userAgentString = settings.userAgentString
                .replace("; wv)", ")")
                .replace("Version/4.0 ", "")
            cookieManager.setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar?.progress = newProgress
                    progressBar?.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    inspectCookies(request?.url?.toString())
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    inspectCookies(url)
                }
            }
        }
    }

    private fun inspectCookies(currentUrl: String?) {
        if (completed || currentUrl == null) return
        if (!currentUrl.contains("youtube.com") && !currentUrl.contains("google.com")) return

        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()
        val ytmCookies = cookieManager.getCookie("https://music.youtube.com").orEmpty()
        val ytCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
        val combined = mergeCookies(ytmCookies, ytCookies)
        if (!hasAuthCookie(combined)) return

        detectedCookie = combined
        connectButton?.visibility = View.VISIBLE
        statusView?.text = getString(R.string.sign_in_ready_hint)

        if (currentUrl.contains("music.youtube.com")) {
            completeWithCookie(combined)
        } else if (!redirectedToMusicOnce) {
            redirectedToMusicOnce = true
            webView?.loadUrl(YTM_HOME_URL)
        }
    }

    private fun completeWithCookie(cookie: String) {
        if (completed) return
        completed = true
        setResult(RESULT_OK, Intent().putExtra(EXTRA_COOKIE, cookie))
        finish()
    }

    private fun hasAuthCookie(cookieHeader: String): Boolean {
        val parts = cookieHeader.split(';').map { it.trim() }
        val keys = listOf("SAPISID=", "__Secure-1PAPISID=", "__Secure-3PAPISID=")
        return parts.any { entry -> keys.any { key -> entry.startsWith(key) && entry.substringAfter('=').isNotBlank() } }
    }

    private fun mergeCookies(primary: String, secondary: String): String {
        val jar = linkedMapOf<String, String>()
        for (raw in listOf(secondary, primary)) {
            for (part in raw.split(';')) {
                val eqIndex = part.indexOf('=')
                if (eqIndex > 0) {
                    val key = part.substring(0, eqIndex).trim()
                    val value = part.substring(eqIndex + 1).trim()
                    if (key.isNotEmpty()) jar[key] = value
                }
            }
        }
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_COOKIE = "osma_google_cookie"
        private const val YTM_HOME_URL = "https://music.youtube.com/"
        private const val START_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
    }
}
