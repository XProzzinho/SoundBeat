package com.geanalves.soundbeat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * As músicas das playlists prontas ficam guardadas no celular: a lista abre na hora, mesmo depois de fechar o app ou sem internet.
 * Na primeira vez usa as que já vêm dentro do app (assets/listas.json). Por trás, de tempos em tempos, busca as novas
 * e guarda pra próxima vez (a lista aberta não muda na frente da pessoa).
 */
object Guarda {
    class Lista(val musicas: List<Yt.Found>, val prox: String?, val hora: Long)

    const val VALE_MS = 12 * 60 * 60_000L
    private const val MAX = 120
    /** o YouTube devolve muita coletânea de horas, que o app pula: junta mais páginas até ter esse tanto de músicas */
    private const val MINIMO = 30
    private const val PAGINAS = 6
    private lateinit var ctx: Context
    private val memoria = java.util.concurrent.ConcurrentHashMap<String, Lista>()
    /** o que está sendo buscado agora e quem está esperando (duas capas do mesmo artista fazem uma busca só) */
    private val buscando = HashMap<String, MutableList<(List<Yt.Found>) -> Unit>>()
    fun init(c: Context) { ctx = c.applicationContext }

    const val maisTocadas = "mais-tocadas"
    const val SAMBA_PAGODE = "samba e pagode 2026 top 100"
    const val CLIPES = "clipes mais vistos brasil 2026"
    /** de qual playlist do YouTube vem cada lista pronta (os donos delas vão trocando as músicas, e o app acompanha) */
    private val FONTES: Map<String, String> = mapOf(
        "piseiro 2026 atualizado" to "PLJn4hP4ODKFxQhyzWIGZP0P_MqUj9z-Jh", "Piseiro músicas" to "PLJn4hP4ODKFxQhyzWIGZP0P_MqUj9z-Jh",
        "forró e piseiro 2026" to "PLz5qkjG8i6lP0xvJNUF_F1NGcNjmyEQ6Z", "Forró músicas" to "PLz5qkjG8i6lP0xvJNUF_F1NGcNjmyEQ6Z",
        "músicas pra festa animada" to "PLDUAx1zZF7lsoEN3g3M4XcSDksp5sABx3",
        SAMBA_PAGODE to "PL0ao6cotJFFU34ZCy3XJBAJNPsZdGbb5F",
        "modão sertanejo raiz" to "PLMjwKxlkmGEeGcEuqZBy08pgkc6JuFXHA",
        "pagode 2026" to "PL3oW2tjiIxvT3pWYtbOAE5lao7otzWA_f", "Pagode músicas" to "PL_Q15fKxrBb5pckIW2RHwZbgf-FwRiCWr",
        "funk 2026" to "PLqZFrP0DLButpDis09hFSFkpA9JmvSPgI", "Funk músicas" to "PLqZFrP0DLButpDis09hFSFkpA9JmvSPgI",
        "Sertanejo músicas" to "PL3oW2tjiIxvRrvtGzZmaH6eK1QqAJKeTi",
        "Arrocha músicas" to "PL-qqrXOEjCIhtI4Fs6s0GHg35BF4YQQVe",
        "Gospel músicas" to "PLrDfrGO40emZnpwFHKTFL3xGO2j7tSLGi",
        "Rap músicas" to "PLdxfTh4VWPt256i29MClSxXhg-J2zLtV9",
        "Eletrônica músicas" to "PLOHoVaTp8R7dIyfMT5_JVFBltOZW9kl7X",
        "Brega músicas" to "PL_Q15fKxrBb7QSBJQrC4IT3nSJhbe90lz",
        "Reggae músicas" to "PLB8HqqmpyIBcAHYt_w15AprSLViIGrToO",
        "Rock músicas" to "PL_Q15fKxrBb7wo5SRxHbhk6ZL6zMYh5tH",
        // "Top 100 vídeos de música — Brasil", a lista oficial do YouTube
        CLIPES to "PL4fGSI1pDJn4Gs2meaJRo9O8PNYvhjHIg")
    /** as prontas do Início (nome e o que busca) */
    val INICIO = listOf(
        "Top 100 Brasil" to Yt.TOP_100_BRASIL,
        "Piseiro atualizado" to "piseiro 2026 atualizado",
        "Forró e Piseiro" to "forró e piseiro 2026",
        "Pra festa" to "músicas pra festa animada",
        "Modão" to "modão sertanejo raiz",
        "Pagode" to "pagode 2026",
        "Funk" to "funk 2026")
    val ESTILOS = listOf("Piseiro", "Sertanejo", "Funk", "Pagode", "Forró", "Arrocha", "Gospel", "Rap", "Eletrônica", "Brega", "Reggae", "Rock")
    /** todas as listas que o app já traz prontas */
    val PRONTAS: List<String> get() = INICIO.map { it.second } + SAMBA_PAGODE + maisTocadas + CLIPES + ESTILOS.map { "$it músicas" }

    private fun pasta() = File(ctx.filesDir, "listas").apply { mkdirs() }
    private fun arquivo(q: String) = File(pasta(), java.util.UUID.nameUUIDFromBytes(q.toByteArray()).toString() + ".json")

