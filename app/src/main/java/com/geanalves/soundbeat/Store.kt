package com.geanalves.soundbeat

import android.content.Context
import org.json.JSONArray

/** O que fica guardado no celular: curtidas, tocadas recentemente e buscas */
object Store {
    private lateinit var ctx: Context
    fun init(c: Context) { ctx = c.applicationContext }
    private fun p() = ctx.getSharedPreferences("soundbeat", Context.MODE_PRIVATE)

    private fun lista(k: String): MutableList<Yt.Found> = try {
        val a = JSONArray(p().getString(k, "[]")); MutableList(a.length()) { Yt.Found.de(a.getJSONObject(it)) }
    } catch (_: Exception) { mutableListOf() }
    private fun salva(k: String, l: List<Yt.Found>) = p().edit().putString(k, JSONArray(l.map { it.json() }).toString()).apply()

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
        p().edit().putString("seguindo", JSONArray(l.take(30)).toString()).apply(); return !tem
    }

    // ---- playlists criadas por você
    fun playlists(): List<String> = try { val a = JSONArray(p().getString("playlists", "[]")); List(a.length()) { a.getString(it) } } catch (_: Exception) { emptyList() }
    fun criaPlaylist(nome: String): Boolean {
        val n = nome.trim(); if (n.isEmpty() || playlists().any { it.equals(n, true) }) return false
        p().edit().putString("playlists", JSONArray(playlists() + n).toString()).apply(); return true
    }
    fun apagaPlaylist(nome: String) {
        p().edit().putString("playlists", JSONArray(playlists().filter { it != nome }).toString()).remove("pl_$nome").remove("cor_$nome").apply()
    }
    /** cor da capa escolhida na janela de criar playlist (posição em JanelaPlaylist.CORES) */
    fun poeCor(nome: String, cor: Int) = p().edit().putInt("cor_$nome", cor).apply()
    fun corDa(nome: String): Int = p().getInt("cor_$nome", 0)
    fun musicasDa(nome: String): List<Yt.Found> = lista("pl_$nome")
    fun poeNaPlaylist(nome: String, f: Yt.Found): Boolean {
        val l = lista("pl_$nome"); if (l.any { it.id == f.id }) return false
        l.add(f); salva("pl_$nome", l); return true
    }
    fun tiraDaPlaylist(nome: String, id: String) { val l = lista("pl_$nome"); l.removeAll { it.id == id }; salva("pl_$nome", l) }

    var naTv: Boolean
        get() = p().getBoolean("na_tv", false)
        set(v) = p().edit().putBoolean("na_tv", v).apply()

    var nome: String
        get() = p().getString("nome", "") ?: ""
        set(v) = p().edit().putString("nome", v).apply()
}
