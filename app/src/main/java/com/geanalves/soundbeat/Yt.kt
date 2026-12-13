package com.geanalves.soundbeat

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Busca no YouTube (sem chave de API): músicas, mixes e "mais resultados" rolando a lista */
object Yt {
    data class Found(val id: String, val title: String, val channel: String, val durMs: Long, val views: String = "", val ago: String = "") {
        /** "Nando Moreno - O Homem Dela Sou Eu (Part. Zé Neto)" -> música e artista separados */
        private val partes: Pair<String, String> get() {
            val canal = channel.removeSuffix(" - Topic").removeSuffix("VEVO").trim()
            val pedacos = limpa(title).split(Regex(" [-–—|] ")).map { it.trim() }.filter { it.isNotBlank() && !LIXO.matches(it) }
            if (pedacos.size < 2) return (pedacos.firstOrNull() ?: title) to canal
            var a = pedacos[0]; var m = pedacos[1]
            // descobre qual lado é o cantor: o que tem o nome do canal, ou o que tem vírgula/MC/feat
            fun pareceCantor(x: String) = (canal.length > 2 && (x.contains(canal, true) || canal.contains(x, true))) ||
                Regex("""(,|\bMC\b|\bfeat\b|\bft\.|\bpart\.?|\be\b .+|&)""", RegexOption.IGNORE_CASE).containsMatchIn(x)
            if (pareceCantor(m) && !pareceCantor(a)) { val t = a; a = m; m = t }
            return m to a
        }
        val musica: String get() = partes.first
        val artista: String get() = partes.second
        val capa: String get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        fun json() = JSONObject().put("id", id).put("t", title).put("c", channel).put("d", durMs)
        companion object {
            private val LIXO = Regex("""(?i)\s*(clipe|v[ií]deo|video)\s*(oficial|official)?\s*|\s*(official\s*(music\s*)?video|lyric(s)?\s*video|visualizer|[aá]udio oficial|letra)\s*""")
            fun limpa(t: String) = t.replace(Regex("""\s*[\(\[][^\)\]]*[\)\]]"""), "").replace(Regex("""\s*\|.*$"""), "").trim().ifBlank { t }
            fun de(j: JSONObject) = Found(j.optString("id"), j.optString("t"), j.optString("c"), j.optLong("d"))
        }
    }

    fun parse(html: String): List<Found> {
        val at = html.indexOf("ytInitialData")
        if (at < 0) return emptyList()
        val json: String = run {
            val q = html.indexOf("= '", at)
            val b = html.indexOf('{', at)
            if (q in at..(at + 20) && (b < 0 || q < b)) {
                // versão de celular (m.youtube): o JSON vem como texto com \x7b etc.
                val end = html.indexOf("';", q + 3)
                if (end < 0) return emptyList()
                unescapeJs(html.substring(q + 3, end))
            } else {
                val end = html.indexOf(";</script>", b)
                if (b < 0 || end < 0) return emptyList()
                html.substring(b, end)
            }
        }
        val root = try { JSONObject(json) } catch (_: Exception) { return emptyList() }
        val out = mutableListOf<Found>()
        walk(root, out)
        return out.distinctBy { it.id }
    }

    private fun unescapeJs(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                if (n == 'x' && i + 3 < s.length) { sb.append(s.substring(i + 2, i + 4).toInt(16).toChar()); i += 4; continue }
                if (n == 'u' && i + 5 < s.length) { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 6; continue }
                sb.append(when (n) { 'n' -> '\n'; 't' -> '\t'; else -> n }); i += 2; continue
            }
            sb.append(ch); i++
        }
        return sb.toString()
    }

    private fun walk(node: Any?, out: MutableList<Found>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("videoRenderer")?.let { v -> toFound(v)?.let { out += it } }
                val keys = node.keys()
                while (keys.hasNext()) { val k = keys.next(); if (k != "videoRenderer") walk(node.opt(k), out) }
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), out)
        }
    }

    private fun toFound(v: JSONObject): Found? {
        val id = v.optString("videoId").takeIf { it.length == 11 } ?: return null
        val title = v.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: v.optJSONObject("title")?.optString("simpleText") ?: return null
        val len = v.optJSONObject("lengthText")?.optString("simpleText") ?: return null // sem duração = ao vivo
        val ms = len.split(':').fold(0L) { acc, p -> acc * 60 + (p.toLongOrNull() ?: 0) } * 1000
        if (ms <= 0 || ms > 15 * 60_000) return null // pula vídeo de horas (coletâneas)
        val ch = v.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: ""
        val views = v.optJSONObject("shortViewCountText")?.let { it.optString("simpleText").ifBlank { it.optJSONArray("runs")?.let { r -> (0 until r.length()).joinToString("") { i -> r.optJSONObject(i).optString("text") } } ?: "" } }
            ?: v.optJSONObject("viewCountText")?.optString("simpleText") ?: ""
        val ago = v.optJSONObject("publishedTimeText")?.optString("simpleText") ?: ""
        return Found(id, title, ch, ms, views, ago)
    }


    class Page(val list: List<Found>, val next: String?)

    private fun token(root: Any?): String? { val acc = mutableListOf<String>(); tokens(root, acc); return acc.lastOrNull() }
    private fun tokens(node: Any?, acc: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("continuationItemRenderer")?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }?.let { acc += it }
                val keys = node.keys()
                while (keys.hasNext()) tokens(node.opt(keys.next()), acc)
            }
            is JSONArray -> for (i in 0 until node.length()) tokens(node.opt(i), acc)
        }
    }

    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    fun busca(query: String): Page {
        val c = URL("https://www.youtube.com/results?hl=pt-BR&gl=BR&search_query=" + URLEncoder.encode(query, "UTF-8"))
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val html = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        val at = html.indexOf("ytInitialData")
        val b = html.indexOf('{', at); val end = html.indexOf(";</script>", b)
        val root = try { JSONObject(html.substring(b, end)) } catch (_: Exception) { return Page(parse(html), null) }
        val out = mutableListOf<Found>(); walk(root, out)
        return Page(out.distinctBy { it.id }, token(root))
    }

    /** sugestões enquanto digita (as mesmas da caixa de busca do YouTube) */
    fun sugestoes(q: String): List<String> {
        val c = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=pt-BR&gl=BR&ie=utf-8&oe=utf-8&q=" + URLEncoder.encode(q, "UTF-8"))
            .openConnection() as HttpURLConnection
        c.connectTimeout = 4000; c.readTimeout = 4000
        c.setRequestProperty("User-Agent", UA)
        val a = JSONArray(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }).getJSONArray(1)
        return List(a.length()) { a.getString(it) }
    }

    fun mais(next: String): Page {
        var pg = maisUma(next); var n = 0
        while (pg.list.isEmpty() && pg.next != null && n++ < 3) pg = maisUma(pg.next!!)
        return pg
    }

    private fun maisUma(next: String): Page {
        val c = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val body = JSONObject()
            .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20241210.01.00").put("hl", "pt").put("gl", "BR")))
            .put("continuation", next)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val root = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        val out = mutableListOf<Found>(); walk(root, out)
        return Page(out.distinctBy { it.id }, token(root))
    }
}
