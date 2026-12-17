package com.geanalves.soundbeat

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger

/**
 * Manda a música pro BeatTV: conversa com o BeatPlay (que já está ligado nas TVs).
 * O BeatPlay precisa estar instalado; ele abre sozinho por trás.
 */
object Tv {
    private const val PKG = "com.geanalves.transmiplay"
    private const val OLA = 1; private const val TCHAU = 2; private const val CMD = 3; private const val ESTADO = 10

    private var app: Context? = null
    private var envio: Messenger? = null
    @Volatile var ligado = false; private set      // conectado no BeatPlay
    var ativo = false; private set                  // a música está indo pra TV
    var id = ""; private set
    var titulo = ""; private set
    var pos = 0L; private set
    var dur = 0L; private set
    var tocando = false; private set
    var tvs: List<String> = emptyList(); private set
    /** modo festa do BeatPlay: null = BeatPlay antigo, ainda não sabe começar por aqui */
    var festa: Boolean? = null; private set
    var festaUrl = ""; private set
    var pedidos = 0; private set                    // pedidos dos amigos esperando na fila
    private var posAt = 0L
    var aoMudar: (() -> Unit)? = null

    private val ui = Handler(Looper.getMainLooper())
    private val volta = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(m: Message) {
            if (m.what != ESTADO) return
            val d = m.data ?: return
            id = d.getString("id") ?: ""; titulo = d.getString("titulo") ?: ""
            pos = d.getLong("pos"); dur = d.getLong("dur"); tocando = d.getBoolean("tocando")
            festa = if (d.containsKey("festa")) d.getBoolean("festa") else null
            festaUrl = d.getString("festaUrl") ?: ""; pedidos = d.getInt("pedidos")
            tvs = d.getStringArrayList("tvs") ?: emptyList(); posAt = System.currentTimeMillis()
            aoMudar?.invoke()
        }
    })

    fun posAgora(): Long = if (tocando) pos + (System.currentTimeMillis() - posAt) else pos

    private val con = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
            envio = Messenger(b); ligado = true; pedindo = false; erro = ""
            try { envio?.send(Message.obtain(null, OLA).apply { replyTo = volta }) } catch (_: Exception) {}
            pendente?.let { manda(it) }; pendente = null
            aoMudar?.invoke()
        }
        override fun onServiceDisconnected(n: ComponentName?) {
            envio = null; ligado = false; pedindo = false; aoMudar?.invoke()
            // o BeatPlay fechou: tenta de novo
            app?.let { a -> ui.postDelayed({ liga(a) }, 2000) }
        }
    }

    fun instalado(ctx: Context) = try { ctx.packageManager.getPackageInfo(PKG, 0); true } catch (_: Exception) { false }

    var erro = ""; private set
    private var pedindo = false
    fun liga(ctx: Context): Boolean {
        if (ligado || pedindo) return true
        app = ctx.applicationContext
        if (!instalado(ctx)) { erro = "BeatPlay não instalado"; return false }
        val ok = try {
            ctx.applicationContext.bindService(Intent().setComponent(ComponentName(PKG, "$PKG.RemoteService")), con,
                Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)
        } catch (e: SecurityException) { erro = "Atualize o BeatPlay"; false } catch (e: Exception) { erro = e.message ?: "erro"; false }
        if (!ok && erro.isEmpty()) erro = "Atualize o BeatPlay (versão nova)"
        pedindo = ok
        if (ok) { erro = ""; ui.postDelayed({ if (!ligado) { pedindo = false; erro = "O BeatPlay não respondeu. Abra o BeatPlay uma vez."; aoMudar?.invoke() } }, 8000) }
        return ok
    }

    fun desliga() {
        if (!ligado) return
        try { envio?.send(Message.obtain(null, TCHAU).apply { replyTo = volta }) } catch (_: Exception) {}
        try { app?.unbindService(con) } catch (_: Exception) {}
        envio = null; ligado = false
    }

    private var pendente: Bundle? = null
    private fun manda(b: Bundle) {
        val e = envio ?: run { pendente = b; return }
        try { e.send(Message.obtain(null, CMD).apply { data = b }) } catch (_: Exception) {}
    }

    fun ativa(on: Boolean, para: Boolean = true) { ativo = on; if (!on && para && ligado) manda(Bundle().apply { putString("acao", "parar") }); aoMudar?.invoke() }

    /** toca a lista na TV a partir da primeira */
    fun toca(lista: List<Yt.Found>) {
        manda(Bundle().apply {
            putString("acao", "tocar")
            putStringArrayList("ids", ArrayList(lista.map { it.id }))
            putStringArrayList("titulos", ArrayList(lista.map { it.title }))
            putLongArray("durs", lista.map { it.durMs }.toLongArray())
        })
        id = lista.firstOrNull()?.id ?: ""; pos = 0; tocando = true; posAt = System.currentTimeMillis()
    }
    /** só acrescenta na fila da TV (frente = toca logo depois da atual) */
    fun poe(lista: List<Yt.Found>, frente: Boolean = false) {
        if (lista.isEmpty()) return
        manda(Bundle().apply {
            putString("acao", "poe"); putBoolean("frente", frente)
            putStringArrayList("ids", ArrayList(lista.map { it.id }))
            putStringArrayList("titulos", ArrayList(lista.map { it.title }))
            putLongArray("durs", lista.map { it.durMs }.toLongArray())
        })
    }
    /** começa ou encerra a festa (QR code na TV, amigos pedem música) */
    fun festa(on: Boolean) = manda(Bundle().apply { putString("acao", "festa"); putBoolean("on", on) })
    /** passa pra próxima da fila da TV (o pedido de um amigo) */
    fun proximaDaTv() = manda(Bundle().apply { putString("acao", "prox") })
    fun pausa() { tocando = false; manda(Bundle().apply { putString("acao", "pausa") }) }
    fun continua() { tocando = true; posAt = System.currentTimeMillis(); manda(Bundle().apply { putString("acao", "continua") }) }
    fun vai(ms: Long) { pos = ms; posAt = System.currentTimeMillis(); manda(Bundle().apply { putString("acao", "ir"); putLong("ms", ms) }) }
    fun volume(delta: Int) = manda(Bundle().apply { putString("acao", "vol"); putInt("delta", delta) })
}