    fun texto(l: Lista): JSONObject = JSONObject().put("h", l.hora).put("p", l.prox ?: "")
        .put("l", JSONArray(l.musicas.map { it.json().put("v", it.views).put("a", it.ago) }))
    private fun leTexto(j: JSONObject): Lista {
        val a = j.getJSONArray("l")
        return Lista((0 until a.length()).map { i -> a.getJSONObject(i).let { Yt.Found(it.getString("id"), it.optString("t"), it.optString("c"), it.optLong("d"), it.optString("v"), it.optString("a")) } },
            j.optString("p").ifBlank { null }, j.optLong("h"))
    }
    /** as que vêm dentro do app */
    private val doApp: JSONObject by lazy { try { JSONObject(ctx.assets.open("listas.json").use { it.readBytes().toString(Charsets.UTF_8) }) } catch (_: Exception) { JSONObject() } }

    /** o que está guardado (null = nada ainda) */
    fun le(q: String): Lista? {
        memoria[q]?.let { return it }
        val l = try { arquivo(q).takeIf { it.isFile }?.let { leTexto(JSONObject(it.readText())) } } catch (_: Exception) { null }
            ?: try { doApp.optJSONObject(q)?.let { leTexto(it) } } catch (_: Exception) { null }
        if (l == null || l.musicas.isEmpty()) return null
        memoria[q] = l; return l
    }
    fun velha(l: Lista) = Math.abs(System.currentTimeMillis() - l.hora) > VALE_MS

    /** busca na internet e guarda; [primeiras] recebe logo as que já vieram. Estoura se não tiver internet */
    fun busca(q: String, primeiras: (List<Yt.Found>) -> Unit = {}): Lista {
        var p = when {
            q == maisTocadas -> Yt.Page(Yt.maisTocadasBrasil(), null)
            q in FONTES -> {
                var l = Yt.playlist(FONTES.getValue(q))
                // o YouTube às vezes responde a página sem as músicas: tenta mais uma vez
                if (l.size < 10) { Thread.sleep(1500); l = Yt.playlist(FONTES.getValue(q)) }
                // a playlist saiu do ar? fica com a que já está guardada; sem nenhuma, faz uma busca comum
                if (l.size < 10) le(q)?.let { return Lista(it.musicas, it.prox, System.currentTimeMillis()).also { n -> memoria[q] = n } }
                if (l.size >= 10) Yt.Page(l, null) else Yt.busca(q)
            }
            else -> Yt.busca(q)
        }
        val m = LinkedHashMap<String, Yt.Found>()
        fun junta(l: List<Yt.Found>) = l.forEach { if (it.id !in m) m[it.id] = it }
        junta(p.list); var avisou = m.isNotEmpty(); if (avisou) primeiras(m.values.toList())
        var n = 1; var prox = p.next
        while (m.size < MINIMO && prox != null && n++ < PAGINAS) {
            p = try { Yt.mais(prox) } catch (_: Exception) { break }
            junta(p.list); prox = p.next
            if (!avisou && m.isNotEmpty()) { avisou = true; primeiras(m.values.toList()) }
        }
        val l = Lista(m.values.take(MAX), prox, System.currentTimeMillis())
        if (l.musicas.isEmpty()) return l   // resposta vazia nunca apaga a guardada
        memoria[q] = l
        grava(q, l)
        return l
    }
    /** deixa pronta por trás, se ainda não tem ou se já está velha */
    fun prepara(q: String, primeiras: (List<Yt.Found>) -> Unit = {}, pronto: (Lista) -> Unit = {}) {
        val g = le(q); if (g != null && !velha(g)) return
        synchronized(buscando) { buscando[q]?.let { it += primeiras; return }; buscando[q] = mutableListOf(primeiras) }
        thread(isDaemon = true) {
            var l: Lista? = null
            try { l = busca(q) { m -> synchronized(buscando) { buscando[q]?.toList() }?.forEach { it(m) } } } catch (_: Exception) {}
            // quem chegou depois das primeiras também recebe (a capa repetida não faz mal)
            val quem = synchronized(buscando) { buscando.remove(q) }.orEmpty()
            l?.takeIf { it.musicas.isNotEmpty() }?.let { ok -> quem.drop(1).forEach { it(ok.musicas) }; pronto(ok) }
        }
    }
    @Volatile private var rodando = false
    /** com o app aberto, renova todas as prontas, uma de cada vez e sem pressa */
    fun renova() {
        if (rodando) return
        rodando = true
        thread(isDaemon = true) {
            try { for (q in PRONTAS) { val g = le(q); if ((g == null || velha(g)) && synchronized(buscando) { q !in buscando }) { busca(q); Thread.sleep(700) } } } catch (_: Exception) {} finally { rodando = false }
        }
    }
    /** um de cada vez: duas buscas da mesma lista não escrevem por cima uma da outra */
    @Synchronized private fun grava(q: String, l: Lista) {
        try { val f = arquivo(q); val t = File(f.path + ".tmp"); t.writeText(texto(l).toString()); if (!t.renameTo(f)) t.delete(); limpa() } catch (_: Exception) {}
    }
    /** guarda no máximo 80 listas (as de artistas que a pessoa não ouve mais vão saindo) */
    private fun limpa() { pasta().listFiles()?.filter { it.name.endsWith(".json") }?.sortedByDescending { it.lastModified() }?.drop(80)?.forEach { it.delete() } }
}
