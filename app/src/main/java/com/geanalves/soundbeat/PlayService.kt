package com.geanalves.soundbeat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Mantém a música tocando com o app fechado e mostra os botões na barra de notificação */
class PlayService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "ant" -> Fila.anterior()
            "alterna" -> Fila.alterna()
            "prox" -> Fila.proxima()
            "fechar" -> { if (Fila.tocando) Fila.alterna(); stopForeground(true); stopSelf(); return START_NOT_STICKY }
        }
        val n = nota(this)
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7, n)
        return START_NOT_STICKY
    }

    companion object {
        private const val CANAL = "musica"
        private var ligado = false
        fun liga(c: Context) {
            ligado = true
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(Intent(c, PlayService::class.java)) else c.startService(Intent(c, PlayService::class.java)) } catch (_: Exception) {}
        }
        fun atualiza(c: Context) {
            if (!ligado) return
            try { c.getSystemService(NotificationManager::class.java).notify(7, nota(c)) } catch (_: Exception) {}
        }
        private fun acao(c: Context, a: String, req: Int) = PendingIntent.getService(c, req, Intent(c, PlayService::class.java).setAction(a),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        fun nota(c: Context): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL, "Música tocando", NotificationManager.IMPORTANCE_LOW))
            val f = Fila.atual
            val abre = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else @Suppress("DEPRECATION") Notification.Builder(c)
            @Suppress("DEPRECATION")
            return b.setSmallIcon(R.drawable.ic_nota)
                .setContentTitle(f?.musica ?: "SoundBeat")
                .setContentText((f?.artista ?: "") + if (Fila.naTv) "  ·  no BeatTV" else "")
                .setContentIntent(abre).setOngoing(Fila.tocando).setShowWhen(false)
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "⏮", acao(c, "ant", 1)).build())
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, if (Fila.tocando) "❚❚" else "▶", acao(c, "alterna", 2)).build())
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "⏭", acao(c, "prox", 3)).build())
                .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2))
                .build()
        }
    }
}
