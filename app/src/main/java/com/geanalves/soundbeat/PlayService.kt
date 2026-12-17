package com.geanalves.soundbeat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import java.net.URL
import kotlin.concurrent.thread

/**
 * Mantém a música tocando com o app fechado e mostra o player na notificação e na tela de bloqueio:
 * capa, nome da música, artista, barra de tempo e os botões anterior / tocar-pausar / próxima.
 * Também deixa o fone de ouvido, o relógio e o Bluetooth do carro controlarem a música.
 */
class PlayService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "ant" -> Fila.anterior()
            "alterna" -> Fila.alterna()
            "prox" -> Fila.proxima()
            "fechar" -> {
                if (Fila.tocando) Fila.alterna()
                desliga()
                @Suppress("DEPRECATION") stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        sessao(this)
        val n = nota(this)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7, n)
        } catch (_: Exception) {}
        atualiza(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() { desliga(); super.onDestroy() }

    companion object {
        private const val CANAL = "musica"
        private var ligado = false
        private val ui = Handler(Looper.getMainLooper())
        private lateinit var app: Context

        // ---- a sessão de mídia: é ela que o Android usa no player da notificação, da tela de bloqueio e do fone
        private var ms: MediaSession? = null

        private fun sessao(c: Context): MediaSession {
            ms?.let { return it }
            app = c.applicationContext
            val abre = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val s = MediaSession(app, "SoundBeat")
            @Suppress("DEPRECATION")
            s.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            s.setSessionActivity(abre)
            s.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { if (!Fila.tocando) Fila.alterna() }
                override fun onPause() { if (Fila.tocando) Fila.alterna() }
                override fun onSkipToNext() = Fila.proxima()
                override fun onSkipToPrevious() = Fila.anterior()
                override fun onSeekTo(pos: Long) { Fila.vai(pos); atualiza(app); ui.postDelayed({ atualiza(app) }, 800) }
                override fun onStop() { if (Fila.tocando) Fila.alterna() }
            }, ui)
            s.isActive = true
            ms = s
            ui.removeCallbacks(relogio); ui.postDelayed(relogio, 4000)
            return s
        }

        private fun desliga() {
            ligado = false
            ui.removeCallbacks(relogio)
            ms?.let { try { it.isActive = false; it.release() } catch (_: Exception) {} }
            ms = null
            ultimaMarca = ""; ultimoMeta = ""
        }

        fun liga(c: Context) {
            ligado = true
            app = c.applicationContext
            try {
                val i = Intent(c, PlayService::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (_: Exception) {}
        }

        /** a música, o tempo ou o tocar/pausar mudou: atualiza a notificação e a tela de bloqueio */
        fun atualiza(c: Context) {
            if (!ligado) return
            app = c.applicationContext
            val s = sessao(app)
            atualizaSessao(s)
            val f = Fila.atual
            val marca = "${f?.id}|${Fila.tocando}|${Fila.naTv}|${capaId == f?.id}"
            if (marca == ultimaMarca) return    // nada que aparece mudou: não mexe na notificação (evita piscar)
            ultimaMarca = marca
            try { app.getSystemService(NotificationManager::class.java).notify(7, nota(app)) } catch (_: Exception) {}
            Widget.atualiza(app, if (f != null && capaId == f.id) capa else null)
        }
        private var ultimaMarca = ""

        private var ultimoEstado = -1
        private var ultimaPos = 0L
        private var ultimaHora = 0L
        private var ultimoMeta = ""

        private fun atualizaSessao(s: MediaSession) {
            val f = Fila.atual
            val dur = Fila.dur()
            // título, artista, capa e duração (a duração faz aparecer a barra de tempo)
            val meta = "${f?.id}|$dur|${capaId == f?.id}|${Fila.naTv}"
            if (meta != ultimoMeta) {
                ultimoMeta = meta
                val m = MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, f?.musica ?: "SoundBeat")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, f?.artista ?: "")
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, if (Fila.naTv) "Tocando no BeatTV" else Fila.origem)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, if (dur > 0) dur else -1L)
                if (f != null && capaId == f.id) capa?.let { m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
                s.setMetadata(m.build())
                if (f != null && capaId != f.id) baixaCapa(f)
            }
            // tocando / pausado / carregando, e onde a música está
            val estado = when {
                f == null -> PlaybackState.STATE_NONE
                !Fila.naTv && Celular.estado == 3 -> PlaybackState.STATE_BUFFERING
                Fila.tocando -> PlaybackState.STATE_PLAYING
                else -> PlaybackState.STATE_PAUSED
            }
            val pos = Fila.pos()
            ultimoEstado = estado; ultimaPos = pos; ultimaHora = SystemClock.elapsedRealtime()
            s.setPlaybackState(PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP)
                .setState(estado, pos, if (estado == PlaybackState.STATE_PLAYING) 1f else 0f, ultimaHora)
                .build())
        }

        /** de vez em quando confere se a barra de tempo continua certa (ex.: a música parou pra carregar) */
        private val relogio = object : Runnable {
            override fun run() {
                if (!ligado || ms == null) return
                val tocava = ultimoEstado == PlaybackState.STATE_PLAYING
                val esperado = if (tocava) ultimaPos + (SystemClock.elapsedRealtime() - ultimaHora) else ultimaPos
                if (Math.abs(Fila.pos() - esperado) > 1500 || !ultimoMeta.contains("|${Fila.dur()}|") || tocava != Fila.tocando) atualiza(app)
                ui.postDelayed(this, 4000)
            }
        }

        // ---- capa da música (corta as faixas pretas da capa do YouTube e deixa quadrada)
        private var capa: Bitmap? = null
        private var capaId: String? = null
        private var baixando: String? = null
        private fun baixaCapa(f: Yt.Found) {
            if (baixando == f.id) return
            baixando = f.id
            thread(isDaemon = true) {
                val b = try {
                    if (f.local) Minhas.capa(f.id) else URL(f.capa).openStream().use { BitmapFactory.decodeStream(it) }?.let {
                        val h169 = it.width * 9 / 16
                        val y0 = ((it.height - h169) / 2).coerceAtLeast(0)
                        val semFaixa = Bitmap.createBitmap(it, 0, y0, it.width, h169.coerceAtMost(it.height))
                        val lado = semFaixa.height
                        Bitmap.createBitmap(semFaixa, (semFaixa.width - lado) / 2, 0, lado, lado)
                    }
                } catch (_: Exception) { null }
                ui.post {
                    if (baixando == f.id) baixando = null
                    if (b != null && Fila.atual?.id == f.id) { capa = b; capaId = f.id; atualiza(app) }
                }
            }
        }

        private fun acao(c: Context, a: String, req: Int) = PendingIntent.getService(c, req, Intent(c, PlayService::class.java).setAction(a),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        private fun botao(c: Context, icone: Int, nome: String, a: String, req: Int) =
            Notification.Action.Builder(Icon.createWithResource(c, icone), nome, acao(c, a, req)).build()

        fun nota(c: Context): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL, "Música tocando", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                })
            val f = Fila.atual
            val abre = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else @Suppress("DEPRECATION") Notification.Builder(c)
            val estilo = Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2)
            ms?.let { estilo.setMediaSession(it.sessionToken) }
            b.setSmallIcon(R.drawable.ic_nota)
                .setContentTitle(f?.musica ?: "SoundBeat")
                .setContentText((f?.artista ?: "") + if (Fila.naTv) "  ·  no BeatTV" else "")
                .setContentIntent(abre).setOngoing(Fila.tocando).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setColor(android.graphics.Color.parseColor("#3B82F6"))
                .setDeleteIntent(acao(c, "fechar", 4))
                .addAction(botao(c, R.drawable.ic_n_prev, "Anterior", "ant", 1))
                .addAction(if (Fila.tocando) botao(c, R.drawable.ic_n_pause, "Pausar", "alterna", 2) else botao(c, R.drawable.ic_n_play, "Tocar", "alterna", 2))
                .addAction(botao(c, R.drawable.ic_n_next, "Próxima", "prox", 3))
                .addAction(botao(c, R.drawable.ic_n_fechar, "Fechar", "fechar", 4))
                .setStyle(estilo)
            if (f != null && capaId == f.id) capa?.let { b.setLargeIcon(it) }
            return b.build()
        }
    }
}
