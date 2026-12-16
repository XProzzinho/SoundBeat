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

/** Tela de entrar / criar conta, no visual neon do SoundBeat. Não precisa de chave: criou, entrou */
class LoginActivity : Activity() {
    private val BG = Color.parseColor("#121212")
    private val CARD = Color.parseColor("#1E1E24")
    private val INK = Color.parseColor("#F1F5FF")
    private val SOFT = Color.parseColor("#B3B3B3")
    private val ACC = Color.parseColor("#C084FC")
    private val ROXO = Color.parseColor("#6D28D9")
    private val AZUL = Color.parseColor("#2563EB")
    private val ERRO = Color.parseColor("#FB7185")

    private enum class Modo { ENTRAR, CRIAR, BLOQUEADA, VENCIDA }
    private var modo = Modo.ENTRAR
    private var ocupado = false
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var col: LinearLayout
    // o que a pessoa já digitou continua lá quando troca entre Entrar e Criar conta
    private var emailDigitado = ""

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Versao.barra(this)) return
        Conta.init(this)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(26), d(32), d(26), d(40)) }
        // fundo roxo até embaixo, ondas neon no pé e o conteúdo no meio da tela
        setContentView(Neon.tela(this, col))
        modo = when {
            !Conta.logado -> Modo.ENTRAR
            intent.getBooleanExtra("bloqueada", false) -> Modo.BLOQUEADA
            Conta.vencida() -> Modo.VENCIDA
            else -> Modo.ENTRAR
        }
        monta()
        // já entrou antes mas a conta ainda não foi conferida: confere sozinho
        if (Conta.logado && modo == Modo.ENTRAR) confereConta()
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

    private fun botao(s: String, f: () -> Unit) = Neon.Botao(this, s) { if (!ocupado) f() }.also { botaoAtual = it }
    private fun link(s: String, f: () -> Unit) = txt(s, 14f, ACC, true).apply { gravity = Gravity.CENTER; setPadding(d(8), d(10), d(8), d(10)); toque(this, f) }

    private var aviso: Neon.Aviso? = null
    private var botaoAtual: Neon.Botao? = null
    private fun erro(s: String?) { aviso?.apply { if (s.isNullOrBlank()) some() else erro(s) } }
    private fun info(s: String) { aviso?.ok(s) }

    private fun esconde() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(col.windowToken, 0)
    }

    /** roda f fora da tela e depois chama pronto com o resultado */
    private fun <T> trabalha(f: () -> T, pronto: (T) -> Unit) {
        ocupado = true; erro(null); botaoAtual?.espera(true); esconde()
        thread { val r = f(); ui.post { ocupado = false; botaoAtual?.espera(false); if (!isFinishing) pronto(r) } }
    }

    // ================================================================ telas
    private fun monta() {
        col.removeAllViews(); botaoAtual = null
        col.addView(ImageView(this).apply { setImageResource(R.drawable.logo_soundbeat) }, lp(d(150), d(150), 6))
        val (titulo, sub) = when (modo) {
            Modo.ENTRAR -> "Entrar" to "Use seu e-mail e senha do SoundBeat"
            Modo.CRIAR -> "Criar conta" to "É grátis: coloca seu e-mail e uma senha e já pode ouvir"
            Modo.BLOQUEADA -> "Conta bloqueada" to "A conta ${Conta.email} foi desativada. Fala com o dono do SoundBeat."
            Modo.VENCIDA -> "Seu acesso venceu" to
                "O acesso da conta ${Conta.email} venceu em ${Conta.data(Conta.vence)}. Fala com o dono do SoundBeat para liberar de novo."
        }
        col.addView(txt(titulo, 26f, INK, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, 4))
        col.addView(txt(sub, 14f, SOFT).apply { gravity = Gravity.CENTER }, lp(-1, -2, 24))

        var email: EditText? = null; var senha: EditText? = null; var senha2: EditText? = null
        val tipoEmail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val tipoSenha = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        when (modo) {
            Modo.ENTRAR -> {
                email = campo("E-mail", tipoEmail, emailDigitado); col.addView(Neon.caixa(this, email, R.drawable.ic_email), lp(-1, -2, 12))
                senha = campo("Senha", tipoSenha, acao = EditorInfo.IME_ACTION_DONE); col.addView(Neon.caixa(this, senha, R.drawable.ic_lock, senha = true), lp(-1, -2, 4))
            }
            Modo.CRIAR -> {
                email = campo("E-mail", tipoEmail, emailDigitado); col.addView(Neon.caixa(this, email, R.drawable.ic_email), lp(-1, -2, 12))
                senha = campo("Senha (mínimo 6)", tipoSenha); col.addView(Neon.caixa(this, senha, R.drawable.ic_lock, senha = true), lp(-1, -2, 12))
                senha2 = campo("Repita a senha", tipoSenha, acao = EditorInfo.IME_ACTION_DONE); col.addView(Neon.caixa(this, senha2, R.drawable.ic_lock, senha = true), lp(-1, -2, 4))
            }
            Modo.VENCIDA, Modo.BLOQUEADA -> {}
        }

        aviso = Neon.Aviso(this)
        col.addView(aviso, lp(-1, -2, 14).apply { topMargin = d(10) })

        fun guarda() { email?.let { emailDigitado = it.text.toString().trim() } }

        val acaoPrincipal: () -> Unit = when (modo) {
            Modo.ENTRAR -> fun() {
                guarda()
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString()
                if (e.isEmpty() || s.isEmpty()) { erro("Coloca o e-mail e a senha."); return }
                trabalha({ Conta.entrar(e, s) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else confereConta() }
            }
            Modo.CRIAR -> fun() {
                guarda()
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString()
                when {
                    e.isEmpty() -> { erro("Coloca o e-mail."); return }
                    s.length < 6 -> { erro("A senha precisa ter pelo menos 6 letras ou números."); return }
                    s != senha2!!.text.toString() -> { erro("As duas senhas não estão iguais."); return }
                }
                trabalha({ Conta.criar(e, s) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else confereConta() }
            }
            Modo.VENCIDA, Modo.BLOQUEADA -> fun() { confereConta() }
        }
        (senha2 ?: senha)?.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE && !ocupado) { acaoPrincipal(); true } else false }

        col.addView(botao(when (modo) {
            Modo.ENTRAR -> "Entrar"; Modo.CRIAR -> "Criar conta e entrar"; Modo.BLOQUEADA, Modo.VENCIDA -> "Conferir de novo"
        }, acaoPrincipal), lp(-1, -2, 16).apply { topMargin = d(4) })

        when (modo) {
            Modo.ENTRAR -> {
                col.addView(link("Esqueci a senha") {
                    guarda()
                    val e = email!!.text.toString().trim()
                    if (e.isEmpty()) { erro("Coloca o seu e-mail primeiro e toca de novo em Esqueci a senha."); return@link }
                    trabalha({ Conta.esqueciSenha(e) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else info("Mandamos um e-mail para $e com o link para trocar a senha.") }
                }, lp(-1, -2))
                col.addView(txt("Ainda não tem conta?", 13f, SOFT).apply { gravity = Gravity.CENTER }, lp(-1, -2).apply { topMargin = d(18) })
                col.addView(link("Criar conta grátis") { guarda(); modo = Modo.CRIAR; monta() }, lp(-1, -2))
            }
            Modo.CRIAR -> col.addView(link("Já tenho conta: Entrar") { guarda(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
            Modo.BLOQUEADA, Modo.VENCIDA -> col.addView(link("Sair e entrar com outra conta") { Conta.sair(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
        }
    }

    override fun onResume() {
        super.onResume()
        // a tela de login também procura versão nova (para quem ainda não entrou)
        Updater.check(this, autoDownload = true)
        Versao.confere(this) { if (!isFinishing) Versao.barra(this) }
    }

    /** depois de entrar ou criar: confere a conta (conta nova é criada liberada) */
    private fun confereConta() {
        trabalha({ Conta.verifica() }) { e ->
            when (e) {
                Conta.Estado.LIBERADA -> abreApp()
                Conta.Estado.SAIU -> { modo = Modo.ENTRAR; monta() }
                Conta.Estado.BLOQUEADA -> { modo = Modo.BLOQUEADA; monta() }
                Conta.Estado.VENCIDA -> {
                    if (modo == Modo.VENCIDA) { monta(); erro("O acesso continua vencido. Fala com o dono do SoundBeat.") }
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
