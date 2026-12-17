package com.geanalves.soundbeat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * "Minhas músicas": arquivos de áudio que a pessoa já tem no celular. O app guarda uma cópia só dele,
 * então tocam sem internet e continuam mesmo se o arquivo original for apagado. Não saem deste celular.
 * O código delas começa com "cel-" (as do YouTube têm 11 letras).
 */
object Minhas {
    const val MARCA = "cel-"
    private lateinit var ctx: Context
    private val ui = Handler(Looper.getMainLooper())
    fun init(c: Context) {
        if (::ctx.isInitialized && ctx === c.applicationContext) return
        ctx = c.applicationContext
        if (!guardando) pasta().listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }   // cópia que ficou pela metade
    }
    private fun p() = ctx.getSharedPreferences("soundbeat", Context.MODE_PRIVATE)
    private fun pasta() = File(ctx.noBackupFilesDir, "minhas").apply { mkdirs() }
    fun arquivo(id: String) = File(pasta(), id.removePrefix(MARCA).filter { it.isLetterOrDigit() })
    private fun arquivoCapa(id: String) = File(arquivo(id).path + ".jpg")
    fun tem(id: String) = arquivo(id).isFile

    private fun crua(): List<JSONObject> = try { val a = JSONArray(p().getString("minhas", "[]")); List(a.length()) { a.getJSONObject(it) } } catch (_: Exception) { emptyList() }
    /** as guardadas, a mais nova primeiro */
    fun lista(): List<Yt.Found> = crua().map { Yt.Found.de(it) }.filter { tem(it.id) }
    @Synchronized private fun salva(l: List<JSONObject>) { p().edit().putString("minhas", JSONArray(l).toString()).apply() }
    fun tamanho(): Long = pasta().listFiles()?.sumOf { it.length() } ?: 0
    @Synchronized fun apaga(id: String) { salva(crua().filter { it.optString("id") != id }); arquivo(id).delete(); arquivoCapa(id).delete() }

    // ---------------------------------------------------------------- guardar (com a barrinha de verdade)
    @Volatile var guardando = false; private set
    var total = 0; private set
    var atual = 0; private set            // qual está guardando agora (1, 2, 3...)
    var nome = ""; private set
    /** 0 a 100, desta música */
    var porcento = 0; private set
    /** a tela mostra o andamento; a lista mudou? (true = entrou música) */
    var aoMudar: ((Boolean) -> Unit)? = null
    /** terminou: quantas entraram, quantas já tinha, quantas não deram */
    var aoAcabar: ((Int, Int, Int, Boolean) -> Unit)? = null

    fun guarda(uris: List<Uri>) {
        if (guardando || uris.isEmpty()) return
        guardando = true; total = uris.size; atual = 0; porcento = 0; nome = ""
        thread {
            var ok = 0; var ja = 0; var ruim = 0; var cheio = false
            for ((i, u) in uris.withIndex()) {
                atual = i + 1; porcento = 0
                try { if (uma(u)) ok++ else ja++ } catch (e: Exception) {
                    ruim++
                    if (pasta().usableSpace < 30L * 1024 * 1024) { cheio = true; ruim += uris.size - i - 1 }
                }
                ui.post { aoMudar?.invoke(true) }
                if (cheio) break
            }
            guardando = false
            ui.post { aoMudar?.invoke(true); aoAcabar?.invoke(ok, ja, ruim, cheio) }
        }
    }
    /** falso = essa já estava guardada */
    private fun uma(u: Uri): Boolean {
        var arq = ""; var tam = -1L
        try { ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) { arq = c.getString(0) ?: ""; if (!c.isNull(1)) tam = c.getLong(1) } } } catch (_: Exception) {}
        if (arq.isBlank()) arq = u.lastPathSegment?.substringAfterLast('/') ?: "Música"
        nome = arq.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Música" }
        ui.post { aoMudar?.invoke(false) }
        if (tam > 0 && crua().any { it.optString("arq") == arq && it.optLong("tam") == tam && tem(it.optString("id")) }) return false
        val id = MARCA + java.util.UUID.randomUUID().toString().replace("-", "")
        val tmp = File(arquivo(id).path + ".tmp")
        try {
            var lidos = 0L
            (ctx.contentResolver.openInputStream(u) ?: throw java.io.IOException("não abriu")).use { e -> tmp.outputStream().use { s ->
                val b = ByteArray(128 * 1024)
                while (true) {
                    val n = e.read(b); if (n < 0) break
                    s.write(b, 0, n); lidos += n
                    val x = if (tam > 0) (lidos * 100 / tam).toInt().coerceIn(0, 100) else 0
                    if (x != porcento) { porcento = x; ui.post { aoMudar?.invoke(false) } }
                }
            } }
            if (lidos == 0L) throw java.io.IOException("vazio")
            // confere se é música mesmo e pega nome, artista, tempo e capa de dentro do arquivo
            val m = MediaMetadataRetriever()
            var t = ""; var a = ""; var d = 0L; var capa: ByteArray? = null
            try {
                m.setDataSource(tmp.path)
                t = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
                a = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
                d = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                capa = m.embeddedPicture
            } finally { try { m.release() } catch (_: Exception) {} }
            if (d <= 0) throw java.io.IOException("não é música")
            capa?.let { c -> try { arquivoCapa(id).writeBytes(c) } catch (_: Exception) {} }
            if (!tmp.renameTo(arquivo(id))) throw java.io.IOException("não gravou")
            val f = Yt.Found(id, t.ifBlank { nome }, a.ifBlank { "Do seu celular" }, d)
            synchronized(this) { salva(listOf(f.json().put("arq", arq).put("tam", if (tam > 0) tam else lidos)) + crua()) }
            return true
        } catch (e: Exception) { tmp.delete(); arquivoCapa(id).delete(); throw e }
    }

    /** a capa que vem dentro do arquivo, quadrada; sem capa, um desenho azul com a nota */
    fun capa(id: String): Bitmap {
        try {
            val f = arquivoCapa(id)
            if (f.isFile) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
                var s = 1; while (minOf(o.outWidth, o.outHeight) / (s * 2) >= 400) s *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.let { val l = minOf(it.width, it.height); return Bitmap.createBitmap(it, (it.width - l) / 2, (it.height - l) / 2, l, l) }
            }
        } catch (_: Throwable) {}
        val b = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(b)
        val t = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        t.shader = android.graphics.LinearGradient(0f, 0f, 360f, 360f, android.graphics.Color.parseColor("#38BDF8"), android.graphics.Color.parseColor("#1D4ED8"), android.graphics.Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, 360f, 360f, t)
        t.shader = null; t.color = android.graphics.Color.WHITE; t.textSize = 190f; t.textAlign = android.graphics.Paint.Align.CENTER
        cv.drawText("♪", 180f, 245f, t)
        return b
    }

    // ---------------------------------------------------------------- tocar (mesmos números de estado do YouTube)
    private var mp: MediaPlayer? = null
    private var pronto = false
    var estado = -1; private set
    private var mudou: (Int) -> Unit = {}
    private val am get() = ctx.getSystemService(AudioManager::class.java)
    private var voltaSozinha = false
    private val foco = AudioManager.OnAudioFocusChangeListener { m ->
        when (m) {
            AudioManager.AUDIOFOCUS_LOSS -> { voltaSozinha = false; if (estado == 1) pausa() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (estado == 1) { pausa(); voltaSozinha = true }   // ligação: volta quando acabar
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> try { mp?.setVolume(0.25f, 0.25f) } catch (_: Exception) {}
            AudioManager.AUDIOFOCUS_GAIN -> { try { mp?.setVolume(1f, 1f) } catch (_: Exception) {}; if (voltaSozinha) { voltaSozinha = false; play() } }
        }
    }
    /** tirou o fone: pausa, pra não sair no alto-falante */
    private val fone = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { if (estado == 1) pausa() } }
    private var ouvindoFone = false

    private fun vira(e: Int) { estado = e; mudou(e) }
    @Suppress("DEPRECATION")
    fun toca(id: String, aoMudar: (Int) -> Unit, aoErro: () -> Unit) {
        solta(); mudou = aoMudar; estado = 3
        if (!tem(id)) { ui.post(aoErro); return }
        am.requestAudioFocus(foco, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        if (!ouvindoFone) { ouvindoFone = true; ctx.registerReceiver(fone, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)) }
        val m = MediaPlayer(); mp = m
        try {
            m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            m.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK)   // não para com a tela apagada
            m.setOnPreparedListener { if (mp === m) { pronto = true; if (estado == 3) { m.start(); vira(1) } } }
            m.setOnCompletionListener { if (mp === m && pronto) vira(0) }
            m.setOnErrorListener { _, _, _ -> if (mp === m) { solta(); aoErro() }; true }
            m.setDataSource(arquivo(id).path); m.prepareAsync()
        } catch (_: Exception) { solta(); ui.post(aoErro) }
    }
    fun play() { val m = mp ?: return; try { if (pronto) { @Suppress("DEPRECATION") am.requestAudioFocus(foco, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); m.start(); vira(1) } else estado = 3 } catch (_: Exception) {} }
    fun pausa() { try { if (pronto) mp?.pause() } catch (_: Exception) {}; if (mp != null) vira(2) }
    fun vai(ms: Long) { try { if (pronto) mp?.seekTo(ms.toInt()) } catch (_: Exception) {} }
    val pos: Long get() = try { if (pronto) mp?.currentPosition?.toLong() ?: 0 else 0 } catch (_: Exception) { 0 }
    val dur: Long get() = try { if (pronto) mp?.duration?.toLong()?.coerceAtLeast(0) ?: 0 else 0 } catch (_: Exception) { 0 }
    private fun solta() { val m = mp; mp = null; pronto = false; estado = -1; try { m?.release() } catch (_: Exception) {} }
    @Suppress("DEPRECATION")
    fun para() {
        voltaSozinha = false; mudou = {}; solta()
        if (ouvindoFone) { ouvindoFone = false; try { ctx.unregisterReceiver(fone) } catch (_: Exception) {}; am.abandonAudioFocus(foco) }
    }
}
