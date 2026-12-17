package com.geanalves.soundbeat

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

/**
 * Equalizador do SoundBeat (grave, voz, agudo e modos prontos).
 * O som vem do YouTube escondido, então usa o equalizador geral do Android (sessão 0).
 * Alguns celulares não deixam: aí [funciona] fica false e a tela avisa.
 */
object Equalizador {
    private var eq: Equalizer? = null
    private var grave: BassBoost? = null
    var funciona = true; private set

    /** modos prontos: nome e o ajuste de cada faixa (-10 a +10), do grave pro agudo */
    val MODOS = listOf(
        "Normal" to intArrayOf(0, 0, 0, 0, 0),
        "Mais grave" to intArrayOf(7, 4, 0, 0, 0),
        "Voz" to intArrayOf(-2, 0, 5, 4, 0),
        "Festa" to intArrayOf(6, 3, -1, 3, 5),
        "Fone" to intArrayOf(3, 1, 0, 2, 4),
        "Carro" to intArrayOf(5, 3, 1, 2, 3),
    )

    val ligado get() = Store.preferencia("eq_on", 0) == 1
    fun nivel(faixa: Int) = Store.preferencia("eq_$faixa", 0)
    val modo get() = Store.preferencia("eq_modo", 0)

    private fun abre(): Equalizer? {
        eq?.let { return it }
        return try {
            Equalizer(1000, 0).also { eq = it; funciona = true }
        } catch (_: Throwable) { funciona = false; null }
    }

    /** quantas faixas o celular tem (normalmente 5) */
    fun faixas(): Int = (abre()?.numberOfBands?.toInt() ?: 5).coerceIn(1, 10)
    fun nomeFaixa(i: Int): String {
        val hz = (abre()?.getCenterFreq(i.toShort()) ?: 0) / 1000
        return when { hz <= 0 -> "Faixa ${i + 1}"; hz < 1000 -> "${hz} Hz"; else -> "${hz / 1000} kHz" }
    }

    /** aplica o que está guardado (chamar ao abrir o app) */
    fun aplica() {
        val e = abre() ?: return
        try {
            e.enabled = ligado
            if (!ligado) { grave?.enabled = false; return }
            val r = e.bandLevelRange   // em milibéis, ex.: -1500..1500
            val max = minOf(-r[0].toInt(), r[1].toInt()).coerceAtLeast(300)
            for (i in 0 until faixas()) e.setBandLevel(i.toShort(), (nivel(i) * max / 10).toShort())
            try {
                val g = grave ?: BassBoost(1000, 0).also { grave = it }
                val forca = (nivel(0).coerceAtLeast(0) * 100).toShort()
                g.enabled = forca > 0; if (g.strengthSupported) g.setStrength(forca)
            } catch (_: Throwable) {}
        } catch (_: Throwable) { funciona = false }
    }

    fun liga(sim: Boolean) { Store.guardaPreferencia("eq_on", if (sim) 1 else 0); aplica() }
    fun muda(faixa: Int, v: Int) { Store.guardaPreferencia("eq_$faixa", v.coerceIn(-10, 10)); Store.guardaPreferencia("eq_modo", -1); aplica() }
    fun usaModo(i: Int) {
        val m = MODOS[i].second
        for (f in 0 until faixas()) {
            // celular com mais ou menos de 5 faixas: espalha os 5 ajustes
            val k = if (faixas() <= 1) 0 else f * (m.size - 1) / (faixas() - 1)
            Store.guardaPreferencia("eq_$f", m[k])
        }
        Store.guardaPreferencia("eq_modo", i); Store.guardaPreferencia("eq_on", 1); aplica()
    }
}
