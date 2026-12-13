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
    private val BG = Color.parseColor("#121212")
    private val CARD = Color.parseColor("#2A2A2A")
    private val CHIP = Color.parseColor("#2A2A2A")
    private val INK = Color.parseColor("#F1F5FF")
    private val SOFT = Color.parseColor("#B3B3B3")
    private val ACC = Color.parseColor("#C084FC")
    private val ROXO = Color.parseColor("#6D28D9")
    private val AZUL = Color.parseColor("#2563EB")
    private val GENEROS = listOf(
        Triple("Piseiro", "#F97316", "#7C2D12"), Triple("Sertanejo", "#EC4899", "#4C0519"), Triple("Funk", "#22D3EE", "#164E63"),
        Triple("Pagode", "#A3E635", "#365314"), Triple("Forró", "#A78BFA", "#2E1065"), Triple("Arrocha", "#FACC15", "#713F12"),
        Triple("Gospel", "#38BDF8", "#0C4A6E"), Triple("Rap", "#F43F5E", "#4C0519"), Triple("Eletrônica", "#2DD4BF", "#134E4A"),
        Triple("Brega", "#FB7185", "#881337"), Triple("Reggae", "#4ADE80", "#14532D"), Triple("Rock", "#94A3B8", "#1E293B"))

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var pages: FrameLayout
    private val telas = arrayOfNulls<View>(4)
    private var aba = 0
    private val pilha = ArrayList<View>()       // telas abertas por cima (playlist)
    private lateinit var nav: LinearLayout
    private lateinit var mini: LinearLayout
    private lateinit var miniCapa: ImageView
    private lateinit var miniTit: TextView
    private lateinit var miniSub: TextView
    private lateinit var miniPlay: TextView
    private lateinit var miniBar: View
    private lateinit var miniCurte: TextView
    private var miniCorId = ""
    private var player: View? = null
    private val ouvinte: () -> Unit = { atualizaTudo() }

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun d(v: Float) = v * resources.displayMetrics.density

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Store.init(this); Fila.init(this)
        window.statusBarColor = BG; window.navigationBarColor = Color.parseColor("#0A0A0A")
        root = FrameLayout(this).apply { setBackgroundColor(BG) }
        Celular.prende(root)
        pages = FrameLayout(this)
        root.addView(pages, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = d(66) })
        montaMini(); montaNav()
        setContentView(root)
        mostraAba(0)
        Fila.ouvintes += ouvinte
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (Store.nome.isBlank()) ui.postDelayed({ perguntaNome() }, 600)
        ui.post(relogio)
    }

    override fun onResume() {
        super.onResume()
        Updater.listener = { avisoAtualizacao() }
        Updater.check(this, autoDownload = true)
        atualizaTudo()
    }
    override fun onPause() { super.onPause(); Updater.listener = null }
    override fun onDestroy() { Fila.ouvintes -= ouvinte; ui.removeCallbacks(relogio); super.onDestroy() }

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
            gaveta != null -> { root.removeView(gaveta); gaveta = null }
            player != null -> fechaPlayer()
            pilha.isNotEmpty() -> fechaTela()
            aba != 0 -> mostraAba(0)
            else -> moveTaskToBack(true)   // continua tocando
        }
    }

    // ================================================================ peças de tela
    private fun txt(s: CharSequence, size: Float = 14f, color: Int = INK, bold: Boolean = false, linhas: Int = 1) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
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
    private fun blocoCor(nome: String, c1: String, c2: String, r: Int, tam: Float = 15f) = FrameLayout(this).apply {
        background = degrade(Color.parseColor(c1), Color.parseColor(c2), r)
        addView(txt(nome, tam, Color.WHITE, true).apply { gravity = Gravity.CENTER; setShadowLayer(d(4f), 0f, d(1f), Color.argb(120, 0, 0, 0)) },
            FrameLayout.LayoutParams(-1, -1))
    }

    // ================================================================ navegação
    private val NAV = listOf(
        Triple(R.drawable.nav_inicio, "Início", false), Triple(R.drawable.nav_buscar, "Buscar", false),
        Triple(R.drawable.nav_biblioteca, "Sua Biblioteca", false), Triple(R.drawable.nav_logo, "SoundBeat", true),
        Triple(R.drawable.nav_criar, "Criar", false))

    private fun montaNav() {
        nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(235, 10, 10, 10), Color.parseColor("#0A0A0A"))); gravity = Gravity.CENTER_VERTICAL }
        NAV.forEachIndexed { i, (ic, nome, colorido) ->
            val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; tag = i }
            b.addView(ImageView(this).apply { setImageResource(ic); tag = "ic" }, lp(d(if (colorido) 30 else 24), d(if (colorido) 30 else 24)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            b.addView(txt(nome, 11f, SOFT).apply { gravity = Gravity.CENTER; setPadding(0, d(if (colorido) 1 else 4), 0, 0) })
            toque(b) {
                if (i == 4) { criaPlaylist(null); return@toque }
                while (pilha.isNotEmpty()) fechaTela(); mostraAba(i)
            }
            nav.addView(b, LinearLayout.LayoutParams(0, -1, 1f))
        }
        root.addView(nav, FrameLayout.LayoutParams(-1, d(66), Gravity.BOTTOM))
    }

    private fun mostraAba(i: Int) {
        aba = i
        if (i == 0 || i == 2 || i == 3 || telas[i] == null) telas[i] = when (i) { 0 -> telaInicio(); 1 -> telaBuscar(); 2 -> telaBiblioteca(); else -> telaSoundBeat() }
        pages.removeAllViews(); pages.addView(telas[i], FrameLayout.LayoutParams(-1, -1))
        for (k in 0 until nav.childCount) {
            val b = nav.getChildAt(k) as LinearLayout
            val on = k == i
            (b.getChildAt(0) as ImageView).apply { if (NAV[k].third) alpha = if (on) 1f else 0.6f else { setColorFilter(if (on) Color.WHITE else SOFT); alpha = 1f } }
            (b.getChildAt(1) as TextView).setTextColor(if (on) INK else SOFT)
        }
    }

    // ================================================================ CRIAR / PLAYLISTS
    private fun criaPlaylist(primeira: Yt.Found?) {
        val et = EditText(this).apply { hint = "Nome da playlist"; setPadding(d(20), d(14), d(20), d(14)) }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Criar playlist").setView(et)
            .setPositiveButton("Criar") { _, _ ->
                val n = et.text.toString().trim()
                if (!Store.criaPlaylist(n)) { aviso(if (n.isEmpty()) "Põe um nome" else "Já existe uma com esse nome"); return@setPositiveButton }
                primeira?.let { Store.poeNaPlaylist(n, it) }
                aviso("Playlist “$n” criada"); if (aba == 2) mostraAba(2)
                if (primeira == null) abrePlaylist(n)
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun escolhePlaylist(f: Yt.Found) {
        val pls = Store.playlists()
        val ops = (listOf("＋  Nova playlist") + pls.map { "♪  $it" }).toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Pôr na playlist").setItems(ops) { _, w ->
            if (w == 0) criaPlaylist(f) else { val n = pls[w - 1]; aviso(if (Store.poeNaPlaylist(n, f)) "Foi pra “$n”" else "Já está em “$n”") }
        }.show()
    }

    private fun abrePlaylist(n: String) {
        val l = Store.musicasDa(n)
        abreLista(n, null, l, Triple(n, "#6D28D9", "#2563EB"))
        if (l.isEmpty()) aviso("Playlist vazia: use o ⋮ de uma música › Pôr na playlist")
    }

    // ================================================================ SOUNDBEAT (logo)
    private fun telaSoundBeat(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(d(20), d(30), d(20), d(100)) }
        sv.addView(col)
        col.addView(ImageView(this).apply { setImageResource(R.drawable.logo_soundbeat) }, lp(d(200), d(200)))
        col.addView(txt("Sua música no celular e no BeatTV", 14f, SOFT).apply { gravity = Gravity.CENTER; setPadding(0, d(4), 0, d(20)) })
        fun cartao(titulo: String, sub: String, bt: String, f: () -> Unit) {
            val c = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(CARD, 14); setPadding(d(16), d(14), d(14), d(14)) }
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            t.addView(txt(titulo, 16f, INK, true)); t.addView(txt(sub, 12f, SOFT, linhas = 3))
            c.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            c.addView(txt(bt, 13f, Color.BLACK, true).apply { background = redondo(Color.WHITE, 99); setPadding(d(14), d(8), d(14), d(8)); toque(this, f) })
            col.addView(c, lp(-1, -2).apply { bottomMargin = d(12) })
        }
        cartao(if (Fila.naTv) "Tocando no BeatTV" else "Tocar no BeatTV", if (Fila.naTv) textoTv().removePrefix("BeatTV: ") else "Manda as músicas pras TVs (precisa do BeatPlay)",
            if (Fila.naTv) "Trocar" else "Ligar") { escolheOnde() }
        cartao("Seu nome", Store.nome.ifBlank { "Não colocado" }, "Mudar") { perguntaNome() }
        cartao("Playlists", "${Store.playlists().size} criadas · ${Store.curtidas().size} curtidas", "Criar") { criaPlaylist(null) }
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        cartao("Atualização", "Versão $v", "Procurar") { avisouUpdate = false; aviso("Procurando versão nova…"); Updater.check(this, autoDownload = true) }
        return sv
    }

    private fun abreTela(v: View) {
        pilha += v
        pages.addView(v, FrameLayout.LayoutParams(-1, -1))
        v.translationX = d(40).toFloat(); v.alpha = 0f
        v.animate().translationX(0f).alpha(1f).setDuration(200).start()
    }
    private fun fechaTela() { val v = pilha.removeAt(pilha.size - 1); pages.removeView(v) }

    // ================================================================ INÍCIO
    private fun saudacao(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val s = when (h) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
        return if (Store.nome.isBlank()) s else "$s, ${Store.nome}"
    }

    private fun botaoTv(): View = FrameLayout(this).apply {
        background = redondo(if (Fila.naTv) ACC else CHIP, 99)
        addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_cast); setColorFilter(if (Fila.naTv) Color.parseColor("#1A0533") else ACC) },
            FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER))
        toque(this) { escolheOnde() }
    }

    private fun telaInicio(): View {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(14), d(16), d(90)) }
        sv.addView(col)
        // topo: bolinha com a sua letra + pílulas + botão da TV
        val hd = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val nomeLetra = Store.nome.trim().take(1).uppercase().ifBlank { "♪" }
        hd.addView(txt(nomeLetra, 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(ROXO, AZUL)).apply { shape = GradientDrawable.OVAL }
            toque(this) { perguntaNome() }
        }, lp(d(38), d(38)))
        val pills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(d(10), 0, 0, 0) }
        listOf("Tudo", "Curtidas", "Recentes", "Artistas").forEachIndexed { i, n ->
            val p = txt(n, 14f, if (i == 0) Color.parseColor("#1A0533") else INK, i == 0).apply {
                background = redondo(if (i == 0) ACC else CHIP, 99); setPadding(d(16), d(8), d(16), d(8))
            }
            toque(p) { when (i) { 1 -> abreLista("Músicas curtidas", null, Store.curtidas(), Triple("Curtidas", "#6D28D9", "#2563EB")); 2 -> abreLista("Tocadas recentemente", null, Store.recentes()); 3 -> mostraAba(2) } }
            pills.addView(p, lp(-2, -2).apply { rightMargin = d(8) })
        }
        hd.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(pills) }, LinearLayout.LayoutParams(0, -2, 1f))
        hd.addView(botaoTv(), lp(d(38), d(38)).apply { leftMargin = d(6) })
        col.addView(hd)
        if (Fila.naTv) col.addView(statusTv(), lp(-2, -2).apply { topMargin = d(10) })

        // 8 atalhos com a capa de verdade (2 colunas)
        val fav = Store.artistasFavoritos()
        val atalhos = listOf(
            "Mais tocadas 2026" to "mais tocadas brasil 2026",
            "Top Brasil" to "top 50 brasil músicas",
            "Piseiro atualizado" to "piseiro 2026 atualizado",
            "Forró e Piseiro" to "forró e piseiro 2026",
            "Pra festa" to "músicas pra festa animada",
            "Modão" to "modão sertanejo raiz",
            "Pagode" to "pagode 2026",
            (if (fav.isNotEmpty()) "Rádio de ${fav[0]}" else "Funk") to (if (fav.isNotEmpty()) "${fav[0]} músicas" else "funk 2026"))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (r in 0..3) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0..1) {
                val (n, q) = atalhos[r * 2 + c]
                val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(CARD, 6); arredonda(this, 6) }
                val g = GENEROS[(r * 2 + c) % GENEROS.size]
                val cap = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = degrade(Color.parseColor(g.second), Color.parseColor(g.third), 0) }
                box.addView(cap, lp(d(56), d(56)))
                box.addView(txt(n, 13f, INK, true, 2).apply { setPadding(d(10), 0, d(6), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
                toque(box) { abreLista(n, q, null) }
                capaDaBusca(q, cap)
                row.addView(box, LinearLayout.LayoutParams(0, d(56), 1f).apply { if (c == 0) rightMargin = d(8) })
            }
            grid.addView(row, lp(-1, -2).apply { topMargin = d(8) })
        }
        col.addView(grid, lp(-1, -2).apply { topMargin = d(10) })

        // destaque grande
        val dest = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = redondo(CARD, 18); setPadding(d(14), d(14), d(14), d(14)) }
        val bf = FrameLayout(this).apply { background = degrade(ROXO, AZUL, 12); arredonda(this, 12) }
        val bimg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        bf.addView(bimg, FrameLayout.LayoutParams(-1, -1))
        bf.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.argb(200, 0, 0, 0), Color.TRANSPARENT)) }, FrameLayout.LayoutParams(-1, -1))
        bf.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(14), d(12), d(14), d(12))
            addView(txt("DESTAQUE", 11f, Color.WHITE, true).apply { background = redondo(Color.argb(140, 0, 0, 0), 6); setPadding(d(8), d(3), d(8), d(3)) }, lp(-2, -2))
            addView(txt("AS MAIS\nTOCADAS", 30f, Color.WHITE, true, 2).apply { setPadding(0, d(10), 0, 0); setShadowLayer(d(6f), 0f, d(2f), Color.BLACK) })
            addView(txt("BRASIL 2026", 16f, Color.parseColor("#FDE047"), true))
        }, FrameLayout.LayoutParams(-1, -1))
        val w = resources.displayMetrics.widthPixels - d(60)
        dest.addView(bf, lp(-1, w * 9 / 16))
        val dr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(4), d(14), 0, 0) }
        dr.addView(txt("SoundBeat Brasil", 17f, INK), LinearLayout.LayoutParams(0, -2, 1f))
        val ouca = txt("Ouça agora", 15f, Color.BLACK, true).apply { gravity = Gravity.CENTER; background = redondo(Color.WHITE, 99); setPadding(d(20), d(11), d(20), d(11)) }
        dr.addView(ouca)
        dest.addView(dr)
        val qDest = "mais tocadas brasil 2026"
        capaDaBusca(qDest, bimg)
        toque(ouca) { tocaBusca(qDest, "As mais tocadas") }
        toque(bf) { abreLista("As mais tocadas", qDest, null) }
        col.addView(dest, lp(-1, -2).apply { topMargin = d(26) })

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

    private fun tituloGrande(s: String) = txt(s, 22f, INK, true, 2).apply { setPadding(0, d(30), 0, d(12)) }

    /** toca direto as músicas de uma busca */
    private fun tocaBusca(q: String, nome: String) {
        aviso("Carregando…")
        thread { val p = try { Yt.busca(q) } catch (_: Exception) { null }; ui.post { if (p != null && p.list.isNotEmpty()) { Fila.toca(p.list, 0, nome); abrePlayer() } else aviso("Sem internet") } }
    }

    /** pílula "📺 BeatTV: Sala" mostrando se a TV está conectada */
    private fun statusTv(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; tag = "statusTv"
        val ok = Tv.ligado && Tv.tvs.isNotEmpty()
        background = if (ok) degrade(Color.parseColor("#9333EA"), Color.parseColor("#3B82F6"), 99, GradientDrawable.Orientation.LEFT_RIGHT) else redondo(CHIP, 99, 1, Color.parseColor("#3B3670"))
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
        if (Fila.atual?.id == f.id) th.addView(txt("▶ Tocando", 12f, Color.parseColor("#1A0533"), true).apply {
            background = redondo(ACC, 6); setPadding(d(8), d(3), d(8), d(3))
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
        gravity = Gravity.CENTER; background = redondo(CHIP, 99, 1, Color.parseColor("#3B3670"))
    }

    private fun titulo(s: String) = txt(s, 19f, INK, true).apply { setPadding(0, d(22), 0, d(10)) }

    private val capaCache = HashMap<String, String>()
    /** põe na capinha a capa da primeira música daquela busca */
    private fun capaDaBusca(q: String, iv: ImageView) {
        capaCache[q]?.let { Img.carrega(iv, it); return }
        thread { try { Yt.busca(q).list.firstOrNull()?.capa?.let { c -> capaCache[q] = c; ui.post { Img.carrega(iv, c) } } } catch (_: Exception) {} }
    }

    // ================================================================ LISTA (playlist / mix / artista)
    private fun abreLista(nome: String, busca: String?, pronta: List<Yt.Found>?, cor: Triple<String, String, String>? = null) {
        val musicas = ArrayList<Yt.Found>()
        var prox: String? = null
        var carregando = false
        val sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(12), d(16), d(100)) }
        sv.addView(col)
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(txt("‹", 34f, INK).apply { setPadding(d(4), 0, d(16), d(4)); toque(this) { fechaTela() } })
        col.addView(top)
        val g = cor ?: GENEROS[Math.floorMod(nome.hashCode(), GENEROS.size)]
        val capa = FrameLayout(this)
        capa.addView(blocoCor(nome.removeSuffix(" Mix"), g.second, g.third, 14, 26f), FrameLayout.LayoutParams(-1, -1))
        val capaImg = capaView(null, 14, Color.TRANSPARENT)
        if (cor == null) capa.addView(capaImg, FrameLayout.LayoutParams(-1, -1))
        col.addView(capa, lp(d(220), d(220)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = d(4) })
        col.addView(txt(nome, 24f, INK, true).apply { setPadding(0, d(18), 0, 0) })
        val info = txt(if (pronta != null) "${pronta.size} músicas" else "Carregando…", 13f, SOFT)
        col.addView(info)
        val bts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val play = txt("▶", 24f, Color.parseColor("#1A0533"), true).apply { gravity = Gravity.CENTER; background = redondo(ACC, 99) }
        val shuf = txt("⤨  Aleatório", 14f, INK, true).apply { setPadding(d(16), d(10), d(16), d(10)); background = redondo(CHIP, 99) }
        bts.addView(shuf); bts.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); bts.addView(play, lp(d(58), d(58)))
        col.addView(bts, lp(-1, -2).apply { topMargin = d(12); bottomMargin = d(8) })
        toque(play) { if (musicas.isNotEmpty()) { Fila.aleatorio = false; Fila.toca(musicas, 0, nome); abrePlayer() } }
        toque(shuf) { if (musicas.isNotEmpty()) { Fila.aleatorio = true; Fila.toca(musicas, (musicas.indices).random(), nome); abrePlayer() } }
        val itens = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(itens)
        val verMais = botaoVerMais()
        col.addView(verMais, lp(-1, d(52)).apply { topMargin = d(14) })
        verMais.visibility = View.GONE
        fun poe(l: List<Yt.Found>) {
            val novas = l.filter { n -> musicas.none { it.id == n.id } }
            val ini = musicas.size
            musicas += novas
            novas.forEachIndexed { k, f -> itens.addView(linhaMusica(f) { Fila.toca(musicas, ini + k, nome); abrePlayer() }) }
            info.text = "${musicas.size} músicas"
            if (cor == null && ini == 0) musicas.firstOrNull()?.let { Img.carrega(capaImg, it.capa) }
        }
        fun carrega() {
            if (busca == null || carregando || (musicas.isNotEmpty() && prox == null)) return
            carregando = true
            verMais.text = "Carregando…"
            thread {
                val p = try { prox?.let { Yt.mais(it) } ?: Yt.busca(busca) } catch (_: Exception) { null }
                ui.post {
                    carregando = false
                    if (p != null) { prox = p.next; poe(p.list) } else if (musicas.isEmpty()) info.text = "Sem internet. Tenta de novo."
                    verMais.text = "Ver mais"
                    verMais.visibility = if (prox != null || p == null) View.VISIBLE else View.GONE
                }
            }
        }
        toque(verMais) { carrega() }
        if (pronta != null) poe(pronta) else carrega()
        sv.viewTreeObserver.addOnScrollChangedListener {
            if (sv.getChildAt(0).bottom - (sv.height + sv.scrollY) < d(600)) carrega()
        }
        abreTela(sv)
    }

    private fun linhaMusica(f: Yt.Found, aoTocar: () -> Unit): View {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
        r.addView(capaView(f.capa, 6), lp(d(54), d(54)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(6), 0) }
        t.addView(txt(f.musica, 15f, if (Fila.atual?.id == f.id) ACC else INK, true))
        t.addView(txt(listOf(f.artista, if (f.durMs > 0) fmt(f.durMs) else "").filter { it.isNotBlank() }.joinToString(" · "), 12f, SOFT))
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(txt("⋮", 22f, SOFT).apply { setPadding(d(12), d(4), d(4), d(4)); toque(this) { menuMusica(f) } })
        toque(r, aoTocar)
        r.setOnLongClickListener { menuMusica(f); true }
        return r
    }

    private fun menuMusica(f: Yt.Found) {
        val curtiu = Store.curtiu(f.id)
        val ops = arrayOf("▶  Tocar agora", "⤵  Tocar a seguir", "＋  Pôr no fim da fila", if (curtiu) "♡  Tirar das curtidas" else "♥  Curtir", "♪  Pôr na playlist")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(f.musica).setItems(ops) { _, w ->
            when (w) {
                0 -> { Fila.tocaAgora(f); abrePlayer() }
                1 -> { Fila.adicionaProxima(f); aviso("Toca depois dessa") }
                2 -> { Fila.adicionaFim(f); aviso("Foi pro fim da fila") }
                3 -> { val c = Store.alternaCurtida(f); aviso(if (c) "Curtida ♥" else "Tirada das curtidas") }
                4 -> escolhePlaylist(f)
            }
        }.show()
    }

    private fun aviso(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()

    // ================================================================ BUSCAR
    private fun telaBuscar(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(22), d(16), 0) }
        col.addView(txt("Buscar", 23f, INK, true))
        val campo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = redondo(Color.WHITE, 10); setPadding(d(12), 0, d(8), 0) }
        campo.addView(txt("⌕", 22f, Color.parseColor("#1E1B3F")))
        val et = EditText(this).apply {
            hint = "O que você quer ouvir?"; setHintTextColor(Color.parseColor("#64748B")); setTextColor(Color.parseColor("#0F172A"))
            background = null; textSize = 16f; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH; setPadding(d(8), d(12), d(4), d(12))
        }
        campo.addView(et, LinearLayout.LayoutParams(0, -2, 1f))
        val limpa = txt("✕", 18f, Color.parseColor("#64748B")).apply { setPadding(d(8), d(6), d(4), d(6)); visibility = View.GONE }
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

    // ================================================================ BIBLIOTECA
    private fun telaBiblioteca(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(22), d(16), d(100)) }
        sv.addView(col)
        col.addView(txt("Sua Biblioteca", 23f, INK, true).apply { setPadding(0, 0, 0, d(12)) })
        fun item(icone: View, nome: String, sub: String, f: () -> Unit) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(8), 0, d(8)) }
            r.addView(icone, lp(d(64), d(64)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, 0, 0) }
            t.addView(txt(nome, 16f, INK, true)); t.addView(txt(sub, 12f, SOFT))
            r.addView(t); toque(r, f); col.addView(r)
        }
        val cur = Store.curtidas(); val rec = Store.recentes()
        item(FrameLayout(this).apply { background = degrade(ROXO, AZUL, 8); addView(txt("♥", 28f, Color.WHITE).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) },
            "Músicas curtidas", "Playlist · ${cur.size} músicas") { abreLista("Músicas curtidas", null, Store.curtidas(), Triple("Curtidas", "#6D28D9", "#2563EB")) }
        item(FrameLayout(this).apply { background = redondo(CHIP, 8); addView(txt("🕘", 26f, Color.WHITE).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) },
            "Tocadas recentemente", "${rec.size} músicas") { abreLista("Tocadas recentemente", null, Store.recentes()) }
        Store.playlists().forEach { n ->
            val q = Store.musicasDa(n)
            val ic = FrameLayout(this).apply { background = degrade(Color.parseColor("#1F2937"), Color.parseColor("#374151"), 8); arredonda(this, 8) }
            if (q.isNotEmpty()) ic.addView(capaView(q[0].capa, 8), FrameLayout.LayoutParams(-1, -1)) else ic.addView(txt("♪", 26f, Color.WHITE).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
            item(ic, n, "Playlist · ${q.size} músicas") { abrePlaylist(n) }
            col.getChildAt(col.childCount - 1).setOnLongClickListener {
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Apagar “$n”?")
                    .setPositiveButton("Apagar") { _, _ -> Store.apagaPlaylist(n); mostraAba(2) }.setNegativeButton("Não", null).show(); true
            }
        }
        item(FrameLayout(this).apply { background = redondo(CHIP, 8); addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.nav_criar); setPadding(d(18), d(18), d(18), d(18)) }, FrameLayout.LayoutParams(-1, -1)) },
            "Criar playlist", "Junte suas músicas") { criaPlaylist(null) }
        val fav = Store.artistasFavoritos()
        if (fav.isNotEmpty()) {
            col.addView(titulo("Artistas que você ouve"))
            fav.forEach { a -> val cap = capaView(null, 32); capaDaBusca("$a músicas", cap); item(cap, a, "Artista") { abreLista(a, "$a músicas", null) } }
        }
        col.addView(titulo("Tocar no BeatTV"))
        col.addView(txt("Toque no botão de transmitir (no canto de cima do Início ou no player) pra mandar a música pras TVs. Precisa do BeatPlay instalado neste celular e do BeatTV aberto na TV.", 13f, SOFT, linhas = 6))
        return sv
    }

    // ================================================================ MINI PLAYER
    private fun montaMini() {
        mini = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            background = redondo(Color.parseColor("#3B2A5E"), 10); arredonda(this, 10)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(8), d(8), d(8), d(6)) }
        miniCapa = capaView(null, 6); row.addView(miniCapa, lp(d(42), d(42)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(10), 0, d(6), 0) }
        miniTit = txt("", 14f, Color.WHITE, true); miniSub = txt("", 12f, Color.parseColor("#E9D5FF"), true)
        t.addView(miniTit); t.addView(miniSub)
        row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(botaoTv().also { it.background = null }, lp(d(40), d(40)))
        miniCurte = txt("⊕", 24f, Color.WHITE).apply { gravity = Gravity.CENTER; toque(this) { Fila.atual?.let { val c = Store.alternaCurtida(it); aviso(if (c) "Curtida ♥" else "Tirada das curtidas"); atualizaTudo() } } }
        row.addView(miniCurte, lp(d(40), d(44)))
        miniPlay = txt("❚❚", 18f, Color.WHITE, true).apply { gravity = Gravity.CENTER; toque(this) { Fila.alterna() } }
        row.addView(miniPlay, lp(d(44), d(44)))
        mini.addView(row)
        miniBar = View(this).apply { setBackgroundColor(Color.WHITE) }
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
            miniCurte.text = if (Store.curtiu(f.id)) "♥" else "⊕"; miniCurte.setTextColor(if (Store.curtiu(f.id)) ACC else Color.WHITE)
            if (miniCorId != f.id) { miniCorId = f.id; Img.cor(f.capa) { c -> if (miniCorId == f.id) mini.background = redondo(c, 10) } }
            miniPlay.text = if (Fila.tocando) "❚❚" else "▶"
            (mini.getChildAt(0) as LinearLayout).let { row -> row.removeViewAt(2); row.addView(botaoTv().also { it.background = null }, 2, lp(d(40), d(40))) }
        }
        player?.let { pintaPlayer(it) }
        // pílula da TV no Início
        if (aba == 0 && pilha.isEmpty()) {
            val col = ((pages.getChildAt(0) as? ScrollView)?.getChildAt(0) as? LinearLayout)
            if (col != null) {
                val old = col.findViewWithTag<View>("statusTv")
                if (old != null) col.removeView(old)
                if (Fila.naTv) col.addView(statusTv(), 1, lp(-2, -2).apply { topMargin = d(10) })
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
    private fun abrePlayer() {
        if (player != null) { pintaPlayer(player!!); return }
        val p = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#5B21B6"), BG, BG))
            isClickable = true
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(22), d(18), d(22), d(18)) }
        p.addView(col, FrameLayout.LayoutParams(-1, -1))
        val hd = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hd.addView(txt("⌄", 30f, INK).apply { setPadding(0, 0, d(10), d(6)); toque(this) { fechaPlayer() } })
        val hdT = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        hdT.addView(txt("TOCANDO DA PLAYLIST", 10f, SOFT, true).apply { letterSpacing = 0.12f; gravity = Gravity.CENTER })
        hdT.addView(txt("", 13f, INK, true).apply { tag = "origem"; gravity = Gravity.CENTER })
        hd.addView(hdT, LinearLayout.LayoutParams(0, -2, 1f))
        hd.addView(txt("⋮", 26f, INK).apply { setPadding(d(10), 0, 0, 0); toque(this) { Fila.atual?.let { menuMusica(it) } } })
        col.addView(hd)
        val capa = capaView(null, 18).apply { elevation = d(16).toFloat() }
        pCapa = capa; pCapaId = ""
        col.addView(capa, lp(-1, 0).apply { topMargin = d(26); bottomMargin = d(24) })
        capa.post { capa.layoutParams.height = capa.width; capa.requestLayout() }
        val tt = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tcol.addView(txt("", 22f, INK, true).apply { tag = "tit" }); tcol.addView(txt("", 14f, SOFT).apply { tag = "art" })
        tt.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f))
        tt.addView(txt("♡", 28f, ACC).apply { tag = "hrt"; setPadding(d(10), 0, 0, 0); toque(this) { Fila.atual?.let { Store.alternaCurtida(it); pintaPlayer(p) } } })
        col.addView(tt)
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
        col.addView(sb, lp(-1, -2).apply { topMargin = d(14) })
        val tm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tm.addView(txt("0:00", 11f, SOFT).apply { tag = "t1" }, LinearLayout.LayoutParams(0, -2, 1f))
        tm.addView(txt("0:00", 11f, SOFT).apply { tag = "t2" })
        col.addView(tm, lp(-1, -2).apply { leftMargin = d(16); rightMargin = d(16) })
        val ctl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun b(s: String, tg: String, size: Float, f: () -> Unit) = txt(s, size, INK, true).apply { tag = tg; gravity = Gravity.CENTER; toque(this, f) }
        ctl.addView(b("⤨", "shuf", 22f) { Fila.aleatorio = !Fila.aleatorio; pintaPlayer(p) }, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(b("⏮", "ant", 26f) { Fila.anterior() }, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(b("❚❚", "play", 24f) { Fila.alterna() }.apply { background = redondo(ACC, 99); setTextColor(Color.parseColor("#1A0533")) }, lp(d(70), d(70)))
        ctl.addView(b("⏭", "prox", 26f) { Fila.proxima() }, LinearLayout.LayoutParams(0, d(56), 1f))
        ctl.addView(b("↻", "rep", 22f) { Fila.repetir = (Fila.repetir + 1) % 3; pintaPlayer(p) }, LinearLayout.LayoutParams(0, d(56), 1f))
        col.addView(ctl, lp(-1, -2).apply { topMargin = d(14) })
        val cast = LinearLayout(this).apply { tag = "cast"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(14), d(12), d(14), d(12)) }
        cast.addView(ImageView(this).apply { setImageResource(R.drawable.ic_tv); setColorFilter(Color.WHITE) }, lp(d(22), d(22)))
        val cc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(8), 0) }
        cc.addView(txt("", 15f, Color.WHITE, true).apply { tag = "castT" }); cc.addView(txt("", 12f, Color.parseColor("#E9D5FF")).apply { tag = "castS" })
        cast.addView(cc, LinearLayout.LayoutParams(0, -2, 1f))
        cast.addView(txt("", 12f, Color.WHITE, true).apply { tag = "castB"; setPadding(d(12), d(5), d(12), d(5)); background = redondo(Color.TRANSPARENT, 99, 1, Color.WHITE) })
        toque(cast) { escolheOnde() }
        col.addView(cast, lp(-1, -2).apply { topMargin = d(16) })
        val vol = LinearLayout(this).apply { tag = "vol"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun vb(s: String, dl: Int) = txt(s, 15f, INK, true).apply { gravity = Gravity.CENTER; background = redondo(CHIP, 99); setPadding(d(14), d(8), d(14), d(8)); toque(this) { Tv.volume(dl) } }
        vol.addView(vb("🔉  −", -5)); vol.addView(txt("Volume da TV", 12f, SOFT).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f)); vol.addView(vb("+  🔊", 5))
        col.addView(vol, lp(-1, -2).apply { topMargin = d(10) })
        col.addView(txt("", 12f, SOFT).apply { tag = "seguir"; setPadding(0, d(14), 0, 0); toque(this) { mostraFila() } })
        root.addView(p, FrameLayout.LayoutParams(-1, -1))
        p.translationY = root.height.toFloat(); p.animate().translationY(0f).setDuration(250).start()
        player = p
        pintaPlayer(p)
    }

    private fun fechaPlayer() {
        val p = player ?: return; player = null
        p.animate().translationY(root.height.toFloat()).setDuration(220).withEndAction { root.removeView(p) }.start()
    }

    private fun pintaPlayer(p: View) {
        val f = Fila.atual ?: return
        p.findViewWithTag<TextView>("origem").text = Fila.origem
        if (pCapaId != f.id) { pCapaId = f.id; pCapa?.let { Img.carrega(it, f.capa) } }
        p.findViewWithTag<TextView>("tit").text = f.musica
        p.findViewWithTag<TextView>("art").text = f.artista
        p.findViewWithTag<TextView>("hrt").text = if (Store.curtiu(f.id)) "♥" else "♡"
        p.findViewWithTag<TextView>("play").text = if (Fila.tocando) "❚❚" else "▶"
        p.findViewWithTag<TextView>("shuf").setTextColor(if (Fila.aleatorio) ACC else INK)
        p.findViewWithTag<TextView>("rep").apply { setTextColor(if (Fila.repetir > 0) ACC else INK); text = if (Fila.repetir == 2) "↻¹" else "↻" }
        val cast = p.findViewWithTag<LinearLayout>("cast")
        cast.background = if (Fila.naTv) degrade(Color.parseColor("#9333EA"), Color.parseColor("#3B82F6"), 14, GradientDrawable.Orientation.LEFT_RIGHT) else redondo(CARD, 14, 1, Color.parseColor("#3B3670"))
        p.findViewWithTag<TextView>("castT").text = if (Fila.naTv) "Tocando no BeatTV" else "Tocar no BeatTV"
        p.findViewWithTag<TextView>("castS").text = if (Fila.naTv) subTv().removePrefix("Tocando no BeatTV · ") else "Manda essa música pras TVs"
        p.findViewWithTag<TextView>("castB").text = if (Fila.naTv) "Trocar" else "Ligar"
        p.findViewWithTag<View>("vol").visibility = if (Fila.naTv && Tv.ligado) View.VISIBLE else View.GONE
        val prox = Fila.lista.getOrNull(Fila.idx + 1)
        p.findViewWithTag<TextView>("seguir").text = if (prox != null) "A seguir   ${prox.musica} · ${prox.artista}   ›" else "Fim da fila"
        tempoPlayer(p)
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
                col.addView(txt(cab, 14f, INK).apply { setPadding(0, d(22), 0, d(8)) })
            } else col.addView(txt("Procurando mais músicas parecidas…", 13f, SOFT).apply { setPadding(0, d(22), 0, 0) })
            val linhas = ArrayList<View>()
            prox.forEachIndexed { k, f ->
                val pos = Fila.idx + 1 + k
                val lin = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(8), 0, d(8)); setBackgroundColor(Color.parseColor("#242424")) }
                lin.addView(capaView(f.capa, 6), lp(d(56), d(56)))
                val tt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, d(8), 0) }
                tt.addView(txt(f.musica, 16f, INK)); tt.addView(txt(f.artista, 13f, SOFT))
                lin.addView(tt, LinearLayout.LayoutParams(0, -2, 1f))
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
    private fun escolheOnde() {
        if (!Tv.instalado(this)) {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Precisa do BeatPlay")
                .setMessage("Pra tocar no BeatTV, instale o BeatPlay neste celular. Ele é quem manda a música pras TVs.")
                .setPositiveButton("Baixar o BeatPlay") { _, _ ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/XProzzinho/Trasmiplay/releases/latest/download/Transmiplay.apk")))
                }.setNegativeButton("Agora não", null).show()
            return
        }
        Tv.liga(this)
        val tvs = when { Tv.erro.isNotEmpty() -> Tv.erro; !Tv.ligado -> "conectando…"; Tv.tvs.isEmpty() -> "abra o BeatTV na TV"; else -> Tv.tvs.joinToString(", ") }
        val ops = arrayOf((if (!Fila.naTv) "✓  " else "     ") + "📱  Este celular", (if (Fila.naTv) "✓  " else "     ") + "📺  BeatTV  ($tvs)")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Tocar onde?")
            .setItems(ops) { _, w ->
                if (w == 1) {
                    if (!Fila.naTv) Fila.mandaPraTv(true) else Fila.atual?.let { Fila.pulaPara(Fila.idx) }  // já na TV: manda de novo
                    if (Fila.atual == null) aviso("Pronto! Agora escolha uma música que ela toca na TV")
                }
                if (w == 0 && Fila.naTv) Fila.mandaPraTv(false)
                mostraAba(aba)
            }.show()
    }

    // ================================================================ nome + atualização
    private fun perguntaNome() {
        val et = EditText(this).apply { hint = "Seu nome"; setPadding(d(20), d(14), d(20), d(14)) }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Bem-vindo ao SoundBeat!")
            .setMessage("Como você se chama?").setView(et)
            .setPositiveButton("Pronto") { _, _ -> Store.nome = et.text.toString().trim().take(20); if (aba == 0) mostraAba(0) }
            .setNegativeButton("Pular") { _, _ -> Store.nome = " " }.show()
    }

    private var avisouUpdate = false
    private fun avisoAtualizacao() {
        if (Updater.stage != Updater.Stage.READY || avisouUpdate) return
        avisouUpdate = true
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Atualização pronta")
            .setMessage("Tem uma versão nova do SoundBeat. Instalar agora?")
            .setPositiveButton("Instalar") { _, _ -> if (Updater.needsPermission(this)) Updater.openPermissionScreen(this) else Updater.install(this) }
            .setNegativeButton("Depois", null).show()
    }
}
