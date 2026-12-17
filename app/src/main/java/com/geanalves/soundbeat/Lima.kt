package com.geanalves.soundbeat

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Visual "Lima" do SoundBeat (layout da Versão 3): fundo preto, fonte Space Grotesk, letras grandes e azul em degradê. */
object Lima {
    val BG = Color.parseColor("#0C0C0C")
    val CARD = Color.parseColor("#161616")
    val CHIP = Color.parseColor("#1C1C1A")
    val LINHA = Color.parseColor("#2E2E2A")
    val INK = Color.parseColor("#F5F5F0")
    val SOFT = Color.parseColor("#A3A39A")
    val APAGADO = Color.parseColor("#5C5C55")
    /** azul de destaque (texto, linha do campo em foco, selo) */
    val LIMA = Color.parseColor("#5AA9FF")
    /** o degradê azul dos botões e da faixa: do azul-claro ao azul forte */
    val DEGRADE = intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"))
    val ESCURO = Color.parseColor("#0C0C0C")
    val BRANCO = Color.WHITE

    fun degrade(r: Float, o: GradientDrawable.Orientation = GradientDrawable.Orientation.LEFT_RIGHT) =
        GradientDrawable(o, DEGRADE).apply { cornerRadius = r }

    val GENEROS = listOf("PISEIRO", "SERTANEJO", "FUNK", "PAGODE", "FORRÓ", "ARROCHA", "GOSPEL", "RAP", "BREGA", "ELETRÔNICA")

    fun d(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun d(c: Context, v: Float) = v * c.resources.displayMetrics.density

    // ---------------------------------------------------------------- fonte
    private val fontes = HashMap<Int, Typeface>()
    /** Space Grotesk (fica em assets/fonts); se não abrir, usa a fonte do celular */
    fun fonte(c: Context, peso: Int = 400): Typeface = fontes.getOrPut(peso) {
        val arq = when { peso >= 700 -> "SpaceGrotesk-Bold.ttf"; peso >= 500 -> "SpaceGrotesk-Medium.ttf"; else -> "SpaceGrotesk-Regular.ttf" }
        try { Typeface.createFromAsset(c.assets, "fonts/$arq") }
        catch (_: Exception) { Typeface.create("sans-serif", if (peso >= 700) Typeface.BOLD else Typeface.NORMAL) }
    }

    fun texto(c: Context, s: CharSequence, tam: Float, cor: Int = INK, peso: Int = 400) = TextView(c).apply {
        text = s; textSize = tam; setTextColor(cor); typeface = fonte(c, peso); includeFontPadding = false
    }

    /** etiqueta pequena em maiúsculas, com as letras um pouco separadas */
    fun etiqueta(c: Context, s: String, cor: Int = SOFT, tam: Float = 11f) = texto(c, s.uppercase(), tam, cor, 700).apply { letterSpacing = 0.12f }

    fun quadrado(cor: Int, r: Float, borda: Int = 0, corBorda: Int = 0) = GradientDrawable().apply {
        setColor(cor); cornerRadius = r; if (borda > 0) setStroke(borda, corBorda)
    }

    // ---------------------------------------------------------------- selo do tempo de uso
    /** "VITALÍCIO", "1 ANO", "30 DIAS", "1 DIA" ou "VENCEU": desce um a cada dia */
    fun textoSelo(dias: Int? = Conta.diasRestantes()): String = when {
        dias == null -> "VITALÍCIO"
        dias <= 0 -> "VENCEU"
        dias == 1 -> "1 DIA"
        dias == 365 -> "1 ANO"
        else -> "$dias DIAS"
    }

    val OURO = Color.parseColor("#E9BC55")
    /** "vitalício" em dourado, com o símbolo do infinito pequeno na frente */
    fun dourado(v: TextView, altura: Int) {
        val c = v.context
        v.setTextColor(OURO)
        v.paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, v.lineHeight.toFloat(), intArrayOf(Color.parseColor("#FFE9A8"), Color.parseColor("#E9BC55"), Color.parseColor("#C8922E")), null, android.graphics.Shader.TileMode.CLAMP)
        val img = c.getDrawable(R.drawable.infinito_ouro)!!.apply { setBounds(0, 0, d(c, altura) * intrinsicWidth / intrinsicHeight, d(c, altura)) }
        v.setCompoundDrawables(img, null, null, null); v.compoundDrawablePadding = d(c, 6); v.gravity = Gravity.CENTER_VERTICAL
    }

