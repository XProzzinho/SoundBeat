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

    fun carrega(iv: ImageView, url: String?, quadrada: Boolean = true) {
        iv.tag = url
        if (url.isNullOrBlank()) { iv.setImageDrawable(null); return }
        val k = "$url|$quadrada"
        cache.get(k)?.let { iv.setImageBitmap(it); return }
        iv.setImageDrawable(null)
        pool.execute {
            val b = try {
                val raw = URL(url).openStream().use { BitmapFactory.decodeStream(it) } ?: return@execute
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
