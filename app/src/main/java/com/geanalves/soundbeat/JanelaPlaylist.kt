package com.geanalves.soundbeat

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * Janela de criar playlist (layout da prévia "Roxo de hoje", com azul em degradê):
 * capa com as iniciais do nome, cor da capa, nome com contador e "já colocar a música que está tocando".
 */
class JanelaPlaylist(
    private val a: Activity,
    private val raiz: FrameLayout,
    /** música que já vai junto (veio do "Pôr na playlist" ou é a que está tocando) */
    private val musica: Yt.Found?,
    /** a música veio do "Pôr na playlist": o botão já começa ligado */
    private val escolhida: Boolean,
    private val criou: (nome: String) -> Unit,
    private val adicionarMusicas: (nome: String) -> Unit,
    private val fechou: () -> Unit,
) {
    companion object {
        val CORES = listOf(
            Triple("Azul", "#38BDF8", "#1D4ED8"), Triple("Ciano", "#22D3EE", "#0E7490"), Triple("Anil", "#818CF8", "#3730A3"),
            Triple("Rosa", "#F472B6", "#9D174D"), Triple("Laranja", "#FB923C", "#9A3412"), Triple("Verde", "#4ADE80", "#166534"))
        private const val MAX = 40

        fun iniciais(nome: String): String {
            val p = nome.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when { p.isEmpty() -> "+"; p.size == 1 -> p[0].take(2).uppercase(); else -> (p[0].take(1) + p[1].take(1)).uppercase() }
        }

        /** capa com degradê e as iniciais (usada também na Biblioteca para playlist vazia) */
        fun capa(c: Context, nome: String, cor: Int, raio: Float, tamLetra: Float): FrameLayout = FrameLayout(c).apply {
            val k = CORES[cor.coerceIn(0, CORES.size - 1)]
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(k.second), Color.parseColor(k.third))).apply { cornerRadius = raio }
            addView(TextView(c).apply {
                text = iniciais(nome); textSize = tamLetra; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                typeface = Lima.fonte(c, 700); setShadowLayer(Lima.d(c, 6f), 0f, Lima.d(c, 2f), Color.argb(90, 0, 0, 0))
            }, FrameLayout.LayoutParams(-1, -1))
        }
    }

    private val INK = Color.parseColor("#F1F5FF")
    private val SOFT = Color.parseColor("#94A3B8")
    private val CAMPO = Color.parseColor("#121A2E")
    private val BORDA = Color.parseColor("#24375E")
    private val AZUL = Color.parseColor("#5AA9FF")
    private val VERDE = Color.parseColor("#86EFAC")
    private val DEG = intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"))

    private fun d(v: Int) = Lima.d(a, v)
    private fun df(v: Float) = Lima.d(a, v)
    private fun txt(s: CharSequence, tam: Float, cor: Int = INK, peso: Int = 400) = Lima.texto(a, s, tam, cor, peso)
    private fun redondo(cor: Int, r: Float, borda: Int = 0, corBorda: Int = 0) = Lima.quadrado(cor, r, borda, corBorda)
    private fun pilula(deg: Boolean) = if (deg) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, DEG).apply { cornerRadius = df(99f) }
        else redondo(Color.parseColor("#1F2638"), df(99f))

    private val fundo = FrameLayout(a)
    private val folha = LinearLayout(a)
    private var nome = ""
    private var cor = 0
    private var junto = musica != null
    private var feita = false

    val view: View get() = fundo

    fun mostra() {
        fundo.setBackgroundColor(Color.argb(160, 0, 0, 0))
        fundo.isClickable = true
        fundo.contentDescription = "Fechar a janela"
        fundo.setOnClickListener { fecha() }
        folha.orientation = LinearLayout.VERTICAL
        folha.isClickable = true
        folha.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#172443"), Color.parseColor("#0F1424"))).apply { cornerRadius = df(28f); setStroke(d(1), BORDA) }
        folha.setPadding(d(20), d(10), d(20), d(18))
        val sv = ScrollView(a).apply { isVerticalScrollBarEnabled = false; isFillViewport = false }
        sv.addView(folha)
        fundo.addView(sv, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { leftMargin = d(8); rightMargin = d(8); bottomMargin = d(8) })
        raiz.addView(fundo, FrameLayout.LayoutParams(-1, -1))
        montaForm()
        // sobe de baixo
        sv.translationY = df(500f); fundo.alpha = 0f
        fundo.animate().alpha(1f).setDuration(160).start()
        sv.animate().translationY(0f).setDuration(260).setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
    }

    private var fechando = false
    fun fecha() {
        if (fechando) return
        fechando = true
        esconde()
        fundo.animate().alpha(0f).setDuration(180).withEndAction { raiz.removeView(fundo) }.start()
        fechou()
    }

    private fun esconde() {
        (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(fundo.windowToken, 0)
    }

    private fun alca() = View(a).apply { background = redondo(Color.parseColor("#33415C"), df(99f)) }

    // ---------------------------------------------------------------- formulário
    private fun montaForm() {
        folha.removeAllViews()
        folha.addView(alca(), LinearLayout.LayoutParams(d(44), d(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = d(16) })

        // título e o X
        val topo = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        tt.addView(txt("Criar playlist", 22f, INK, 700))
        tt.addView(txt("Dê um nome e escolha a cor da capa", 13f, SOFT).apply { setPadding(0, d(4), 0, 0) })
        topo.addView(tt, LinearLayout.LayoutParams(0, -2, 1f))
        topo.addView(txt("✕", 18f, SOFT).apply {
            gravity = Gravity.CENTER; background = redondo(Color.parseColor("#1F2638"), df(99f)); contentDescription = "Fechar"
            isClickable = true; setOnClickListener { fecha() }
        }, LinearLayout.LayoutParams(d(38), d(38)))
        folha.addView(topo, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(18) })

        // capa ao vivo + nome como vai ficar
        val linhaCapa = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val caixaCapa = FrameLayout(a).apply { elevation = df(10f) }
        if (android.os.Build.VERSION.SDK_INT >= 28) { caixaCapa.outlineSpotShadowColor = Color.parseColor("#3B82F6"); caixaCapa.outlineAmbientShadowColor = Color.parseColor("#3B82F6") }
        fun poeCapa() { caixaCapa.removeAllViews(); caixaCapa.addView(capa(a, nome, cor, df(20f), 36f), FrameLayout.LayoutParams(-1, -1)) }
        poeCapa()
        linhaCapa.addView(caixaCapa, LinearLayout.LayoutParams(d(104), d(104)))
        val info = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), 0, 0, 0) }
        val prevNome = txt("", 18f, INK, 700).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        val prevInfo = txt("", 13f, SOFT).apply { setPadding(0, d(6), 0, 0) }
        info.addView(prevNome); info.addView(prevInfo)
        linhaCapa.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        folha.addView(linhaCapa, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(20) })

        // campo do nome com contador
        val caixa = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(16), d(4), d(14), d(4)) }
        val campo = EditText(a).apply {
            hint = "Nome da playlist"; setHintTextColor(Color.parseColor("#5B6B85")); setTextColor(INK); textSize = 16f
            typeface = Lima.fonte(a, 500); background = null; isSingleLine = true; setPadding(0, d(14), d(8), d(14))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(MAX)); setText(nome)
        }
        val conta = txt("0/$MAX", 12f, SOFT)
        caixa.addView(campo, LinearLayout.LayoutParams(0, -2, 1f)); caixa.addView(conta)
        folha.addView(caixa, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(20) })

        // cores da capa
        folha.addView(Lima.etiqueta(a, "Cor da capa", SOFT, 11f), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(10) })
        val cores = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val bolas = ArrayList<FrameLayout>()
        fun pintaBolas() {
            bolas.forEachIndexed { i, b ->
                b.foreground = if (i == cor) redondo(Color.TRANSPARENT, df(99f), d(3), Color.WHITE) else null
                b.scaleX = if (i == cor) 1.08f else 1f; b.scaleY = b.scaleX
            }
        }
        CORES.forEachIndexed { i, k ->
            val b = FrameLayout(a).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(k.second), Color.parseColor(k.third))).apply { shape = GradientDrawable.OVAL }
                contentDescription = "Cor ${k.first}"; isClickable = true
                setOnClickListener { cor = i; pintaBolas(); poeCapa() }
            }
            bolas += b
            cores.addView(b, LinearLayout.LayoutParams(d(38), d(38)).apply { if (i > 0) leftMargin = d(12) })
        }
        pintaBolas()
        folha.addView(cores, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(18) })

        // já colocar a música
        if (musica != null) {
            val linha = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = redondo(CAMPO, df(16f)); setPadding(d(14), d(10), d(10), d(10))
            }
            val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            tx.addView(txt(if (escolhida) "Já colocar esta música" else "Já colocar a música que está tocando", 14f, INK, 500))
            tx.addView(txt(musica.musica, 12f, SOFT).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, d(3), 0, 0) })
            linha.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
            val sw = Switch(a).apply {
                isChecked = junto
                val est = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                thumbTintList = ColorStateList(est, intArrayOf(Color.WHITE, Color.parseColor("#94A3B8")))
                trackTintList = ColorStateList(est, intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#334155")))
                setOnCheckedChangeListener { _, v -> junto = v; atualiza() }
            }
            linha.addView(sw)
            linha.setOnClickListener { sw.toggle() }
            folha.addView(linha, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(18) })
        }

        // botões
        val bts = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val cancela = txt("Cancelar", 15f, INK, 700).apply {
            gravity = Gravity.CENTER; background = pilula(false); setPadding(0, d(15), 0, d(15)); isClickable = true; setOnClickListener { fecha() }
        }
        val cria = txt("Criar playlist", 15f, Color.WHITE, 700).apply { gravity = Gravity.CENTER; setPadding(0, d(15), 0, d(15)); isClickable = true }
        bts.addView(cancela, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(10) })
        bts.addView(cria, LinearLayout.LayoutParams(0, -2, 1.4f))
        folha.addView(bts, LinearLayout.LayoutParams(-1, -2))

        fun atualizaTudo() {
            val tem = nome.isNotBlank()
            prevNome.text = if (tem) nome.trim() else "Minha playlist"
            prevNome.setTextColor(if (tem) INK else Color.parseColor("#5B6B85"))
            val n = if (musica != null && junto) 1 else 0
            prevInfo.text = (if (n == 1) "1 música" else "Nenhuma música ainda") + " · Só você vê"
            conta.text = "${nome.length}/$MAX"
            caixa.background = redondo(CAMPO, df(16f), d(if (tem || campo.hasFocus()) 2 else 1), if (tem || campo.hasFocus()) AZUL else BORDA)
            cria.background = if (tem) pilula(true) else redondo(Color.parseColor("#1F2638"), df(99f))
            cria.setTextColor(if (tem) Color.WHITE else Color.parseColor("#5B6B85"))
            cria.isEnabled = tem
            poeCapa()
        }
        atualizaCb = { atualizaTudo() }
        campo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { nome = s?.toString() ?: ""; atualizaTudo() }
        })
        campo.setOnFocusChangeListener { _, _ -> atualizaTudo() }
        campo.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { cria.performClick(); true } else false }
        cria.setOnClickListener { tentaCriar(campo) }
        atualizaTudo()
        campo.postDelayed({ if (!feita) { campo.requestFocus(); (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(campo, 0) } }, 300)
    }

    private var atualizaCb: (() -> Unit)? = null
    private fun atualiza() { atualizaCb?.invoke() }

    private fun tentaCriar(campo: EditText) {
        val n = nome.trim()
        if (n.isEmpty()) return
        if (!Store.criaPlaylist(n)) { campo.error = "Já existe uma playlist com esse nome"; return }
        Store.poeCor(n, cor)
        if (musica != null && junto) Store.poeNaPlaylist(n, musica)
        feita = true
        esconde()
        criou(n)
        montaPronto(n)
    }

    // ---------------------------------------------------------------- deu certo
    private fun montaPronto(n: String) {
        folha.removeAllViews()
        folha.addView(alca(), LinearLayout.LayoutParams(d(44), d(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = d(22) })
        val c = capa(a, n, cor, df(24f), 44f)
        val caixa = FrameLayout(a)
        caixa.addView(c, FrameLayout.LayoutParams(d(132), d(132), Gravity.CENTER))
        // selo de "certo" no canto da capa
        caixa.addView(txt("✓", 18f, Color.parseColor("#0F1424"), 700).apply {
            gravity = Gravity.CENTER; background = redondo(VERDE, df(99f), d(3), Color.parseColor("#0F1424"))
        }, FrameLayout.LayoutParams(d(36), d(36), Gravity.CENTER).apply { leftMargin = d(60); topMargin = d(60) })
        folha.addView(caixa, LinearLayout.LayoutParams(-1, d(150)).apply { bottomMargin = d(14) })
        c.scaleX = 0.6f; c.scaleY = 0.6f; c.alpha = 0f
        c.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(1.6f)).start()

        folha.addView(txt("Playlist criada", 14f, VERDE, 700).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(6) })
        folha.addView(txt(n, 22f, INK, 700).apply { gravity = Gravity.CENTER; maxLines = 2 }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(6) })
        val q = Store.musicasDa(n).size
        folha.addView(txt((if (q == 1) "1 música" else if (q == 0) "Nenhuma música ainda" else "$q músicas") + " · Só você vê", 13f, SOFT).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(22) })

        folha.addView(txt("Adicionar músicas", 15f, Color.WHITE, 700).apply {
            gravity = Gravity.CENTER; background = pilula(true); setPadding(0, d(15), 0, d(15)); isClickable = true
            setOnClickListener { fecha(); adicionarMusicas(n) }
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(10) })
        folha.addView(txt("Agora não", 15f, INK, 700).apply {
            gravity = Gravity.CENTER; background = pilula(false); setPadding(0, d(15), 0, d(15)); isClickable = true
            setOnClickListener { fecha() }
        }, LinearLayout.LayoutParams(-1, -2))
    }
}
