package com.geanalves.soundbeat

import android.content.Context
import android.os.Handler
import android.os.Looper

/** A fila de músicas: toca no celular ou no BeatTV, e passa pra próxima sozinha */
object Fila {
    private val ui = Handler(Looper.getMainLooper())
    var lista: MutableList<Yt.Found> = mutableListOf(); private set
    var idx = -1; private set
    var origem = ""; private set          // "Piseiro Mix", "Curtidas"...
    var aleatorio = false
    var repetir = 0                       // 0 não, 1 a lista, 2 a música
    private lateinit var app: Context
    val ouvintes = mutableListOf<() -> Unit>()
    fun avisa() = ouvintes.toList().forEach { it() }

    val atual: Yt.Found? get() = lista.getOrNull(idx)
    val naTv: Boolean get() = Tv.ativo

    fun init(c: Context) {
        app = c.applicationContext
        // lembra se da última vez estava tocando na TV
        if (Store.naTv && Tv.instalado(app)) { Tv.liga(app); Tv.ativa(true, false) }
        Celular.aoMudar = { avisa(); PlayService.atualiza(app) }
        Celular.aoAcabar = { if (!naTv) { if (repetir == 2) Celular.vai(0).also { Celular.play() } else proxima(true) } }
        Celular.aoErro = { if (!naTv) ui.postDelayed({ proxima(true) }, 800) }  // vídeo que não deixa tocar fora do YouTube: pula
        Tv.aoMudar = {
            // a TV passou pra próxima sozinha: acompanha
            if (naTv && Tv.id.isNotEmpty() && Tv.id != atual?.id) {
                val i = lista.indexOfFirst { it.id == Tv.id }
                if (i >= 0) { idx = i; atual?.let { Store.tocou(it) } }
            }
            avisa(); PlayService.atualiza(app)
        }
    }

    fun toca(l: List<Yt.Found>, inicio: Int, de: String) {
        if (l.isEmpty()) return
        lista = l.toMutableList(); origem = de
        if (aleatorio) { val f = lista.removeAt(inicio); lista.shuffle(); lista.add(0, f); idx = 0 } else idx = inicio
        tocaAtual()
    }

    fun tocaAgora(f: Yt.Found, de: String = "Busca") {
        // uma música só: toca e já põe as próximas da lista (se existir) depois
        toca(listOf(f), 0, de)
    }

    fun adicionaProxima(f: Yt.Found) { if (idx < 0) { tocaAgora(f); return }; lista.add(idx + 1, f); if (naTv) Tv.toca(lista.drop(idx)); avisa() }
    fun adicionaFim(f: Yt.Found) { if (idx < 0) { tocaAgora(f); return }; lista.add(f); if (naTv) Tv.toca(lista.drop(idx)); avisa() }

    private fun tocaAtual() {
        val f = atual ?: return
        Store.tocou(f)
        if (naTv) { Tv.toca(lista.drop(idx).take(40)); Celular.para() } else Celular.toca(f.id)
        PlayService.liga(app)
        avisa()
    }

    fun proxima(sozinha: Boolean = false) {
        if (lista.isEmpty()) return
        if (idx + 1 < lista.size) idx++ else if (repetir == 1 || !sozinha) idx = 0 else { avisa(); return }
        tocaAtual()
    }
    fun anterior() {
        if (lista.isEmpty()) return
        if (pos() > 4000) { vai(0); return }
        idx = if (idx > 0) idx - 1 else 0
        tocaAtual()
    }
    fun pulaPara(i: Int) { if (i in lista.indices) { idx = i; tocaAtual() } }

    val tocando: Boolean get() = if (naTv) Tv.tocando else Celular.estado == 1 || Celular.estado == 3
    fun alterna() {
        if (atual == null) return
        if (naTv) { if (Tv.tocando) Tv.pausa() else Tv.continua() }
        else if (Celular.estado == 1 || Celular.estado == 3) Celular.pausa() else if (Celular.estado == 0 || Celular.estado == -1) Celular.toca(atual!!.id) else Celular.play()
        avisa(); PlayService.atualiza(app)
    }
    fun pos(): Long = if (naTv) Tv.posAgora() else Celular.pos
    fun dur(): Long = if (naTv) (Tv.dur.takeIf { it > 0 } ?: atual?.durMs ?: 0) else (Celular.dur.takeIf { it > 0 } ?: atual?.durMs ?: 0)
    fun vai(ms: Long) { if (naTv) Tv.vai(ms) else Celular.vai(ms) }

    /** liga/desliga o "Tocar no BeatTV": a música continua de onde estava */
    fun mandaPraTv(on: Boolean) {
        val p = pos()
        Store.naTv = on
        if (on) Tv.liga(app)
        if (on) {
            Tv.ativa(true)
            if (atual != null) {
                Celular.pausa(); Celular.para()
                Tv.toca(lista.drop(idx).take(40))
                if (p > 5000) ui.postDelayed({ Tv.vai(p) }, 4000)
            }
        } else {
            Tv.ativa(false)
            atual?.let { Celular.toca(it.id); if (p > 5000) ui.postDelayed({ Celular.vai(p) }, 2500) }
        }
        avisa(); PlayService.atualiza(app)
    }
}