    val PRATA = Color.parseColor("#C9CDD3")
    /** letra prateada, de metal: é a cor de quem tem prazo */
    fun prateado(v: TextView) {
        v.setTextColor(PRATA)
        v.paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, v.lineHeight.toFloat(), intArrayOf(Color.WHITE, Color.parseColor("#D5D8DC"), Color.parseColor("#8F959D")), null, android.graphics.Shader.TileMode.CLAMP)
    }

    /** selo quadrado do canto de cima: mostra quanto tempo de uso a conta ainda tem, e se acerta sozinho com o app aberto */
    fun selo(c: Context): TextView = etiqueta(c, "", LIMA, 11f).apply {
        setPadding(d(c, 9), d(c, 6), d(c, 9), d(c, 6)); pintaSelo(this)
        val confere = object : Runnable { override fun run() { pintaSelo(this@apply); postDelayed(this, 60_000) } }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { removeCallbacks(confere); post(confere) }
            override fun onViewDetachedFromWindow(v: View) { removeCallbacks(confere) }
        })
    }
    fun pintaSelo(v: TextView) {
        val dias = Conta.diasRestantes(); val s = textoSelo(dias)
        v.contentDescription = "Tempo de uso: " + Conta.prazoTexto()
        if (v.text.toString() == s) return
        v.text = s; v.paint.shader = null; v.setCompoundDrawables(null, null, null, null)
        val cor = when { dias == null -> OURO; dias <= 3 -> Color.parseColor("#FF5A5A"); else -> PRATA }
        when { dias == null -> dourado(v, 9); dias <= 3 -> v.setTextColor(cor); else -> prateado(v) }
        v.background = quadrado(Color.TRANSPARENT, d(v.context, 3f), d(v.context, 1), cor)
    }

    // ---------------------------------------------------------------- faixa de gêneros correndo
    /** faixa azul em degradê, inclinada, com os gêneros passando devagar */
    class Faixa(c: Context, private val palavras: List<String> = GENEROS) : View(c) {
        private val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRANCO; typeface = fonte(c, 700); textSize = d(c, 15f); letterSpacing = 0.06f }
        private val linha = palavras.joinToString("  ✦  ", postfix = "  ✦  ")
        private val larg = tinta.measureText(linha)
        private val inicio = SystemClock.uptimeMillis()
        private val vel = d(c, 38f)   // pontos por segundo

        init { background = degrade(0f); rotation = -3f; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

        override fun onDraw(cv: Canvas) {
            if (larg <= 0f) return
            val t = (SystemClock.uptimeMillis() - inicio) / 1000f
            var x = -((t * vel) % larg)
            val y = height / 2f - (tinta.descent() + tinta.ascent()) / 2f
            while (x < width) { cv.drawText(linha, x, y, tinta); x += larg }
            if (isAttachedToWindow && windowVisibility == VISIBLE) postInvalidateOnAnimation()
        }

        override fun onWindowVisibilityChanged(v: Int) {
            super.onWindowVisibilityChanged(v)
            if (v == VISIBLE) postInvalidateOnAnimation()
        }
    }

    // ---------------------------------------------------------------- campo com linha embaixo
    /** campo com o nome em cima e só uma linha embaixo (fica azul quando está digitando) */
    fun campo(c: Context, nome: String, campo: EditText, senha: Boolean = false): LinearLayout {
        val caixa = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val rot = etiqueta(c, nome)
        caixa.addView(rot)
        val linhaCampo = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        campo.background = null
        campo.typeface = fonte(c, 500)
        campo.textSize = 18f
        campo.setTextColor(INK); campo.setHintTextColor(APAGADO)
        campo.setPadding(0, d(c, 8), d(c, 6), d(c, 10))
        linhaCampo.addView(campo, LinearLayout.LayoutParams(0, -2, 1f))
        if (senha) {
            val olho = ImageView(c).apply {
                setImageResource(R.drawable.ic_olho_fechado); imageTintList = ColorStateList.valueOf(SOFT)
                setPadding(d(c, 9), d(c, 9), d(c, 9), d(c, 9)); contentDescription = "Mostrar senha"
            }
            var mostrando = false
            olho.setOnClickListener {
                mostrando = !mostrando
                val fim = campo.selectionEnd
                campo.inputType = InputType.TYPE_CLASS_TEXT or
                    if (mostrando) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
                campo.typeface = fonte(c, 500)
                campo.setSelection(fim.coerceIn(0, campo.text.length))
                olho.setImageResource(if (mostrando) R.drawable.ic_olho else R.drawable.ic_olho_fechado)
                olho.contentDescription = if (mostrando) "Esconder senha" else "Mostrar senha"
            }
            linhaCampo.addView(olho, LinearLayout.LayoutParams(d(c, 40), d(c, 40)))
        }
        caixa.addView(linhaCampo, LinearLayout.LayoutParams(-1, -2))
        val baixo = View(c)
        caixa.addView(baixo, LinearLayout.LayoutParams(-1, d(c, 1)))
        fun pinta(foco: Boolean) {
            rot.setTextColor(if (foco) LIMA else SOFT)
            baixo.setBackgroundColor(if (foco) LIMA else LINHA)
            baixo.layoutParams = (baixo.layoutParams as LinearLayout.LayoutParams).apply { height = d(c, if (foco) 2 else 1) }
        }
        campo.setOnFocusChangeListener { _, foco -> pinta(foco) }
        caixa.setOnClickListener {
            campo.requestFocus()
            (c.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(campo, 0)
        }
        pinta(campo.hasFocus())
        return caixa
    }

    // ---------------------------------------------------------------- botão quadrado azul em degradê
    @SuppressLint("ClickableViewAccessibility")
    class Botao(c: Context, s: String, private val contorno: Boolean = false, f: () -> Unit) : FrameLayout(c) {
        private val texto = TextView(c).apply {
            text = s.uppercase(); textSize = 15f; gravity = Gravity.CENTER; letterSpacing = 0.08f
            typeface = fonte(c, 700); setTextColor(if (contorno) INK else BRANCO)
        }
        private val roda = ProgressBar(c).apply {
            visibility = GONE; isIndeterminate = true; indeterminateTintList = ColorStateList.valueOf(if (contorno) INK else BRANCO)
        }
        var carregando = false
            private set
        private var ligado = true

        init {
            pinta()
            addView(texto, LayoutParams(-1, -2, Gravity.CENTER).apply { topMargin = d(c, 17); bottomMargin = d(c, 17) })
            addView(roda, LayoutParams(d(c, 24), d(c, 24), Gravity.CENTER))
            isClickable = true; isFocusable = true; contentDescription = s
            setOnClickListener { if (!carregando && ligado) f() }
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> if (ligado) animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                }
                false
            }
        }

        private fun pinta() {
            background = when {
                contorno -> quadrado(Color.TRANSPARENT, d(context, 4f), d(context, 1), LINHA)
                ligado -> degrade(d(context, 4f))
                else -> quadrado(Color.parseColor("#2A2A27"), d(context, 4f))
            }
            if (!contorno) texto.setTextColor(if (ligado) BRANCO else APAGADO)
        }

        /** botão apagado (cinza) até ter o que precisa, como o nome da playlist */
        fun liga(sim: Boolean) { ligado = sim; isEnabled = sim; pinta() }

        fun espera(sim: Boolean) {
            carregando = sim
            texto.visibility = if (sim) INVISIBLE else VISIBLE
            roda.visibility = if (sim) VISIBLE else GONE
        }
    }
}
