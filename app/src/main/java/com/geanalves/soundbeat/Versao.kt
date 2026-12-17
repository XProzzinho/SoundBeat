package com.geanalves.soundbeat

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Versão mínima: quem estiver numa versão mais velha que a do arquivo versao-minima.txt
 * (na raiz do repositório, no GitHub) vê a tela "Aplicativo desatualizado" e não usa o app.
 *
 * No arquivo vai o número da versão, do jeito que aparece no app: "1.36" ou só "36".
 * "0" (ou arquivo vazio) desliga o bloqueio.
 *
 * O dono também escolhe a versão mínima pelo SB Painel: fica no banco, em config/app (campo versaoMinima).
 * Vale o maior dos dois números (arquivo ou painel).
 *
 * Proteção: se a versão instalada já é a mais nova publicada, ela nunca é bloqueada
 * (assim um número alto demais no arquivo não tranca todo mundo).
 */
object Versao {
    private const val ARQUIVO = "https://raw.githubusercontent.com/XProzzinho/SoundBeat/main/versao-minima.txt"
    private const val ULTIMA = "https://api.github.com/repos/XProzzinho/SoundBeat/releases/latest"

    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var ultimaChecagem = 0L

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("soundbeat_versao", Context.MODE_PRIVATE)

    /** "1.36" -> 36, "36" -> 36, "" -> 0 */
    fun numero(s: String): Int = s.trim().lineSequence().firstOrNull().orEmpty().substringAfterLast('.').filter { it.isDigit() }.toIntOrNull() ?: 0

    fun minima(c: Context) = p(c).getInt("minima", 0)

    /** usa o que foi conferido da última vez (funciona sem internet) */
    fun velha(c: Context): Boolean {
        val atual = try { Updater.currentVersion(c) } catch (_: Exception) { return false }
        val min = p(c).getInt("minima", 0)
        val ultima = p(c).getInt("ultima", 0)
        return min > atual && (ultima == 0 || ultima > atual)
    }

    /** se a versão é velha, abre a tela de desatualizado e fecha esta. Devolve true se abriu */
    fun barra(a: Activity): Boolean {
        if (!velha(a)) return false
        a.startActivity(Intent(a, DesatualizadoActivity::class.java))
        a.finish()
        return true
    }

    /** confere no GitHub (no máximo a cada 15 min) e avisa se esta versão ficou velha */
    fun confere(c: Context, forca: Boolean = false, aoFicarVelha: () -> Unit) {
        val agora = System.currentTimeMillis()
        if (!forca && agora - ultimaChecagem < 15 * 60_000) return
        ultimaChecagem = agora
        val app = c.applicationContext
        thread(isDaemon = true) {
            val doArquivo = baixa("$ARQUIVO?t=$agora")?.let { numero(it) }
            val doPainel = doPainel()
            val min = if (doArquivo == null && doPainel == null) null else maxOf(doArquivo ?: 0, doPainel ?: 0)
            val ultima = baixa(ULTIMA, json = true)?.let {
                try { JSONObject(it).optString("tag_name").substringAfterLast('.').filter { ch -> ch.isDigit() }.toIntOrNull() } catch (_: Exception) { null }
            }
            val ed = p(app).edit()
            if (min != null) ed.putInt("minima", min)
            if (ultima != null) ed.putInt("ultima", ultima)
            ed.apply()
            if (velha(app)) ui.post(aoFicarVelha)
        }
    }

    /** versão mínima que o dono colocou no SB Painel (lida sem login: config/app é público para leitura) */
    private fun doPainel(): Int? {
        val chave = BuildConfig.FIREBASE_API_KEY; val projeto = BuildConfig.FIREBASE_PROJECT_ID
        if (chave.isBlank() || projeto.isBlank()) return null
        val txt = baixa("https://firestore.googleapis.com/v1/projects/$projeto/databases/(default)/documents/config/app?key=$chave") ?: return null
        return try {
            val f = JSONObject(txt).optJSONObject("fields")?.optJSONObject("versaoMinima") ?: return 0
            (f.optString("integerValue", "").toIntOrNull() ?: numero(f.optString("stringValue", "")))
        } catch (_: Exception) { null }
    }

    private fun baixa(url: String, json: Boolean = false): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "SoundBeat")
        c.setRequestProperty("Cache-Control", "no-cache")
        if (json) c.setRequestProperty("Accept", "application/vnd.github+json")
        val r = if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        c.disconnect(); r
    } catch (_: Exception) { null }
}
