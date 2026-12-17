package com.geanalves.soundbeat

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.RemoteViews

/** Widget da tela inicial: capa, música, artista e os botões anterior / tocar-pausar / próxima */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { atualiza(c) }

    companion object {
        private var ultimaCapa: Bitmap? = null

        private fun acao(c: Context, a: String, req: Int): PendingIntent {
            val i = Intent(c, PlayService::class.java).setAction(a)
            return if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(c, 30 + req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            else PendingIntent.getService(c, 30 + req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** chamado quando a música, a capa ou o tocar/pausar muda */
        fun atualiza(c: Context, capa: Bitmap? = null) {
            try {
                val m = AppWidgetManager.getInstance(c)
                val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java))
                if (ids.isEmpty()) return
                if (capa != null) ultimaCapa = capa
                val f = Fila.atual
                val v = RemoteViews(c.packageName, R.layout.widget_player)
                v.setTextViewText(R.id.w_musica, f?.musica ?: "SoundBeat")
                v.setTextViewText(R.id.w_artista, f?.artista ?: "Toque pra abrir e escolher uma música")
                val cp = ultimaCapa
                if (f != null && cp != null) v.setImageViewBitmap(R.id.w_capa, cp) else v.setImageViewResource(R.id.w_capa, R.mipmap.ic_launcher)
                v.setImageViewResource(R.id.w_play, if (Fila.tocando) R.drawable.ic_n_pause else R.drawable.ic_n_play)
                v.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(c, 29, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                if (f != null) {
                    v.setOnClickPendingIntent(R.id.w_ant, acao(c, "ant", 1))
                    v.setOnClickPendingIntent(R.id.w_play, acao(c, "alterna", 2))
                    v.setOnClickPendingIntent(R.id.w_prox, acao(c, "prox", 3))
                } else {
                    val abre = PendingIntent.getActivity(c, 28, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    v.setOnClickPendingIntent(R.id.w_play, abre)
                }
                m.updateAppWidget(ids, v)
            } catch (_: Exception) {}
        }
    }
}
