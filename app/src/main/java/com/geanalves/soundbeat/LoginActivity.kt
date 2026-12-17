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

/** Tela de entrar / criar conta, no layout Lima (preto com azul em degradê). Não precisa de chave: criou, entrou */
class LoginActivity : Activity() {
    private val BG = Lima.BG
    private val INK = Lima.INK
    private val SOFT = Lima.SOFT
    private val ACC = Lima.LIMA

    private enum class Modo { ENTRAR, CRIAR, BLOQUEADA, VENCIDA }
    private var modo = Modo.ENTRAR
    private var ocupado = false
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var col: LinearLayout
    // o que a pessoa já digitou continua lá quando troca entre Entrar e Criar conta
    private var emailDigitado = ""
    private var nomeDigitado = ""

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Versao.barra(this)) return
        Conta.init(this)
        window.statusBarColor = BG; window.navigationBarColor = BG
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(26), d(22), d(26), d(36)) }
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isFillViewport = true; isVerticalScrollBarEnabled = false }
        sv.addView(col, android.view.ViewGroup.LayoutParams(-1, -2))
        setContentView(sv)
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
    private fun txt(s: CharSequence, size: Float = 14f, color: Int = INK, bold: Boolean = false) =
        Lima.texto(this, s, size, color, if (bold) 700 else 400)
    private fun lp(w: Int, h: Int, baixo: Int = 0) = LinearLayout.LayoutParams(w, h).apply { bottomMargin = d(baixo) }
    private fun toque(v: View, f: () -> Unit) { v.isClickable = true; v.setOnClickListener { if (!ocupado) f() } }

    private fun campo(dica: String, tipo: Int, valor: String = "", acao: Int = EditorInfo.IME_ACTION_NEXT) = EditText(this).apply {
        hint = dica; isSingleLine = true; inputType = tipo; imeOptions = acao; setText(valor)
    }

    private fun botao(s: String, f: () -> Unit) = Lima.Botao(this, s) { if (!ocupado) f() }.also { botaoAtual = it }
    private fun link(s: String, f: () -> Unit) = Lima.etiqueta(this, s, ACC, 13f).apply { gravity = Gravity.CENTER; setPadding(d(8), d(12), d(8), d(12)); toque(this, f) }

    private var aviso: Neon.Aviso? = null
    private var botaoAtual: Lima.Botao? = null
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

    /** título enorme em 3 linhas; a última fica azul */
    private fun manchete(linhas: List<String>): TextView {
        val sb = android.text.SpannableStringBuilder()
        linhas.forEachIndexed { i, l ->
            if (i > 0) sb.append("\n")
            val ini = sb.length; sb.append(l.uppercase())
            if (i == linhas.size - 1) sb.setSpan(android.text.style.ForegroundColorSpan(ACC), ini, sb.length, 0)
        }
        return txt(sb, 54f, INK, true).apply { setLineSpacing(0f, 0.92f); letterSpacing = -0.02f }
    }

    // ================================================================ telas
    private fun monta() {
        col.removeAllViews(); botaoAtual = null
        // topo: nome do app e o quadradinho azul
        val topo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(View(this).apply { background = Lima.degrade(d(2).toFloat(), android.graphics.drawable.GradientDrawable.Orientation.TL_BR) }, lp(d(14), d(14)))
        topo.addView(Lima.etiqueta(this, "SoundBeat", INK, 14f).apply { setPadding(d(10), 0, 0, 0) })
        col.addView(topo, lp(-1, -2, 30))

        val (titulo, sub) = when (modo) {
            Modo.ENTRAR -> listOf("Ouça", "sem", "parar.") to "Entre com seu e-mail e senha do SoundBeat."
            Modo.CRIAR -> listOf("Crie", "sua", "conta.") to "É grátis: coloca seu nome, seu e-mail e uma senha e já pode ouvir."
            Modo.BLOQUEADA -> listOf("Conta", "parada.") to "A conta ${Conta.email} foi desativada. Fala com o dono do SoundBeat."
            Modo.VENCIDA -> listOf("Acesso", "venceu.") to
                "O acesso da conta ${Conta.email} venceu em ${Conta.data(Conta.vence)}. Fala com o dono do SoundBeat para liberar de novo."
        }
        col.addView(manchete(titulo), lp(-1, -2, 14))
        col.addView(txt(sub, 15f, SOFT).apply { setLineSpacing(0f, 1.15f) }, lp(-1, -2, 22))

        // faixa de gêneros correndo, de ponta a ponta da tela
        col.addView(Lima.Faixa(this), lp(-1, d(40), 30).apply { leftMargin = -d(40); rightMargin = -d(40) })

        var nome: EditText? = null; var email: EditText? = null; var senha: EditText? = null; var senha2: EditText? = null
        val tipoEmail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val tipoSenha = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        when (modo) {
            Modo.ENTRAR -> {
                email = campo("voce@email.com", tipoEmail, emailDigitado); col.addView(Lima.campo(this, "E-mail", email), lp(-1, -2, 18))
                senha = campo("Sua senha", tipoSenha, acao = EditorInfo.IME_ACTION_DONE); col.addView(Lima.campo(this, "Senha", senha, senha = true), lp(-1, -2, 4))
            }
            Modo.CRIAR -> {
                nome = campo("Como você quer ser chamado", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, nomeDigitado).apply {
                    filters = arrayOf(android.text.InputFilter.LengthFilter(20))
                }
                col.addView(Lima.campo(this, "Seu nome", nome), lp(-1, -2, 18))
                email = campo("voce@email.com", tipoEmail, emailDigitado); col.addView(Lima.campo(this, "E-mail", email), lp(-1, -2, 18))
                senha = campo("Mínimo 6", tipoSenha); col.addView(Lima.campo(this, "Senha", senha, senha = true), lp(-1, -2, 18))
                senha2 = campo("Repita a senha", tipoSenha, acao = EditorInfo.IME_ACTION_DONE); col.addView(Lima.campo(this, "Repita a senha", senha2, senha = true), lp(-1, -2, 4))
            }
            Modo.VENCIDA, Modo.BLOQUEADA -> {}
        }

        aviso = Neon.Aviso(this)
        col.addView(aviso, lp(-1, -2, 14).apply { topMargin = d(12) })

        fun guarda() { email?.let { emailDigitado = it.text.toString().trim() }; nome?.let { nomeDigitado = it.text.toString().trim() } }

        val acaoPrincipal: () -> Unit = when (modo) {
            Modo.ENTRAR -> fun() {
                guarda()
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString()
                if (e.isEmpty() || s.isEmpty()) { erro("Coloca o e-mail e a senha."); return }
                trabalha({ Conta.entrar(e, s) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else confereConta() }
            }
            Modo.CRIAR -> fun() {
                guarda()
                val n = nome!!.text.toString().trim().take(20)
                val e = email!!.text.toString().trim(); val s = senha!!.text.toString()
                when {
                    n.isEmpty() -> { erro("Coloca seu nome."); return }
                    e.isEmpty() -> { erro("Coloca o e-mail."); return }
                    s.length < 6 -> { erro("A senha precisa ter pelo menos 6 letras ou números."); return }
                    s != senha2!!.text.toString() -> { erro("As duas senhas não estão iguais."); return }
                }
                trabalha({ Conta.criar(e, s) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else { Store.nome = n; confereConta() } }
            }
            Modo.VENCIDA, Modo.BLOQUEADA -> fun() { confereConta() }
        }
        (senha2 ?: senha)?.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE && !ocupado) { acaoPrincipal(); true } else false }

        col.addView(botao(when (modo) {
            Modo.ENTRAR -> "Entrar  →"; Modo.CRIAR -> "Criar conta  →"; Modo.BLOQUEADA, Modo.VENCIDA -> "Conferir de novo"
        }, acaoPrincipal), lp(-1, -2, 12).apply { topMargin = d(4) })

        when (modo) {
            Modo.ENTRAR -> {
                col.addView(link("Esqueci a senha") {
                    guarda()
                    val e = email!!.text.toString().trim()
                    if (e.isEmpty()) { erro("Coloca o seu e-mail primeiro e toca de novo em Esqueci a senha."); return@link }
                    trabalha({ Conta.esqueciSenha(e) ?: "" }) { r -> if (r.isNotEmpty()) erro(r) else info("Mandamos um e-mail para $e com o link para trocar a senha.") }
                }, lp(-1, -2))
                col.addView(View(this).apply { setBackgroundColor(Lima.LINHA) }, lp(-1, d(1)).apply { topMargin = d(12); bottomMargin = d(6) })
                col.addView(txt("Ainda não tem conta?", 14f, SOFT).apply { gravity = Gravity.CENTER }, lp(-1, -2).apply { topMargin = d(10) })
                col.addView(link("Criar conta grátis") { guarda(); modo = Modo.CRIAR; monta() }, lp(-1, -2))
            }
            Modo.CRIAR -> col.addView(link("Já tenho conta: entrar") { guarda(); modo = Modo.ENTRAR; monta() }, lp(-1, -2))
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
