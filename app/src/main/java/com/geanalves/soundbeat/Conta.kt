package com.geanalves.soundbeat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Conta do SoundBeat: e-mail e senha (Firebase Authentication) + a conta no banco (Firestore).
 * Tudo pela internet direto nas APIs do Firebase, sem biblioteca extra.
 *
 * Não tem mais chave de uso: qualquer pessoa cria a conta e entra direto, com acesso vitalício.
 * A conta fica em `contas/{uid}`. O dono acompanha tudo pelo app de administrador:
 * e-mail, se está online agora (`vistoEm`), quanto tempo já usou (`minutosUso`) e se está ativa.
 * O dono ainda pode pôr um prazo (`venceEm`) ou desativar (`ativa` = false). Veja docs/CONTAS.md.
 *
 * Se o build não tiver as configurações do Firebase, o login fica desligado e o app abre direto.
 */
object Conta {
    private val API_KEY = BuildConfig.FIREBASE_API_KEY
    private val PROJETO = BuildConfig.FIREBASE_PROJECT_ID
    private val DOCS get() = "projects/$PROJETO/databases/(default)/documents"

    /** o login só vale quando o app foi gerado com as configurações do Firebase */
    val ligado: Boolean get() = API_KEY.isNotBlank() && PROJETO.isNotBlank()

    /** a "Chave de API da Web" do Firebase sempre começa com AIza (o ID do app, 1:123:android:..., não serve) */
    private val chaveCerta: Boolean get() = API_KEY.startsWith("AIza")
    private const val CHAVE_ERRADA = "O app foi gerado com a chave do Firebase errada. No GitHub, o Secret FIREBASE_API_KEY " +
        "precisa ser a Chave de API da Web (começa com AIza). Depois é só gerar o app de novo."

    enum class Estado { LIBERADA, SAIU, BLOQUEADA, VENCIDA, SEM_INTERNET, BANCO_FECHADO }

    /** o banco recusou ler a própria conta: quase sempre as regras do Firestore não foram publicadas */
    const val BANCO_FECHADO = "O banco do SoundBeat não deixou conferir a conta. No Firebase, em Firestore Database > Regras, " +
        "cole as regras do SoundBeat e toque em Publicar. Depois tenta de novo."

    private lateinit var ctx: Context
    fun init(c: Context) { ctx = c.applicationContext }
    private fun p() = ctx.getSharedPreferences("soundbeat_conta", Context.MODE_PRIVATE)

    val email: String get() = p().getString("email", "") ?: ""
    val uid: String get() = p().getString("uid", "") ?: ""
    val logado: Boolean get() = !p().getString("refresh", "").isNullOrBlank()

    /** pode abrir o app? (sem internet, vale o que foi checado da última vez) */
    fun liberado(): Boolean = !ligado || (logado && p().getBoolean("liberada", false) && !vencida())

    /** quando o acesso vence (em ms). 0 = vitalício */
    val vence: Long get() = p().getLong("vence", 0)

    /** hora certa: a do servidor da última conferência, andando junto com o relógio do celular */
    private fun agora() = System.currentTimeMillis() + p().getLong("diferenca", 0)

    /** o prazo que o dono colocou já passou? (funciona sem internet) */
    fun vencida(): Boolean = ligado && logado && vence > 0 && agora() >= vence

    /** "Acesso vitalício" ou "Faltam 29 dias · vence em 15/01/2027" */
    fun prazoTexto(): String = when {
        vence <= 0 -> "Acesso vitalício"
        vencida() -> "Venceu em ${data(vence)}"
        else -> { val n = diasRestantes() ?: 0; (if (n == 1) "Falta 1 dia" else "Faltam $n dias") + " · vence em ${data(vence)}" }
    }

    /** quantos dias de uso ainda faltam; null = vitalício (sem prazo) */
    fun diasRestantes(): Int? {
        if (!ligado || vence <= 0) return null
        val falta = vence - agora()
        if (falta <= 0) return 0
        return ((falta + 86_399_999L) / 86_400_000L).toInt()
    }

