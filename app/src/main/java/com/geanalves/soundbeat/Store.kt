package com.geanalves.soundbeat

import android.content.Context
import org.json.JSONArray

/** O que fica guardado no celular: curtidas, tocadas recentemente e buscas */
object Store {
    private lateinit var ctx: Context
    fun init(c: Context) { ctx = c.applicationContext; Guarda.init(c); Img.init(c); Minhas.init(c) }
    private fun p() = ctx.getSharedPreferences("soundbeat", Context.MODE_PRIVATE)

    private fun lista(k: String): MutableList<Yt.Found> = try {
        val a = JSONArray(p().getString(k, "[]")); (0 until a.length()).map { Yt.Found.de(a.getJSONObject(it)) }.filter { !it.local || Minhas.tem(it.id) }.toMutableList()   // as do celular que foram apagadas somem daqui também
    } catch (_: Exception) { mutableListOf() }
    private fun salva(k: String, l: List<Yt.Found>) {
        p().edit().putString(k, JSONArray(l.map { it.json() }).toString()).apply()
        if (k != "recentes") mudou()
    }
    /** algo da biblioteca mudou: a nuvem guarda (alguns segundos depois) */
    private fun mudou() { if (!importando) Nuvem.agenda() }
    @Volatile var importando = false

    fun curtidas(): List<Yt.Found> = lista("curtidas")
    fun curtiu(id: String) = curtidas().any { it.id == id }
    fun alternaCurtida(f: Yt.Found): Boolean {
        val l = lista("curtidas"); val tem = l.removeAll { it.id == f.id }
        if (!tem) l.add(0, f)
        salva("curtidas", l); return !tem
    }

    fun recentes(): List<Yt.Found> = lista("recentes")
    fun tocou(f: Yt.Found) { val l = lista("recentes"); l.removeAll { it.id == f.id }; l.add(0, f); salva("recentes", l.take(60)) }

    fun buscas(): List<String> = try { val a = JSONArray(p().getString("buscas", "[]")); List(a.length()) { a.getString(it) } } catch (_: Exception) { emptyList() }
    fun buscou(t: String) {
        if (t.length < 3) return
        val l = buscas().filter { !it.equals(t, true) }.toMutableList(); l.add(0, t)
        p().edit().putString("buscas", JSONArray(l.take(10)).toString()).apply()
    }
    fun limpaBuscas() = p().edit().remove("buscas").apply()

