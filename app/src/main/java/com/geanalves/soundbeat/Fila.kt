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

    /** a cada minuto tocando: soma na retrospectiva (o que você mais ouviu) */
    private val minuto = object : Runnable { override fun run() {
        if (tocando) atual?.let { try { Store.ouviuMinuto(it) } catch (_: Exception) {} }
        ui.postDelayed(this, 60_000)
    } }
    private var minutoLigado = false

    fun init(c: Context) {
        app = c.applicationContext
        if (!minutoLigado) { minutoLigado = true; ui.postDelayed(minuto, 60_000) }
        // lembra se da última vez estava tocando na TV
        if (Store.naTv && Tv.instalado(app)) { Tv.liga(app); Tv.ativa(true, false) }
        Celular.aoMudar = { avisa(); PlayService.atualiza(app) }
        Celular.aoAcabar = { if (timerFimMusica) { timerFimMusica = false; avisa() } else if (!naTv) { if (repetir == 2) Celular.vai(0).also { Celular.play() } else proxima(true) } }
        Celular.aoErro = { if (!naTv) ui.postDelayed({ proxima(true) }, 800) }  // vídeo que não deixa tocar fora do YouTube: pula
        Tv.aoMudar = {
            // a TV passou pra próxima sozinha: acompanha
            if (naTv && Tv.id.isNotEmpty() && Tv.id != atual?.id) {
                val i = lista.indexOfFirst { it.id == Tv.id }
                if (i >= 0) {
                    if (timerFimMusica) { timerFimMusica = false; Tv.pausa() }
                    idx = i; atual?.let { Store.tocou(it) }; completa()
                }
            }
            avisa(); PlayService.atualiza(app)
        }
    }

    fun toca(l: List<Yt.Found>, inicio: Int, de: String) {
        if (l.isEmpty()) return
        if (naTv && l.any { it.local }) {
            // as do celular não vão pra TV: manda só as outras
            if (l[inicio].local) { soNoCelular(); return }
            val so = l.filter { !it.local }; toca(so, so.indexOfFirst { it.id == l[inicio].id }, de); return
        }
        lista = l.toMutableList(); origem = de; continuacao = ""
        if (aleatorio) { val f = lista.removeAt(inicio); lista.shuffle(); lista.add(0, f); idx = 0 } else idx = inicio
        tocaAtual()
    }

    private fun diz(s: String) = android.widget.Toast.makeText(app, s, android.widget.Toast.LENGTH_LONG).show()
    private fun soNoCelular() = diz("Essa música é do seu celular e não vai pra TV. Toque no celular pra ouvir.")
    private fun semInternet(): Boolean = try { app.getSystemService(android.net.ConnectivityManager::class.java).let { m -> m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) != true } } catch (_: Exception) { false }
    /** apagou uma das Minhas músicas: sai da fila também */
    fun apagada(id: String) {
        if (atual?.id == id) {
            val tocava = tocando
            Celular.para(); lista.removeAt(idx); if (idx >= lista.size) idx = lista.size - 1
            if (atual != null && tocava) tocaAtual()
        }
        lista.indices.reversed().filter { lista[it].id == id }.forEach { lista.removeAt(it); if (it < idx) idx-- }
        avisa(); PlayService.atualiza(app)
    }

    fun tocaAgora(f: Yt.Found, de: String = "Busca") {
        // uma música só: toca e já põe as próximas da lista (se existir) depois
        toca(listOf(f), 0, de)
    }

    fun adicionaProxima(f: Yt.Found) { if (naTv && f.local) { soNoCelular(); return }; if (idx < 0) { tocaAgora(f); return }; lista.add(idx + 1, f); if (naTv) Tv.poe(listOf(f), true); avisa() }
    fun adicionaFim(f: Yt.Found) { if (naTv && f.local) { soNoCelular(); return }; if (idx < 0) { tocaAgora(f); return }; lista.add(f); if (naTv) Tv.poe(listOf(f)); avisa() }

    // ---- continua sozinha: quando a fila está acabando, põe músicas parecidas
    var continuacao = ""; private set
    private var completando = false
    private fun completa() {
        val base = atual ?: return
        if (base.local) return   // Minhas músicas: toca só as da pessoa
        if (completando || idx < lista.size - 2 || !Store.continuarSozinho) return
        completando = true
        kotlin.concurrent.thread {
            val novas = try { Yt.busca("${base.artista} músicas").list } catch (_: Exception) { emptyList() }
            ui.post {
                completando = false
                val add = novas.filter { n -> lista.none { it.id == n.id } }.shuffled().take(15)
                if (add.isEmpty()) return@post
                lista.addAll(add); continuacao = base.artista
                if (naTv) Tv.poe(add)   // a TV recebe as novas no fim, sem recomeçar a atual
                avisa()
            }
        }
    }

    fun move(de: Int, para: Int) {
        if (de !in lista.indices || para !in lista.indices || de == idx || para <= idx) return
        val f = lista.removeAt(de); lista.add(para, f); avisa()
    }
    fun remove(i: Int) { if (i in lista.indices && i != idx) { lista.removeAt(i); if (i < idx) idx--; avisa() } }
    /** tira todas as próximas (a que está tocando continua) */
    fun limpaProximas() { while (lista.size > idx + 1) lista.removeAt(lista.size - 1); continuacao = ""; avisa() }

    fun embaralhaResto() {
        aleatorio = !aleatorio
        if (aleatorio && idx + 1 < lista.size) { val resto = lista.subList(idx + 1, lista.size).shuffled(); while (lista.size > idx + 1) lista.removeAt(lista.size - 1); lista.addAll(resto) }
        avisa()
    }

    // ---- timer pra dormir
    var timerAte = 0L; private set
    var timerFimMusica = false; private set
    private val timerCheca = object : Runnable { override fun run() {
        if (timerAte > 0 && System.currentTimeMillis() >= timerAte) { timerAte = 0; if (tocando) alterna(); avisa(); return }
        if (timerAte > 0) ui.postDelayed(this, 5000)
    } }
    fun timer(min: Int) {
        ui.removeCallbacks(timerCheca); timerFimMusica = false; timerAte = 0
        when { min == -1 -> timerFimMusica = true; min > 0 -> { timerAte = System.currentTimeMillis() + min * 60_000L; ui.post(timerCheca) } }
        avisa()
    }

    private fun tocaAtual() {
        var f = atual ?: return
        if (!naTv && !f.local && semInternet()) {
            // sem internet: pula pra próxima que está no celular
            val i = (idx + 1 until lista.size).firstOrNull { lista[it].local }
            if (i != null) { idx = i; f = lista[i] } else diz("Sem internet. As de Minhas músicas tocam assim mesmo.")
        }
        Store.tocou(f)
        if (naTv) { Tv.toca(lista.drop(idx).take(40)); Celular.para() } else Celular.toca(f.id)
        PlayService.liga(app)
        avisa()
        completa()
    }

    fun proxima(sozinha: Boolean = false) {
        // na festa, se tem pedido de amigo esperando, ele é o próximo
        if (naTv && !sozinha && Tv.ligado && Tv.pedidos > 0) { Tv.proximaDaTv(); return }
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
            if (lista.any { it.local }) {
                // pra TV vão só as do YouTube, a partir da que estava tocando
                if (atual?.local == true) diz("As de Minhas músicas tocam só no celular.")
                val antes = lista.take(idx.coerceAtLeast(0)).count { !it.local }
                lista = lista.filter { !it.local }.toMutableList(); idx = if (lista.isEmpty()) -1 else antes.coerceAtMost(lista.size - 1)
                Celular.para()
            }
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
