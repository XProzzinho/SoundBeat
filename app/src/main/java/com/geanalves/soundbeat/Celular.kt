package com.geanalves.soundbeat

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/** Toca a música no próprio celular (YouTube escondido, só o som) */
object Celular {
    private val ui = Handler(Looper.getMainLooper())
    private var web: FundoWebView? = null
    var estado = -1; private set      // -1 nada, 0 acabou, 1 tocando, 2 pausado, 3 carregando
    var pos = 0L; private set
    var dur = 0L; private set
    var aoMudar: (() -> Unit)? = null
    var aoAcabar: (() -> Unit)? = null
    var aoErro: ((Int) -> Unit)? = null

    /** WebView que continua tocando com o app minimizado ou a tela apagada */
    private class FundoWebView(ctx: Context) : WebView(ctx) {
        override fun onWindowVisibilityChanged(visibility: Int) { if (visibility != View.GONE) super.onWindowVisibilityChanged(View.VISIBLE) }
        override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, View.VISIBLE) }
    }

    /** o "fundo" onde o YouTube fica escondido (só o som) */
    private var casa: ViewGroup? = null
    /** true quando o vídeo está aparecendo no player (modo vídeo) */
    val noVideo: Boolean get() { val w = web ?: return false; return w.parent != null && w.parent !== casa }

    /** mostra o vídeo de verdade dentro do quadro do player (a música não para) */
    fun mostraVideo(quadro: ViewGroup) {
        val w = web ?: return
        if (w.parent === quadro) return
        (w.parent as? ViewGroup)?.removeView(w)
        w.alpha = 1f
        quadro.addView(w, 0, FrameLayout.LayoutParams(-1, -1))
    }

    /** volta a esconder o vídeo (só o som) */
    fun escondeVideo() {
        val w = web ?: return; val r = casa ?: return
        if (w.parent === r) return
        (w.parent as? ViewGroup)?.removeView(w)
        w.alpha = 0.01f
        r.addView(w, 0, FrameLayout.LayoutParams(2, 2))
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun prende(root: ViewGroup) {
        casa = root
        val w = web ?: FundoWebView(root.context.applicationContext).apply {
            alpha = 0.01f; isFocusable = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) { carregou = true; pendente?.let { evaluateJavascript("load('$it')", null) }; pendente = null }
            }
            addJavascriptInterface(Ponte(), "Android")
            val html = context.assets.open("player.html").bufferedReader().readText()
            loadDataWithBaseURL("https://com.geanalves.soundbeat", html, "text/html", "utf-8", null)
        }.also { web = it }
        (w.parent as? ViewGroup)?.removeView(w)
        w.alpha = 0.01f
        root.addView(w, 0, FrameLayout.LayoutParams(2, 2))
    }

    private fun js(s: String) = ui.post { web?.evaluateJavascript(s, null) }
    private var carregou = false
    private var pendente: String? = null
    fun toca(id: String) { pos = 0; dur = 0; estado = 3; if (carregou) js("load('$id')") else pendente = id; aoMudar?.invoke() }
    fun play() = js("play()")
    fun pausa() = js("pause()")
    fun vai(ms: Long) { pos = ms; js("seek(${ms / 1000.0})") }
    fun para() { estado = -1; js("stopVideo()") }

    private class Ponte {
        @JavascriptInterface fun pronto() {}
        @JavascriptInterface fun estado(s: Int) = ui.post {
            estado = s
            if (s == 0) aoAcabar?.invoke()
            aoMudar?.invoke()
        }
        @JavascriptInterface fun tempo(p: Long, d: Long) = ui.post { if (estado == 1 || estado == 2) { pos = p; if (d > 0) dur = d } }
        @JavascriptInterface fun erro(c: Int) = ui.post { aoErro?.invoke(c) }
    }
}
