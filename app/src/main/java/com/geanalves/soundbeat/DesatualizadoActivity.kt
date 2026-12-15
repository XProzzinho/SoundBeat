package com.geanalves.soundbeat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** "Aplicativo desatualizado": versão velha não entra, só dá para atualizar */
class DesatualizadoActivity : Activity() {
    private val BG = Color.parseColor("#121212")
    private val INK = Color.parseColor("#F1F5FF")
    private val SOFT = Color.parseColor("#B3B3B3")
    private val ACC = Color.parseColor("#C084FC")
    private val ROXO = Color.parseColor("#6D28D9")
    private val AZUL = Color.parseColor("#2563EB")

    private lateinit var status: TextView
    private lateinit var botao: TextView

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun txt(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun lp(w: Int, h: Int, baixo: Int = 0) = LinearLayout.LayoutParams(w, h).apply { bottomMargin = d(baixo) }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.statusBarColor = BG; window.navigationBarColor = Color.parseColor("#0A0A0A")
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(d(28), d(40), d(28), d(40))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#1A0B33"), BG, BG))
        }
        col.addView(ImageView(this).apply { setImageResource(R.drawable.logo_soundbeat) }, lp(d(150), d(150), 10))
        col.addView(txt("Aplicativo desatualizado", 25f, INK, true), lp(-1, -2, 8))
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        col.addView(txt("Esta versão ($v) não funciona mais. Procure a nova versão do SoundBeat para continuar ouvindo.", 15f, SOFT), lp(-1, -2, 28))
        botao = txt("Atualizar agora", 16f, Color.WHITE, true).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ROXO, AZUL)).apply { cornerRadius = d(99).toFloat() }
            setPadding(0, d(15), 0, d(15)); elevation = d(6).toFloat()
            isClickable = true; setOnClickListener { atualiza() }
        }
        col.addView(botao, lp(-1, -2, 12))
        status = txt("", 13f, ACC).apply { visibility = View.GONE }
        col.addView(status, lp(-1, -2, 12))
        col.addView(txt("Baixar pelo navegador", 14f, ACC, true).apply {
            setPadding(d(8), d(10), d(8), d(10)); isClickable = true
            setOnClickListener {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/XProzzinho/TV-online/releases/latest/download/SoundBeat.apk"))) } catch (_: Exception) {}
            }
        }, lp(-1, -2))
        setContentView(col)
    }

    override fun onResume() {
        super.onResume()
        Updater.listener = { mostra() }
        // se já atualizou (ou o bloqueio foi tirado), volta pro app
        if (!Versao.velha(this)) { abreApp(); return }
        Updater.check(this, force = true, autoDownload = true)
        Versao.confere(this, forca = true) {}
        mostra()
    }
    override fun onPause() { super.onPause(); Updater.listener = null }

    private fun mostra() {
        if (!Versao.velha(this)) { abreApp(); return }
        val (t, b) = when (Updater.stage) {
            Updater.Stage.DOWNLOADING -> "Baixando a nova versão… ${Updater.percent}%" to "Baixando…"
            Updater.Stage.READY -> "A nova versão está pronta." to "Instalar agora"
            Updater.Stage.INSTALLING -> "Instalando…" to "Instalando…"
            Updater.Stage.ERROR -> Updater.message.ifBlank { "Não deu certo. Tente de novo." } to "Tentar de novo"
            else -> "" to "Atualizar agora"
        }
        status.text = t; status.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
        botao.text = b
    }

    private fun atualiza() {
        when (Updater.stage) {
            Updater.Stage.DOWNLOADING, Updater.Stage.INSTALLING -> return
            Updater.Stage.READY -> if (Updater.needsPermission(this)) Updater.openPermissionScreen(this) else Updater.install(this)
            else -> {
                if (Updater.release == null) {
                    status.text = "Procurando a nova versão…"; status.visibility = View.VISIBLE
                    Updater.check(this, force = true, autoDownload = true)
                } else Updater.download(this, thenInstall = !Updater.needsPermission(this))
            }
        }
        mostra()
    }

    private var saiu = false
    private fun abreApp() {
        if (saiu) return; saiu = true
        startActivity(Intent(this, MainActivity::class.java)); finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { moveTaskToBack(true) }
}
