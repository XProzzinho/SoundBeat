package com.geanalves.soundbeat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.URL
import java.util.concurrent.Executors

/** Baixa as capas e guarda na memória (corta o "tarja preta" das capas do YouTube) */
object Img {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    private val pool = Executors.newFixedThreadPool(4)
    private val ui = Handler(Looper.getMainLooper())
    private var pasta: java.io.File? = null
    fun init(c: android.content.Context) { if (pasta == null) pasta = java.io.File(c.applicationContext.cacheDir, "capas").apply { mkdirs() } }

    /** a capa guardada no celular, ou baixa e guarda (assim aparece na hora e até sem internet) */
    private fun abre(url: String): Bitmap? {
        if (url.startsWith(Minhas.MARCA)) return Minhas.capa(url)
        val f = pasta?.let { java.io.File(it, java.util.UUID.nameUUIDFromBytes(url.toByteArray()).toString()) }
        if (f != null && f.isFile) BitmapFactory.decodeFile(f.path)?.let { f.setLastModified(System.currentTimeMillis()); return it }
        val c = URL(url).openConnection().apply { connectTimeout = 10_000; readTimeout = 15_000 }
        val b = c.getInputStream().use { it.readBytes() }
        val bm = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return null
        if (f != null) try { val t = java.io.File(f.path + "." + System.nanoTime() + ".tmp"); t.writeBytes(b); if (!t.renameTo(f)) t.delete(); limpa() } catch (_: Exception) {}
        return bm
    }
    private val baixadas = java.util.concurrent.atomic.AtomicInteger()
    /** de vez em quando apaga as capas mais antigas: ficam umas 800 (perto de 20 MB) */
    private fun limpa() { if (baixadas.incrementAndGet() % 50 == 1) pasta?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(800)?.forEach { it.delete() } }

    /** cor de fundo tirada da capa (escurecida), pro mini player ficar da cor da música */
    fun cor(url: String, cb: (Int) -> Unit) {
        pool.execute {
            val c = try {
                val b = abre(url.replace("hqdefault", "default")) ?: return@execute
                val s = Bitmap.createScaledBitmap(b, 12, 9, true)
                var r = 0L; var g = 0L; var bl = 0L; var n = 0
                for (y in 1 until 8) for (x in 0 until 12) { val p = s.getPixel(x, y); r += (p shr 16) and 255; g += (p shr 8) and 255; bl += p and 255; n++ }
                val hsv = FloatArray(3); android.graphics.Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (bl / n).toInt(), hsv)
                hsv[1] = (hsv[1] * 1.3f).coerceAtMost(0.85f); hsv[2] = 0.34f
                android.graphics.Color.HSVToColor(hsv)
            } catch (_: Exception) { return@execute }
            ui.post { cb(c) }
        }
    }

    /** corta = tira as faixas pretas das capas do YouTube; pra foto de canal (já quadrada) use corta = false */
    fun carrega(iv: ImageView, url: String?, quadrada: Boolean = true, corta: Boolean = true) {
        iv.tag = url
        if (url.isNullOrBlank()) { iv.setImageDrawable(null); return }
        val k = "$url|$quadrada|$corta"
        cache.get(k)?.let { iv.setImageBitmap(it); return }
        iv.setImageDrawable(null)
        pool.execute {
            val b = try {
                val raw = abre(url) ?: return@execute
                if (!corta || url.startsWith(Minhas.MARCA)) { cache.put(k, raw); ui.post { if (iv.tag == url) iv.setImageBitmap(raw) }; return@execute }
                // capa do YouTube (4:3) vem com faixas pretas em cima e embaixo: corta pra 16:9 e depois pra quadrado
                val h169 = raw.width * 9 / 16
                val y0 = (raw.height - h169) / 2
                val semFaixa = Bitmap.createBitmap(raw, 0, y0.coerceAtLeast(0), raw.width, h169.coerceAtMost(raw.height))
                if (quadrada) { val s = semFaixa.height; Bitmap.createBitmap(semFaixa, (semFaixa.width - s) / 2, 0, s, s) } else semFaixa
            } catch (_: Exception) { null } ?: return@execute
            cache.put(k, b)
            ui.post { if (iv.tag == url) iv.setImageBitmap(b) }
        }
    }
}
