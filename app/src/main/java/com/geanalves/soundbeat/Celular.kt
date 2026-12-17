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
    private var web0 = -1             // o estado do YouTube
    /** tocando um arquivo do celular (Minhas músicas) em vez do YouTube */
    private var local = false
    val estado: Int get() = if (local) Minhas.estado else web0      // -1 nada, 0 acabou, 1 tocando, 2 pausado, 3 carregando
    private var pos0 = 0L; private var dur0 = 0L
    val pos: Long get() = if (local) Minhas.pos else pos0
    val dur: Long get() = if (local) Minhas.dur else dur0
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
    fun toca(id: String) {
        if (id.startsWith(Minhas.MARCA)) {
            if (web0 != -1) { web0 = -1; js("stopVideo()") }; pendente = null
            local = true
            Minhas.toca(id, { s -> if (s == 0) aoAcabar?.invoke(); aoMudar?.invoke() }) { aoErro?.invoke(0) }
            aoMudar?.invoke(); return
        }
        if (local) { local = false; Minhas.para() }
        pos0 = 0; dur0 = 0; web0 = 3; if (carregou) js("load('$id')") else pendente = id; aoMudar?.invoke()
    }
    fun play() { if (local) Minhas.play() else js("play()") }
    fun pausa() { if (local) Minhas.pausa() else js("pause()") }
    fun vai(ms: Long) { if (local) Minhas.vai(ms) else { pos0 = ms; js("seek(${ms / 1000.0})") } }
    fun para() { if (local) { local = false; Minhas.para() }; web0 = -1; js("stopVideo()") }

    private class Ponte {
        @JavascriptInterface fun pronto() {}
        @JavascriptInterface fun estado(s: Int) = ui.post {
            if (local) return@post   // aviso atrasado do YouTube: agora quem toca é o arquivo
            web0 = s
            if (s == 0) aoAcabar?.invoke()
            aoMudar?.invoke()
        }
        @JavascriptInterface fun tempo(p: Long, d: Long) = ui.post { if (web0 == 1 || web0 == 2) { pos0 = p; if (d > 0) dur0 = d } }
        @JavascriptInterface fun erro(c: Int) = ui.post { if (!local) aoErro?.invoke(c) }
    }
}
