package com.geanalves.soundbeat

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Letra da música pelo LRCLIB (base aberta e grátis de letras, sem chave). Quando não acha, o app não mostra a letra. */
object Letra {
    class L(val linhas: List<String>, val tempos: List<Long>)   // tempos vazio = letra sem sincronia
    private val cache = HashMap<String, L?>()

    fun busca(id: String, musica: String, artista: String): L? {
        if (cache.containsKey(id)) return cache[id]
        val principal = artista.split(Regex("""(?i)\s*(,|&|\bfeat\.?|\bft\.?|\bpart\.?|\bpart\b|\bcom\b)\s*""")).firstOrNull()?.trim().orEmpty()
        val achada = tenta("track_name=${enc(musica)}&artist_name=${enc(principal)}")
            ?: tenta("q=${enc("$musica $principal")}")
        cache[id] = achada
        return achada
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun tenta(q: String): L? {
        val c = URL("https://lrclib.net/api/search?$q").openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "SoundBeat (app Android)")
        if (c.responseCode != 200) return null
        val a = JSONArray(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optBoolean("instrumental")) continue
            val sync = o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            if (sync != null) {
                val ls = ArrayList<String>(); val ts = ArrayList<Long>()
                val re = Regex("""^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$""")
                sync.lines().forEach { ln -> re.find(ln.trim())?.let { m ->
                    val t = (m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong())
                    val txt = m.groupValues[3].trim()
                    if (txt.isNotEmpty()) { ls += txt; ts += t }
                } }
                if (ls.size >= 4) return L(ls, ts)
            }
            val plain = o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" } ?: continue
            val ls = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (ls.size >= 4) return L(ls, emptyList())
        }
        return null
    }
}
