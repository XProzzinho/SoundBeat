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
        /** é um arquivo do celular (Minhas músicas), não do YouTube */
        val local: Boolean get() = id.startsWith(Minhas.MARCA)
        val capa: String get() = if (local) id else "https://i.ytimg.com/vi/$id/hqdefault.jpg"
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

    /** "Top 100 músicas — Brasil", a lista oficial do YouTube Music: ele mesmo troca as músicas, então o app acompanha sozinho */
    const val TOP_100_BRASIL = "lista:PL4fGSI1pDJn7rGBE8kEC0CqTa1nMh9AKB"
    @Volatile private var topCache: Page? = null
    @Volatile private var topHora = 0L
    private fun top100(): Page {
        topCache?.let { if (System.currentTimeMillis() - topHora < 60 * 60_000) return it }
        val l = try { playlist(TOP_100_BRASIL.removePrefix("lista:")) } catch (_: Exception) { emptyList() }
        // se um dia a lista sair do ar, mostra a busca no lugar em vez de ficar vazio
        if (l.isEmpty()) return busca("top 50 brasil músicas")
        return Page(l, null).also { topCache = it; topHora = System.currentTimeMillis() }
    }
    /** as músicas de uma playlist pública do YouTube, na ordem dela (até 100) */
    fun playlist(id: String): List<Found> {
        val root = dados(pagina("https://www.youtube.com/playlist?hl=pt-BR&gl=BR&list=$id")) ?: return emptyList()
        val out = mutableListOf<Found>(); walkRel(root.optJSONObject("contents") ?: root, out)
        return out.filter { it.durMs > 0 }.distinctBy { it.id }
    }
    private fun dados(html: String): JSONObject? {
        val at = html.indexOf("ytInitialData"); if (at < 0) return null
        val b = html.indexOf('{', at); val end = html.indexOf(";</script>", b)
        return try { JSONObject(html.substring(b, end)) } catch (_: Exception) { null }
    }

    fun busca(query: String, sp: String? = null): Page {
        if (query == TOP_100_BRASIL) return top100()
        val filtro = if (sp != null) "&sp=$sp" else ""
        val html = pagina("https://www.youtube.com/results?hl=pt-BR&gl=BR$filtro&search_query=" + URLEncoder.encode(query, "UTF-8"))
        val root = dados(html) ?: return Page(parse(html), null)
        val out = mutableListOf<Found>(); walk(root, out)
        return Page(out.distinctBy { it.id }, token(root))
    }
    private fun pagina(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    // ---------------------------------------------------------------- as mais tocadas do Brasil no ano
    /** filtro da busca: vídeos deste ano, do mais visto para o menos visto */
    private const val SP_ANO_MAIS_VISTOS = "CAMSBAgFEAE%3D"
    /** vídeos de qualquer data, do mais visto para o menos visto (se o ano ainda tiver pouca coisa) */
    private const val SP_MAIS_VISTOS = "CAMSAhAB"
    private val ESTILOS = listOf("sertanejo", "funk", "pagode", "piseiro", "forró", "trap brasileiro", "gospel", "arrocha")
    @Volatile private var maisTocadasCache: List<Found>? = null
    @Volatile private var maisTocadasHora = 0L

    /** "1,2 mi de visualizações" -> 1.200.000; "12.345 visualizações" -> 12345; não deu para ler -> 0 */
    fun visualizacoes(t: String): Long {
        val s = t.lowercase()
        val m = Regex("""([\d.,]+)\s*(mil|mi|bi|k|m|b)?\b""").find(s) ?: return 0
        val num = m.groupValues[1]
        val mult = when (m.groupValues[2]) { "mil", "k" -> 1_000.0; "mi", "m" -> 1_000_000.0; "bi", "b" -> 1_000_000_000.0; else -> 1.0 }
        val v = if (mult == 1.0) num.filter { it.isDigit() }.toDoubleOrNull()
                else num.replace(".", "").replace(',', '.').toDoubleOrNull()
        return ((v ?: 0.0) * mult).toLong()
    }

    /**
     * As músicas brasileiras mais vistas no YouTube neste ano: busca os clipes de cada estilo
     * em ordem de visualizações (filtro "este ano") e junta tudo do mais visto para o menos visto.
     * Sem internet ou se o YouTube mudar, devolve lista vazia (quem chama esconde a seção).
     */
    fun maisTocadasBrasil(): List<Found> {
        maisTocadasCache?.let { if (System.currentTimeMillis() - maisTocadasHora < 60 * 60_000) return it }
        val todas = java.util.concurrent.ConcurrentLinkedQueue<Found>()
        val threads = ESTILOS.map { e ->
            Thread {
                try { todas += busca("$e clipe oficial", SP_ANO_MAIS_VISTOS).list } catch (_: Exception) {}
            }.apply { isDaemon = true; start() }
        }
        threads.forEach { it.join(15_000) }
        var lista = todas.filter { visualizacoes(it.views) > 0 && it.durMs in 60_000..8 * 60_000 }
        if (lista.size < 15) {
            // começo do ano: ainda tem pouca coisa, completa com os mais vistos de sempre com o ano no nome
            try { lista = lista + busca("músicas brasileiras ${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}", SP_MAIS_VISTOS).list
                .filter { visualizacoes(it.views) > 0 && it.durMs in 60_000..8 * 60_000 } } catch (_: Exception) {}
        }
        // se o YouTube parar de mostrar o número de visualizações, usa a ordem que ele mesmo deu (já é por visualizações)
        val r = if (lista.isNotEmpty()) lista.distinctBy { it.id }.sortedByDescending { visualizacoes(it.views) }.take(50)
                else todas.filter { it.durMs in 60_000..8 * 60_000 }.distinctBy { it.id }.take(50)
        if (r.isNotEmpty()) { maisTocadasCache = r; maisTocadasHora = System.currentTimeMillis() }
        return r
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

    // ---------------------------------------------------------------- vídeos relacionados (os mesmos da coluna do lado no YouTube)
    fun relacionados(id: String): List<Found> {
        val c = URL("https://www.youtube.com/youtubei/v1/next?prettyPrint=false").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val body = JSONObject()
            .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20241210.01.00").put("hl", "pt").put("gl", "BR")))
            .put("videoId", id)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val root = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        val res = root.optJSONObject("contents")?.optJSONObject("twoColumnWatchNextResults")?.optJSONObject("secondaryResults") ?: root
        val out = mutableListOf<Found>(); walkRel(res, out)
        return out.filter { it.id != id }.distinctBy { it.id }
    }

    /** "46 mi", "9,8 mil" (nas playlists o YouTube não escreve "visualizações") */
    private val VISTAS = Regex("""^[\d.,]+[\s\u00a0]+(mil|mi|bi)$""")
    private val DUR = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private fun msDe(t: String) = t.split(':').fold(0L) { acc, p -> acc * 60 + (p.toLongOrNull() ?: 0) } * 1000

    private fun walkRel(node: Any?, out: MutableList<Found>, maximo: Long = 15 * 60_000L) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("compactVideoRenderer")?.let { v -> compacto(v)?.let { out += it }; return }
                node.optJSONObject("videoRenderer")?.let { v -> toFound(v)?.let { out += it }; return }
                node.optJSONObject("lockupViewModel")?.let { v -> lockup(v, maximo)?.let { out += it }; return }
                val keys = node.keys()
                while (keys.hasNext()) walkRel(node.opt(keys.next()), out, maximo)
            }
            is JSONArray -> for (i in 0 until node.length()) walkRel(node.opt(i), out, maximo)
        }
    }

    private fun texto(o: JSONObject?): String = o?.optString("simpleText")?.takeIf { it.isNotBlank() }
        ?: o?.optJSONArray("runs")?.let { r -> (0 until r.length()).joinToString("") { r.optJSONObject(it)?.optString("text") ?: "" } } ?: ""

    private fun compacto(v: JSONObject): Found? {
        val id = v.optString("videoId").takeIf { it.length == 11 } ?: return null
        val title = texto(v.optJSONObject("title")).ifBlank { return null }
        val ms = msDe(texto(v.optJSONObject("lengthText")))
        if (ms <= 0 || ms > 15 * 60_000) return null
        val ch = texto(v.optJSONObject("shortBylineText")).ifBlank { texto(v.optJSONObject("longBylineText")) }
        return Found(id, title, ch, ms, texto(v.optJSONObject("shortViewCountText")), texto(v.optJSONObject("publishedTimeText")))
    }

    /** formato novo do YouTube (lockupViewModel): título, canal e tempo ficam espalhados em "content"/"text" */
    private fun lockup(v: JSONObject, maximo: Long): Found? {
        val id = v.optString("contentId").takeIf { it.length == 11 } ?: return null
        if (!v.optString("contentType").contains("VIDEO")) return null
        val meta = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = meta.optJSONObject("title")?.optString("content")?.takeIf { it.isNotBlank() } ?: return null
        val textos = mutableListOf<String>(); conteudos(meta.optJSONObject("metadata"), textos)
        val ms = achaDuracao(v.optJSONObject("contentImage"))?.let { msDe(it) } ?: 0L
        if (ms > maximo) return null
        val partes = textos.map { it.trim() }.filter { it.isNotBlank() && it != "•" }
        val views = partes.firstOrNull { it.contains("visualiza", true) || it.contains("views", true) || VISTAS.matches(it) } ?: ""
        val ago = partes.firstOrNull { it.startsWith("há ", true) } ?: ""
        val ch = partes.firstOrNull { it != views && it != ago } ?: ""
        return Found(id, title, ch, ms, views, ago)
    }
    private fun conteudos(node: Any?, acc: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("text")?.optString("content")?.takeIf { it.isNotBlank() }?.let { acc += it; return }
                val keys = node.keys(); while (keys.hasNext()) conteudos(node.opt(keys.next()), acc)
            }
            is JSONArray -> for (i in 0 until node.length()) conteudos(node.opt(i), acc)
        }
    }
    private fun achaDuracao(node: Any?): String? {
        when (node) {
            is JSONObject -> { val keys = node.keys(); while (keys.hasNext()) { val k = keys.next(); val x = node.opt(k)
                if (x is String && DUR.matches(x.trim())) return x.trim()
                achaDuracao(x)?.let { return it } } }
            is JSONArray -> for (i in 0 until node.length()) achaDuracao(node.opt(i))?.let { return it }
        }
        return null
    }

    // ---------------------------------------------------------------- sobre o artista (o canal dele no YouTube)
    class Canal(val nome: String, val foto: String, val inscritos: String, val sobre: String)

    fun canal(artista: String): Canal? {
        val c = URL("https://www.youtube.com/results?hl=pt-BR&gl=BR&sp=EgIQAg%3D%3D&search_query=" + URLEncoder.encode(artista, "UTF-8"))
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val html = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        val at = html.indexOf("ytInitialData"); if (at < 0) return null
        val b = html.indexOf('{', at); val end = html.indexOf(";</script>", b)
        if (b < 0 || end < 0) return null
        val root = try { JSONObject(html.substring(b, end)) } catch (_: Exception) { return null }
        val achados = mutableListOf<JSONObject>(); canais(root, achados)
        val ch = achados.firstOrNull() ?: return null
        val nome = texto(ch.optJSONObject("title")).ifBlank { return null }
        val th = ch.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        var foto = if (th != null && th.length() > 0) th.optJSONObject(th.length() - 1)?.optString("url") ?: "" else ""
        if (foto.startsWith("//")) foto = "https:$foto"
        foto = foto.replace(Regex("""=s\d+-"""), "=s720-")
        val ins = listOf(texto(ch.optJSONObject("videoCountText")), texto(ch.optJSONObject("subscriberCountText")))
            .firstOrNull { it.contains("inscrit", true) || it.contains("subscriber", true) } ?: ""
        return Canal(nome, foto, ins, texto(ch.optJSONObject("descriptionSnippet")))
    }
    private fun canais(node: Any?, acc: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("channelRenderer")?.let { acc += it; return }
                val keys = node.keys(); while (keys.hasNext()) canais(node.opt(keys.next()), acc)
            }
            is JSONArray -> for (i in 0 until node.length()) canais(node.opt(i), acc)
        }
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
