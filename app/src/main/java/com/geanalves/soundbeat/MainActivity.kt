package com.geanalves.soundbeat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : Activity() {
    // ---------------------------------------------------------------- cores (neon)
    private val BG = Color.parseColor("#0C0C0C")
    private val CARD = Color.parseColor("#161616")
    private val CHIP = Color.parseColor("#1C1C1A")
    private val INK = Color.parseColor("#F5F5F0")
    private val SOFT = Color.parseColor("#A3A39A")
    private val ACC = Lima.LIMA
    // azuis da barra de baixo (os mesmos do ícone novo)
    private val NAV_AZUL1 = Color.parseColor("#0B1A4A")
    private val NAV_AZUL2 = Color.parseColor("#1440A8")
    private val NAV_AZUL3 = Color.parseColor("#1D4ED8")
    private val NAV_APAGADO = Color.parseColor("#A9C2F2")
    private val ROXO = Color.parseColor("#3B82F6")
    private val AZUL = Color.parseColor("#1D4ED8")
    private val GENEROS = listOf(
        Triple("Piseiro", "#F97316", "#7C2D12"), Triple("Sertanejo", "#EC4899", "#4C0519"), Triple("Funk", "#22D3EE", "#164E63"),
        Triple("Pagode", "#A3E635", "#365314"), Triple("Forró", "#818CF8", "#1E1B4B"), Triple("Arrocha", "#FACC15", "#713F12"),
        Triple("Gospel", "#38BDF8", "#0C4A6E"), Triple("Rap", "#F43F5E", "#4C0519"), Triple("Eletrônica", "#2DD4BF", "#134E4A"),
        Triple("Brega", "#FB7185", "#881337"), Triple("Reggae", "#4ADE80", "#14532D"), Triple("Rock", "#94A3B8", "#1E293B"))

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var pages: FrameLayout
    private val telas = arrayOfNulls<View>(5)
    private var aba = 0
    private val pilha = ArrayList<View>()       // telas abertas por cima (playlist)
    private lateinit var nav: LinearLayout
    private lateinit var mini: LinearLayout
    private lateinit var miniCapa: ImageView
    private lateinit var miniTit: TextView
    private lateinit var miniSub: TextView
    private lateinit var miniPlay: ImageView
    private lateinit var miniDisp: ImageView
    private lateinit var miniBar: View
    private lateinit var miniCurte: ImageView
    private var miniCorId = ""
    private var player: View? = null
    private val ouvinte: () -> Unit = { atualizaTudo() }

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun d(v: Float) = v * resources.displayMetrics.density

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        // versão velha demais: só mostra "Aplicativo desatualizado"
        if (Versao.barra(this)) return
        // sem conta liberada (login), vai pra tela de entrar
        Conta.init(this)
        if (!Conta.liberado()) { startActivity(Intent(this, LoginActivity::class.java)); finish(); return }
        montou = true
        Store.init(this); Fila.init(this)
        window.statusBarColor = BG; window.navigationBarColor = NAV_AZUL2
        root = FrameLayout(this).apply { setBackgroundColor(BG) }
        Celular.prende(root)
        pages = FrameLayout(this)
        root.addView(pages, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = d(66) })
        montaMini(); montaNav()
        setContentView(root)
        mostraAba(0)
        Fila.ouvintes += ouvinte
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        ui.post(relogio)
        // online e tempo de uso para o painel do dono
        Conta.ligaSinal()
        // playlists e curtidas na nuvem (volta tudo se trocar de celular)
        Nuvem.aoBaixar = { seguro { if (aba == 2 && pilha.isEmpty()) mostraAba(2); aviso("Suas playlists e curtidas foram recuperadas da sua conta") } }
        thread { try { Nuvem.sincroniza() } catch (_: Exception) {} }
        try { Equalizador.aplica() } catch (_: Throwable) {}
        Widget.atualiza(this)
    }

    // ================================================================ AVISO DO DONO
    private var ultimaChecagemAviso = 0L
    /** o dono escreveu um aviso no SB Painel: mostra uma vez */
    private fun checaAviso() {
        if (!Conta.ligado || !Conta.logado || System.currentTimeMillis() - ultimaChecagemAviso < 10 * 60_000L) return
        ultimaChecagemAviso = System.currentTimeMillis()
        thread {
            val (cod, doc) = Conta.leDoc("avisos/geral")
            if (cod != 200) return@thread
            val texto = Conta.texto(doc, "texto").trim(); val versao = Conta.numero(doc, "versao")
            if (texto.isEmpty() || versao <= Store.ultimoAviso) return@thread
            ui.post { seguro { mostraAviso(texto, versao) } }
        }
    }
    private fun mostraAviso(texto: String, versao: Long) {
        if (isFinishing) return
        val fundo = FrameLayout(this).apply { setBackgroundColor(Color.argb(170, 0, 0, 0)); isClickable = true }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(22), d(22), d(22), d(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0B1A4A"), Color.parseColor("#1440A8"))).apply { cornerRadius = d(20).toFloat() }
        }
        card.addView(Lima.etiqueta(this, "Aviso do SoundBeat", Color.parseColor("#9CC8FF"), 12f))
        card.addView(txt(texto, 17f, Color.WHITE, true, 12).apply { setPadding(0, d(12), 0, d(18)); setLineSpacing(0f, 1.15f) })
        card.addView(txt("Entendi", 15f, Color.parseColor("#1440A8"), true).apply {
            gravity = Gravity.CENTER; background = redondo(Color.WHITE, 99); setPadding(0, d(12), 0, d(12))
            toque(this) { Store.ultimoAviso = versao; root.removeView(fundo) }
        }, lp(-1, -2))
        fundo.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { leftMargin = d(26); rightMargin = d(26) })
        root.addView(fundo, FrameLayout.LayoutParams(-1, -1))
    }

    private var montou = false

    override fun onResume() {
        super.onResume()
        Versao.confere(this) {
            if (isFinishing) return@confere
            if (Fila.tocando) Fila.alterna()   // para a música
            Versao.barra(this)
        }
        Conta.aberto = true
        checaConta()
        checaAviso()
        Updater.listener = { seguro { avisoAtualizacao() } }
        Updater.continuaDepoisDaPermissao(this)
        Updater.check(this, autoDownload = true)
        seguro { avisoAtualizacao() }
        atualizaTudo()
        ui.postDelayed({ if (!isFinishing) Guarda.renova() }, 4000)
    }
    override fun onPause() { super.onPause(); Conta.aberto = false; Updater.listener = null }
    override fun onDestroy() { if (isFinishing) { Minhas.aoMudar = null; Minhas.aoAcabar = null }; if (montou) { Fila.ouvintes -= ouvinte; ui.removeCallbacks(relogio) }; super.onDestroy() }

    /** de vez em quando confere se a conta continua ativa (sem internet, deixa usar) */
    private fun checaConta() {
        // o prazo que o dono colocou acabou (confere até sem internet)
        if (Conta.vencida()) { vaiProLogin(); return }
        if (!Conta.precisaChecar()) return
        thread {
            val e = Conta.verifica()
            if (e == Conta.Estado.SAIU || e == Conta.Estado.BLOQUEADA || e == Conta.Estado.VENCIDA)
                ui.post { vaiProLogin(e == Conta.Estado.BLOQUEADA) }
            // o dono pode ter mudado o prazo: o contador lá de cima acerta na hora
            else ui.post { root.findViewWithTag<TextView>("seloUso")?.let { Lima.pintaSelo(it) } }
        }
    }
    private fun vaiProLogin(bloqueada: Boolean = false) {
        if (isFinishing) return
        if (Fila.tocando) Fila.alterna()   // para a música
        startActivity(Intent(this, LoginActivity::class.java).putExtra("bloqueada", bloqueada)); finish()
    }

    override fun onKeyDown(code: Int, e: android.view.KeyEvent?): Boolean {
        if (Fila.naTv && Tv.ligado && (code == android.view.KeyEvent.KEYCODE_VOLUME_UP || code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)) {
            Tv.volume(if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP) 5 else -5)
            aviso(if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP) "🔊 Volume da TV +" else "🔉 Volume da TV −")
            return true
        }
        return super.onKeyDown(code, e)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            janelaPl != null -> janelaPl?.fecha()
            gaveta != null -> { root.removeView(gaveta); gaveta = null }
            letraView != null -> fechaLetra()
            player != null -> fechaPlayer()
            pilha.isNotEmpty() -> fechaTela()
            aba == 4 -> mostraAba(3)   // Minhas músicas volta pra tela SoundBeat, de onde abriu
            aba != 0 -> mostraAba(0)
            else -> moveTaskToBack(true)   // continua tocando
        }
    }

    // ================================================================ peças de tela
    private fun txt(s: CharSequence, size: Float = 14f, color: Int = INK, bold: Boolean = false, linhas: Int = 1) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = Lima.fonte(this@MainActivity, if (bold) 700 else 400)
        maxLines = linhas; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true
    }
    private fun redondo(cor: Int, r: Int, borda: Int = 0, corBorda: Int = 0) = GradientDrawable().apply {
        setColor(cor); cornerRadius = d(r).toFloat(); if (borda > 0) setStroke(d(borda), corBorda)
    }
    private fun degrade(a: Int, b: Int, r: Int, o: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR) =
        GradientDrawable(o, intArrayOf(a, b)).apply { cornerRadius = d(r).toFloat() }
    private fun arredonda(v: View, r: Int) {
        v.outlineProvider = object : ViewOutlineProvider() { override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, d(r).toFloat()) } }
        v.clipToOutline = true
    }
    private fun capaView(url: String?, r: Int, fundo: Int = CHIP): ImageView = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP; background = redondo(fundo, r); arredonda(this, r); Img.carrega(this, url)
    }
    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)
    private fun toque(v: View, f: () -> Unit) { v.isClickable = true; v.setOnClickListener { f() } }
    private fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

    /** quadrado colorido com o nome (capa dos mixes) */
    /** ícone das Músicas curtidas (coração azul com fone) sobre fundo azul escuro */
    private fun iconeCurtidas(raio: Int, margem: Int) = FrameLayout(this).apply {
        background = degrade(Color.parseColor("#0B1A4A"), Color.parseColor("#020617"), raio)
        arredonda(this, raio)
        addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.curtidas_icone); scaleType = ImageView.ScaleType.FIT_CENTER },
            FrameLayout.LayoutParams(-1, -1).apply { setMargins(d(margem), d(margem), d(margem), d(margem)) })
    }

    private fun abreCurtidas() = abreLista("Músicas curtidas", null, Store.curtidas(), Triple("Curtidas", "#3B82F6", "#1D4ED8"), icone = true)

    private fun blocoCor(nome: String, c1: String, c2: String, r: Int, tam: Float = 15f) = FrameLayout(this).apply {
        background = degrade(Color.parseColor(c1), Color.parseColor(c2), r)
        addView(txt(nome, tam, Color.WHITE, true).apply { gravity = Gravity.CENTER; setShadowLayer(d(4f), 0f, d(1f), Color.argb(120, 0, 0, 0)) },
            FrameLayout.LayoutParams(-1, -1))
    }

    // ================================================================ navegação
    private val NAV = listOf(
        Triple(R.drawable.nav_inicio, "Início", false), Triple(R.drawable.nav_buscar, "Buscar", false),
        Triple(R.drawable.nav_biblioteca, "Biblioteca", false), Triple(R.drawable.nav_logo, "SoundBeat", false))

    private fun montaNav() {
        // barra de baixo em azul degradê, igual ao ícone (céu azul)
        nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(NAV_AZUL1, NAV_AZUL2, NAV_AZUL3)); gravity = Gravity.CENTER_VERTICAL }
        NAV.forEachIndexed { i, (ic, nome, colorido) ->
            val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; tag = i }
            b.addView(ImageView(this).apply { setImageResource(ic); tag = "ic" }, lp(d(if (colorido) 30 else 24), d(if (colorido) 30 else 24)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            b.addView(txt(nome.uppercase(), 9.5f, NAV_APAGADO, true).apply { letterSpacing = 0.06f; gravity = Gravity.CENTER; setPadding(0, d(if (colorido) 1 else 4), 0, 0) })
            toque(b) {
                while (pilha.isNotEmpty()) fechaTela(); mostraAba(i)
            }
            nav.addView(b, LinearLayout.LayoutParams(0, -1, 1f))
        }
        root.addView(nav, FrameLayout.LayoutParams(-1, d(66), Gravity.BOTTOM))
    }

    private fun mostraAba(i: Int) {
        aba = i
        if (i != 1 || telas[i] == null) telas[i] = when (i) { 0 -> telaInicio(); 1 -> telaBuscar(); 2 -> telaBiblioteca(); 3 -> telaSoundBeat(); else -> telaMinhas() }
        pages.removeAllViews(); pages.addView(telas[i], FrameLayout.LayoutParams(-1, -1))
        for (k in 0 until nav.childCount) {
            val b = nav.getChildAt(k) as LinearLayout
            val on = k == i
            (b.getChildAt(0) as ImageView).apply { if (NAV[k].third) alpha = if (on) 1f else 0.75f else { setColorFilter(if (on) Color.WHITE else NAV_APAGADO); alpha = 1f } }
            (b.getChildAt(1) as TextView).setTextColor(if (on) Color.WHITE else NAV_APAGADO)
        }
    }

    // ================================================================ CRIAR / PLAYLISTS
    /** janela nova de criar playlist (sobe de baixo, com capa, cor e nome) */
    private var janelaPl: JanelaPlaylist? = null
    private fun criaPlaylist(primeira: Yt.Found?) {
        if (janelaPl != null) return
        val musica = primeira ?: Fila.atual
        janelaPl = JanelaPlaylist(this, root, musica, primeira != null,
            criou = { n -> if (aba == 2 && pilha.isEmpty()) mostraAba(2) },
            adicionarMusicas = { n ->
                while (pilha.isNotEmpty()) fechaTela()
                if (aba != 2) mostraAba(2)
                abrePlaylist(n); abreAdicionar(n)
            },
            fechou = { janelaPl = null }).also { it.mostra() }
    }

    private fun escolhePlaylist(f: Yt.Found) {
        val pls = Store.playlists()
        val ops = (listOf("＋  Nova playlist") + pls.map { "♪  $it" }).toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Pôr na playlist").setItems(ops) { _, w ->
            if (w == 0) criaPlaylist(f) else { val n = pls[w - 1]; aviso(if (Store.poeNaPlaylist(n, f)) "Foi pra “$n”" else "Já está em “$n”") }
        }.show()
    }

    private fun abrePlaylist(n: String, anima: Boolean = true) {
        val l = Store.musicasDa(n)
        val k = JanelaPlaylist.CORES[Store.corDa(n).coerceIn(0, JanelaPlaylist.CORES.size - 1)]
        abreLista(n, null, l, Triple(n, k.second, k.third), playlist = n, anima = anima)
    }

    // ================================================================ ADICIONAR MÚSICAS NA PLAYLIST
    /** busca no YouTube e põe na playlist com um toque no ＋ (vira ✓; tocar no ✓ tira de novo) */
    private fun abreAdicionar(n: String) {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG); setPadding(d(16), d(12), d(16), 0); tag = "pl+:$n" }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(txt("‹", 34f, INK).apply { setPadding(d(4), 0, d(14), d(4)); toque(this) { fechaTela() } })
        val tt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tt.addView(txt("Adicionar músicas", 20f, INK, true)); tt.addView(txt("na playlist “$n”", 13f, SOFT))
        top.addView(tt, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(txt("Pronto", 14f, Color.WHITE, true).apply { background = Lima.degrade(d(99).toFloat()); setPadding(d(16), d(9), d(16), d(9)); toque(this) { fechaTela() } })
        col.addView(top)
        val campo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(CARD, 12, 1, Color.parseColor("#2B3A5C")); setPadding(d(12), 0, d(8), 0) }
        campo.addView(txt("⌕", 22f, ACC))
        val et = EditText(this).apply {
            hint = "Buscar música ou artista"; setHintTextColor(SOFT); setTextColor(INK)
            background = null; textSize = 16f; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH; setPadding(d(8), d(12), d(4), d(12))
        }
        campo.addView(et, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(campo, lp(-1, -2).apply { topMargin = d(14) })
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val corpo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, d(6), 0, d(100)) }
        sv.addView(corpo)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        fun linha(f: Yt.Found): View {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
            r.addView(capaView(f.capa, 6), lp(d(52), d(52)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(8), 0) }
            t.addView(txt(f.musica, 15f, INK, true)); t.addView(txt(listOf(f.artista, if (f.durMs > 0) fmt(f.durMs) else "").filter { it.isNotBlank() }.joinToString(" · "), 12f, SOFT))
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            val bt = txt("", 20f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
            fun pinta() {
                val tem = Store.musicasDa(n).any { it.id == f.id }
                bt.text = if (tem) "✓" else "＋"
                bt.background = if (tem) Lima.degrade(d(99).toFloat()) else redondo(Color.TRANSPARENT, 99, 2, Color.parseColor("#5A6B8C"))
            }
            pinta()
            r.addView(bt, lp(d(38), d(38)))
            val acao = {
                if (Store.musicasDa(n).any { it.id == f.id }) { Store.tiraDaPlaylist(n, f.id); aviso("Tirada de “$n”") }
                else { Store.poeNaPlaylist(n, f); aviso("Adicionada em “$n”") }
                pinta()
            }
            toque(bt, acao); toque(r, acao)
            return r
        }
        fun sugestoes() {
            corpo.removeAllViews()
            val ja = Store.musicasDa(n).map { it.id }.toSet()
            val sug = (Store.recentes() + Store.curtidas()).distinctBy { it.id }.filter { it.id !in ja }.let { l -> Minhas.lista().filter { it.id !in ja } + l.filter { !it.local } }.take(40)
            if (sug.isEmpty()) {
                corpo.addView(txt("Busque uma música ou artista ali em cima e toque no ＋ pra pôr na playlist.", 14f, SOFT, linhas = 4).apply { setPadding(0, d(18), 0, 0) })
                return
            }
            corpo.addView(titulo("Sugestões pra você"))
            sug.forEach { corpo.addView(linha(it)) }
        }
        var seq = 0
        fun busca() {
            val q = et.text.toString().trim(); if (q.isEmpty()) { sugestoes(); return }
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0)
            val my = ++seq
            corpo.removeAllViews(); corpo.addView(txt("Procurando “$q”…", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) })
            thread {
                val p = try { Yt.busca(q) } catch (_: Exception) { null }
                ui.post {
                    if (my != seq) return@post
                    corpo.removeAllViews()
                    when {
                        p == null -> corpo.addView(txt("Sem internet. Tenta de novo.", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) })
                        p.list.isEmpty() -> corpo.addView(txt("Nada encontrado pra “$q”.", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) })
                        else -> p.list.forEach { corpo.addView(linha(it)) }
                    }
                }
            }
        }
        et.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { busca(); true } else false }
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}
            override fun afterTextChanged(a: Editable?) { if (a.isNullOrBlank()) { seq++; sugestoes() } }
        })
        sugestoes()
        abreTela(col)
        et.requestFocus()
    }

    // ================================================================ SOUNDBEAT (logo)
    private fun telaSoundBeat(): View {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(18), d(16), d(110)) }
        sv.addView(col)

        // ---- topo: logo pequeno + versão
        val topo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(ImageView(this).apply { setImageResource(R.drawable.nav_logo); setColorFilter(ACC) }, lp(d(26), d(26)))
        topo.addView(Lima.etiqueta(this, "SoundBeat", INK, 13f).apply { setPadding(d(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        topo.addView(Lima.etiqueta(this, "v$v", SOFT, 11f))
        col.addView(topo)

        // ---- cartão do perfil, em azul degradê
        val perfil = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(18), d(18), d(18), d(16))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0B1A4A"), Color.parseColor("#1440A8"), Color.parseColor("#38BDF8"))).apply { cornerRadius = d(22).toFloat() }
        }
        val pl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        pl.addView(avatar(60) { abrePerfil() }, lp(d(60), d(60)))
        val pt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(6), 0) }
        pt.addView(txt(Store.nome.ifBlank { "Sem nome" }, 21f, Color.WHITE, true))
        if (Conta.ligado && Conta.email.isNotBlank()) pt.addView(txt(Conta.email, 13f, Color.parseColor("#C7D7FA")))
        pl.addView(pt, LinearLayout.LayoutParams(0, -2, 1f))
        pl.addView(txt("✎", 18f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = redondo(Color.argb(45, 255, 255, 255), 99); toque(this) { perguntaNome() } }, lp(d(40), d(40)))
        perfil.addView(pl)
        if (Conta.ligado) perfil.addView(txt(if (Conta.diasRestantes() == null) "Acesso vitalício" else "⏳  " + Conta.prazoTexto(), 12f, Color.WHITE, true).apply {
            val sempre = Conta.diasRestantes() == null
            if (sempre) Lima.dourado(this, 10) else Lima.prateado(this)
            background = redondo(Color.argb(150, 6, 10, 24), 99); setPadding(d(12), d(6), d(12), d(6))
        }, lp(-2, -2).apply { topMargin = d(14) })
        col.addView(perfil, lp(-1, -2).apply { topMargin = d(14) })

        // ---- números
        val r7 = Store.resumo(7)
        val nums = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun numero(valor: String, nome: String, f: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = redondo(CARD, 16); setPadding(d(12), d(12), d(12), d(12))
            addView(txt(valor, 19f, INK, true)); addView(txt(nome, 11f, SOFT).apply { setPadding(0, d(2), 0, 0) })
            toque(this, f)
        }
        nums.addView(numero(when { r7.minutos < 60 -> "${r7.minutos} min"; r7.minutos % 60 == 0 -> "${r7.minutos / 60} h"; else -> "${r7.minutos / 60}h${"%02d".format(r7.minutos % 60)}" }, "ouvidos em 7 dias") { abreRetrospectiva() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(8) })
        nums.addView(numero("${Store.playlists().size}", "playlists") { mostraAba(2) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(8) })
        nums.addView(numero("${Store.curtidas().size}", "curtidas") { abreCurtidas() }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(nums, lp(-1, -2).apply { topMargin = d(10) })

        // ---- grupos de opções (linhas com ícone, como nos ajustes do celular)
        fun grupo(titulo: String): LinearLayout {
            col.addView(Lima.etiqueta(this, titulo, SOFT, 11f).apply { setPadding(d(6), d(24), 0, d(8)) })
            val g = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CARD, 18); setPadding(d(14), d(4), d(14), d(4)) }
            col.addView(g, lp(-1, -2)); return g
        }
        /** ícone desenhado (os ícones azuis do SoundBeat) */
        fun icone(res: Int) = ImageView(this).apply { setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER }
        fun iconeTexto(simbolo: String, c1: String, c2: String) = txt(simbolo, 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(c1), Color.parseColor(c2))).apply { cornerRadius = d(11).toFloat() }
        }
        fun linha(g: LinearLayout, ic: View, titulo: String, sub: String, direita: View? = null, corTitulo: Int = INK, f: (() -> Unit)?) {
            if (g.childCount > 0) g.addView(View(this).apply { setBackgroundColor(LINHA_SUAVE) }, lp(-1, d(1)).apply { leftMargin = d(52) })
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(12), 0, d(12)) }
            r.addView(ic, lp(d(42), d(42)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(8), 0) }
            t.addView(txt(titulo, 15f, corTitulo, true))
            if (sub.isNotBlank()) t.addView(txt(sub, 12f, SOFT, linhas = 2).apply { setPadding(0, d(2), 0, 0) })
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(direita ?: txt("›", 22f, Color.parseColor("#5C5C55")).apply { setPadding(d(6), 0, d(2), d(2)) })
            if (f != null) toque(r, f)
            g.addView(r)
        }
        fun chave(ligada: Boolean): View = FrameLayout(this).apply {
            background = if (ligada) Lima.degrade(d(99).toFloat()) else redondo(Color.parseColor("#2E2E2A"), 99)
            addView(View(this@MainActivity).apply { background = redondo(Color.WHITE, 99) },
                FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER_VERTICAL or if (ligada) Gravity.END else Gravity.START).apply { leftMargin = d(3); rightMargin = d(3) })
            layoutParams = LinearLayout.LayoutParams(d(46), d(28))
        }
        fun pilulaTexto(s: String) = txt(s, 12f, ACC, true).apply { background = redondo(Color.parseColor("#11223D"), 99); setPadding(d(10), d(5), d(10), d(5)) }

        // tocar
        val gTocar = grupo("Tocar")
        linha(gTocar, icone(R.drawable.sbi_tv), if (Fila.naTv) "Tocando no BeatTV" else "Tocar no BeatTV",
            if (Fila.naTv) textoTv().removePrefix("BeatTV: ") else "Manda as músicas pras TVs (precisa do BeatPlay)",
            pilulaTexto(if (Fila.naTv) "Trocar" else "Ligar")) { escolheOnde() }
        linha(gTocar, icone(R.drawable.sbi_infinito), "Continuar tocando sozinho",
            if (Store.continuarSozinho) "Quando a lista acaba, toca músicas parecidas" else "Para quando a lista acaba",
            chave(Store.continuarSozinho)) { Store.continuarSozinho = !Store.continuarSozinho; mostraAba(3) }

        // seu som
        val gSom = grupo("Seu som")
        linha(gSom, icone(R.drawable.sbi_ondas), "Equalizador",
            if (Equalizador.ligado) "Ligado · " + (Equalizador.MODOS.getOrNull(Equalizador.modo)?.first ?: "Do seu jeito") else "Grave, voz e modos Festa, Fone e Carro") { abreEqualizador() }
        linha(gSom, icone(R.drawable.sbi_estrela), "Sua retrospectiva",
            if (r7.minutos > 0) "Você ouviu ${tempoTxt(r7.minutos)} nesta semana" else "O que você mais ouviu na semana, no mês e no ano") { abreRetrospectiva() }

        // suas músicas
        val gMus = grupo("Suas músicas")
        linha(gMus, icone(R.drawable.sbi_criar), "Criar playlist", "${Store.playlists().size} criadas · ${Store.curtidas().size} curtidas") { criaPlaylist(null) }
        // Minhas músicas saiu da barra de baixo e fica aqui
        linha(gMus, iconeTexto("♪", "#3B82F6", "#1D4ED8"), "Minhas músicas", "As músicas do seu celular, tocam sem internet") { mostraAba(4) }
        linha(gMus, icone(R.drawable.sbi_receber), "Recebeu uma playlist?", "Coloque o código que te mandaram") { importaPlaylist() }
        if (Conta.ligado && Conta.logado) linha(gMus, icone(R.drawable.sbi_nuvem), "Salvo na sua conta",
            if (Nuvem.ultimaVez > 0) "Salvo hoje às " + java.text.SimpleDateFormat("HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date(Nuvem.ultimaVez)) + " · toque pra salvar agora"
            else "Playlists e curtidas voltam se trocar de celular",
            pilulaTexto("Salvar")) { aviso("Salvando…"); thread { val m = Nuvem.sincroniza(); ui.post { seguro { aviso(m ?: "Tudo salvo na sua conta"); if (aba == 3) mostraAba(3) } } } }

        // app e conta
        val gApp = grupo("App e conta")
        linha(gApp, icone(R.drawable.sbi_atualizar), "Atualização", "Versão $v", pilulaTexto("Procurar")) {
            escondeuUpdate = 0; aviso("Procurando versão nova…"); Updater.check(this, force = true, autoDownload = true)
        }
        linha(gApp, icone(R.drawable.sbi_nome), "Seu nome", Store.nome.ifBlank { "Não colocado" }) { perguntaNome() }
        if (Conta.ligado) linha(gApp, icone(R.drawable.sbi_ajuda), "Sair da conta", Conta.email.ifBlank { "Entrar com outra conta" }, null, Color.parseColor("#FB7185")) {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Sair da conta?")
                .setMessage("Para voltar, é só entrar com o mesmo e-mail e senha. Suas playlists ficam salvas na conta.")
                .setPositiveButton("Sair") { _, _ -> Conta.sair(); vaiProLogin() }.setNegativeButton("Cancelar", null).show()
        }

        col.addView(txt("SoundBeat · sua música no celular e no BeatTV", 12f, Color.parseColor("#5C5C55")).apply { gravity = Gravity.CENTER; setPadding(0, d(26), 0, 0) }, lp(-1, -2))
        return sv
    }
    private val LINHA_SUAVE = Color.parseColor("#22221F")

    private fun abreTela(v: View, anima: Boolean = true) {
        pilha += v
        pages.addView(v, FrameLayout.LayoutParams(-1, -1))
        if (!anima) return
        v.translationX = d(40).toFloat(); v.alpha = 0f
        v.animate().translationX(0f).alpha(1f).setDuration(200).start()
    }
    private fun fechaTela() {
        val v = pilha.removeAt(pilha.size - 1); pages.removeView(v)
        // saiu de "Adicionar músicas": mostra a playlist de novo já com as músicas novas
        val t = v.tag as? String
        if (t != null && t.startsWith("pl+:")) {
            val n = t.removePrefix("pl+:")
            if (pilha.isNotEmpty() && pilha.last().tag == "pl:$n") { pages.removeView(pilha.removeAt(pilha.size - 1)); abrePlaylist(n, anima = false) }
        }
        if (pilha.isEmpty() && aba == 2) mostraAba(2)
    }

    // ================================================================ INÍCIO
    private fun saudacao(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val s = when (h) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
        return if (Store.nome.isBlank()) s else "$s, ${Store.nome}"
    }

    private fun botaoTv(): View = FrameLayout(this).apply {
        background = if (Fila.naTv) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99)
        addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_cast); setColorFilter(if (Fila.naTv) Color.WHITE else ACC) },
            FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER))
        toque(this) { escolheOnde() }
    }

    private fun telaInicio(): View {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(14), d(16), d(90)) }
        sv.addView(col)
        col.clipChildren = false
        // topo no visual Lima: sua bolinha, o nome do app, o tempo de uso no canto e o botão da TV
        val topo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(avatar(34) { abrePerfil() }, lp(d(34), d(34)))
        topo.addView(View(this).apply { background = Lima.degrade(d(2f)) }, lp(d(10), d(10)).apply { leftMargin = d(12); rightMargin = d(8) })
        topo.addView(Lima.etiqueta(this, "SoundBeat", INK, 13f), LinearLayout.LayoutParams(0, -2, 1f))
        if (Conta.ligado && Conta.logado) topo.addView(Lima.selo(this).apply { tag = "seloUso"; toque(this) { aviso(Conta.prazoTexto()) } }, lp(-2, -2).apply { rightMargin = d(8) })
        topo.addView(botaoTv(), lp(d(36), d(36)))
        col.addView(topo, lp(-1, -2))
        // saudação grande em maiúsculas, a última linha em azul
        val sd = saudacao().uppercase().split(", ", limit = 2)
        val manchete = android.text.SpannableStringBuilder()
        sd.forEachIndexed { k, parte ->
            if (k > 0) manchete.append(",\n")
            val ini = manchete.length
            manchete.append(parte)
            if (k == sd.lastIndex) {
                manchete.append(".")
                manchete.setSpan(android.text.style.ForegroundColorSpan(ACC), ini, manchete.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        col.addView(Lima.texto(this, manchete, 38f, INK, 700).apply { letterSpacing = -0.02f; setLineSpacing(0f, 0.95f) }, lp(-1, -2).apply { topMargin = d(22) })
        // faixa de gêneros correndo
        col.addView(Lima.Faixa(this), lp(-1, d(36)).apply { topMargin = d(20); bottomMargin = d(18); leftMargin = -d(40); rightMargin = -d(40) })
        // pílulas quadradas: a escolhida em azul degradê
        val pills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Tudo", "Curtidas", "Recentes", "Artistas").forEachIndexed { i, n ->
            val p = Lima.etiqueta(this, n, if (i == 0) Color.WHITE else INK, 12f).apply {
                background = if (i == 0) Lima.degrade(d(4f)) else Lima.quadrado(CHIP, d(4f), d(1), Lima.LINHA)
                setPadding(d(14), d(9), d(14), d(9))
            }
            toque(p) { when (i) { 1 -> abreCurtidas(); 2 -> abreLista("Tocadas recentemente", null, Store.recentes()); 3 -> mostraAba(2) } }
            pills.addView(p, lp(-2, -2).apply { rightMargin = d(8) })
        }
        col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; tag = "inicioPilulas"; addView(pills) }, lp(-1, -2))
        if (Fila.naTv) col.addView(statusTv(), lp(-2, -2).apply { topMargin = d(10) })

        // 8 atalhos em 2 colunas: primeiro as suas coisas (curtidas e playlists), depois as listas prontas com a capa de verdade
        val fav = Store.artistasFavoritos()
        val prontas = Guarda.INICIO.dropLast(1) + (if (fav.isNotEmpty()) "Rádio de ${fav[0]}" to "${fav[0]} músicas" else Guarda.INICIO.last())
        class Atalho(val nome: String, val capa: () -> View, val abre: () -> Unit)
        val atalhos = ArrayList<Atalho>()
        if (Store.curtidas().isNotEmpty()) atalhos += Atalho("Músicas curtidas", {
            iconeCurtidas(0, 3)
        }) { abreCurtidas() }
        Store.playlists().filter { Store.musicasDa(it).isNotEmpty() }.take(3).forEach { n -> atalhos += Atalho(n, { mosaico(n) }) { abrePlaylist(n) } }
        atalhos += Atalho("Samba e Pagode 2026 TOP 100", {
            ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = degrade(Color.parseColor("#A3E635"), Color.parseColor("#365314"), 0); capaDaBusca(Guarda.SAMBA_PAGODE, this) }
        }) { abreLista("Samba e Pagode 2026 TOP 100", Guarda.SAMBA_PAGODE, null) }
        prontas.forEachIndexed { i, (n, q) ->
            if (atalhos.size >= 8) return@forEachIndexed
            val g = GENEROS[i % GENEROS.size]
            atalhos += Atalho(n, { ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = degrade(Color.parseColor(g.second), Color.parseColor(g.third), 0); capaDaBusca(q, this) } }) { abreLista(n, q, null) }
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        atalhos.chunked(2).forEach { par ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            par.forEachIndexed { c, at ->
                val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = Lima.quadrado(CARD, d(4f), d(1), Lima.LINHA); arredonda(this, 4) }
                box.addView(at.capa(), lp(d(56), d(56)))
                box.addView(txt(at.nome, 13f, INK, true, 2).apply { setPadding(d(10), 0, d(6), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
                toque(box) { at.abre() }
                row.addView(box, LinearLayout.LayoutParams(0, d(56), 1f).apply { if (c == 0) rightMargin = d(8) })
            }
            if (par.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, d(56), 1f).apply { leftMargin = d(8) })
            grid.addView(row, lp(-1, -2).apply { topMargin = d(8) })
        }
        col.addView(grid, lp(-1, -2).apply { topMargin = d(10) })

        // destaque grande
        val dest = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Lima.quadrado(CARD, d(6f), d(1), Lima.LINHA); setPadding(d(14), d(14), d(14), d(14)) }
        val bf = FrameLayout(this).apply { background = Lima.degrade(d(4f), GradientDrawable.Orientation.TL_BR); arredonda(this, 4) }
        val bimg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        bf.addView(bimg, FrameLayout.LayoutParams(-1, -1))
        bf.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.argb(200, 0, 0, 0), Color.TRANSPARENT)) }, FrameLayout.LayoutParams(-1, -1))
        bf.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(14), d(12), d(14), d(12))
            addView(Lima.etiqueta(this@MainActivity, "Destaque", Color.WHITE, 11f).apply { background = Lima.degrade(d(3f)); setPadding(d(8), d(4), d(8), d(4)) }, lp(-2, -2))
            addView(txt("AS MAIS\nTOCADAS", 30f, Color.WHITE, true, 2).apply { setPadding(0, d(10), 0, 0); setShadowLayer(d(6f), 0f, d(2f), Color.BLACK) })
            addView(txt("BRASIL ${Calendar.getInstance().get(Calendar.YEAR)}", 16f, Color.parseColor("#7DD3FC"), true))
        }, FrameLayout.LayoutParams(-1, -1))
        val w = resources.displayMetrics.widthPixels - d(60)
        dest.addView(bf, lp(-1, w * 9 / 16))
        val dr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(4), d(14), 0, 0) }
        dr.addView(txt("Mais vistas no YouTube", 17f, INK), LinearLayout.LayoutParams(0, -2, 1f))
        val ouca = Lima.etiqueta(this, "Ouça agora", Color.WHITE, 13f).apply { gravity = Gravity.CENTER; background = Lima.degrade(d(4f)); setPadding(d(18), d(12), d(18), d(12)) }
        dr.addView(ouca)
        dest.addView(dr)
        // as músicas brasileiras mais vistas no YouTube neste ano (busca ao vivo; sem resposta, o destaque some)
        val anoDest = Calendar.getInstance().get(Calendar.YEAR)
        val nomeDest = "As mais tocadas Brasil $anoDest"
        var maisTocadas: List<Yt.Found> = emptyList()
        dest.visibility = View.GONE
        toque(ouca) { if (maisTocadas.isNotEmpty()) { Fila.aleatorio = false; Fila.toca(maisTocadas, 0, nomeDest); abrePlayer() } }
        toque(bf) { if (maisTocadas.isNotEmpty()) abreLista(nomeDest, null, maisTocadas) }
        col.addView(dest, lp(-1, -2).apply { topMargin = d(26) })
        fun mostraDestaque(l: Guarda.Lista) {
            maisTocadas = l.musicas
            Img.carrega(bimg, l.musicas[0].capa, quadrada = false)
            dest.visibility = View.VISIBLE
        }
        Guarda.le(Guarda.maisTocadas)?.let { mostraDestaque(it) }
        Guarda.prepara(Guarda.maisTocadas) { l -> ui.post { seguro { mostraDestaque(l) } } }

        // suas músicas estão com saudade (recentes, capas grandes)
        val rec = Store.recentes()
        if (rec.isNotEmpty()) {
            col.addView(tituloGrande("Suas músicas estão com saudade"))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rec.take(12).forEachIndexed { i, f ->
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                c.addView(capaView(f.capa, 8), lp(d(160), d(160)))
                c.addView(txt(f.musica, 14f, INK, true).apply { setPadding(0, d(8), 0, 0) })
                c.addView(txt(f.artista, 12f, SOFT, linhas = 2))
                toque(c) { Fila.toca(rec, i, "Tocadas recentemente"); abrePlayer() }
                row.addView(c, lp(d(160), -2).apply { rightMargin = d(14) })
            }
            col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        }

        // feito pra você: as que você mais ouviu e mixes dos seus artistas
        seguro {
            val mais = Store.maisOuvidas()
            if (mais.size >= 3) {
                col.addView(tituloGrande("Suas mais ouvidas"))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                mais.forEachIndexed { i, f ->
                    val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val fr = FrameLayout(this)
                    fr.addView(capaView(f.capa, 8), FrameLayout.LayoutParams(-1, -1))
                    fr.addView(txt("${i + 1}", 26f, Color.WHITE, true).apply { setShadowLayer(d(6f), 0f, d(1f), Color.BLACK); setPadding(d(10), d(4), 0, 0) }, FrameLayout.LayoutParams(-2, -2))
                    c.addView(fr, lp(d(140), d(140)))
                    c.addView(txt(f.musica, 14f, INK, true).apply { setPadding(0, d(8), 0, 0) }, lp(d(140), -2))
                    c.addView(txt(f.artista, 12f, SOFT), lp(d(140), -2))
                    toque(c) { Fila.toca(mais, i, "Suas mais ouvidas"); abrePlayer() }
                    c.setOnLongClickListener { menuMusica(f); true }
                    row.addView(c, lp(d(140), -2).apply { rightMargin = d(14) })
                }
                col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
            }
            if (fav.isNotEmpty()) {
                col.addView(tituloGrande("Feito pra você"))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                fav.take(6).forEachIndexed { i, a ->
                    val cor = JanelaPlaylist.CORES[i % JanelaPlaylist.CORES.size]
                    val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val fr = FrameLayout(this).apply { background = degrade(Color.parseColor(cor.second), Color.parseColor(cor.third), 10); arredonda(this, 10) }
                    val im = capaView(null, 99)
                    fr.addView(im, FrameLayout.LayoutParams(d(96), d(96), Gravity.CENTER or Gravity.TOP).apply { topMargin = d(14) })
                    fr.addView(txt("MIX", 11f, Color.WHITE, true).apply { letterSpacing = 0.12f; setPadding(d(10), d(8), 0, 0) }, FrameLayout.LayoutParams(-2, -2))
                    fr.addView(txt(a, 15f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setShadowLayer(d(4f), 0f, d(1f), Color.BLACK) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = d(10) })
                    capaDaBusca("$a músicas", im)
                    c.addView(fr, lp(d(160), d(160)))
                    c.addView(txt("$a e parecidos, feito com o que você ouve", 12f, SOFT, linhas = 2).apply { setPadding(0, d(8), 0, 0) }, lp(d(160), -2))
                    Guarda.prepara("$a mix músicas")
                    toque(c) { abreLista("Mix de $a", "$a mix músicas", null, Triple(a, cor.second, cor.third)) }
                    row.addView(c, lp(d(160), -2).apply { rightMargin = d(14) })
                }
                col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
            }
        }

        // estações de rádio: toca músicas do artista (ou do estilo) sem parar, a fila vai se completando sozinha
        col.addView(tituloGrande("Estações de rádio"))
        val radios = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val nomesRadio = (fav + GENEROS.map { it.first }).distinct().take(10)
        nomesRadio.forEach { n ->
            val g = GENEROS[Math.floorMod(n.hashCode(), GENEROS.size)]
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val f = FrameLayout(this).apply { background = degrade(Color.parseColor(g.second), Color.parseColor(g.third), 10); arredonda(this, 10) }
            val foto = capaView(null, 99)
            f.addView(foto, FrameLayout.LayoutParams(d(104), d(104), Gravity.CENTER).apply { topMargin = d(10) })
            f.addView(txt("RÁDIO", 11f, Color.WHITE, true).apply { letterSpacing = 0.1f; setShadowLayer(d(3f), 0f, d(1f), Color.BLACK) },
                FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, d(8), d(10), 0) })
            capaDaBusca("$n músicas", foto)
            c.addView(f, lp(d(150), d(150)))
            c.addView(txt("Rádio $n", 14f, INK, true).apply { setPadding(0, d(8), 0, 0) }, lp(d(150), -2))
            c.addView(txt("Músicas de $n e parecidas, sem parar", 12f, SOFT, linhas = 2), lp(d(150), -2))
            toque(c) { tocaBusca("$n músicas", "Rádio $n") }
            radios.addView(c, lp(d(150), -2).apply { rightMargin = d(14) })
        }
        col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(radios) })

        // clipes pra assistir: abrem o player já no modo vídeo
        col.addView(tituloGrande("Clipes pra assistir"))
        val clipes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(clipes) })
        val qClipes = if (fav.isNotEmpty()) "${fav[0]} clipe oficial" else Guarda.CLIPES
        thread {
            val l = (Guarda.le(qClipes) ?: try { Guarda.busca(qClipes) } catch (_: Exception) { null })?.musicas.orEmpty().take(12)
            Guarda.prepara(qClipes)
            ui.post { seguro {
                if (l.isEmpty()) { clipes.addView(txt("Sem internet agora.", 13f, SOFT)); return@seguro }
                val larg = d(220)
                l.forEachIndexed { k, v ->
                    val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val th = FrameLayout(this).apply { background = redondo(CHIP, 10); arredonda(this, 10) }
                    th.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; Img.carrega(this, v.capa, quadrada = false) }, FrameLayout.LayoutParams(-1, -1))
                    th.addView(txt(fmt(v.durMs), 11f, Color.WHITE, true).apply { background = redondo(Color.argb(210, 0, 0, 0), 5); setPadding(d(5), d(1), d(5), d(1)) },
                        FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, d(6), d(6)) })
                    c.addView(th, lp(larg, larg * 9 / 16))
                    c.addView(txt(v.musica, 14f, INK, true).apply { setPadding(0, d(8), 0, 0) }, lp(larg, -2))
                    c.addView(txt(v.artista, 12f, SOFT), lp(larg, -2))
                    toque(c) { modoVideo = true; Fila.toca(l, k, "Clipes pra assistir"); abrePlayer() }
                    c.setOnLongClickListener { menuMusica(v); true }
                    clipes.addView(c, lp(larg, -2).apply { rightMargin = d(14) })
                }
            } }
        }

        // mixes com capa de verdade e o nome por cima
        col.addView(tituloGrande("Mixes pra você"))
        val mixes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        GENEROS.take(10).forEach { (n, a, b) ->
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val f = FrameLayout(this).apply { background = degrade(Color.parseColor(a), Color.parseColor(b), 8); arredonda(this, 8) }
            val im = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            f.addView(im, FrameLayout.LayoutParams(-1, -1))
            f.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(Color.parseColor(a), Color.TRANSPARENT)) }, FrameLayout.LayoutParams(-1, d(70), Gravity.BOTTOM))
            f.addView(txt("$n Mix", 18f, Color.WHITE, true).apply { setShadowLayer(d(4f), 0f, d(1f), Color.BLACK); setPadding(d(10), 0, d(10), d(10)) }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM))
            capaDaBusca("$n músicas", im)
            c.addView(f, lp(d(160), d(160)))
            c.addView(txt("O melhor do $n, sem parar", 12f, SOFT, linhas = 2).apply { setPadding(0, d(8), 0, 0) })
            toque(c) { abreLista("$n Mix", "$n músicas", null, Triple(n, a, b)) }
            mixes.addView(c, lp(d(160), -2).apply { rightMargin = d(14) })
        }
        col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(mixes) })

        // artistas
        if (fav.isNotEmpty()) {
            col.addView(tituloGrande("Seus artistas"))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fav.forEach { a ->
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
                val cap = capaView(null, 80)
                c.addView(cap, lp(d(140), d(140)))
                c.addView(txt(a, 14f, INK, true).apply { gravity = Gravity.CENTER; setPadding(0, d(8), 0, 0) }, lp(d(140), -2))
                capaDaBusca("$a músicas", cap)
                toque(c) { abreLista(a, "$a músicas", null) }
                row.addView(c, lp(d(140), -2).apply { rightMargin = d(14) })
            }
            col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        }
        return sv
    }

    // ================================================================ PERFIL (com foto)
    private var fotoCache: android.graphics.Bitmap? = null
    private fun fotoPerfil(): android.graphics.Bitmap? {
        fotoCache?.let { return it }
        val f = java.io.File(filesDir, "perfil.jpg"); if (!f.exists()) return null
        return android.graphics.BitmapFactory.decodeFile(f.path)?.also { fotoCache = it }
    }
    /** bolinha com a sua foto (ou a letra do nome) */
    private fun avatar(tam: Int, aoTocar: (() -> Unit)?): View {
        val ft = fotoPerfil()
        val v: View = if (ft != null) ImageView(this).apply { setImageBitmap(ft); scaleType = ImageView.ScaleType.CENTER_CROP; background = redondo(CHIP, 99); arredonda(this, tam / 2) }
        else txt(Store.nome.trim().take(1).uppercase().ifBlank { "♪" }, tam * 0.42f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = GradientDrawable(GradientDrawable.Orientation.TL_BR, Lima.DEGRADE).apply { shape = GradientDrawable.OVAL }
        }
        if (aoTocar != null) toque(v, aoTocar)
        return v
    }

    private fun escolheFoto() {
        try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 77) } catch (_: Exception) { aviso("Não achei a galeria") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 78 && res == RESULT_OK && data != null) {
            val v = data.clipData
            Minhas.guarda(if (v != null) (0 until v.itemCount).mapNotNull { v.getItemAt(it).uri } else listOfNotNull(data.data))
            while (pilha.isNotEmpty()) fechaTela(); mostraAba(4); return
        }
        if (req != 77 || res != RESULT_OK) return
        val uri = data?.data ?: return
        thread {
            try {
                val raw = contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
                val sz = minOf(raw.width, raw.height)
                val q = android.graphics.Bitmap.createBitmap(raw, (raw.width - sz) / 2, (raw.height - sz) / 2, sz, sz)
                val b = android.graphics.Bitmap.createScaledBitmap(q, 512, 512, true)
                java.io.FileOutputStream(java.io.File(filesDir, "perfil.jpg")).use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                fotoCache = b
                ui.post { aviso("Foto colocada!"); while (pilha.isNotEmpty()) fechaTela(); mostraAba(0); abrePerfil() }
            } catch (_: Exception) { ui.post { aviso("Não deu pra usar essa foto") } }
        }
    }

    private fun mosaico(pl: String): View {
        val q = Store.musicasDa(pl)
        val g = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CHIP, 4); arredonda(this, 4) }
        if (q.size < 4) {
            return FrameLayout(this).apply { background = redondo(CHIP, 4); arredonda(this, 4)
                if (q.isNotEmpty()) addView(capaView(q[0].capa, 0), FrameLayout.LayoutParams(-1, -1))
                else addView(JanelaPlaylist.capa(this@MainActivity, pl, Store.corDa(pl), d(4f), 20f), FrameLayout.LayoutParams(-1, -1)) }
        }
        for (r in 0..1) { val row = LinearLayout(this); for (c in 0..1) row.addView(capaView(q[r * 2 + c].capa, 0), LinearLayout.LayoutParams(0, -1, 1f)); g.addView(row, LinearLayout.LayoutParams(-1, 0, 1f)) }
        return g
    }

    private fun abrePerfil() {
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.addView(col)
        val topo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(10), d(16), d(18))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#0F1B33"), BG)) }
        topo.addView(txt("←", 28f, INK).apply { setPadding(0, 0, d(16), d(6)); toque(this) { fechaTela() } })
        val linha = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val av = FrameLayout(this)
        av.addView(avatar(110) { escolheFoto() }, FrameLayout.LayoutParams(-1, -1))
        av.addView(txt("📷", 15f, Color.WHITE).apply { gravity = Gravity.CENTER; background = redondo(Color.parseColor("#333333"), 99, 2, BG) }, FrameLayout.LayoutParams(d(32), d(32), Gravity.BOTTOM or Gravity.END))
        linha.addView(av, lp(d(110), d(110)))
        val nt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(18), 0, 0, 0) }
        nt.addView(txt(Store.nome.ifBlank { "Seu nome" }, 28f, INK, true, 2))
        nt.addView(txt("${Store.playlists().size} playlists · ${Store.curtidas().size} curtidas", 14f, SOFT).apply { setPadding(0, d(4), 0, 0) })
        linha.addView(nt, LinearLayout.LayoutParams(0, -2, 1f))
        topo.addView(linha, lp(-1, -2).apply { topMargin = d(4) })
        val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bts.addView(txt("Editar", 15f, INK, true).apply { setPadding(d(22), d(9), d(22), d(9)); background = redondo(Color.TRANSPARENT, 99, 1, Color.parseColor("#888888"))
            toque(this) { AlertDialog.Builder(this@MainActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Editar perfil")
                .setItems(arrayOf("📷  Trocar foto", "✎  Mudar nome", "🗑  Tirar foto")) { _, w -> when (w) { 0 -> escolheFoto(); 1 -> perguntaNome(); 2 -> { java.io.File(filesDir, "perfil.jpg").delete(); fotoCache = null; fechaTela(); mostraAba(0); abrePerfil() } } }.show() } })
        bts.addView(txt("⚙", 24f, INK).apply { setPadding(d(22), 0, d(10), 0); toque(this) { fechaTela(); mostraAba(3) } })
        topo.addView(bts, lp(-1, -2).apply { topMargin = d(20) })
        col.addView(topo)
        val corpo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(10), d(16), d(110)) }
        col.addView(corpo)
        val h = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        h.addView(txt("Playlists", 22f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        h.addView(txt("＋ Criar", 15f, INK, true).apply { toque(this) { criaPlaylist(null) } })
        corpo.addView(h)
        val pls = Store.playlists()
        if (pls.isEmpty()) corpo.addView(txt("Você ainda não criou playlists. Toque em ＋ Criar.", 14f, SOFT, linhas = 3).apply { setPadding(0, d(12), 0, 0) })
        pls.take(5).forEach { n ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(10), 0, d(10)) }
            r.addView(mosaico(n), lp(d(64), d(64)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), 0, 0, 0) }
            t.addView(txt(n, 17f, INK)); t.addView(txt("${Store.musicasDa(n).size} músicas", 13f, SOFT))
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(txt("⋮", 24f, SOFT).apply { setPadding(d(12), d(4), d(4), d(4)); toque(this) {
                AlertDialog.Builder(this@MainActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(n).setItems(arrayOf("▶  Tocar", "🗑  Apagar playlist")) { _, w ->
                    if (w == 0) { val q = Store.musicasDa(n); if (q.isNotEmpty()) { Fila.toca(q, 0, n); abrePlayer() } else aviso("Playlist vazia") }
                    else { Store.apagaPlaylist(n); fechaTela(); abrePerfil() }
                }.show() } })
            toque(r) { abrePlaylist(n) }
            corpo.addView(r)
        }
        corpo.addView(txt("Ver todas as playlists", 15f, INK, true).apply {
            gravity = Gravity.CENTER; background = redondo(Color.TRANSPARENT, 99, 1, Color.parseColor("#888888")); setPadding(d(24), d(12), d(24), d(12))
            toque(this) { while (pilha.isNotEmpty()) fechaTela(); mostraAba(2) }
        }, lp(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = d(20) })
        abreTela(sv)
    }

    private fun tituloGrande(s: String) = txt(s.uppercase(), 20f, INK, true, 2).apply { letterSpacing = 0.02f; setPadding(0, d(30), 0, d(12)) }

    /** toca direto as músicas de uma busca */
    private fun tocaBusca(q: String, nome: String) {
        Guarda.le(q)?.let { Fila.toca(it.musicas, 0, nome); abrePlayer(); Guarda.prepara(q); return }
        aviso("Carregando…")
        thread { val p = try { Guarda.busca(q).musicas } catch (_: Exception) { emptyList() }; ui.post { if (p.isNotEmpty()) { Fila.toca(p, 0, nome); abrePlayer() } else aviso("Sem internet") } }
    }

    /** pílula "📺 BeatTV: Sala" mostrando se a TV está conectada */
    private fun statusTv(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; tag = "statusTv"
        val ok = Tv.ligado && Tv.tvs.isNotEmpty()
        background = if (ok) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99, 1, Color.parseColor("#24375E"))
        setPadding(d(12), d(7), d(14), d(7))
        addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_tv); setColorFilter(Color.WHITE) }, lp(d(16), d(16)))
        addView(txt(textoTv(), 13f, Color.WHITE, true).apply { setPadding(d(8), 0, 0, 0) })
        toque(this) { escolheOnde() }
    }
    private fun textoTv(): String = when {
        Tv.erro.isNotEmpty() -> "BeatTV: " + Tv.erro
        !Tv.ligado -> "BeatTV: conectando no BeatPlay…"
        Tv.tvs.isEmpty() -> "BeatTV: abra o BeatTV na TV"
        else -> "Tocando no BeatTV · " + Tv.tvs.joinToString(" · ")
    }

    private var busca: (String) -> Unit = {}
    private var ignoraTexto = false

    /** linha de sugestão: 🔍 texto … ↖ (põe o texto na caixa pra completar) */
    private fun linhaSugestao(t: String, ic: String, aoTocar: () -> Unit, aoSeta: (() -> Unit)?): View {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(11), 0, d(11)) }
        r.addView(txt(ic, 18f, SOFT).apply { gravity = Gravity.CENTER }, lp(d(28), -2))
        r.addView(txt(t, 16f, INK).apply { setPadding(d(12), 0, d(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (aoSeta != null) r.addView(txt("↖", 18f, SOFT).apply { setPadding(d(14), 0, d(4), 0); toque(this) { aoSeta() } })
        toque(r, aoTocar)
        return r
    }

    /** resultado igual ao do YouTube: capa grande com o tempo, título, canal · visualizações · quando */
    private fun cardYt(f: Yt.Found, aoTocar: () -> Unit): View {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, d(8), 0, d(14)) }
        val w = resources.displayMetrics.widthPixels - d(32)
        val th = FrameLayout(this).apply { background = redondo(CHIP, 14); arredonda(this, 14) }
        th.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; Img.carrega(this, f.capa, quadrada = false) }, FrameLayout.LayoutParams(-1, -1))
        if (f.durMs > 0) th.addView(txt(fmt(f.durMs), 12f, Color.WHITE, true).apply {
            background = redondo(Color.argb(210, 0, 0, 0), 6); setPadding(d(6), d(2), d(6), d(2))
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, d(8), d(8)) })
        if (Fila.atual?.id == f.id) th.addView(txt("▶ Tocando", 12f, Color.WHITE, true).apply {
            background = Lima.degrade(d(6).toFloat()); setPadding(d(8), d(3), d(8), d(3))
        }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(d(8), d(8), 0, 0) })
        c.addView(th, lp(-1, w * 9 / 16))
        val m = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, d(10), 0, 0) }
        val av = txt(f.channel.trim().take(1).uppercase(), 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; val g = GENEROS[Math.floorMod(f.channel.hashCode(), GENEROS.size)]
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(g.second), Color.parseColor(g.third))).apply { shape = GradientDrawable.OVAL }
        }
        m.addView(av, lp(d(36), d(36)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(4), 0) }
        t.addView(txt(f.title, 15f, INK, true, 2))
        t.addView(txt(listOf(f.channel, f.views, f.ago).filter { it.isNotBlank() }.joinToString(" · "), 12f, SOFT, linhas = 2).apply { setPadding(0, d(3), 0, 0) })
        m.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        m.addView(txt("⋮", 22f, SOFT).apply { setPadding(d(10), 0, 0, d(4)); toque(this) { menuMusica(f) } })
        c.addView(m)
        toque(c, aoTocar)
        c.setOnLongClickListener { menuMusica(f); true }
        return c
    }

    private fun botaoVerMais() = txt("Ver mais", 15f, INK, true).apply {
        gravity = Gravity.CENTER; background = redondo(CHIP, 99, 1, Color.parseColor("#24375E"))
    }

    private fun titulo(s: String) = txt(s, 19f, INK, true).apply { setPadding(0, d(22), 0, d(10)) }

    /** põe na capinha a capa da primeira música daquela busca */
    private fun capaDaBusca(q: String, iv: ImageView) {
        val g = Guarda.le(q)
        if (g != null) { Img.carrega(iv, g.musicas[0].capa); Guarda.prepara(q); return }
        Guarda.prepara(q, { l -> ui.post { Img.carrega(iv, l[0].capa) } })
    }

    // ================================================================ LISTA (playlist / mix / artista)
    /** cria uma playlist nova (nome livre, sem repetir) com estas músicas */
    private fun copiaPraPlaylist(base: String, l: List<Yt.Found>) {
        if (l.isEmpty()) { aviso("A lista ainda está vazia"); return }
        var n = base.take(40).trim(); var k = 2
        while (!Store.criaPlaylist(n)) { n = "${base.take(36).trim()} $k"; k++ }
        l.forEach { Store.poeNaPlaylist(n, it) }
        aviso("Salva na sua Biblioteca como “$n”")
    }

    private fun poeVariasNaPlaylist(sel: List<Yt.Found>, origem: String) {
        val pls = Store.playlists()
        val ops = (listOf("＋  Nova playlist") + pls.map { "♪  $it" }).toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Pôr na playlist").setItems(ops) { _, w ->
            if (w == 0) copiaPraPlaylist("$origem (seleção)", sel)
            else { val n = pls[w - 1]; val q = sel.count { Store.poeNaPlaylist(n, it) }; aviso(if (q > 0) "$q foram pra “$n”" else "Já estavam em “$n”") }
        }.show()
    }

    /** manda o nome e os links das músicas (as do celular não têm link) */
    private fun compartilhaLista(nome: String, l: List<Yt.Found>) {
        val comLink = l.filter { !it.local }
        if (comLink.isEmpty()) { aviso("Não tem música com link pra mandar"); return }
        val texto = "$nome (SoundBeat)\n\n" + comLink.take(30).mapIndexed { i, f -> "${i + 1}. ${f.musica} · ${f.artista}\nhttps://youtu.be/${f.id}" }.joinToString("\n")
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), "Compartilhar lista"))
    }

    private fun abreLista(nome: String, busca: String?, pronta: List<Yt.Found>?, cor: Triple<String, String, String>? = null,
                          playlist: String? = null, anima: Boolean = true, icone: Boolean = false) {
        val musicas = ArrayList<Yt.Found>()
        var prox: String? = null
        var carregando = false
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false; if (playlist != null) tag = "pl:$playlist" }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(12), d(16), d(100)) }
        sv.addView(col)
        // botões redondos com os ícones novos (mesmo lugar do print do Spotify)
        fun icBt(res: Int, pad: Int, f: () -> Unit) = ImageView(this).apply {
            setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(d(pad), d(pad), d(pad), d(pad)); toque(this, f)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(icBt(R.drawable.ic_voltar, 4) { fechaTela() }, lp(d(44), d(44)))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val btMais = icBt(R.drawable.ic_mais, 10) {}
        top.addView(btMais, lp(d(44), d(44)))
        col.addView(top)
        val g = cor ?: GENEROS[Math.floorMod(nome.hashCode(), GENEROS.size)]
        val capa = FrameLayout(this)
        capa.addView(if (icone) iconeCurtidas(14, 20) else blocoCor(nome.removeSuffix(" Mix"), g.second, g.third, 14, 26f), FrameLayout.LayoutParams(-1, -1))
        val capaImg = capaView(null, 14, Color.TRANSPARENT)
        if (cor == null) capa.addView(capaImg, FrameLayout.LayoutParams(-1, -1))
        col.addView(capa, lp(d(220), d(220)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = d(4) })
        col.addView(txt(nome, 24f, INK, true).apply { setPadding(0, d(18), 0, 0) })
        val info = txt(if (pronta != null) "${pronta.size} músicas" else "Carregando…", 13f, SOFT)
        col.addView(info)
        // + baixar compartilhar ......... aleatório play/pausa
        val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val btAdd = icBt(R.drawable.pl_add, 9) { if (playlist != null) abreAdicionar(playlist) else copiaPraPlaylist(nome, musicas) }
        val btBaixar = icBt(R.drawable.ic_baixar, 9) { aviso("Baixar pra ouvir sem internet ainda não tem. As de Minhas músicas já tocam sem internet.") }
        val btShare = icBt(R.drawable.pl_share, 10) { if (playlist != null) compartilhaPlaylist(playlist) else compartilhaLista(nome, musicas) }
        bts.addView(btAdd, lp(d(46), d(46)).apply { rightMargin = d(10) })
        bts.addView(btBaixar, lp(d(46), d(46)).apply { rightMargin = d(10) })
        bts.addView(btShare, lp(d(46), d(46)))
        bts.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val shuf = icBt(R.drawable.pl_shuffle, 8) {}
        val play = ImageView(this).apply { setImageResource(R.drawable.pl_play); scaleType = ImageView.ScaleType.FIT_CENTER }
        bts.addView(shuf, lp(d(50), d(50)).apply { rightMargin = d(12) })
        bts.addView(play, lp(d(62), d(62)))
        col.addView(bts, lp(-1, -2).apply { topMargin = d(14); bottomMargin = d(12) })
        // Classificar · Selecionar · Duplicar
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun chip(res: Int, t: String, f: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(CHIP, 99); setPadding(d(14), d(9), d(16), d(9))
            addView(ImageView(this@MainActivity).apply { setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER }, lp(d(20), d(20)))
            addView(txt(t, 14f, INK, true).apply { setPadding(d(8), 0, 0, 0) })
            toque(this, f)
        }
        val chClass = chip(R.drawable.ic_classificar, "Classificar") {}
        val chSel = chip(R.drawable.ic_selecionar, "Selecionar") {}
        val chDup = chip(R.drawable.ic_duplicar, "Duplicar") { copiaPraPlaylist("$nome (cópia)", musicas) }
        chips.addView(chClass, lp(-2, -2).apply { rightMargin = d(8) })
        chips.addView(chSel, lp(-2, -2).apply { rightMargin = d(8) })
        chips.addView(chDup, lp(-2, -2))
        col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, lp(-1, -2).apply { bottomMargin = d(10) })
        if (playlist != null) {
            // botão grande de pôr músicas nesta playlist
            val add = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(CARD, 12, 1, Color.parseColor("#2B3A5C")); setPadding(d(12), d(10), d(12), d(10)) }
            add.addView(txt("＋", 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = Lima.degrade(d(8).toFloat()) }, lp(d(44), d(44)))
            val at = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, 0, 0) }
            at.addView(txt("Adicionar músicas", 15f, INK, true)); at.addView(txt("Busque e toque no ＋", 12f, SOFT))
            add.addView(at, LinearLayout.LayoutParams(0, -2, 1f))
            toque(add) { abreAdicionar(playlist) }
            col.addView(add, lp(-1, -2).apply { topMargin = d(6); bottomMargin = d(8) })
            if (pronta.isNullOrEmpty()) col.addView(txt("Sua playlist ainda está vazia. Toque em Adicionar músicas pra começar.", 14f, SOFT, linhas = 3).apply { gravity = Gravity.CENTER; setPadding(d(10), d(24), d(10), 0) })
        }
        // play vira pausa quando esta lista está tocando
        fun pintaPlay() { play.setImageResource(if (Fila.origem == nome && Fila.tocando) R.drawable.pl_pause else R.drawable.pl_play) }
        pintaPlay()
        val tique = object : Runnable { override fun run() { if (sv.isAttachedToWindow) { pintaPlay(); ui.postDelayed(this, 1000) } } }
        sv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { ui.removeCallbacks(tique); ui.post(tique) }
            override fun onViewDetachedFromWindow(v: View) { ui.removeCallbacks(tique) }
        })
        toque(play) {
            if (Fila.origem == nome && Fila.atual != null) { Fila.alterna(); ui.postDelayed({ seguro { pintaPlay() } }, 300) }
            else if (musicas.isNotEmpty()) { Fila.aleatorio = false; Fila.toca(musicas, 0, nome); abrePlayer() }
        }
        toque(shuf) { if (musicas.isNotEmpty()) { Fila.aleatorio = true; Fila.toca(musicas, (musicas.indices).random(), nome); abrePlayer() } }
        val itens = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(itens)
        val verMais = botaoVerMais()
        col.addView(verMais, lp(-1, d(52)).apply { topMargin = d(14) })
        verMais.visibility = View.GONE
        // as linhas entram aos poucos: as primeiras na hora, o resto logo em seguida (lista de 100 abre sem travar)
        val faltam = ArrayDeque<() -> Unit>()
        fun desenha() { repeat(12) { (faltam.removeFirstOrNull() ?: return)() }; if (faltam.isNotEmpty()) ui.post { seguro { desenha() } } }
        val ordem = ArrayList<Yt.Found>()   // ordem de quando abriu (Classificar > Ordem original)
        fun linha(f: Yt.Found): View {
            val r = linhaMusica(f) { Fila.toca(musicas, musicas.indexOfFirst { it.id == f.id }.coerceAtLeast(0), nome); abrePlayer() }
            if (playlist != null) r.setOnLongClickListener {
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(f.musica)
                    .setItems(arrayOf("✕  Tirar da playlist", "⋮  Mais opções")) { _, w ->
                        if (w == 0) { Store.tiraDaPlaylist(playlist, f.id); musicas.removeAll { it.id == f.id }; ordem.removeAll { it.id == f.id }; itens.removeView(r); info.text = "${musicas.size} músicas"; aviso("Tirada de “$playlist”") }
                        else menuMusica(f)
                    }.show(); true
            }
            return r
        }
        fun poe(l: List<Yt.Found>) {
            val novas = l.filter { n -> musicas.none { it.id == n.id } }
            val ini = musicas.size
            musicas += novas; ordem += novas
            val parado = faltam.isEmpty()
            novas.forEach { f -> faltam += { itens.addView(linha(f)) } }
            if (parado) desenha()
            info.text = "${musicas.size} músicas"
            if (cor == null && ini == 0) musicas.firstOrNull()?.let { Img.carrega(capaImg, it.capa) }
        }
        fun redesenha() {
            faltam.clear(); itens.removeAllViews()
            musicas.forEach { f -> faltam += { itens.addView(linha(f)) } }
            desenha(); info.text = "${musicas.size} músicas"
        }
        toque(chClass) {
            val ops = arrayOf("Ordem original", "Título (A a Z)", "Artista (A a Z)", "As mais curtas primeiro")
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Classificar por").setItems(ops) { _, w ->
                val l = when (w) { 1 -> musicas.sortedBy { it.musica.lowercase() }; 2 -> musicas.sortedBy { it.artista.lowercase() }; 3 -> musicas.sortedBy { if (it.durMs > 0) it.durMs else Long.MAX_VALUE }; else -> ordem.filter { o -> musicas.any { it.id == o.id } } }
                musicas.clear(); musicas += l; redesenha()
            }.show()
        }
        toque(chSel) {
            if (musicas.isEmpty()) return@toque
            val marcadas = BooleanArray(musicas.size)
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Selecionar músicas")
                .setMultiChoiceItems(musicas.map { "${it.musica} · ${it.artista}" }.toTypedArray(), marcadas) { _, i, v -> marcadas[i] = v }
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Continuar") { _, _ ->
                    val sel = musicas.filterIndexed { i, _ -> marcadas[i] }
                    if (sel.isEmpty()) { aviso("Nenhuma música marcada"); return@setPositiveButton }
                    val acoes = arrayOf("▶  Tocar as ${sel.size}", "♪  Pôr numa playlist") + if (playlist != null) arrayOf("✕  Tirar desta playlist") else emptyArray<String>()
                    AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("${sel.size} selecionadas").setItems(acoes) { _, w ->
                        when (w) {
                            0 -> { Fila.aleatorio = false; Fila.toca(sel, 0, nome); abrePlayer() }
                            1 -> poeVariasNaPlaylist(sel, nome)
                            2 -> if (playlist != null) {
                                sel.forEach { f -> Store.tiraDaPlaylist(playlist, f.id) }
                                musicas.removeAll { m -> sel.any { it.id == m.id } }; ordem.removeAll { m -> sel.any { it.id == m.id } }
                                redesenha(); aviso("${sel.size} tiradas de “$playlist”")
                            }
                        }
                    }.show()
                }.show()
        }
        toque(btMais) {
            val ops = ArrayList<Pair<String, () -> Unit>>()
            ops += "▶  Tocar" to { if (musicas.isNotEmpty()) { Fila.aleatorio = false; Fila.toca(musicas, 0, nome); abrePlayer() } }
            ops += "⤨  Tocar no aleatório" to { if (musicas.isNotEmpty()) { Fila.aleatorio = true; Fila.toca(musicas, musicas.indices.random(), nome); abrePlayer() } }
            if (playlist != null) {
                ops += "✎  Editar playlist" to { editaPlaylist(playlist) }
                ops += "＋  Adicionar músicas" to { abreAdicionar(playlist) }
                ops += "⇪  Compartilhar" to { compartilhaPlaylist(playlist) }
            } else {
                ops += "＋  Salvar como playlist" to { copiaPraPlaylist(nome, musicas) }
                ops += "⇪  Compartilhar" to { compartilhaLista(nome, musicas) }
            }
            ops += "⧉  Duplicar" to { copiaPraPlaylist("$nome (cópia)", musicas) }
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(nome).setItems(ops.map { it.first }.toTypedArray()) { _, w -> ops[w].second() }.show()
        }
        fun carrega() {
            if (busca == null || carregando || (musicas.isNotEmpty() && prox == null)) return
            carregando = true
            verMais.text = "Carregando…"
            thread {
                val p = try { prox?.let { Yt.mais(it) } ?: Guarda.busca(busca) { l -> ui.post { poe(l) } }.let { Yt.Page(it.musicas, it.prox) } } catch (_: Exception) { null }
                ui.post {
                    carregando = false
                    if (p != null) { prox = p.next; poe(p.list) } else if (musicas.isEmpty()) info.text = "Sem internet. Tenta de novo."
                    verMais.text = "Ver mais"
                    verMais.visibility = if (prox != null || p == null) View.VISIBLE else View.GONE
                }
            }
        }
        toque(verMais) { carrega() }
        val salva = if (pronta == null && busca != null) Guarda.le(busca) else null
        when {
            pronta != null -> poe(pronta)
            salva != null -> {
                // já estava guardada: aparece na hora; se está velha, as novas ficam prontas pra próxima vez
                poe(salva.musicas)
                if (Guarda.velha(salva)) Guarda.prepara(busca!!) { n -> ui.post { prox = n.prox; if (prox != null) verMais.visibility = View.VISIBLE } }
                else { prox = salva.prox; if (prox != null) verMais.visibility = View.VISIBLE }
            }
            else -> carrega()
        }
        sv.viewTreeObserver.addOnScrollChangedListener {
            if (sv.getChildAt(0).bottom - (sv.height + sv.scrollY) < d(600)) carrega()
        }
        abreTela(sv, anima)
    }

    private fun linhaMusica(f: Yt.Found, aoTocar: () -> Unit): View {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
        r.addView(capaView(f.capa, 6), lp(d(54), d(54)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(6), 0) }
        t.addView(txt(f.musica, 15f, if (Fila.atual?.id == f.id) ACC else INK, true))
        val vistas = f.views.replace(" de visualizações", "").replace(" visualizações", "").trim()
        t.addView(txt(listOf(f.artista, vistas, if (f.durMs > 0) fmt(f.durMs) else "").filter { it.isNotBlank() }.joinToString(" · "), 12f, SOFT))
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(ImageView(this).apply { setImageResource(R.drawable.ic_mais); setColorFilter(SOFT); setPadding(d(9), d(9), d(9), d(9)); toque(this) { menuMusica(f) } }, lp(d(38), d(38)))
        toque(r, aoTocar)
        r.setOnLongClickListener { menuMusica(f); true }
        return r
    }

    private fun menuMusica(f: Yt.Found) {
        val curtiu = Store.curtiu(f.id)
        val ops = arrayOf("▶  Tocar agora", "⤵  Tocar a seguir", "＋  Pôr no fim da fila", if (curtiu) "♡  Tirar das curtidas" else "♥  Curtir", "♪  Pôr na playlist") + if (f.local) arrayOf("✕  Tirar de Minhas músicas") else emptyArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(f.musica).setItems(ops) { _, w ->
            when (w) {
                0 -> { Fila.tocaAgora(f); abrePlayer() }
                1 -> { Fila.adicionaProxima(f); aviso("Toca depois dessa") }
                2 -> { Fila.adicionaFim(f); aviso("Foi pro fim da fila") }
                3 -> { val c = Store.alternaCurtida(f); aviso(if (c) "Curtida ♥" else "Tirada das curtidas") }
                4 -> escolhePlaylist(f)
                5 -> apagaMinha(f)
            }
        }.show()
    }

    private fun aviso(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()

    // ================================================================ MINHAS MÚSICAS (do celular, tocam sem internet)
    private fun telaMinhas(): View {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(22), d(16), d(100)) }
        sv.addView(col)
        col.addView(txt("Minhas músicas", 23f, INK, true))
        val sub = txt("", 13f, SOFT, linhas = 2).apply { setPadding(0, d(4), 0, d(14)) }
        col.addView(sub)
        // a barrinha: aparece enquanto guarda
        val cart = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CARD, 14, 1, Color.parseColor("#2B3A5C")); setPadding(d(14), d(12), d(14), d(14)) }
        val ct = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cn = txt("", 14f, INK, true); val cp = txt("", 14f, ACC, true).apply { setPadding(d(10), 0, 0, 0) }
        ct.addView(cn, LinearLayout.LayoutParams(0, -2, 1f)); ct.addView(cp); cart.addView(ct)
        val barra = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progressTintList = android.content.res.ColorStateList.valueOf(ACC); progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#3A3A36")) }
        cart.addView(barra, lp(-1, d(10)).apply { topMargin = d(10) })
        val cq = txt("", 12f, SOFT).apply { setPadding(0, d(6), 0, 0) }; cart.addView(cq)
        col.addView(cart, lp(-1, -2).apply { bottomMargin = d(12) })
        val por = txt("＋  Pôr músicas do celular", 15f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = Lima.degrade(d(99).toFloat()); setPadding(0, d(14), 0, d(14)) }
        toque(por) {
            if (Minhas.guardando) { aviso("Espera terminar de guardar essas"); return@toque }
            try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 78) }
            catch (_: Exception) { aviso("Não achei os arquivos do celular") }
        }
        col.addView(por, lp(-1, -2))
        val itens = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(itens, lp(-1, -2).apply { topMargin = d(14) })
        fun lista() {
            val l = Minhas.lista()
            sub.text = if (l.isEmpty()) "Tocam sem internet." else (if (l.size == 1) "1 música" else "${l.size} músicas") + " · ${(Minhas.tamanho() / 1_048_576).coerceAtLeast(1)} MB · tocam sem internet"
            itens.removeAllViews()
            if (l.isEmpty()) {
                if (!Minhas.guardando) itens.addView(txt("Ponha aqui as músicas que você já tem baixadas no celular, tipo MP3. Elas ficam guardadas no app e tocam até sem internet.", 14f, SOFT, linhas = 5).apply { gravity = Gravity.CENTER; setPadding(d(10), d(30), d(10), 0) })
                return
            }
            val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            bts.addView(txt("⤨  Aleatório", 14f, INK, true).apply { setPadding(d(16), d(10), d(16), d(10)); background = redondo(CHIP, 99); toque(this) { Fila.aleatorio = true; Fila.toca(l, l.indices.random(), "Minhas músicas"); if (!Fila.naTv) abrePlayer() } })
            bts.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            bts.addView(txt("▶", 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = Lima.degrade(d(99).toFloat()); toque(this) { Fila.aleatorio = false; Fila.toca(l, 0, "Minhas músicas"); if (!Fila.naTv) abrePlayer() } }, lp(d(52), d(52)))
            itens.addView(bts, lp(-1, -2).apply { bottomMargin = d(8) })
            l.forEachIndexed { i, f -> itens.addView(linhaMusica(f) { Fila.toca(l, i, "Minhas músicas"); if (!Fila.naTv) abrePlayer() }) }
        }
        fun pinta() {
            cart.visibility = if (Minhas.guardando) View.VISIBLE else View.GONE
            cn.text = Minhas.nome.ifBlank { "Preparando…" }; cp.text = "${Minhas.porcento}%"; barra.progress = Minhas.porcento
            cq.text = "Guardando ${Minhas.atual} de ${Minhas.total}"
        }
        Minhas.aoMudar = { nova -> seguro { pinta(); if (nova) lista() } }
        Minhas.aoAcabar = { ok, ja, ruim, cheio -> seguro {
            aviso(listOfNotNull(if (ok == 1) "1 música guardada" else if (ok > 1) "$ok músicas guardadas" else null, if (ja == 1) "1 já estava aqui" else if (ja > 1) "$ja já estavam aqui" else null,
                if (ruim == 0) null else if (cheio) "o celular está sem espaço" else if (ruim == 1) "1 não deu pra usar" else "$ruim não deram pra usar").joinToString(" · ").replaceFirstChar { it.uppercase() })
        } }
        pinta(); lista()
        return sv
    }
    private fun apagaMinha(f: Yt.Found) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Tirar “${f.musica}”?")
            .setMessage("Ela sai do SoundBeat e das suas playlists. O arquivo original do celular não é apagado.")
            .setPositiveButton("Tirar") { _, _ -> Minhas.apaga(f.id); Fila.apagada(f.id); if (aba == 4) mostraAba(4); aviso("Tirada de Minhas músicas") }
            .setNegativeButton("Cancelar", null).show()
    }

    // ================================================================ BUSCAR
    private fun telaBuscar(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(22), d(16), 0) }
        col.addView(txt("Buscar", 23f, INK, true))
        // campo de busca escuro com borda azul (igual ao resto do app)
        val campo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(Color.parseColor("#111A2E"), 14, 1, Color.parseColor("#2F5BD3")); setPadding(d(12), 0, d(8), 0) }
        campo.addView(txt("⌕", 22f, ACC))
        val et = EditText(this).apply {
            hint = "O que você quer ouvir?"; setHintTextColor(Color.parseColor("#7D8FB8")); setTextColor(INK)
            background = null; textSize = 16f; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH; setPadding(d(8), d(12), d(4), d(12))
        }
        campo.addView(et, LinearLayout.LayoutParams(0, -2, 1f))
        val limpa = txt("✕", 18f, Color.parseColor("#7D8FB8")).apply { setPadding(d(8), d(6), d(4), d(6)); visibility = View.GONE }
        campo.addView(limpa)
        col.addView(campo, lp(-1, -2).apply { topMargin = d(14) })
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val corpo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, d(6), 0, d(100)) }
        sv.addView(corpo)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        var seq = 0; var prox: String? = null; var carregando = false; var termo = ""
        var sugSeq = 0
        val achadas = ArrayList<Yt.Found>()
        val esconde = { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0) }

        fun vazio() {
            corpo.removeAllViews()
            val h = Store.buscas()
            if (h.isNotEmpty()) {
                val hr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                hr.addView(titulo("Suas buscas"), LinearLayout.LayoutParams(0, -2, 1f))
                hr.addView(txt("limpar", 12f, SOFT).apply { setPadding(d(8), d(20), 0, 0); toque(this) { Store.limpaBuscas(); vazio() } })
                corpo.addView(hr)
                h.forEach { b -> corpo.addView(linhaSugestao(b, "🕘", { busca(b) }) { et.setText(b); et.setSelection(b.length) }) }
            }
            corpo.addView(titulo("Navegar por gênero"))
            var row: LinearLayout? = null
            GENEROS.forEachIndexed { i, (n, a, b) ->
                if (i % 2 == 0) { row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; corpo.addView(row, lp(-1, d(96)).apply { bottomMargin = d(10) }) }
                val bl = blocoCor(n, a, b, 10, 17f)
                toque(bl) { abreLista(n, "$n músicas", null, Triple(n, a, b)) }
                row!!.addView(bl, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i % 2 == 0) rightMargin = d(10) })
            }
        }
        val verMais = botaoVerMais()
        fun poe(l: List<Yt.Found>) {
            val novas = l.filter { n -> achadas.none { it.id == n.id } }
            val ini = achadas.size
            achadas += novas
            corpo.removeView(verMais)
            novas.forEachIndexed { k, f -> corpo.addView(cardYt(f) { Fila.toca(achadas.toList(), ini + k, "Busca: $termo"); abrePlayer() }) }
            if (prox != null) { verMais.text = "Ver mais"; corpo.addView(verMais, lp(-1, d(52)).apply { topMargin = d(6); bottomMargin = d(10) }) }
        }
        busca = fun(t: String) {
            val q = t.trim(); if (q.isEmpty()) return
            if (et.text.toString() != q) { ignoraTexto = true; et.setText(q); et.setSelection(q.length); ignoraTexto = false }
            esconde(); Store.buscou(q)
            val my = ++seq; sugSeq++; termo = q; achadas.clear(); prox = null
            corpo.removeAllViews(); corpo.addView(txt("Procurando “$q” no YouTube…", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) })
            carregando = true
            thread {
                val p = try { Yt.busca(q) } catch (_: Exception) { null }
                ui.post {
                    if (my != seq) return@post
                    carregando = false; corpo.removeAllViews()
                    if (p == null) { corpo.addView(txt("Sem internet. Tenta de novo.", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) }); return@post }
                    if (p.list.isEmpty()) { corpo.addView(txt("Nada encontrado pra “$q”.", 14f, SOFT).apply { setPadding(0, d(16), 0, 0) }); return@post }
                    prox = p.next; poe(p.list)
                }
            }
        }
        fun mais() {
            val n = prox ?: return
            if (carregando) return
            carregando = true; val my = seq; verMais.text = "Carregando…"
            thread { val p = try { Yt.mais(n) } catch (_: Exception) { null }; ui.post { if (my != seq) return@post; carregando = false; if (p != null) { prox = p.next; poe(p.list) } else verMais.text = "Ver mais" } }
        }
        toque(verMais) { mais() }
        sv.viewTreeObserver.addOnScrollChangedListener { if (achadas.isNotEmpty() && sv.getChildAt(0).bottom - (sv.height + sv.scrollY) < d(900)) mais() }

        // sugestões enquanto digita (igual à caixa do YouTube); só busca quando aperta Enter ou toca numa sugestão
        var timer: Runnable? = null
        fun sugere(t: String) {
            val my = ++sugSeq
            thread {
                val l = try { Yt.sugestoes(t) } catch (_: Exception) { emptyList() }
                ui.post {
                    if (my != sugSeq || et.text.toString().trim() != t) return@post
                    seq++; achadas.clear(); prox = null
                    corpo.removeAllViews()
                    corpo.addView(linhaSugestao(t, "⌕", { busca(t) }, null))
                    l.filter { !it.equals(t, true) }.forEach { sg -> corpo.addView(linhaSugestao(sg, "⌕", { busca(sg) }) { et.setText(sg); et.setSelection(sg.length) }) }
                }
            }
        }
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (ignoraTexto) return
                val t = s.toString().trim()
                limpa.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
                timer?.let { ui.removeCallbacks(it) }
                if (t.isEmpty()) { seq++; sugSeq++; vazio(); return }
                timer = Runnable { sugere(t) }.also { ui.postDelayed(it, 220) }
            }
        })
        et.setOnEditorActionListener { _, _, _ -> timer?.let { ui.removeCallbacks(it) }; busca(et.text.toString()); true }
        toque(limpa) { et.setText("") }
        vazio()
        return col
    }

    // ================================================================ EDITAR PLAYLIST
    private fun editaPlaylist(n: String) {
        val musicas = Store.musicasDa(n).toMutableList()
        var nome = n; var cor = Store.corDa(n)
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false; tag = "pl+:$n" }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(12), d(16), d(110)) }
        sv.addView(col)
        fun pinta() {
            col.removeAllViews()
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(txt("‹", 34f, INK).apply { setPadding(d(4), 0, d(14), d(4)); toque(this) { fechaTela() } })
            top.addView(txt("Editar playlist", 20f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(txt("Pronto", 14f, Color.WHITE, true).apply { background = Lima.degrade(d(99).toFloat()); setPadding(d(16), d(9), d(16), d(9)); toque(this) { fechaTela() } })
            col.addView(top)
            // capa + nome
            val k = JanelaPlaylist.CORES[cor.coerceIn(0, JanelaPlaylist.CORES.size - 1)]
            col.addView(blocoCor(nome, k.second, k.third, 14, 22f), lp(d(150), d(150)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = d(14) })
            col.addView(txt("✎  Mudar o nome", 14f, ACC, true).apply {
                gravity = Gravity.CENTER; setPadding(0, d(12), 0, d(6))
                toque(this) {
                    val et = EditText(this@MainActivity).apply { setText(nome); setTextColor(INK); setSelection(nome.length) }
                    val box = FrameLayout(this@MainActivity).apply { setPadding(d(20), d(8), d(20), 0); addView(et) }
                    AlertDialog.Builder(this@MainActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Nome da playlist").setView(box)
                        .setPositiveButton("Salvar") { _, _ ->
                            val novo = et.text.toString().trim()
                            if (Store.renomeiaPlaylist(nome, novo)) { pilha.getOrNull(pilha.size - 2)?.takeIf { it.tag == "pl:$nome" }?.tag = "pl:$novo"; nome = novo; sv.tag = "pl+:$novo"; pinta() } else if (novo != nome) aviso("Já existe uma playlist com esse nome")
                        }.setNegativeButton("Cancelar", null).show()
                }
            }, lp(-1, -2))
            // cores
            col.addView(titulo("Cor da capa"))
            val cores = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            JanelaPlaylist.CORES.forEachIndexed { i, c ->
                cores.addView(View(this).apply {
                    background = degrade(Color.parseColor(c.second), Color.parseColor(c.third), 99).apply { if (i == cor) setStroke(d(3), Color.WHITE) }
                    toque(this) { cor = i; Store.poeCor(nome, i); pinta() }
                }, lp(d(40), d(40)).apply { rightMargin = d(12) })
            }
            col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(cores) })
            // músicas: subir, descer, tirar
            col.addView(titulo("Músicas (${musicas.size})"))
            if (musicas.isEmpty()) col.addView(txt("Nenhuma música ainda.", 13f, SOFT))
            musicas.forEachIndexed { i, f ->
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
                r.addView(capaView(f.capa, 6), lp(d(46), d(46)))
                val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(10), 0, d(4), 0) }
                t.addView(txt(f.musica, 14f, INK, true)); t.addView(txt(f.artista, 12f, SOFT))
                r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                fun bt(s: String, ativo: Boolean, a: () -> Unit) = txt(s, 17f, if (ativo) INK else Color.parseColor("#3A3A3A"), true).apply {
                    gravity = Gravity.CENTER; if (ativo) toque(this) { a(); Store.ordenaPlaylist(nome, musicas); pinta() }
                }
                r.addView(bt("↑", i > 0) { musicas.add(i - 1, musicas.removeAt(i)) }, lp(d(36), d(40)))
                r.addView(bt("↓", i < musicas.size - 1) { musicas.add(i + 1, musicas.removeAt(i)) }, lp(d(36), d(40)))
                r.addView(bt("✕", true) { musicas.removeAt(i) }.apply { setTextColor(Color.parseColor("#FB7185")) }, lp(d(36), d(40)))
                col.addView(r)
            }
        }
        pinta()
        abreTela(sv)
    }

    // ================================================================ COMPARTILHAR / IMPORTAR PLAYLIST
    private fun compartilhaPlaylist(n: String) {
        val l = Store.musicasDa(n).filter { !it.local }   // os arquivos do celular não vão junto
        if (l.isEmpty()) { aviso(if (Store.musicasDa(n).isEmpty()) "Põe músicas na playlist antes de compartilhar" else "As de Minhas músicas ficam só no seu celular"); return }
        if (!Conta.ligado || !Conta.logado) { aviso("Entre na sua conta pra compartilhar"); return }
        aviso("Criando o código…")
        thread {
            val letras = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            var codigo = ""; var cod = 0
            for (tentativa in 0 until 4) {
                codigo = (1..6).map { letras.random() }.joinToString("")
                cod = Conta.gravaDoc("compartilhadas/$codigo", org.json.JSONObject()
                    .put("nome", Conta.s2(n)).put("cor", Conta.n2(Store.corDa(n).toLong()))
                    .put("json", Conta.s2(org.json.JSONArray(l.take(300).map { it.json() }).toString()))
                    .put("dono", Conta.s2(Conta.uid)).put("de", Conta.s2(Store.nome.ifBlank { Conta.email.substringBefore("@") })),
                    criarSoSeNaoExiste = true, comHora = "em")
                if (cod != 409) break
            }
            ui.post { seguro {
                when (cod) {
                    200 -> {
                        val msg = "Escuta minha playlist “$n” no SoundBeat! 🎧\nNo app, vai em Sua Biblioteca › Recebeu um código de playlist? e coloca: $codigo"
                        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Código: $codigo")
                            .setMessage("Quem tiver o SoundBeat coloca esse código em Sua Biblioteca e recebe a playlist “$n”.")
                            .setPositiveButton("Mandar") { _, _ -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), "Mandar a playlist")) }
                            .setNegativeButton("Fechar", null).show()
                    }
                    403 -> aviso("Compartilhar ainda não está ligado (faltam as regras novas no Firebase)")
                    -1 -> aviso("Sem internet")
                    else -> aviso("Não deu certo agora. Tenta de novo.")
                }
            } }
        }
    }

    private fun importaPlaylist() {
        val et = EditText(this).apply {
            hint = "Ex.: K7PQ2M"; setTextColor(INK); isSingleLine = true
            filters = arrayOf(android.text.InputFilter.AllCaps(), android.text.InputFilter.LengthFilter(8))
        }
        val box = FrameLayout(this).apply { setPadding(d(20), d(8), d(20), 0); addView(et) }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Código da playlist").setView(box)
            .setPositiveButton("Pegar") { _, _ ->
                val c = et.text.toString().trim().uppercase()
                if (c.length < 4) { aviso("Código curto demais"); return@setPositiveButton }
                aviso("Procurando…")
                thread {
                    val (cod, doc) = Conta.leDoc("compartilhadas/$c")
                    ui.post { seguro {
                        when (cod) {
                            200 -> {
                                val l = try { val a = org.json.JSONArray(Conta.texto(doc, "json")); List(a.length()) { Yt.Found.de(a.getJSONObject(it)) } } catch (_: Exception) { emptyList() }
                                if (l.isEmpty()) { aviso("Essa playlist está vazia"); return@seguro }
                                val nome = Store.importaPlaylist(Conta.texto(doc, "nome"), Conta.numero(doc, "cor").toInt(), l)
                                val de = Conta.texto(doc, "de")
                                aviso("Playlist “$nome” salva" + if (de.isNotBlank()) " (de $de)" else "")
                                while (pilha.isNotEmpty()) fechaTela()
                                mostraAba(2); abrePlaylist(nome)
                            }
                            404 -> aviso("Não achei esse código. Confere as letras.")
                            -1 -> aviso("Sem internet")
                            else -> aviso("Não deu certo agora. Tenta de novo.")
                        }
                    } }
                }
            }.setNegativeButton("Cancelar", null).show()
    }

    // ================================================================ RETROSPECTIVA
    private fun tempoTxt(min: Int): String = when {
        min < 60 -> "$min min"
        min % 60 == 0 -> "${min / 60} h"
        else -> "${min / 60} h ${min % 60} min"
    }

    private fun abreRetrospectiva(dias: Int = 7) {
        val r = Store.resumo(dias)
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(12), d(16), d(110)) }
        sv.addView(col)
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(txt("‹", 34f, INK).apply { setPadding(d(4), 0, d(14), d(4)); toque(this) { fechaTela() } })
        top.addView(txt("Sua retrospectiva", 20f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(top)
        val per = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, d(12), 0, d(12)) }
        listOf(7 to "Semana", 30 to "Mês", 365 to "Ano").forEach { (n, nome) ->
            per.addView(txt(nome, 13f, if (n == dias) Color.WHITE else INK, true).apply {
                gravity = Gravity.CENTER; background = if (n == dias) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99, 1, Color.parseColor("#2B3A5C"))
                setPadding(d(16), d(8), d(16), d(8)); toque(this) { if (n != dias) { fechaTela(); abreRetrospectiva(n) } }
            }, lp(-2, -2).apply { rightMargin = d(8) })
        }
        col.addView(per)

        // o cartão (é ele que vira imagem pra postar)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(20), d(22), d(20), d(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0B1A4A"), Color.parseColor("#1440A8"), Color.parseColor("#38BDF8"))).apply { cornerRadius = d(22).toFloat() }
        }
        val periodo = when (dias) { 7 -> "nesta semana"; 30 -> "neste mês"; else -> "neste ano" }
        card.addView(Lima.etiqueta(this, "SoundBeat · retrospectiva", Color.parseColor("#BFDBFE"), 11f))
        card.addView(txt(if (Store.nome.isNotBlank()) "${Store.nome}, você ouviu" else "Você ouviu", 16f, Color.WHITE).apply { setPadding(0, d(14), 0, 0) })
        card.addView(txt(tempoTxt(r.minutos), 44f, Color.WHITE, true))
        card.addView(txt("de música $periodo · em ${r.dias} ${if (r.dias == 1) "dia" else "dias"}", 13f, Color.parseColor("#DBEAFE")))
        // barrinhas dos últimos dias (até 14)
        val barras = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM; setPadding(0, d(16), 0, d(4)) }
        val ult = r.porDia.takeLast(14); val mx = (ult.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
        ult.forEach { (_, m) -> barras.addView(View(this).apply { background = redondo(Color.argb(if (m > 0) 230 else 60, 255, 255, 255), 3) }, LinearLayout.LayoutParams(0, d(6) + d(54) * m / mx, 1f).apply { leftMargin = d(2); rightMargin = d(2) }) }
        card.addView(barras, lp(-1, d(76)))
        fun secao(t: String, itens: List<Pair<String, String>>) {
            card.addView(txt(t, 12f, Color.parseColor("#BFDBFE"), true).apply { letterSpacing = 0.08f; setPadding(0, d(16), 0, d(6)) })
            if (itens.isEmpty()) card.addView(txt("Ouça umas músicas que aparece aqui", 13f, Color.WHITE))
            itens.forEachIndexed { i, (a, b) ->
                val l = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(4), 0, d(4)) }
                l.addView(txt("${i + 1}", 16f, Color.WHITE, true), lp(d(24), -2))
                l.addView(txt(a, 15f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
                l.addView(txt(b, 12f, Color.parseColor("#DBEAFE")))
                card.addView(l)
            }
        }
        secao("ARTISTAS QUE VOCÊ MAIS OUVIU", r.artistas.take(5).map { it.first to tempoTxt(it.second) })
        secao("MÚSICAS QUE VOCÊ MAIS OUVIU", r.musicas.take(5).map { it.first.musica to tempoTxt(it.second) })
        col.addView(card, lp(-1, -2))

        val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, d(16), 0, 0) }
        bts.addView(txt("⇪  Postar / mandar", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = Lima.degrade(d(99).toFloat()); setPadding(0, d(13), 0, d(13))
            toque(this) { compartilhaImagem(card, "retrospectiva_soundbeat") }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(8) })
        if (r.musicas.isNotEmpty()) bts.addView(txt("▶  Tocar as mais ouvidas", 14f, INK, true).apply {
            gravity = Gravity.CENTER; background = redondo(CHIP, 99, 1, Color.parseColor("#2B3A5C")); setPadding(0, d(13), 0, d(13))
            toque(this) { Fila.toca(r.musicas.map { it.first }, 0, "Sua retrospectiva"); abrePlayer() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(bts)
        col.addView(txt("Conta só o que você ouviu neste celular, a partir desta versão do app.", 12f, SOFT, linhas = 3).apply { setPadding(d(4), d(14), d(4), 0) })
        abreTela(sv)
    }

    /** transforma uma parte da tela em imagem e abre o "compartilhar" (TikTok, WhatsApp, Instagram…) */
    private fun compartilhaImagem(v: View, nome: String) {
        try {
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(b); cv.drawColor(BG); v.draw(cv)
            if (Build.VERSION.SDK_INT < 29) { aviso("Tira um print da tela pra postar"); return }
            val valores = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "${nome}_${System.currentTimeMillis()}.png")
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SoundBeat")
            }
            val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: run { aviso("Não consegui salvar a imagem"); return }
            contentResolver.openOutputStream(uri)?.use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Postar a retrospectiva"))
        } catch (_: Exception) { aviso("Não deu pra criar a imagem. Tira um print da tela.") }
    }

    // ================================================================ EQUALIZADOR
    private fun abreEqualizador() {
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(12), d(16), d(110)) }
        sv.addView(col)
        fun pinta() {
            col.removeAllViews()
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(txt("‹", 34f, INK).apply { setPadding(d(4), 0, d(14), d(4)); toque(this) { fechaTela() } })
            top.addView(txt("Equalizador", 20f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
            val on = Equalizador.ligado
            top.addView(txt(if (on) "Ligado" else "Desligado", 13f, if (on) Color.WHITE else INK, true).apply {
                background = if (on) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99, 1, Color.parseColor("#2B3A5C")); setPadding(d(16), d(9), d(16), d(9))
                toque(this) { Equalizador.liga(!on); pinta() }
            })
            col.addView(top)
            val n = Equalizador.faixas()
            if (!Equalizador.funciona) {
                col.addView(txt("Este celular não deixa o SoundBeat mudar o som. Use o equalizador do próprio celular (em Configurações › Som).", 14f, SOFT, linhas = 5).apply { setPadding(d(4), d(20), d(4), 0) })
                return
            }
            col.addView(titulo("Modos prontos"))
            val modos = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            Equalizador.MODOS.forEachIndexed { i, (nome, _) ->
                val sel = on && Equalizador.modo == i
                modos.addView(txt(nome, 13f, if (sel) Color.WHITE else INK, true).apply {
                    background = if (sel) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99, 1, Color.parseColor("#2B3A5C")); setPadding(d(16), d(9), d(16), d(9))
                    toque(this) { Equalizador.usaModo(i); pinta() }
                }, lp(-2, -2).apply { rightMargin = d(8) })
            }
            col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(modos) })
            col.addView(titulo("Do seu jeito"))
            for (f in 0 until n) {
                val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CARD, 12); setPadding(d(14), d(10), d(14), d(6)) }
                val nomeF = when (f) { 0 -> "Grave"; n - 1 -> "Agudo"; else -> if (f == n / 2) "Voz" else "Médio" } + " · " + Equalizador.nomeFaixa(f)
                val valor = txt("", 12f, ACC, true)
                val h = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                h.addView(txt(nomeF, 14f, INK, true), LinearLayout.LayoutParams(0, -2, 1f)); h.addView(valor)
                r.addView(h)
                fun mostra(v: Int) { valor.text = if (v > 0) "+$v" else "$v" }
                mostra(Equalizador.nivel(f))
                r.addView(SeekBar(this).apply {
                    max = 20; progress = Equalizador.nivel(f) + 10; isEnabled = on
                    progressTintList = android.content.res.ColorStateList.valueOf(ACC); thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, user: Boolean) { if (user) { mostra(p - 10); Equalizador.muda(f, p - 10) } }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }, lp(-1, -2))
                col.addView(r, lp(-1, -2).apply { bottomMargin = d(8) })
            }
            if (!on) col.addView(txt("Ligue o equalizador lá em cima pra mexer.", 12f, SOFT).apply { setPadding(d(4), d(6), 0, 0) })
            col.addView(txt("Funciona no som tocado neste celular (não muda o som do BeatTV).", 12f, SOFT, linhas = 3).apply { setPadding(d(4), d(10), d(4), 0) })
        }
        pinta()
        abreTela(sv)
    }

    // ================================================================ BIBLIOTECA
    private var filtroBib = 0   // 0 tudo, 1 playlists, 2 artistas

    private fun telaBiblioteca(): View {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(22), d(16), d(110)) }
        sv.addView(col)

        // topo: título e botão de criar
        val topo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(txt("Sua Biblioteca", 23f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        topo.addView(txt("＋", 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = Lima.degrade(d(99).toFloat()); toque(this) { criaPlaylist(null) } }, lp(d(40), d(40)))
        col.addView(topo)

        // filtros
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, d(14), 0, d(6)) }
        listOf("Tudo", "Playlists", "Artistas").forEachIndexed { i, nome ->
            val on = i == filtroBib
            chips.addView(txt(nome, 13f, if (on) Color.WHITE else INK, true).apply {
                background = if (on) Lima.degrade(d(99).toFloat()) else redondo(CHIP, 99, 1, Color.parseColor("#2B3A5C"))
                setPadding(d(16), d(8), d(16), d(8)); toque(this) { filtroBib = i; mostraAba(2) }
            }, lp(-2, -2).apply { rightMargin = d(8) })
        }
        col.addView(chips)

        val cur = Store.curtidas(); val rec = Store.recentes(); val pls = Store.playlists()
        val mostraPl = filtroBib != 2; val mostraArt = filtroBib != 1

        if (mostraPl) {
            // cartão grande das curtidas, em azul degradê
            val hero = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(18), d(18), d(16), d(18))
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0B1A4A"), Color.parseColor("#1440A8"), Color.parseColor("#38BDF8"))).apply { cornerRadius = d(16).toFloat() }
            }
            hero.addView(iconeCurtidas(12, 4), lp(d(60), d(60)))
            val ht = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(8), 0) }
            ht.addView(txt("Músicas curtidas", 18f, Color.WHITE, true)); ht.addView(txt("${cur.size} músicas", 13f, Color.parseColor("#C7D7FA")))
            hero.addView(ht, LinearLayout.LayoutParams(0, -2, 1f))
            hero.addView(txt("▶", 20f, Color.parseColor("#1440A8"), true).apply {
                gravity = Gravity.CENTER; background = redondo(Color.WHITE, 99)
                toque(this) { val l = Store.curtidas(); if (l.isNotEmpty()) { Fila.aleatorio = false; Fila.toca(l, 0, "Músicas curtidas"); abrePlayer() } else aviso("Você ainda não curtiu músicas") }
            }, lp(d(46), d(46)))
            toque(hero) { abreCurtidas() }
            col.addView(hero, lp(-1, -2).apply { topMargin = d(10) })

            // grade de 2 colunas: recentes, playlists e "nova playlist"
            col.addView(titulo("Suas playlists"))
            val cards = ArrayList<View>()
            fun cartao(capa: View, nome: String, sub: String, abre: () -> Unit, longo: (() -> Unit)? = null): View {
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CARD, 14); setPadding(d(10), d(10), d(10), d(12)) }
                val fr = FrameLayout(this); fr.addView(capa, FrameLayout.LayoutParams(-1, -1))
                c.addView(fr, lp(-1, 0).apply { height = ((resources.displayMetrics.widthPixels - d(32) - d(12)) / 2) - d(20) })
                c.addView(txt(nome, 14f, INK, true).apply { setPadding(d(2), d(10), 0, 0) })
                c.addView(txt(sub, 12f, SOFT).apply { setPadding(d(2), d(2), 0, 0) })
                toque(c, abre)
                if (longo != null) c.setOnLongClickListener { longo(); true }
                return c
            }
            cards += cartao(FrameLayout(this).apply { background = redondo(CHIP, 10); arredonda(this, 10)
                    if (rec.isNotEmpty()) addView(capaView(rec[0].capa, 10), FrameLayout.LayoutParams(-1, -1))
                    addView(txt("🕘", 22f, Color.WHITE).apply { gravity = Gravity.CENTER; background = redondo(Color.argb(150, 11, 26, 74), 99) }, FrameLayout.LayoutParams(d(42), d(42), Gravity.CENTER)) },
                "Tocadas recentemente", "${rec.size} músicas", { abreLista("Tocadas recentemente", null, Store.recentes()) })
            pls.forEach { n ->
                val q = Store.musicasDa(n)
                cards += cartao(FrameLayout(this).apply { arredonda(this, 10); addView(mosaico(n), FrameLayout.LayoutParams(-1, -1)) },
                    n, "Playlist · ${q.size} músicas", { abrePlaylist(n) }) {
                    AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(n)
                        .setItems(arrayOf("＋  Adicionar músicas", "▶  Tocar", "✕  Apagar playlist")) { _, w ->
                            when (w) {
                                0 -> { abrePlaylist(n); abreAdicionar(n) }
                                1 -> { val l = Store.musicasDa(n); if (l.isNotEmpty()) { Fila.toca(l, 0, n); abrePlayer() } else aviso("Playlist vazia") }
                                2 -> AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Apagar “$n”?")
                                    .setPositiveButton("Apagar") { _, _ -> Store.apagaPlaylist(n); mostraAba(2) }.setNegativeButton("Não", null).show()
                            }
                        }.show()
                }
            }
            cards += cartao(FrameLayout(this).apply { background = redondo(Color.TRANSPARENT, 10, 2, Color.parseColor("#2B3A5C"))
                    addView(txt("＋", 34f, ACC, true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) },
                "Nova playlist", "Junte suas músicas", { criaPlaylist(null) })
            var row: LinearLayout? = null
            cards.forEachIndexed { i, v ->
                if (i % 2 == 0) { row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; col.addView(row, lp(-1, -2).apply { bottomMargin = d(12) }) }
                row!!.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 2 == 0) rightMargin = d(12) })
            }
            if (cards.size % 2 == 1) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }

        if (mostraPl) col.addView(txt("Recebeu um código de playlist? Toque aqui pra colocar", 13f, ACC, true, 2).apply {
            gravity = Gravity.CENTER; background = redondo(CARD, 12, 1, Color.parseColor("#2B3A5C")); setPadding(d(14), d(14), d(14), d(14)); toque(this) { importaPlaylist() }
        }, lp(-1, -2).apply { topMargin = d(4) })

        val fav = Store.artistasFavoritos()
        if (mostraArt) {
            col.addView(titulo("Artistas que você ouve"))
            if (fav.isEmpty()) col.addView(txt("Os artistas que você mais ouve e segue aparecem aqui.", 13f, SOFT, linhas = 3))
            else {
                val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                fav.forEach { a ->
                    val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, 0, d(14), 0) }
                    val cap = capaView(null, 48); capaDaBusca("$a músicas", cap)
                    c.addView(cap, lp(d(96), d(96)))
                    c.addView(txt(a, 13f, INK, true).apply { gravity = Gravity.CENTER; setPadding(0, d(8), 0, 0) }, lp(d(96), -2))
                    toque(c) { abreLista(a, "$a músicas", null) }
                    fila.addView(c)
                }
                col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(fila) })
            }
        }
        return sv
    }

    // ================================================================ MINI PLAYER
    private fun montaMini() {
        mini = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            background = redondo(Color.parseColor("#16213A"), 10); arredonda(this, 10)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(8), d(8), d(8), d(6)) }
        miniCapa = capaView(null, 6); row.addView(miniCapa, lp(d(42), d(42)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(10), 0, d(6), 0) }
        miniTit = txt("", 14f, Color.WHITE, true); miniSub = txt("", 12f, Color.parseColor("#BFDBFE"), true)
        t.addView(miniTit); t.addView(miniSub)
        row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        fun ib(res: Int, tam: Int, f: () -> Unit) = ImageView(this).apply { setImageResource(res); setPadding(d(8), d(8), d(8), d(8)); toque(this, f) }.also { row.addView(it, lp(d(tam), d(tam))) }
        miniDisp = ib(R.drawable.pl_disp, 42) { escolheOnde() }
        miniCurte = ib(R.drawable.pl_add, 42) { Fila.atual?.let { val c = Store.alternaCurtida(it); aviso(if (c) "Curtida ♥" else "Tirada das curtidas"); atualizaTudo() } }
        miniPlay = ib(R.drawable.mi_pause, 44) { Fila.alterna() }.apply { setPadding(d(11), d(11), d(11), d(11)) }
        mini.addView(row)
        miniBar = View(this).apply { background = Lima.degrade(0f) }
        mini.addView(FrameLayout(this).apply { setBackgroundColor(Color.argb(60, 255, 255, 255)); addView(miniBar, FrameLayout.LayoutParams(0, -1)) }, lp(-1, d(2)))
        toque(mini) { abrePlayer() }
        root.addView(mini, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { leftMargin = d(8); rightMargin = d(8); bottomMargin = d(72) })
    }

    private fun subTv(): String = if (!Fila.naTv) Fila.atual?.artista ?: "" else textoTv()

    private fun atualizaTudo() {
        val f = Fila.atual
        mini.visibility = if (f == null) View.GONE else View.VISIBLE
        (pages.layoutParams as FrameLayout.LayoutParams).bottomMargin = d(if (f == null) 66 else 132)
        if (f != null) {
            miniTit.text = f.musica; miniSub.text = subTv()
            if (miniCapa.tag != f.capa) Img.carrega(miniCapa, f.capa)
            if (Store.curtiu(f.id)) miniCurte.setColorFilter(ACC) else miniCurte.clearColorFilter()
            if (miniCorId != f.id) { miniCorId = f.id; Img.cor(f.capa) { c -> if (miniCorId == f.id) mini.background = redondo(c, 10) } }
            miniPlay.setImageResource(if (Fila.tocando) R.drawable.mi_pause else R.drawable.mi_play)
            if (Fila.naTv) miniDisp.setColorFilter(ACC) else miniDisp.clearColorFilter()
        }
        player?.let { pintaPlayer(it) }
        // pílula da TV no Início
        if (aba == 0 && pilha.isEmpty()) {
            val col = ((pages.getChildAt(0) as? ScrollView)?.getChildAt(0) as? LinearLayout)
            if (col != null) {
                val old = col.findViewWithTag<View>("statusTv")
                if (old != null) col.removeView(old)
                val ap = col.findViewWithTag<View>("inicioPilulas")
                if (Fila.naTv && ap != null) col.addView(statusTv(), col.indexOfChild(ap) + 1, lp(-2, -2).apply { topMargin = d(10) })
            }
        }
    }

    private val relogio = object : Runnable {
        override fun run() {
            val d = Fila.dur()
            if (Fila.atual != null && d > 0) {
                val f = (Fila.pos().toFloat() / d).coerceIn(0f, 1f)
                (miniBar.layoutParams as FrameLayout.LayoutParams).width = (mini.width * f).toInt(); miniBar.requestLayout()
                player?.let { tempoPlayer(it) }
            }
            ui.postDelayed(this, 500)
        }
    }

    // ================================================================ PLAYER (tela cheia)
    private var arrastando = false
    private var pCapa: ImageView? = null
    private var pCapaId = ""
    private var modoVideo = false        // "Mudar para vídeo": mostra o clipe do YouTube no lugar da capa
    private var extrasId = ""
    private fun abrePlayer() {
        if (player != null) { pintaPlayer(player!!); return }
        val p = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#1E3A8A"), BG, BG))
            isClickable = true
        }
        val tudo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p.addView(tudo, FrameLayout.LayoutParams(-1, -1))
        val hd = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(22), d(18), d(22), d(6)) }
        hd.addView(ImageView(this).apply { setImageResource(R.drawable.cn_desce); setPadding(d(6), d(6), d(6), d(6)); toque(this) { fechaPlayer() } }, lp(d(40), d(40)))
        val hdT = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        hdT.addView(txt("TOCANDO DA PLAYLIST", 10f, SOFT, true).apply { letterSpacing = 0.12f; gravity = Gravity.CENTER })
        hdT.addView(txt("", 13f, INK, true).apply { tag = "origem"; gravity = Gravity.CENTER })
        hd.addView(hdT, LinearLayout.LayoutParams(0, -2, 1f))
        hd.addView(txt("⋮", 26f, INK).apply { setPadding(d(10), 0, 0, 0); toque(this) { menuPlayer() } })
        tudo.addView(hd)
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; tag = "rolagem" }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(22), d(8), d(22), d(40)) }
        sv.addView(col)
        tudo.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        // capa (modo áudio) ou o vídeo de verdade (modo vídeo)
        val larg = resources.displayMetrics.widthPixels - d(44)
        val midia = FrameLayout(this)
        val capa = capaView(null, 18).apply { elevation = d(16).toFloat() }   // sem tag: o Img.carrega usa a tag da capa pra guardar o endereço
        pCapa = capa; pCapaId = ""
        midia.addView(capa, FrameLayout.LayoutParams(-1, larg))
        val quadro = FrameLayout(this).apply { tag = "quadro"; background = redondo(Color.BLACK, 14); arredonda(this, 14); visibility = View.GONE }
        // película por cima do vídeo: o toque não pausa nem abre o YouTube
        quadro.addView(View(this).apply { isClickable = true; setOnClickListener { Fila.alterna() } }, FrameLayout.LayoutParams(-1, -1))
        midia.addView(quadro, FrameLayout.LayoutParams(-1, larg * 9 / 16))
        col.addView(midia, lp(-1, -2).apply { topMargin = d(14) })

        // pílula "Mudar para vídeo / áudio"
        val modo = txt("", 12f, INK, true).apply {
            tag = "modo"; gravity = Gravity.CENTER_VERTICAL
            background = redondo(Color.argb(60, 255, 255, 255), 99); setPadding(d(12), d(6), d(14), d(6))
            toque(this) { modoVideo = !modoVideo; pintaPlayer(p); rolaPraCima(p) }
        }
        col.addView(modo, lp(-2, -2).apply { topMargin = d(16) })

        val tt = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tcol.addView(txt("", 22f, INK, true).apply { tag = "tit" }); tcol.addView(txt("", 15f, SOFT).apply { tag = "art" })
        tt.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f))
        fun ic(res: Int, tg: String, tam: Int, pad: Int, f: () -> Unit) = ImageView(this).apply { setImageResource(res); tag = tg; setPadding(d(pad), d(pad), d(pad), d(pad)); toque(this, f) }
        tt.addView(ic(R.drawable.pl_add, "hrt", 46, 8) { Fila.atual?.let { val c = Store.alternaCurtida(it); aviso(if (c) "Curtida ♥" else "Tirada das curtidas"); pintaPlayer(p); atualizaTudo() } }, lp(d(46), d(46)))
        col.addView(tt, lp(-1, -2).apply { topMargin = d(12) })
        val sb = SeekBar(this).apply {
            tag = "bar"; max = 1000; setPadding(0, d(12), 0, d(6))
            progressTintList = android.content.res.ColorStateList.valueOf(INK); thumbTintList = android.content.res.ColorStateList.valueOf(INK)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.argb(60, 255, 255, 255))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) { arrastando = true }
                override fun onStopTrackingTouch(s: SeekBar?) { arrastando = false; Fila.vai(Fila.dur() * progress / 1000) }
            })
        }
        col.addView(sb, lp(-1, -2).apply { topMargin = d(10) })
        val tm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tm.addView(txt("0:00", 11f, SOFT).apply { tag = "t1" }, LinearLayout.LayoutParams(0, -2, 1f))
        tm.addView(txt("0:00", 11f, SOFT).apply { tag = "t2" })
        col.addView(tm, lp(-1, -2).apply { leftMargin = d(16); rightMargin = d(16) })
        // controles: aleatório · anterior · play · próxima · timer
        val ctl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val shufBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        shufBox.addView(ic(R.drawable.pl_shuffle, "shuf", 40, 6) { Fila.embaralhaResto(); pintaPlayer(p) }, lp(d(40), d(40)))
        shufBox.addView(View(this).apply { tag = "shufDot"; background = redondo(ACC, 99) }, lp(d(5), d(5)))
        ctl.addView(shufBox, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(FrameLayout(this).apply { addView(ic(R.drawable.pl_prev, "ant", 44, 8) { Fila.anterior() }, FrameLayout.LayoutParams(d(44), d(44), Gravity.CENTER)) }, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(ic(R.drawable.pl_pause, "play", 76, 0) { Fila.alterna() }, lp(d(76), d(76)))
        ctl.addView(FrameLayout(this).apply { addView(ic(R.drawable.pl_next, "prox", 44, 8) { Fila.proxima() }, FrameLayout.LayoutParams(d(44), d(44), Gravity.CENTER)) }, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(FrameLayout(this).apply { addView(ic(R.drawable.pl_timer, "timer", 42, 6) { escolheTimer { pintaPlayer(p) } }, FrameLayout.LayoutParams(d(42), d(42), Gravity.CENTER)) }, LinearLayout.LayoutParams(0, d(56), 1f))
        col.addView(ctl, lp(-1, -2).apply { topMargin = d(16) })
        // linha de baixo: dispositivos (TV) · compartilhar · fila
        val bx = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bx.addView(ic(R.drawable.pl_disp, "disp", 40, 6) { escolheOnde() }, lp(d(40), d(40)))
        bx.addView(txt("", 12f, ACC, true).apply { tag = "castS"; setPadding(d(8), 0, d(8), 0); toque(this) { escolheOnde() } }, LinearLayout.LayoutParams(0, -2, 1f))
        bx.addView(ic(R.drawable.pl_share, "share", 40, 7) { compartilha() }, lp(d(40), d(40)).apply { rightMargin = d(18) })
        bx.addView(ic(R.drawable.pl_fila, "fila", 40, 6) { mostraFila() }, lp(d(40), d(40)))
        col.addView(bx, lp(-1, -2).apply { topMargin = d(22) })
        val vol = LinearLayout(this).apply { tag = "vol"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun vb(s: String, dl: Int) = txt(s, 15f, INK, true).apply { gravity = Gravity.CENTER; background = redondo(Color.argb(50, 255, 255, 255), 99); setPadding(d(14), d(8), d(14), d(8)); toque(this) { Tv.volume(dl) } }
        vol.addView(vb("🔉  −", -5)); vol.addView(txt("Volume da TV", 12f, SOFT).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f)); vol.addView(vb("+  🔊", 5))
        col.addView(vol, lp(-1, -2).apply { topMargin = d(14) })

        // rolando pra baixo: vídeos relacionados, letra, sobre o artista, artistas da música
        col.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "extras" }, lp(-1, -2).apply { topMargin = d(26) })

        root.addView(p, FrameLayout.LayoutParams(-1, -1))
        p.translationY = root.height.toFloat(); p.animate().translationY(0f).setDuration(250).start()
        player = p; extrasId = ""
        pintaPlayer(p)
    }

    private fun rolaPraCima(p: View) { p.findViewWithTag<ScrollView>("rolagem")?.smoothScrollTo(0, 0) }

    private fun fechaPlayer() {
        val p = player ?: return; player = null
        Celular.escondeVideo()      // o vídeo volta a ficar escondido; a música continua
        letraView?.let { root.removeView(it); letraView = null }
        p.animate().translationY(root.height.toFloat()).setDuration(220).withEndAction { root.removeView(p) }.start()
    }

    private var pCorId = ""
    private var pCor = Color.parseColor("#1E3A8A")
    private fun pintaPlayer(p: View) {
        val f = Fila.atual ?: return
        p.findViewWithTag<TextView>("origem").text = Fila.origem
        if (pCapaId != f.id) { pCapaId = f.id; pCapa?.let { Img.carrega(it, f.capa) } }
        if (pCorId != f.id) { pCorId = f.id; Img.cor(f.capa) { c -> if (pCorId == f.id) { pCor = c; p.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(c, Color.parseColor("#151515"), Color.parseColor("#121212"))); p.findViewWithTag<View>("cartaoLetra")?.background = redondo(c, 16) } } }
        p.findViewWithTag<TextView>("tit").text = f.musica
        p.findViewWithTag<TextView>("art").text = f.artista
        p.findViewWithTag<ImageView>("hrt").apply { if (Store.curtiu(f.id)) setColorFilter(ACC) else clearColorFilter() }
        p.findViewWithTag<ImageView>("play").setImageResource(if (Fila.tocando) R.drawable.pl_pause else R.drawable.pl_play)
        p.findViewWithTag<ImageView>("shuf").apply { if (Fila.aleatorio) clearColorFilter() else setColorFilter(Color.WHITE) }
        p.findViewWithTag<View>("shufDot").visibility = if (Fila.aleatorio) View.VISIBLE else View.INVISIBLE
        p.findViewWithTag<ImageView>("ant").alpha = if (Fila.idx > 0 || Fila.pos() > 4000) 1f else 0.35f
        p.findViewWithTag<ImageView>("timer").apply { if (Fila.timerAte > 0 || Fila.timerFimMusica) setColorFilter(ACC) else clearColorFilter() }
        p.findViewWithTag<ImageView>("disp").apply { if (Fila.naTv) setColorFilter(ACC) else clearColorFilter() }
        p.findViewWithTag<TextView>("castS").text = if (Fila.naTv) textoTv().removePrefix("Tocando no ") else ""
        p.findViewWithTag<View>("vol").visibility = if (Fila.naTv && Tv.ligado) View.VISIBLE else View.GONE
        // vídeo x áudio (na TV o celular não toca, então não tem vídeo aqui). Se der erro, fica só a capa: nunca fecha o app.
        seguro {
            val verVideo = modoVideo && !Fila.naTv && !f.local
            val quadro = p.findViewWithTag<FrameLayout>("quadro")
            if (verVideo && quadro != null) {
                pCapa?.visibility = View.GONE; quadro.visibility = View.VISIBLE; Celular.mostraVideo(quadro)
            } else {
                Celular.escondeVideo(); quadro?.visibility = View.GONE; pCapa?.visibility = View.VISIBLE
            }
            p.findViewWithTag<TextView>("modo")?.apply {
                visibility = if (Fila.naTv || f.local) View.GONE else View.VISIBLE
                text = if (modoVideo) "♪   Mudar para áudio" else "▶   Mudar para vídeo"
            }
        }
        if (extrasId != f.id) { extrasId = f.id; p.findViewWithTag<LinearLayout>("extras")?.let { ex -> seguro { montaExtras(ex, f) } } }
        tempoPlayer(p)
    }

    /** roda sem deixar um erro fechar o app (as partes novas do player e do Início são extras) */
    private fun seguro(f: () -> Unit) { try { f() } catch (e: Exception) { android.util.Log.w("SoundBeat", "parte extra falhou", e) } }

    // ---------------------------------------------------------------- partes de baixo do player
    private fun cartao(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(Color.parseColor("#242424"), 16); setPadding(d(16), d(16), d(16), d(16)) }
    private fun tituloCartao(s: String) = txt(s, 16f, INK, true).apply { setPadding(0, 0, 0, d(12)) }

    /** separa "DG e Batidão Stronda, Mc Livinho, MC Jvila" em cada artista */
    private fun artistasDe(s: String): List<String> =
        s.split(Regex("""(?i)\s*(,|&|\bfeat\.?|\bft\.?|\bpart\.?|\bpart\b|\bcom\b)\s*""")).map { it.trim().trim('(', ')', '.') }.filter { it.length > 1 }.distinctBy { it.lowercase() }.take(6)

    private fun montaExtras(ex: LinearLayout, f: Yt.Found) {
        ex.removeAllViews()
        val id = f.id
        val vivo = { extrasId == id && player != null }

        // 1) vídeos relacionados (o mesmo que o YouTube mostra do lado do vídeo)
        val rel = cartao().apply { visibility = View.GONE }
        rel.addView(tituloCartao("Vídeos relacionados"))
        val relRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rel.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(relRow) })
        ex.addView(rel, lp(-1, -2).apply { bottomMargin = d(14) })
        if (!f.local) thread {
            var l = try { Yt.relacionados(id) } catch (_: Exception) { emptyList() }
            if (l.size < 3) l = try { Yt.busca("${f.artista} músicas").list } catch (_: Exception) { emptyList() }
            val lista = l.filter { it.id != id }.take(15)
            ui.post { seguro {
                if (!vivo() || lista.isEmpty()) return@seguro
                val larg = d(210)
                lista.forEachIndexed { k, v ->
                    val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val th = FrameLayout(this).apply { background = redondo(CHIP, 10); arredonda(this, 10) }
                    th.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; Img.carrega(this, v.capa, quadrada = false) }, FrameLayout.LayoutParams(-1, -1))
                    if (v.durMs > 0) th.addView(txt(fmt(v.durMs), 11f, Color.WHITE, true).apply { background = redondo(Color.argb(210, 0, 0, 0), 5); setPadding(d(5), d(1), d(5), d(1)) },
                        FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, d(6), d(6), 0) })
                    th.addView(txt("▶", 14f, Color.BLACK, true).apply { gravity = Gravity.CENTER; background = redondo(Color.WHITE, 99) },
                        FrameLayout.LayoutParams(d(34), d(34), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, d(8), d(8)) })
                    c.addView(th, lp(larg, larg * 9 / 16))
                    c.addView(txt(v.musica, 13f, INK, true).apply { setPadding(0, d(8), 0, 0) }, lp(larg, -2))
                    c.addView(txt(v.artista, 12f, SOFT), lp(larg, -2))
                    toque(c) { modoVideo = true; Fila.toca(lista, k, "Vídeos relacionados"); player?.let { rolaPraCima(it) } }
                    c.setOnLongClickListener { menuMusica(v); true }
                    relRow.addView(c, lp(larg, -2).apply { rightMargin = d(12) })
                }
                rel.visibility = View.VISIBLE
            } }
        }

        // 2) prévia da letra (só aparece quando a letra existe)
        val let = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "cartaoLetra"; background = redondo(pCor, 16); setPadding(d(16), d(16), d(16), d(16)); visibility = View.GONE }
        ex.addView(let, lp(-1, -2).apply { bottomMargin = d(14) })
        thread {
            val l = try { Letra.busca(id, f.musica, f.artista) } catch (_: Exception) { null }
            ui.post { seguro {
                if (!vivo() || l == null) return@seguro
                let.addView(txt("Prévia da letra", 15f, Color.WHITE, true).apply { setPadding(0, 0, 0, d(14)) })
                l.linhas.take(5).forEach { ln -> let.addView(txt(ln, 19f, Color.WHITE, true, 2).apply { setPadding(0, 0, 0, d(8)) }) }
                let.addView(txt("Mostrar letra", 13f, Color.BLACK, true).apply {
                    background = redondo(Color.WHITE, 99); setPadding(d(16), d(9), d(16), d(9)); toque(this) { seguro { mostraLetra(f, l) } }
                }, lp(-2, -2).apply { topMargin = d(10) })
                toque(let) { seguro { mostraLetra(f, l) } }
                let.visibility = View.VISIBLE
            } }
        }

        // 3) sobre o artista (canal do YouTube: foto, inscritos e descrição)
        val nomes = artistasDe(f.artista)
        val principal = nomes.firstOrNull() ?: f.artista
        val sobre = cartao().apply { setPadding(0, 0, 0, d(16)); visibility = View.GONE }
        ex.addView(sobre, lp(-1, -2).apply { bottomMargin = d(14) })
        thread {
            val c = try { Yt.canal(principal) } catch (_: Exception) { null }
            ui.post { seguro {
                if (!vivo() || c == null) return@seguro
                arredonda(sobre, 16)
                val topo = FrameLayout(this)
                val foto = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = degrade(ROXO, AZUL, 0) }
                if (c.foto.isNotBlank()) Img.carrega(foto, c.foto, quadrada = false, corta = false)
                topo.addView(foto, FrameLayout.LayoutParams(-1, -1))
                topo.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(150, 0, 0, 0), Color.TRANSPARENT)) }, FrameLayout.LayoutParams(-1, d(60)))
                topo.addView(txt("Sobre o artista", 15f, Color.WHITE, true).apply { setPadding(d(16), d(14), d(16), 0) }, FrameLayout.LayoutParams(-2, -2))
                sobre.addView(topo, lp(-1, d(230)))
                val ln = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(16), d(14), d(16), 0) }
                val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                tx.addView(txt(c.nome, 18f, INK, true, 2))
                if (c.inscritos.isNotBlank()) tx.addView(txt(c.inscritos + " no YouTube", 12f, SOFT).apply { setPadding(0, d(3), 0, 0) })
                ln.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
                val seg = txt("", 13f, INK, true).apply { setPadding(d(16), d(7), d(16), d(7)) }
                fun pintaSeg() { val s = Store.segue(principal); seg.text = if (s) "Seguindo" else "Seguir"; seg.background = redondo(if (s) Color.argb(40, 90, 169, 255) else Color.TRANSPARENT, 99, 1, if (s) ACC else Color.parseColor("#888888")); seg.setTextColor(if (s) ACC else INK) }
                pintaSeg()
                toque(seg) { val s = Store.alternaSeguir(principal); pintaSeg(); aviso(if (s) "Seguindo $principal: aparece no Início" else "Deixou de seguir $principal") }
                ln.addView(seg)
                sobre.addView(ln)
                if (c.sobre.isNotBlank()) sobre.addView(txt(c.sobre, 13f, SOFT, linhas = 4).apply { setPadding(d(16), d(10), d(16), 0) })
                sobre.visibility = View.VISIBLE
            } }
        }

        // 4) conheça o artista (atalhos pra mais músicas dele)
        val conheca = cartao()
        conheca.addView(tituloCartao("Conheça $principal"))
        val cRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Músicas de $principal" to "$principal músicas", "Parecidas com $principal" to "músicas parecidas com $principal", "$principal ao vivo" to "$principal ao vivo")
            .forEachIndexed { k, (nome, q) ->
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val im = FrameLayout(this).apply { val g = GENEROS[Math.floorMod((principal + k).hashCode(), GENEROS.size)]; background = degrade(Color.parseColor(g.second), Color.parseColor(g.third), 10); arredonda(this, 10) }
                val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                im.addView(iv, FrameLayout.LayoutParams(-1, -1))
                im.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(Color.argb(200, 0, 0, 0), Color.TRANSPARENT)) }, FrameLayout.LayoutParams(-1, d(70), Gravity.BOTTOM))
                im.addView(txt(nome, 12f, Color.WHITE, true, 2).apply { setPadding(d(8), 0, d(8), d(8)) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
                capaDaBusca(q, iv)
                c.addView(im, lp(d(120), d(150)))
                toque(c) { fechaPlayer(); abreLista(nome, q, null) }
                cRow.addView(c, lp(d(120), -2).apply { rightMargin = d(10) })
            }
        conheca.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(cRow) })
        ex.addView(conheca, lp(-1, -2).apply { bottomMargin = d(14) })

        // 5) artistas nesta música (tirados do título do vídeo)
        if (nomes.size > 1) {
            val cr = cartao()
            cr.addView(tituloCartao("Artistas nesta música"))
            nomes.forEach { a ->
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
                r.addView(txt(a, 15f, INK), LinearLayout.LayoutParams(0, -2, 1f))
                r.addView(txt("Ver músicas", 12f, INK, true).apply { setPadding(d(12), d(6), d(12), d(6)); background = redondo(Color.TRANSPARENT, 99, 1, Color.parseColor("#888888")) })
                toque(r) { fechaPlayer(); abreLista(a, "$a músicas", null) }
                cr.addView(r)
            }
            ex.addView(cr, lp(-1, -2).apply { bottomMargin = d(14) })
        }
    }

    // ---------------------------------------------------------------- letra inteira (acompanha a música quando a letra tem tempo)
    private var letraView: View? = null
    private fun mostraLetra(f: Yt.Found, l: Letra.L) {
        if (letraView != null) return
        val v = FrameLayout(this).apply { background = redondo(pCor, 0); isClickable = true }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        v.addView(col, FrameLayout.LayoutParams(-1, -1))
        val hd = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(16), d(18), d(16), d(10)) }
        hd.addView(ImageView(this).apply { setImageResource(R.drawable.cn_desce); setPadding(d(6), d(6), d(6), d(6)); toque(this) { fechaLetra() } }, lp(d(40), d(40)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        t.addView(txt(f.musica, 15f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        t.addView(txt(f.artista, 12f, Color.argb(200, 255, 255, 255)).apply { gravity = Gravity.CENTER })
        hd.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        hd.addView(View(this), lp(d(40), d(40)))
        col.addView(hd)
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val lin = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(22), d(10), d(22), d(200)) }
        sv.addView(lin)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        val sinc = l.tempos.size == l.linhas.size && l.tempos.isNotEmpty()
        val views = l.linhas.mapIndexed { i, ln ->
            txt(ln, 24f, if (sinc) Color.argb(130, 0, 0, 0) else Color.WHITE, true, 4).apply {
                setPadding(0, d(8), 0, d(8))
                if (sinc) toque(this) { Fila.vai(l.tempos[i]) }    // tocar numa linha pula pra ela
            }.also { lin.addView(it) }
        }
        if (!sinc) lin.addView(txt("Esta letra não acompanha o tempo da música.", 12f, Color.argb(180, 255, 255, 255), linhas = 2).apply { setPadding(0, d(18), 0, 0) })
        lin.addView(txt("Letra: LRCLIB", 11f, Color.argb(160, 255, 255, 255)).apply { setPadding(0, d(18), 0, 0) })
        root.addView(v, FrameLayout.LayoutParams(-1, -1))
        letraView = v
        v.translationY = root.height.toFloat(); v.animate().translationY(0f).setDuration(240).start()
        if (sinc) {
            var atual = -1
            val r = object : Runnable { override fun run() {
                if (letraView !== v) return
                if (Fila.atual?.id != f.id) { fechaLetra(); return }
                try {
                val pos = Fila.pos()
                val i = l.tempos.indexOfLast { it <= pos + 300 }
                if (i != atual) {
                    atual = i
                    views.forEachIndexed { k, tv -> tv.setTextColor(when { k == i -> Color.WHITE; k < i -> Color.argb(200, 255, 255, 255); else -> Color.argb(130, 0, 0, 0) }) }
                    if (i >= 0) sv.smoothScrollTo(0, (views[i].top - sv.height / 3).coerceAtLeast(0))
                }
                } catch (_: Exception) {}
                ui.postDelayed(this, 300)
            } }
            ui.post(r)
        }
    }
    private fun fechaLetra() {
        val v = letraView ?: return; letraView = null
        v.animate().translationY(root.height.toFloat()).setDuration(200).withEndAction { root.removeView(v) }.start()
    }

    private fun compartilha() {
        val f = Fila.atual ?: return
        if (f.local) { aviso("Essa música é um arquivo do seu celular, não tem link"); return }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${f.musica} · ${f.artista}\nhttps://youtu.be/${f.id}"), "Compartilhar música"))
    }

    private fun menuPlayer() {
        val f = Fila.atual ?: return
        val rep = when (Fila.repetir) { 0 -> "Repetir: desligado"; 1 -> "Repetir: a lista"; else -> "Repetir: esta música" }
        val ops = arrayOf("↻  $rep", "♪  Pôr na playlist", "⤵  Tocar a seguir", "⇪  Compartilhar", "⏱  Timer")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(f.musica).setItems(ops) { _, w ->
            when (w) {
                0 -> { Fila.repetir = (Fila.repetir + 1) % 3; aviso(when (Fila.repetir) { 0 -> "Repetir desligado"; 1 -> "Repetindo a lista"; else -> "Repetindo esta música" }) }
                1 -> escolhePlaylist(f)
                2 -> { Fila.adicionaProxima(f); aviso("Toca depois dessa") }
                3 -> compartilha()
                4 -> escolheTimer { player?.let { pintaPlayer(it) } }
            }
        }.show()
    }

    private fun tempoPlayer(p: View) {
        val d = Fila.dur(); val pos = Fila.pos()
        if (!arrastando && d > 0) p.findViewWithTag<SeekBar>("bar").progress = (pos * 1000 / d).toInt()
        p.findViewWithTag<TextView>("t1").text = fmt(pos)
        p.findViewWithTag<TextView>("t2").text = fmt(d)
    }

    // ================================================================ FILA (gaveta de baixo)
    private var gaveta: View? = null
    private fun mostraFila() {
        if (Fila.lista.isEmpty() || gaveta != null) return
        val fundo = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); isClickable = true }
        val g = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            background = GradientDrawable().apply { setColor(Color.parseColor("#242424")); cornerRadii = FloatArray(8) { i -> if (i < 4) d(26f) else 0f } }
            setPadding(d(18), d(10), d(18), d(14))
        }
        g.addView(View(this).apply { background = redondo(Color.parseColor("#5A5A5A"), 99) }, lp(d(44), d(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = d(14) })
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.addView(col)
        g.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        // botões de baixo
        val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, d(10), 0, 0) }
        fun botao(ic: String, nome: String, on: Boolean, f: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = redondo(Color.parseColor("#333333"), 14); setPadding(d(8), d(10), d(8), d(10))
            addView(txt(ic, 24f, if (on) ACC else INK).apply { gravity = Gravity.CENTER })
            addView(txt(nome, 12f, if (on) ACC else INK, true).apply { gravity = Gravity.CENTER })
            toque(this, f)
        }
        g.addView(bts, lp(-1, -2))
        val alto = (resources.displayMetrics.heightPixels * 0.78).toInt()
        fundo.addView(g, FrameLayout.LayoutParams(-1, alto, Gravity.BOTTOM))
        root.addView(fundo, FrameLayout.LayoutParams(-1, -1))
        gaveta = fundo
        fun fecha() { val v = gaveta ?: return; gaveta = null; g.animate().translationY(alto.toFloat()).setDuration(200).withEndAction { root.removeView(v) }.start() }
        toque(fundo) { fecha() }
        // arrastar a barrinha pra baixo fecha
        g.getChildAt(0).setOnTouchListener(object : View.OnTouchListener {
            var y0 = 0f
            override fun onTouch(v: View, e: android.view.MotionEvent): Boolean {
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> y0 = e.rawY
                    android.view.MotionEvent.ACTION_MOVE -> g.translationY = (e.rawY - y0).coerceAtLeast(0f)
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> if (g.translationY > d(120)) fecha() else g.animate().translationY(0f).setDuration(150).start()
                }
                return true
            }
        })

        fun pinta() {
            col.removeAllViews(); bts.removeAllViews()
            val l = Fila.lista; val at = Fila.atual ?: return
            col.addView(txt("Fila", 24f, INK, true))
            col.addView(txt(android.text.SpannableStringBuilder("Tocando ").append(Fila.origem, android.text.style.StyleSpan(Typeface.BOLD), 0), 14f, SOFT).apply { setPadding(0, d(2), 0, d(16)) })
            // a que está tocando
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(capaView(at.capa, 6), lp(d(56), d(56)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(8), 0) }
            t.addView(txt((if (Fila.tocando) "▮▮▮ " else "") + at.musica, 16f, ACC, true))
            t.addView(txt(at.artista, 13f, SOFT))
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(txt(if (Fila.tocando) "❚❚" else "▶", 18f, Color.BLACK, true).apply { gravity = Gravity.CENTER; background = redondo(Color.WHITE, 99); toque(this) { Fila.alterna(); ui.postDelayed({ pinta() }, 300) } }, lp(d(46), d(46)))
            col.addView(r)
            // próximas
            val prox = l.drop(Fila.idx + 1)
            if (prox.isNotEmpty()) {
                val cab = when { Fila.aleatorio -> "⤨  Tocando em ordem aleatória"; Fila.continuacao.isNotEmpty() && Fila.idx + 1 >= l.size - 15 -> "A seguir · com base em ${Fila.continuacao}"; else -> "A seguir" }
                val cabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(22), 0, d(8)) }
                cabRow.addView(txt(cab, 14f, INK), LinearLayout.LayoutParams(0, -2, 1f))
                cabRow.addView(txt("Limpar", 13f, ACC, true).apply { setPadding(d(12), d(4), 0, d(4)); toque(this) { Fila.limpaProximas(); pinta() } })
                col.addView(cabRow)
            } else col.addView(txt("Procurando mais músicas parecidas…", 13f, SOFT).apply { setPadding(0, d(22), 0, 0) })
            val linhas = ArrayList<View>()
            prox.forEachIndexed { k, f ->
                val pos = Fila.idx + 1 + k
                val lin = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(8), 0, d(8)); setBackgroundColor(Color.parseColor("#242424")) }
                lin.addView(capaView(f.capa, 6), lp(d(56), d(56)))
                val tt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(8), 0) }
                tt.addView(txt(f.musica, 16f, INK)); tt.addView(txt(f.artista, 13f, SOFT))
                lin.addView(tt, LinearLayout.LayoutParams(0, -2, 1f))
                lin.addView(txt("✕", 16f, SOFT).apply { gravity = Gravity.CENTER; toque(this) { Fila.remove(pos); pinta() } }, lp(d(36), d(56)))
                val alca = txt("≡", 26f, SOFT).apply { gravity = Gravity.CENTER; setPadding(d(12), 0, d(4), 0) }
                lin.addView(alca, lp(d(46), d(56)))
                toque(lin) { Fila.pulaPara(pos); pinta() }
                lin.setOnLongClickListener {
                    AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(f.musica)
                        .setItems(arrayOf("Tocar agora", "Tirar da fila")) { _, w -> if (w == 0) Fila.pulaPara(pos) else Fila.remove(pos); pinta() }.show(); true
                }
                // segurar o ≡ e arrastar muda a ordem
                alca.setOnTouchListener(object : View.OnTouchListener {
                    var y0 = 0f; var atualK = k
                    override fun onTouch(v: View, e: android.view.MotionEvent): Boolean {
                        val h = lin.height.toFloat().coerceAtLeast(1f)
                        when (e.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> { y0 = e.rawY; atualK = k; lin.elevation = d(8f); lin.setBackgroundColor(Color.parseColor("#3A3A3A")); sv.requestDisallowInterceptTouchEvent(true) }
                            android.view.MotionEvent.ACTION_MOVE -> {
                                val dy = e.rawY - y0
                                lin.translationY = dy
                                val alvo = (k + Math.round(dy / h)).coerceIn(0, linhas.size - 1)
                                if (alvo != atualK) {
                                    atualK = alvo
                                    linhas.forEachIndexed { j, o -> if (o !== lin) o.animate().translationY(when { j in (k + 1)..alvo -> -h; j in alvo until k -> h; else -> 0f }).setDuration(120).start() }
                                }
                            }
                            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                                sv.requestDisallowInterceptTouchEvent(false)
                                if (atualK != k) Fila.move(pos, Fila.idx + 1 + atualK)
                                pinta()
                            }
                        }
                        return true
                    }
                })
                linhas += lin; col.addView(lin)
            }
            // botões
            bts.addView(botao("⤨", "Ordem aleatória", Fila.aleatorio) { Fila.embaralhaResto(); pinta() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(10) })
            val tm = when { Fila.timerFimMusica -> "Fim da música"; Fila.timerAte > 0 -> "Timer · " + ((Fila.timerAte - System.currentTimeMillis()) / 60000 + 1) + " min"; else -> "Timer" }
            bts.addView(botao("⏱", tm, Fila.timerAte > 0 || Fila.timerFimMusica) { escolheTimer { pinta() } }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        pinta()
        val ouvinteFila: () -> Unit = { if (gaveta === fundo && !arrastandoFila) pinta() }
        Fila.ouvintes += ouvinteFila
        fundo.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { Fila.ouvintes -= ouvinteFila }
        })
        g.translationY = alto.toFloat(); g.animate().translationY(0f).setDuration(240).start()
    }
    private var arrastandoFila = false

    private fun escolheTimer(depois: () -> Unit) {
        val ops = arrayOf("Desligar timer", "5 minutos", "15 minutos", "30 minutos", "45 minutos", "1 hora", "Fim da música")
        val mins = intArrayOf(0, 5, 15, 30, 45, 60, -1)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Parar a música em…").setItems(ops) { _, w ->
            Fila.timer(mins[w]); aviso(if (w == 0) "Timer desligado" else "A música para em: ${ops[w].lowercase()}"); depois()
        }.show()
    }

    // ================================================================ ONDE TOCAR (celular / BeatTV)
    /** gaveta de baixo genérica (mesmo jeito da fila) */
    private fun gaveta(fracao: Double, monta: (LinearLayout, () -> Unit) -> Unit) {
        if (gaveta != null) return
        val fundo = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); isClickable = true }
        val g = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            background = GradientDrawable().apply { setColor(Color.parseColor("#242424")); cornerRadii = FloatArray(8) { i -> if (i < 4) d(26f) else 0f } }
            setPadding(d(16), d(10), d(16), d(16))
        }
        g.addView(View(this).apply { background = redondo(Color.parseColor("#5A5A5A"), 99) }, lp(d(44), d(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = d(16) })
        val alto = (resources.displayMetrics.heightPixels * fracao).toInt()
        fundo.addView(g, FrameLayout.LayoutParams(-1, alto, Gravity.BOTTOM))
        root.addView(fundo, FrameLayout.LayoutParams(-1, -1)); gaveta = fundo
        fun fecha() { val v = gaveta ?: return; gaveta = null; g.animate().translationY(alto.toFloat()).setDuration(200).withEndAction { root.removeView(v) }.start() }
        toque(fundo) { fecha() }
        monta(g) { fecha() }
        g.translationY = alto.toFloat(); g.animate().translationY(0f).setDuration(240).start()
    }

    /** os apps não baixam uns aos outros: quem não tem pede pra quem mandou o SoundBeat */
    private val PEDE_APP = "Peça pra quem te enviou o SoundBeat."

    // ================================================================ CONNECT (onde tocar: celular / BeatTV / Bluetooth)
    private fun escolheOnde() {
        if (Tv.instalado(this)) Tv.liga(this)
        gaveta(0.82) { g, fecha ->
            val sv = ScrollView(this); val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            sv.addView(col); g.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
            col.addView(txt("Connect", 24f, INK, true).apply { setPadding(d(4), 0, 0, d(14)) })
            val f = Fila.atual
            val tocandoTxt = if (Fila.naTv && Tv.id.isNotEmpty() && Fila.lista.none { it.id == Tv.id }) Tv.titulo   // pedido da festa
                else if (f != null) "${f.musica} — ${f.artista}" else ""
            fun icone(res: Int, cor: Int?, tam: Int) = ImageView(this).apply { setImageResource(res); if (cor != null) setColorFilter(cor) }.let { it to tam }
            // cartão do aparelho que está tocando agora
            fun cartao(nome: String, sub: String, ic: Int) = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(Color.parseColor("#333333"), 22); setPadding(d(20), d(20), d(20), d(20))
                val t = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                t.addView(txt(nome, 24f, INK, true))
                if (sub.isNotEmpty()) t.addView(txt(sub, 14f, ACC, linhas = 2).apply { setPadding(0, d(6), 0, 0) })
                addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                addView(ImageView(this@MainActivity).apply { setImageResource(ic); setColorFilter(ACC) }, lp(d(44), d(44)))
            }
            // linha de outro aparelho
            fun linha(ic: Int, nome: String, sub: String?, subIc: Int?, acao: () -> Unit) = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(6), d(14), d(6), d(14))
                addView(ImageView(this@MainActivity).apply { setImageResource(ic) }, lp(d(34), d(34)))
                val t = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(d(18), 0, 0, 0) }
                t.addView(txt(nome, 18f, INK))
                if (sub != null) t.addView(LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(3), 0, 0)
                    if (subIc != null) addView(ImageView(this@MainActivity).apply { setImageResource(subIc); setColorFilter(SOFT) }, lp(d(16), d(16)))
                    addView(txt(sub, 13f, SOFT, linhas = 2).apply { setPadding(d(if (subIc != null) 7 else 0), 0, 0, 0) }) })
                addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                toque(this) { acao() }
            }
            val tvNome = when { !Tv.instalado(this) -> "BeatTV"; Tv.tvs.size == 1 -> Tv.tvs[0]; Tv.tvs.size > 1 -> "Todas as TVs"; else -> "BeatTV" }
            val tvSub = when {
                !Tv.instalado(this) -> "Precisa do BeatPlay. $PEDE_APP"
                Tv.erro.isNotEmpty() -> Tv.erro
                !Tv.ligado -> "Conectando no BeatPlay…"
                Tv.tvs.isEmpty() -> "Abra o BeatTV na TV"
                Tv.tvs.size > 1 -> "BeatTV · " + Tv.tvs.joinToString(" · ")
                else -> "BeatTV"
            }
            val tvIc = if (Tv.tvs.size > 1) R.drawable.cn_grupo else R.drawable.cn_tv
            val irTv = {
                if (!Tv.instalado(this)) android.widget.Toast.makeText(this, "Você não tem o BeatPlay. $PEDE_APP", android.widget.Toast.LENGTH_LONG).show()
                else { if (!Fila.naTv) Fila.mandaPraTv(true) else Fila.atual?.let { Fila.pulaPara(Fila.idx) }; if (Fila.atual == null) aviso("Pronto! Escolha uma música que ela toca na TV"); mostraAba(aba) }
                fecha()
            }
            if (Fila.naTv) {
                col.addView(cartao(tvNome, if (tocandoTxt.isNotEmpty()) tocandoTxt else tvSub, tvIc).apply { toque(this) { irTv() } })
                col.addView(linha(R.drawable.cn_celular, "Este telefone", null, null) { Fila.mandaPraTv(false); mostraAba(aba); fecha() }, lp(-1, -2).apply { topMargin = d(8) })
            } else {
                col.addView(cartao("Este telefone", tocandoTxt, R.drawable.cn_celular))
                col.addView(linha(tvIc, tvNome, tvSub, R.drawable.cn_cast) { irTv() }, lp(-1, -2).apply { topMargin = d(8) })
            }
            if (Fila.naTv && Tv.ligado && Tv.tvs.isNotEmpty()) {
                col.addView(txt("Volume da TV", 14f, SOFT, true).apply { setPadding(d(6), d(18), 0, d(8)) })
                val v = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                fun vb(t: String, dl: Int) = txt(t, 16f, INK, true).apply { gravity = Gravity.CENTER; background = redondo(Color.parseColor("#333333"), 14); setPadding(0, d(12), 0, d(12)); toque(this) { Tv.volume(dl) } }
                v.addView(vb("🔉  Mais baixo", -5), LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(10) }); v.addView(vb("🔊  Mais alto", 5), LinearLayout.LayoutParams(0, -2, 1f))
                col.addView(v)
            }
            col.addView(cartaoFesta { fecha(); ui.postDelayed({ if (!isFinishing) escolheOnde() }, 260) })
            col.addView(txt("Outros aparelhos", 15f, SOFT, true).apply { setPadding(d(6), d(22), 0, d(4)) })
            col.addView(linha(R.drawable.cn_caixa, "Caixinha ou fone Bluetooth", "Conecte no celular que o som sai nela", null) {
                try { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {}; fecha() })
            // botão de baixo: Bluetooth
            g.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = redondo(Color.parseColor("#2E2E2E"), 12); setPadding(0, d(14), 0, d(14))
                addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.cn_bt) }, lp(d(30), d(30)))
                addView(txt("Encontre dispositivos Bluetooth", 14f, INK).apply { gravity = Gravity.CENTER; setPadding(0, d(8), 0, 0) })
                toque(this) { try { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {}; fecha() }
            }, lp(-1, -2).apply { topMargin = d(10) })
        }
    }

    /** modo festa: QR code na TV e os amigos pedem música pelo celular deles */
    private fun cartaoFesta(reabre: () -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var visto = ""
        // quem já tem atualiza por dentro do próprio BeatPlay (o SoundBeat não baixa outros apps)
        fun abreBeatPlay() = try { startActivity(packageManager.getLaunchIntentForPackage("com.geanalves.transmiplay")!!) } catch (_: Exception) { aviso("Abra o BeatPlay pra atualizar") }
        fun botao(s: String, fundo: android.graphics.drawable.Drawable, cor: Int, f: () -> Unit) = txt(s, 16f, cor, true).apply {
            gravity = Gravity.CENTER; background = fundo; setPadding(d(8), d(13), d(8), d(13)); toque(this, f)
        }
        fun mostra() {
            val instalado = Tv.instalado(this)
            val chave = "$instalado|${Tv.ligado}|${Tv.erro}|${Tv.festa}|${Tv.festaUrl}|${Tv.pedidos}|${Tv.tvs.size}"
            if (chave == visto) return
            visto = chave
            box.removeAllViews()
            box.addView(txt("Festa", 15f, SOFT, true).apply { setPadding(d(6), d(22), 0, d(8)) })
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(Color.parseColor("#333333"), 22); setPadding(d(20), d(16), d(20), d(18)) }
            val ligada = instalado && Tv.ligado && Tv.festa == true
            c.addView(txt(if (ligada) "Festa ligada" else "Modo festa", 18f, INK, true))
            c.addView(txt(when {
                !instalado -> "A festa na TV precisa do BeatPlay. $PEDE_APP"
                Tv.erro.isNotEmpty() -> Tv.erro
                !Tv.ligado -> "Conectando no BeatPlay…"
                Tv.festa == null -> "O BeatPlay está desatualizado. Abra ele e toque em atualizar pra começar a festa por aqui."
                ligada && Tv.tvs.isEmpty() -> "Abra o BeatTV na TV pra aparecer o QR code."
                ligada && Tv.pedidos > 0 -> if (Tv.pedidos == 1) "1 pedido de amigo na fila. Ele toca antes da sua playlist." else "${Tv.pedidos} pedidos de amigos na fila. Eles tocam antes da sua playlist."
                ligada -> "Os amigos leem o QR code na TV e pedem música. Os pedidos tocam antes da sua playlist."
                else -> "Os amigos no mesmo Wi-Fi leem o QR code na TV e pedem música pelo celular deles."
            }, 14f, SOFT, linhas = 3).apply { setPadding(0, d(4), 0, d(14)) }, lp(-1, -2))
            when {
                !instalado || !Tv.ligado -> {}
                Tv.festa == null -> c.addView(botao("Abrir o BeatPlay", Lima.degrade(d(99).toFloat()), Color.WHITE) { abreBeatPlay() }, lp(-1, -2))
                ligada -> {
                    val l = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    if (Tv.festaUrl.isNotEmpty()) l.addView(botao("Mandar link", Lima.degrade(d(99).toFloat()), Color.WHITE) {
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "Põe sua música na festa (no mesmo Wi-Fi): ${Tv.festaUrl}"), "Mandar o link"))
                    }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = d(10) })
                    l.addView(botao("Encerrar", redondo(Color.parseColor("#454545"), 99), INK) { Tv.festa(false); aviso("Festa encerrada") }, LinearLayout.LayoutParams(0, -2, 1f))
                    c.addView(l, lp(-1, -2))
                }
                else -> c.addView(botao("Começar a festa", Lima.degrade(d(99).toFloat()), Color.WHITE) {
                    Tv.festa(true)
                    if (!Fila.naTv) { Fila.mandaPraTv(true); mostraAba(aba); reabre() }   // a festa é na TV: a música vai junto
                    aviso(if (Tv.tvs.isEmpty()) "Festa ligada! Abra o BeatTV na TV" else "Festa ligada! O QR code está na TV")
                }, lp(-1, -2))
            }
            box.addView(c, lp(-1, -2))
        }
        // enquanto a gaveta está aberta, acompanha o BeatPlay
        val ouvinte = { mostra() }
        box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { Fila.ouvintes.add(ouvinte); mostra() }
            override fun onViewDetachedFromWindow(v: View) { Fila.ouvintes.remove(ouvinte) }
        })
        mostra()
        return box
    }

    // ================================================================ nome + atualização
    private fun perguntaNome() {
        // mudar o nome (o nome é colocado no cadastro, ao criar a conta)
        val et = EditText(this).apply {
            hint = "Seu nome"; setText(Store.nome.trim()); setSelection(text.length); setPadding(d(20), d(14), d(20), d(14))
            isSingleLine = true; filters = arrayOf(android.text.InputFilter.LengthFilter(20))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Seu nome")
            .setMessage("Como você quer ser chamado?").setView(et)
            .setPositiveButton("Salvar") { _, _ ->
                val n = et.text.toString().trim().take(20)
                if (n.isNotEmpty()) { Store.nome = n; while (pilha.isNotEmpty()) fechaTela(); mostraAba(aba) }
            }
            .setNegativeButton("Cancelar", null).show()
    }

    // painel de atualização: baixa dentro do app, mostra a barra e abre o instalador do Android
    private var painelUpdate: LinearLayout? = null
    private var barraUpdate: android.widget.ProgressBar? = null
    private var textoUpdate: TextView? = null
    private var botaoUpdate: TextView? = null
    private var escondeuUpdate = 0      // versão que a pessoa mandou esconder ("Depois")
    private var abriuInstalador = 0     // versão cujo instalador já abriu sozinho uma vez

    private fun avisoAtualizacao() {
        if (isFinishing || !montou) return
        // o instalador do Android pediu confirmação: abre a tela dele
        Updater.pegaConfirmacao()?.let { try { startActivity(it) } catch (_: Exception) {} }
        val r = Updater.release
        val st = Updater.stage
        if (r == null || st == Updater.Stage.IDLE) { painelUpdate?.visibility = View.GONE; return }
        if (escondeuUpdate == r.version) { painelUpdate?.visibility = View.GONE; return }
        val p = painelUpdate ?: montaPainelUpdate()
        p.visibility = View.VISIBLE
        val txt = textoUpdate!!; val bar = barraUpdate!!; val bt = botaoUpdate!!
        when (st) {
            Updater.Stage.AVAILABLE -> { txt.text = "Começando a baixar…"; bar.isIndeterminate = true; bar.visibility = View.VISIBLE; bt.text = "Baixando…" }
            Updater.Stage.DOWNLOADING -> {
                txt.text = "Baixando a versão 1.${r.version}… ${Updater.percent}%"
                bar.visibility = View.VISIBLE
                if (Updater.percent > 0) { bar.isIndeterminate = false; bar.progress = Updater.percent } else bar.isIndeterminate = true
                bt.text = "Baixando…"
            }
            Updater.Stage.READY -> {
                bar.isIndeterminate = false; bar.progress = 100; bar.visibility = View.VISIBLE
                if (Updater.needsPermission(this)) {
                    txt.text = "Pronta! Na primeira vez, o Android pede para você permitir instalar apps do SoundBeat."
                    bt.text = "Permitir e instalar"
                } else {
                    txt.text = Updater.message.ifBlank { "Pronta! No instalador, toque em Instalar." }
                    bt.text = "Instalar"
                    // abre o instalador sozinho, uma vez por versão
                    if (abriuInstalador != r.version) { abriuInstalador = r.version; Updater.install(this) }
                }
            }
            Updater.Stage.INSTALLING -> { txt.text = "Abrindo o instalador… toque em Instalar."; bar.visibility = View.GONE; bt.text = "Instalando…" }
            Updater.Stage.ERROR -> { txt.text = Updater.message.ifBlank { "Não deu certo. Tente de novo." }; bar.visibility = View.GONE; bt.text = "Tentar de novo" }
            Updater.Stage.REINSTALAR -> {
                bar.visibility = View.GONE
                txt.text = if (!Updater.foiProNavegador) TEXTO_REINSTALAR
                    else "Agora desinstale este SoundBeat e abra o arquivo SoundBeat.apk que baixou. Depois é só entrar na sua conta."
                bt.text = if (!Updater.foiProNavegador) "Baixar a versão nova" else "Desinstalar este"
            }
            else -> {}
        }
    }

    private fun montaPainelUpdate(): LinearLayout {
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = redondo(Color.parseColor("#141B2B"), 18, 1, Color.parseColor("#24375E"))
            setPadding(d(16), d(14), d(16), d(14)); elevation = d(12).toFloat()
            isClickable = true
        }
        val topo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(txt("Versão nova do SoundBeat", 15f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        topo.addView(txt("Depois", 13f, SOFT, true).apply {
            setPadding(d(10), d(6), d(4), d(6))
            toque(this) { escondeuUpdate = Updater.release?.version ?: 0; painelUpdate?.visibility = View.GONE }
        })
        p.addView(topo)
        val t = txt("", 13f, SOFT, linhas = 7)
        p.addView(t, lp(-1, -2).apply { topMargin = d(6) })
        val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(ACC)
            indeterminateTintList = android.content.res.ColorStateList.valueOf(ACC)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#3A3A3A"))
        }
        p.addView(bar, lp(-1, d(8)).apply { topMargin = d(10) })
        val bt = txt("Baixando…", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ROXO, AZUL)).apply { cornerRadius = d(99).toFloat() }
            setPadding(0, d(11), 0, d(11))
            toque(this) { seguro { botaoAtualizacao() } }
        }
        p.addView(bt, lp(-1, -2).apply { topMargin = d(12) })
        p.addView(txt("O Android sempre pede para você tocar em Instalar.", 11f, SOFT, linhas = 2), lp(-1, -2).apply { topMargin = d(8) })
        painelUpdate = p; barraUpdate = bar; textoUpdate = t; botaoUpdate = bt
        root.addView(p, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            leftMargin = d(12); rightMargin = d(12); bottomMargin = d(140)
        })
        return p
    }

    private fun botaoAtualizacao() {
        when (Updater.stage) {
            Updater.Stage.DOWNLOADING, Updater.Stage.INSTALLING -> return
            Updater.Stage.READY -> { Updater.clearMessage(); Updater.installOrAsk(this) }
            Updater.Stage.REINSTALAR -> if (!Updater.foiProNavegador) Updater.abreDownload(this) else Updater.abreDesinstalar(this)
            Updater.Stage.AVAILABLE, Updater.Stage.ERROR -> {
                Updater.clearMessage()
                if (Updater.release == null) Updater.check(this, force = true, autoDownload = true)
                else Updater.download(this, thenInstall = !Updater.needsPermission(this))
            }
            else -> {}
        }
        avisoAtualizacao()
    }
}