    /** artistas que a pessoa mais ouve (pra montar o "Feitas pra você") */
    fun artistasFavoritos(): List<String> = (seguindo() +
        (curtidas() + recentes()).map { it.artista }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }).distinctBy { it.lowercase() }.take(6)

    // ---- artistas que você segue (botão "Seguir" do player)
    fun seguindo(): List<String> = try { val a = JSONArray(p().getString("seguindo", "[]")); List(a.length()) { a.getString(it) } } catch (_: Exception) { emptyList() }
    fun segue(a: String) = seguindo().any { it.equals(a, true) }
    fun alternaSeguir(a: String): Boolean {
        val l = seguindo().toMutableList(); val tem = l.removeAll { it.equals(a, true) }
        if (!tem) l.add(0, a)
        p().edit().putString("seguindo", JSONArray(l.take(30)).toString()).apply(); mudou(); return !tem
    }

    // ---- playlists criadas por você
    fun playlists(): List<String> = try { val a = JSONArray(p().getString("playlists", "[]")); List(a.length()) { a.getString(it) } } catch (_: Exception) { emptyList() }
    fun criaPlaylist(nome: String): Boolean {
        val n = nome.trim(); if (n.isEmpty() || playlists().any { it.equals(n, true) }) return false
        p().edit().putString("playlists", JSONArray(playlists() + n).toString()).apply(); mudou(); return true
    }
    fun apagaPlaylist(nome: String) {
        p().edit().putString("playlists", JSONArray(playlists().filter { it != nome }).toString()).remove("pl_$nome").remove("cor_$nome").apply()
        mudou()
    }
    /** cor da capa escolhida na janela de criar playlist (posição em JanelaPlaylist.CORES) */
    fun poeCor(nome: String, cor: Int) { p().edit().putInt("cor_$nome", cor).apply(); mudou() }
    fun corDa(nome: String): Int = p().getInt("cor_$nome", 0)
    fun musicasDa(nome: String): List<Yt.Found> = lista("pl_$nome")
    fun poeNaPlaylist(nome: String, f: Yt.Found): Boolean {
        val l = lista("pl_$nome"); if (l.any { it.id == f.id }) return false
        l.add(f); salva("pl_$nome", l); return true
    }
    fun tiraDaPlaylist(nome: String, id: String) { val l = lista("pl_$nome"); l.removeAll { it.id == id }; salva("pl_$nome", l) }
    /** nova ordem das músicas da playlist (tela de editar) */
    fun ordenaPlaylist(nome: String, l: List<Yt.Found>) = salva("pl_$nome", l)
    /** muda o nome de uma playlist (mantém a cor e as músicas, no mesmo lugar da lista) */
    fun renomeiaPlaylist(velho: String, novo: String): Boolean {
        val n = novo.trim()
        if (n.isEmpty() || n == velho || playlists().any { it.equals(n, true) && it != velho }) return false
        val musicas = lista("pl_$velho"); val cor = corDa(velho)
        p().edit().putString("playlists", JSONArray(playlists().map { if (it == velho) n else it }).toString())
            .remove("pl_$velho").remove("cor_$velho").putInt("cor_$n", cor)
            .putString("pl_$n", JSONArray(musicas.map { it.json() }).toString()).apply()
        mudou(); return true
    }
    /** cria uma playlist recebida (código de compartilhar). Se o nome já existe, põe (2), (3)... */
    fun importaPlaylist(nome: String, cor: Int, l: List<Yt.Found>): String {
        var n = nome.trim().ifBlank { "Playlist" }; var k = 2
        while (playlists().any { it.equals(n, true) }) n = "${nome.trim()} ($k)".also { k++ }
        p().edit().putString("playlists", JSONArray(playlists() + n).toString()).putInt("cor_$n", cor)
            .putString("pl_$n", JSONArray(l.map { it.json() }).toString()).apply()
        mudou(); return n
    }

    // ---- nuvem: tudo da biblioteca num JSON só (menos as Minhas músicas: os arquivos ficam só neste celular)
    fun exporta(): org.json.JSONObject {
        val o = org.json.JSONObject()
        o.put("curtidas", JSONArray(curtidas().filter { !it.local }.map { it.json() }))
        o.put("seguindo", JSONArray(seguindo()))
        val pls = JSONArray()
        playlists().forEach { n -> pls.put(org.json.JSONObject().put("nome", n).put("cor", corDa(n)).put("musicas", JSONArray(musicasDa(n).filter { !it.local }.map { it.json() }))) }
        o.put("playlists", pls)
        return o
    }
    /** junta o que veio da nuvem com o que tem no celular (não apaga nada) */
    fun junta(o: org.json.JSONObject) {
        importando = true
        try {
            fun arr(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { Yt.Found.de(a.getJSONObject(it)) }
            val cur = lista("curtidas"); arr(o.optJSONArray("curtidas")).forEach { f -> if (cur.none { it.id == f.id }) cur.add(f) }
            p().edit().putString("curtidas", JSONArray(cur.map { it.json() }).toString()).apply()
            val seg = seguindo().toMutableList(); o.optJSONArray("seguindo")?.let { a -> for (i in 0 until a.length()) { val x = a.getString(i); if (seg.none { it.equals(x, true) }) seg.add(x) } }
            p().edit().putString("seguindo", JSONArray(seg.take(30)).toString()).apply()
            val pls = o.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until pls.length()) {
                val pl = pls.getJSONObject(i); val n = pl.optString("nome"); if (n.isBlank()) continue
                if (playlists().none { it == n }) { p().edit().putString("playlists", JSONArray(playlists() + n).toString()).putInt("cor_$n", pl.optInt("cor", 0)).apply() }
                val l = lista("pl_$n"); arr(pl.optJSONArray("musicas")).forEach { f -> if (l.none { it.id == f.id }) l.add(f) }
                p().edit().putString("pl_$n", JSONArray(l.map { it.json() }).toString()).apply()
            }
        } finally { importando = false }
    }

    // ---- quanto você ouviu (retrospectiva e "suas mais tocadas")
    /** soma 1 minuto ouvindo esta música (chamado a cada minuto enquanto toca) */
    fun ouviuMinuto(f: Yt.Found) {
        val hoje = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val st = estatisticas()
        val dia = st.optJSONObject(hoje) ?: org.json.JSONObject().also { st.put(hoje, it) }
        dia.put("min", dia.optInt("min") + 1)
        val ms = dia.optJSONObject("m") ?: org.json.JSONObject().also { dia.put("m", it) }
        ms.put(f.id, ms.optInt(f.id) + 1)
        val ar = dia.optJSONObject("a") ?: org.json.JSONObject().also { dia.put("a", it) }
        if (f.artista.isNotBlank()) ar.put(f.artista, ar.optInt(f.artista) + 1)
        // guarda só os últimos 400 dias
        val dias = st.keys().asSequence().toList().sorted()
        if (dias.size > 400) dias.take(dias.size - 400).forEach { st.remove(it) }
        // músicas conhecidas (pra mostrar capa e nome depois)
        val conhecidas = try { org.json.JSONObject(p().getString("conhecidas", "{}")) } catch (_: Exception) { org.json.JSONObject() }
        conhecidas.put(f.id, f.json())
        if (conhecidas.length() > 800) { val k = conhecidas.keys().next(); conhecidas.remove(k) }
        p().edit().putString("stats", st.toString()).putString("conhecidas", conhecidas.toString()).apply()
    }
    fun estatisticas(): org.json.JSONObject = try { org.json.JSONObject(p().getString("stats", "{}")) } catch (_: Exception) { org.json.JSONObject() }
    fun musicaConhecida(id: String): Yt.Found? = try { org.json.JSONObject(p().getString("conhecidas", "{}")).optJSONObject(id)?.let { Yt.Found.de(it) }?.takeIf { !it.local || Minhas.tem(id) } } catch (_: Exception) { null }

    class Resumo(val minutos: Int, val dias: Int, val musicas: List<Pair<Yt.Found, Int>>, val artistas: List<Pair<String, Int>>, val porDia: List<Pair<String, Int>>)
    /** soma dos últimos [nDias] dias */
    fun resumo(nDias: Int): Resumo {
        val st = estatisticas()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        var total = 0; var diasComMusica = 0
        val m = HashMap<String, Int>(); val a = HashMap<String, Int>(); val porDia = ArrayList<Pair<String, Int>>()
        for (i in 0 until nDias) {
            val k = fmt.format(cal.time); cal.add(java.util.Calendar.DAY_OF_MONTH, -1)
            val dia = st.optJSONObject(k)
            val min = dia?.optInt("min") ?: 0
            porDia.add(0, k to min)
            if (dia == null) continue
            total += min; if (min > 0) diasComMusica++
            dia.optJSONObject("m")?.let { o -> o.keys().forEach { id -> m[id] = (m[id] ?: 0) + o.optInt(id) } }
            dia.optJSONObject("a")?.let { o -> o.keys().forEach { n -> a[n] = (a[n] ?: 0) + o.optInt(n) } }
        }
        val musicas = m.entries.sortedByDescending { it.value }.mapNotNull { e -> musicaConhecida(e.key)?.let { it to e.value } }.take(10)
        return Resumo(total, diasComMusica, musicas, a.entries.sortedByDescending { it.value }.map { it.key to it.value }.take(10), porDia)
    }
    /** as músicas que você mais ouviu nos últimos 30 dias */
    fun maisOuvidas(): List<Yt.Found> = resumo(30).musicas.map { it.first }

    // ---- ajustes
    var continuarSozinho: Boolean
        get() = p().getBoolean("continuar", true)
        set(v) = p().edit().putBoolean("continuar", v).apply()
    var ultimoAviso: Long
        get() = p().getLong("ultimo_aviso", 0)
        set(v) = p().edit().putLong("ultimo_aviso", v).apply()
    fun preferencia(k: String, padrao: Int) = p().getInt(k, padrao)
    fun guardaPreferencia(k: String, v: Int) = p().edit().putInt(k, v).apply()

    var naTv: Boolean
        get() = p().getBoolean("na_tv", false)
        set(v) = p().edit().putBoolean("na_tv", v).apply()

    var nome: String
        get() = p().getString("nome", "") ?: ""
        set(v) = p().edit().putString("nome", v).apply()
}
