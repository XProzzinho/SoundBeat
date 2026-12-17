package com.geanalves.soundbeat

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Guarda curtidas, playlists e artistas seguidos na conta (Firebase), em contas/{uid}/dados/biblioteca.
 * Trocou de celular ou reinstalou: é só entrar na mesma conta que tudo volta.
 * Envia alguns segundos depois de cada mudança; ao abrir o app, junta o que tem na nuvem com o do celular.
 */
object Nuvem {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile var ultimaVez = 0L; private set
    var aoBaixar: (() -> Unit)? = null
    private val envio = Runnable { thread { envia() } }

    fun agenda() { if (!Conta.ligado || !Conta.logado) return; ui.removeCallbacks(envio); ui.postDelayed(envio, 4000) }

    private fun caminho() = "contas/${Conta.uid}/dados/biblioteca"

    @Synchronized private fun envia(): Boolean {
        val json = Store.exporta().toString()
        val cod = Conta.gravaDoc(caminho(), JSONObject().put("json", Conta.s2(json)).put("versao", Conta.n2(System.currentTimeMillis())))
        if (cod == 200) ultimaVez = System.currentTimeMillis()
        return cod == 200
    }

    /** ao abrir o app: baixa, junta e manda de volta o resultado. Devolve mensagem para mostrar (ou null) */
    fun sincroniza(): String? {
        if (!Conta.ligado || !Conta.logado) return null
        val (cod, doc) = Conta.leDoc(caminho())
        when (cod) {
            200 -> {
                val txt = Conta.texto(doc, "json")
                if (txt.isNotBlank()) {
                    val antes = Store.exporta().toString()
                    try { Store.junta(JSONObject(txt)) } catch (_: Exception) {}
                    if (Store.exporta().toString() != antes) ui.post { aoBaixar?.invoke() }
                }
                envia()
            }
            404 -> envia()      // primeira vez: sobe o que tem no celular
            403 -> return "A nuvem ainda não está ligada (falta colar as regras novas no Firebase)."
        }
        return null
    }
}
