package com.geanalves.soundbeat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/** Tela de entrar / criar conta / usar a chave de uso, no visual neon do SoundBeat */
class LoginActivity : Activity() {
    private val BG = Color.parseColor("#121212")
    private val CARD = Color.parseColor("#1E1E24")
    private val INK = Color.parseColor("#F1F5FF")
    private val SOFT = Color.parseColor("#B3B3B3")
    private val ACC = Color.parseColor("#C084FC")
    private val ROXO = Color.parseColor("#6D28D9")
    private val AZUL = Color.parseColor("#2563EB")
    private val ERRO = Color.parseColor("#FB7185")

    private enum class Modo { ENTRAR, CRIAR, CHAVE, BLOQUEADA, VENCIDA }
    private var modo = Modo.ENTRAR
    private var ocupado = false
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var col: LinearLayout
    // o que a pessoa já digitou continua lá quando troca entre Entrar e Criar conta
    private var emailDigitado = ""
    private var chaveDigitada = ""

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Versao.barra(this)) return
        Conta.init(this)
        window.statusBarColor = BG; window.navigationBarColor = Color.parseColor("#0A0A0A")
        val sv = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#1A0B33"), BG, BG))
        }
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(d(26), d(40), d(26), d(30)) }
        sv.addView(col)
        setContentView(sv)
        modo = when {
            !Conta.logado -> Modo.ENTRAR
            intent.getBooleanExtra("bloqueada", false) -> Modo.BLOQUEADA
            Conta.vencida() -> Modo.VENCIDA
            else -> Modo.CHAVE
        }
        monta()
    }

    // ================================================================ peças
    private fun txt(s: CharSequence, size: Float = 14f, color: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun redondo(cor: Int, r: Int, borda: Int = 0, corBorda: Int = 0) = GradientDrawable().apply {
        setColor(cor); cornerRadius = d(r).toFloat(); if (borda > 0) setStroke(d(borda), corBorda)
    }
    private fun lp(w: Int, h: Int, baixo: Int = 0) = LinearLayout.LayoutParams(w, h).apply { bottomMargin = d(baixo) }
    private fun toque(v: View, f: () -> Unit) { v.isClickable = true; v.setOnClickListener { if (!ocupado) f() } }

    private fun campo(dica: String, tipo: Int, valor: String = "", acao: Int = EditorInfo.IME_ACTION_NEXT) = EditText(this).apply {
        hint = dica; setHintTextColor(Color.parseColor("#6B7280")); setTextColor(INK); textSize = 16f
        isSingleLine = true; inputType = tipo; imeOptions = acao; setText(valor)
        background = redondo(CARD, 14, 1, Color.parseColor("#3B2A5C")); setPadding(d(16), d(15), d(16), d(15))
        setOnFocusChangeListener { v, foco -> v.background = redondo(CARD, 14, if (foco) 2 else 1, if (foco) ACC else Color.parseColor("#3B2A5C")) }
    }

    private fun botao(s: String, f: () -> Unit) = TextView(this).apply {
        text = s; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ROXO, AZUL)).apply { cornerRadius = d(99).toFloat() }
        setPadding(0, d(15), 0, d(15)); elevation = d(6).toFloat()
        toque(this, f)
    }
    private fun link(s: String, f: () -> Unit) = txt(s, 14f, ACC, true).apply { gravity = Gravity.CENTER; setPadding(d(8), d(10), d(8), d(10)); toque(this, f) }

    private var msg: TextView? = null
    private var roda: ProgressBar? = null
    private fun erro(s: String?) { msg?.apply { text = s ?: ""; setTextColor(ERRO); visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE } }
    private fun info(s: String) { msg?.apply { text = s; setTextColor(Color.parseColor("#86EFAC")); visibility = View.VISIBLE } }

    private fun esconde() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(col.windowToken, 0)
    }

    /** roda f fora da tela e depois chama pronto com o resultado */
    private fun <T> trabalha(f: () -> T, pronto: (T) -> Unit) {
        ocupado = true; erro(null); roda?.visibility = View.VISIBLE; esconde()
        thread { val r = f(); ui.post { ocupado = false; roda?.visibility = View.GONE; if (!isFinishing) pronto(r) } }
    }

    // ================================================================ telas
    private fun monta() {
        col.removeAllViews()
        col.addView(ImageView(this).apply { setImageResource(R.drawable.logo_soundbeat) }, lp(d(150), d(150), 6))
        val (titulo, sub) = when (modo) {
            Modo.ENTRAR -> "Entrar" to "Use seu e-mail e senha do SoundBeat"
            Modo.CRIAR -> "Criar conta" to "Você precisa de uma chave de uso para criar a conta"
            Modo.CHAVE -> "Chave de uso" to "Sua conta ${Conta.email} ainda não tem uma chave. Coloca a chave que você recebeu."
            Modo.BLOQUEADA -> "Conta bloqueada" to "A conta ${Conta.email} foi desativada. Fala com quem te deu a chave."
            Modo.VENCIDA -> "Seu acesso venceu" to
                "O acesso da conta ${Conta.email} venceu em ${Conta.data(Conta.vence)}. Coloca uma chave nova para continuar ouvindo."
        }
        col.addView(txt(titulo, 26f, INK, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, 4))
        col.addView(txt(sub, 14f, SOFT).apply { gravity = Gravity.CENTER }, lp(-1, -2, 24))

        var email: EditText? = null; var senha: EditText? = null; var senha2: EditText? = null; var chave: EditText? = null
        val tipoEmail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val tipoSenha = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val tipoChave = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

        fun novaChave(acao: Int) = campo("Chave de uso (ex.: SB-AB12-CD34-EF56)", tipoChave, chaveDigitada, acao).apply {
            filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(40))
        }

        when (modo) {
            Modo.ENTRAR -> {
                email = campo("E-mail", tipoEmail, emailDigitado); col.addView(email, lp(-1, -2, 12))
                senha = campo("Senha", tipoSenha, acao = EditorInfo.IME_ACTION_DONE); col.addView(senha, lp(-1, -2, 4))
            }
            Modo.CRIAR -> {
                email = campo("E-mail", tipoEmail, emailDigitado); col.addView(email, lp(-1, -2, 12))
                senha = campo("Senha (mínimo 6)", tipoSenha); col.addView(senha, lp(-1, -2, 12))
                senha2 = campo("Repita a senha", tipoSenha); col.addView(senha2, lp(-1, -2, 12))
                chave = novaChave(EditorInfo.IME_ACTION_DONE); col.addView(chave, lp(-1, -2, 4))
            }
            Modo.CHAVE, Modo.VENCIDA -> { chave = novaChave(EditorInfo.IME_ACTION_DONE); col.addView(chave, lp(-1, -2, 4)) }
            Modo.BLOQUEADA -> {}
        }

        msg = txt("", 13f, ERRO).apply { gravity = Gravity.CENTER; visibility = View.GONE; setPadding(0, d(8), 0, 0) }
        col.addView(msg, lp(-1, -2, 8))
        roda = ProgressBar(this).apply { visibility = View.GONE; indeterminateTintList = android.content.res.ColorStateList.valueOf(ACC) }
        col.addView(roda, lp(d(36), d(36), 8))

        fun guarda() { email?.let { emailDigitado = it.text.toString().trim() }; chave?.let { chaveDigitada = it.text.toString() } }

        val acaoPrincipal: () -> Unit = when (modo) {
            Modo.ENTRAR -> fun() {
                guarda()
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString()
                if (e.isEmpty() || s.isEmpty()) { erro("Coloca o e-mail e a senha."); return }
                trabalha({ Conta.entrar(e, s) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else confereConta() }
            }
            Modo.CRIAR -> fun() {
                guarda()
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString(); val c = chave!!.text.toString()
                when {
                    e.isEmpty() -> { erro("Coloca o e-mail."); return }
                    s.length < 6 -> { erro("A senha precisa ter pelo menos 6 letras ou números."); return }
                    s != senha2!!.text.toString() -> { erro("As duas senhas não estão iguais."); return }
                    Conta.normaliza(c).length < 4 -> { erro("Coloca a chave de uso que você recebeu."); return }
                }
                trabalha({
                    Conta.criar(e, s)?.let { return@trabalha "criar:$it" }
                    Conta.usarChave(c)?.let { "chave:$it" } ?: ""
                }) { r ->
                    when {
                        r.isEmpty() -> abreApp()
                        r.startsWith("criar:") -> erro(r.removePrefix("criar:"))
                        // a conta foi criada mas a chave não deu: fica na tela da chave
                        else -> { modo = Modo.CHAVE; monta(); erro(r.removePrefix("chave:")) }
                    }
                }
            }
            Modo.CHAVE -> fun() {
                guarda()
                val c = chave!!.text.toString()
                if (Conta.normaliza(c).length < 4) { erro("Coloca a chave de uso que você recebeu."); return }
                trabalha({ Conta.usarChave(c) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else abreApp() }
            }
            Modo.VENCIDA -> fun() {
                guarda()
                val c = chave!!.text.toString()
                if (Conta.normaliza(c).length < 4) { erro("Coloca a chave nova que você recebeu."); return }
                trabalha({ Conta.usarChave(c, renovar = true) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else { chaveDigitada = ""; abreApp() } }
            }
            Modo.BLOQUEADA -> fun() { confereConta() }
        }
        (chave ?: senha)?.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE && !ocupado) { acaoPrincipal(); true } else false }

        col.addView(botao(when (modo) {
            Modo.ENTRAR -> "Entrar"; Modo.CRIAR -> "Criar conta"; Modo.CHAVE -> "Usar chave"; Modo.BLOQUEADA -> "Tentar de novo"
            Modo.VENCIDA -> "Renovar com a chave"
        }, acaoPrincipal), lp(-1, -2, 14))

        when (modo) {
            Modo.ENTRAR -> {
                col.addView(link("Esqueci a senha") {
                    guarda()
                    val e = email!!.text.toString().trim()
                    if (e.isEmpty()) { erro("Coloca o seu e-mail primeiro e toca de novo em Esqueci a senha."); return@link }
                    trabalha({ Conta.esqueciSenha(e) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else info("Mandamos um e-mail para $e com o link para trocar a senha.") }
                }, lp(-1, -2))
                col.addView(txt("Ainda não tem conta?", 13f, SOFT).apply { gravity = Gravity.CENTER }, lp(-1, -2).apply { topMargin = d(18) })
                col.addView(link("Criar conta com chave de uso") { guarda(); modo = Modo.CRIAR; monta() }, lp(-1, -2))
            }
            Modo.CRIAR -> col.addView(link("Já tenho conta: Entrar") { guarda(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
            Modo.CHAVE, Modo.BLOQUEADA -> col.addView(link("Sair e entrar com outra conta") { Conta.sair(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
            Modo.VENCIDA -> {
                // quem renovou pelo app de chaves só precisa conferir de novo
                col.addView(link("Já renovaram meu acesso: conferir") { confereConta() }, lp(-1, -2))
                col.addView(link("Sair e entrar com outra conta") { Conta.sair(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // a tela de login também procura versão nova (para quem ainda não entrou)
        Updater.check(this, autoDownload = true)
        Versao.confere(this) { if (!isFinishing) Versao.barra(this) }
    }

    /** depois de entrar: vê se a conta já tem chave */
    private fun confereConta() {
        trabalha({ Conta.verifica() }) { e ->
            when (e) {
                Conta.Estado.LIBERADA -> abreApp()
                Conta.Estado.SEM_CHAVE -> { modo = if (Conta.logado) Modo.CHAVE else Modo.ENTRAR; monta() }
                Conta.Estado.BLOQUEADA -> { modo = Modo.BLOQUEADA; monta() }
                Conta.Estado.VENCIDA -> {
                    if (modo == Modo.VENCIDA) { monta(); erro("O acesso continua vencido. Coloca uma chave nova.") }
                    else { modo = Modo.VENCIDA; monta() }
                }
                Conta.Estado.SEM_INTERNET -> erro("Sem internet. Confere a conexão e tenta de novo.")
                Conta.Estado.BANCO_FECHADO -> erro(Conta.BANCO_FECHADO)
            }
        }
    }

    private fun abreApp() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (modo == Modo.CRIAR) { modo = Modo.ENTRAR; monta() } else moveTaskToBack(true)
    }
}