    fun data(ms: Long): String = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(ms))

    fun sair() = p().edit().clear().apply()

    // ================================================================ e-mail e senha
    /** devolve null se deu certo, ou a mensagem de erro */
    fun entrar(email: String, senha: String): String? =
        auth("accounts:signInWithPassword", email, senha)

    fun criar(email: String, senha: String): String? =
        auth("accounts:signUp", email, senha)

    fun esqueciSenha(email: String): String? {
        if (!chaveCerta) return CHAVE_ERRADA
        val (cod, j) = post("https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=$API_KEY",
            JSONObject().put("requestType", "PASSWORD_RESET").put("email", email.trim()))
        return if (cod == 200) null else erroAuth(j)
    }

    private fun auth(acao: String, email: String, senha: String): String? {
        if (!chaveCerta) return CHAVE_ERRADA
        val (cod, j) = post("https://identitytoolkit.googleapis.com/v1/$acao?key=$API_KEY",
            JSONObject().put("email", email.trim()).put("password", senha).put("returnSecureToken", true))
        if (cod != 200) return erroAuth(j)
        p().edit().clear()
            .putString("email", j.optString("email", email.trim()))
            .putString("uid", j.optString("localId"))
            .putString("token", j.optString("idToken"))
            .putString("refresh", j.optString("refreshToken"))
            .putLong("expira", System.currentTimeMillis() + (j.optString("expiresIn", "3600").toLongOrNull() ?: 3600) * 1000 - 60_000)
            .apply()
        return null
    }

    private fun erroAuth(j: JSONObject): String {
        val m = j.optJSONObject("error")?.optString("message").orEmpty()
        return when {
            m == "SEM_INTERNET" -> "Sem internet. Confere a conexão e tenta de novo."
            m.contains("API key not valid", true) || m.contains("API_KEY_INVALID") -> CHAVE_ERRADA
            m.contains("API key expired", true) || m.contains("blocked", true) ->
                "A chave do Firebase no app foi bloqueada ou tem restrição. Confere a Chave de API da Web no Google Cloud."
            m.startsWith("CONFIGURATION_NOT_FOUND") -> "O login por e-mail ainda não foi ligado no Firebase (Authentication)."
            m.startsWith("EMAIL_EXISTS") -> "Já existe uma conta com esse e-mail. Toca em Entrar."
            m.startsWith("INVALID_EMAIL") -> "Esse e-mail não parece certo."
            m.startsWith("WEAK_PASSWORD") -> "A senha precisa ter pelo menos 6 letras ou números."
            m.startsWith("INVALID_LOGIN_CREDENTIALS") || m.startsWith("INVALID_PASSWORD") || m.startsWith("EMAIL_NOT_FOUND") ->
                "E-mail ou senha errados."
            m.startsWith("USER_DISABLED") -> "Essa conta foi desativada."
            m.startsWith("TOO_MANY_ATTEMPTS") -> "Muitas tentativas. Espera um pouco e tenta de novo."
            m.startsWith("MISSING_PASSWORD") -> "Coloca a senha."
            m.startsWith("MISSING_EMAIL") -> "Coloca o e-mail."
            m.startsWith("OPERATION_NOT_ALLOWED") -> "O login por e-mail ainda não foi ligado no Firebase."
            else -> "Não deu certo agora ($m). Tenta de novo."
        }
    }

    /** token válido para falar com o banco (renova sozinho) */
    private fun token(): String? {
        val t = p().getString("token", "") ?: ""
        if (t.isNotBlank() && System.currentTimeMillis() < p().getLong("expira", 0)) return t
        val r = p().getString("refresh", "") ?: ""
        if (r.isBlank()) return null
        val (cod, j) = postForm("https://securetoken.googleapis.com/v1/token?key=$API_KEY",
            "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(r, "UTF-8"))
        if (cod != 200) return null
        p().edit()
            .putString("token", j.optString("id_token"))
            .putString("refresh", j.optString("refresh_token", r))
            .putLong("expira", System.currentTimeMillis() + (j.optString("expires_in", "3600").toLongOrNull() ?: 3600) * 1000 - 60_000)
            .apply()
        return j.optString("id_token")
    }

    // ================================================================ conta no banco
    /** olha no banco se a conta continua ativa. Conta nova (sem documento) é criada na hora, liberada */
    fun verifica(): Estado {
        if (!ligado) return Estado.LIBERADA
        val t = token() ?: return if (temInternet()) { sair(); Estado.SAIU } else Estado.SEM_INTERNET
        var (cod, j) = get("https://firestore.googleapis.com/v1/$DOCS/contas/$uid", t)
        if (cod == 404) {
            // primeira vez (ou conta antiga que nunca usou chave): cria a conta e já entra
            val c = criaConta(t)
            if (c == 403) return Estado.BANCO_FECHADO
            if (c == -1) return Estado.SEM_INTERNET
            val r = get("https://firestore.googleapis.com/v1/$DOCS/contas/$uid", t); cod = r.first; j = r.second
        }
        val ed = p().edit()
        if (cod == 200) guardaHora(ed)
        val estado = when (cod) {
            200 -> {
                val v = venceDaConta(j)
                ed.putLong("vence", v)
                val agora = if (horaServidor > 0) horaServidor else System.currentTimeMillis()
                when {
                    campoBool(j, "ativa") == false -> Estado.BLOQUEADA
                    v > 0 && agora >= v -> Estado.VENCIDA
                    else -> Estado.LIBERADA
                }
            }
            -1 -> return Estado.SEM_INTERNET
            // não derruba quem já estava usando por causa de um problema nas regras
            403 -> return if (p().getBoolean("liberada", false) && !vencida()) Estado.LIBERADA else Estado.BANCO_FECHADO
            else -> return if (p().getBoolean("liberada", false) && !vencida()) Estado.LIBERADA else Estado.SEM_INTERNET
        }
        // "liberada" quer dizer que a conta existe e está ativa; o prazo é conferido à parte (vencida())
        ed.putBoolean("liberada", estado == Estado.LIBERADA || estado == Estado.VENCIDA)
            .putLong("checou", System.currentTimeMillis()).apply()
        return estado
    }

    /** cria contas/{uid}: ativa, vitalícia, com a hora do servidor. Devolve o código HTTP (409 = já existia) */
    private fun criaConta(t: String): Int {
        val escrita = JSONObject()
            .put("update", JSONObject().put("name", "$DOCS/contas/$uid")
                .put("fields", JSONObject().put("email", s(email)).put("ativa", b(true)).put("dias", n(0))
                    .put("minutosUso", n(0)).put("versao", s(versao)).put("aparelho", s(aparelho))))
            .put("updateTransforms", JSONArray().put(hora("criadaEm")).put(hora("inicio")).put(hora("vistoEm")))
            .put("currentDocument", JSONObject().put("exists", false))
        val (cod, _) = post("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", JSONArray().put(escrita)), t)
        return cod
    }

    /** confere a conta de novo no máximo a cada 15 minutos (para o bloqueio pegar rápido) */
    fun precisaChecar() = ligado && logado && System.currentTimeMillis() - p().getLong("checou", 0) > 15 * 60_000L

    // ================================================================ online e tempo de uso
    /** a tela do app está aberta agora? (a MainActivity liga e desliga) */
    @Volatile var aberto = false
    private val sinalUi = android.os.Handler(android.os.Looper.getMainLooper())
    private var sinalLigado = false
    private var minutosGuardados = 0

    /** a cada 1 minuto com o app aberto ou tocando música: avisa o banco que está online e soma 1 minuto de uso */
    fun ligaSinal() {
        if (!ligado || sinalLigado) return
        sinalLigado = true
        sinalUi.post(object : Runnable {
            override fun run() {
                if (aberto || Fila.tocando) {
                    val m = synchronized(this@Conta) { minutosGuardados++; minutosGuardados.coerceAtMost(10) }
                    kotlin.concurrent.thread { if (sinal(m)) synchronized(this@Conta) { minutosGuardados -= m } }
                }
                sinalUi.postDelayed(this, 60_000)
            }
        })
        // ao abrir: online na hora (sem somar minuto)
        kotlin.concurrent.thread { sinal(0) }
    }

    /** grava vistoEm (hora do servidor) e soma os minutos. Sem internet os minutos ficam guardados para o próximo envio */
    private fun sinal(minutos: Int): Boolean {
        if (!logado) return false
        val t = token() ?: return false
        val escrita = JSONObject()
            .put("update", JSONObject().put("name", "$DOCS/contas/$uid")
                .put("fields", JSONObject().put("versao", s(versao)).put("aparelho", s(aparelho))))
            .put("updateMask", JSONObject().put("fieldPaths", JSONArray().put("versao").put("aparelho")))
            .put("updateTransforms", JSONArray().put(hora("vistoEm")).apply {
                if (minutos > 0) put(JSONObject().put("fieldPath", "minutosUso").put("increment", n(minutos.toLong())))
            })
            .put("currentDocument", JSONObject().put("exists", true))
        val (cod, _) = post("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", JSONArray().put(escrita)), t)
        return cod == 200
    }

    private val versao: String get() = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    private val aparelho: String get() = (android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + android.os.Build.MODEL).take(60)

    private fun s(v: String) = JSONObject().put("stringValue", v)
    private fun b(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun n(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun hora(campo: String) = JSONObject().put("fieldPath", campo).put("setToServerValue", "REQUEST_TIME")

    /** quando o acesso da conta vence (ms), pelos campos do banco. 0 = vitalício */
    private fun venceDaConta(doc: JSONObject): Long {
        campoData(doc, "venceEm")?.let { return it }
        val dias = campoNum(doc, "dias") ?: 0L
        if (dias <= 0) return 0
        val inicio = campoData(doc, "inicio") ?: campoData(doc, "criadaEm") ?: return 0
        return inicio + dias * 86_400_000L
    }

    /** guarda a diferença entre o relógio do celular e o do servidor (para ninguém voltar o relógio) */
    private fun guardaHora(ed: android.content.SharedPreferences.Editor) {
        if (horaServidor > 0) ed.putLong("diferenca", horaServidor - System.currentTimeMillis())
    }

    private fun campoBool(doc: JSONObject, campo: String): Boolean? =
        doc.optJSONObject("fields")?.optJSONObject(campo)?.let { if (it.has("booleanValue")) it.optBoolean("booleanValue") else null }

    /** número do banco (inteiro ou com vírgula) */
    private fun campoNum(doc: JSONObject, campo: String): Long? =
        doc.optJSONObject("fields")?.optJSONObject(campo)?.let {
            when {
                it.has("integerValue") -> it.optString("integerValue").toLongOrNull()
                it.has("doubleValue") -> it.optDouble("doubleValue").toLong()
                else -> null
            }
        }

    /** data do banco ("2026-12-16T00:09:32.123Z") em ms */
    private fun campoData(doc: JSONObject, campo: String): Long? {
        val v = doc.optJSONObject("fields")?.optJSONObject(campo)?.optString("timestampValue").orEmpty()
        if (v.length < 19) return null
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(v.substring(0, 19))?.time
        } catch (_: Exception) { null }
    }

    // ================================================================ banco (para Nuvem, Aviso e Compartilhar)
    /** lê um documento: (código HTTP, documento). caminho ex.: "avisos/geral" */
    fun leDoc(caminho: String): Pair<Int, JSONObject> {
        if (!ligado || !logado) return -2 to JSONObject()
        val t = token() ?: return -1 to JSONObject()
        return get("https://firestore.googleapis.com/v1/$DOCS/$caminho", t)
    }
    /** grava campos de texto/número num documento (substitui só esses campos). Devolve o código HTTP */
    fun gravaDoc(caminho: String, campos: JSONObject, criarSoSeNaoExiste: Boolean = false, comHora: String? = null): Int {
        if (!ligado || !logado) return -2
        val t = token() ?: return -1
        val mask = JSONArray(); campos.keys().forEach { mask.put(it) }
        val w = JSONObject().put("update", JSONObject().put("name", "$DOCS/$caminho").put("fields", campos))
        if (!criarSoSeNaoExiste) w.put("updateMask", JSONObject().put("fieldPaths", mask))
        else w.put("currentDocument", JSONObject().put("exists", false))
        if (comHora != null) w.put("updateTransforms", JSONArray().put(hora(comHora)))
        return post("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", JSONArray().put(w)), t).first
    }
    fun texto(doc: JSONObject, campo: String): String = doc.optJSONObject("fields")?.optJSONObject(campo)?.optString("stringValue", "") ?: ""
    fun numero(doc: JSONObject, campo: String): Long = doc.optJSONObject("fields")?.optJSONObject(campo)?.let { it.optString("integerValue", "").toLongOrNull() } ?: 0L
    fun s2(v: String) = JSONObject().put("stringValue", v)
    fun n2(v: Long) = JSONObject().put("integerValue", v.toString())

    // ================================================================ internet
    private fun temInternet(): Boolean = try {
        (URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection).run {
            connectTimeout = 5000; readTimeout = 5000; val c = responseCode; disconnect(); c in 200..399
        }
    } catch (_: Exception) { false }

    private fun get(url: String, token: String) = req("GET", url, null, "application/json", token)
    private fun post(url: String, body: JSONObject, token: String? = null) = req("POST", url, body.toString(), "application/json", token)
    private fun postForm(url: String, body: String) = req("POST", url, body, "application/x-www-form-urlencoded", null)

    /** hora do servidor (cabeçalho Date) da última resposta; 0 se não veio */
    @Volatile private var horaServidor = 0L

    /** devolve (código HTTP, resposta). Código -1 = sem internet */
    private fun req(metodo: String, url: String, body: String?, tipo: String, token: String?): Pair<Int, JSONObject> = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = metodo; c.connectTimeout = 12000; c.readTimeout = 15000
        c.setRequestProperty("Content-Type", tipo)
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val cod = c.responseCode
        horaServidor = c.date
        val txt = (if (cod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        cod to (try { JSONObject(txt.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() })
    } catch (_: Exception) {
        -1 to JSONObject().put("error", JSONObject().put("message", "SEM_INTERNET"))
    }
}
