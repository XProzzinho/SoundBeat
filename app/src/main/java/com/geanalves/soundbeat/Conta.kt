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
 * Conta do SoundBeat: e-mail e senha (Firebase Authentication) + chave de uso (Firestore).
 * Tudo pela internet direto nas APIs do Firebase, sem biblioteca extra.
 *
 * Cada conta só entra depois de usar uma chave. A chave fica em `chaves/{CHAVE}` e
 * a conta liberada fica em `contas/{uid}`. Veja docs/CHAVES.md.
 *
 * Prazo: a chave tem `dias` (30, 90, 365; 0 ou sem o campo = vitalícia). O acesso conta a partir
 * do dia em que a chave é usada (`inicio` da conta). O app de chaves pode mudar o vencimento com `venceEm`.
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

    enum class Estado { LIBERADA, SEM_CHAVE, BLOQUEADA, VENCIDA, SEM_INTERNET, BANCO_FECHADO }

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

    /** o prazo da chave já passou? (funciona sem internet) */
    fun vencida(): Boolean = ligado && logado && vence > 0 && agora() >= vence

    /** "Vitalício" ou "Vence em 15/01/2027" */
    fun prazoTexto(): String = when {
        vence <= 0 -> "Acesso vitalício"
        vencida() -> "Venceu em ${data(vence)}"
        else -> "Vence em ${data(vence)}"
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

    // ================================================================ chave de uso
    /** olha no banco se a conta já usou uma chave e se continua ativa */
    fun verifica(): Estado {
        if (!ligado) return Estado.LIBERADA
        val t = token() ?: return if (temInternet()) { sair(); Estado.SEM_CHAVE } else Estado.SEM_INTERNET
        val (cod, j) = get("https://firestore.googleapis.com/v1/$DOCS/contas/$uid", t)
        val ed = p().edit()
        if (cod == 200 || cod == 404) guardaHora(ed)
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
            // conta sem chave. O dono (quem está em admins) entra sem precisar gastar uma chave
            404 -> if (souAdmin(t)) { ed.putLong("vence", 0); Estado.LIBERADA } else Estado.SEM_CHAVE
            -1 -> return Estado.SEM_INTERNET
            // não derruba quem já estava usando por causa de um problema nas regras
            403 -> return if (p().getBoolean("liberada", false) && !vencida()) Estado.LIBERADA else Estado.BANCO_FECHADO
            else -> return if (p().getBoolean("liberada", false) && !vencida()) Estado.LIBERADA else Estado.SEM_INTERNET
        }
        // "liberada" quer dizer que a conta tem chave e está ativa; o prazo é conferido à parte (vencida())
        ed.putBoolean("liberada", estado == Estado.LIBERADA || estado == Estado.VENCIDA)
            .putLong("checou", System.currentTimeMillis()).apply()
        return estado
    }

    /** checa de novo no máximo a cada 6 horas */
    fun precisaChecar() = ligado && logado && System.currentTimeMillis() - p().getLong("checou", 0) > 6 * 3600_000L

    /** "sb-ab12 cd34" -> "SB-AB12CD34" */
    fun normaliza(chave: String) = chave.trim().uppercase().replace(Regex("\\s+"), "")

    /** quando o acesso da conta vence (ms), pelos campos do banco. 0 = vitalício */
    private fun venceDaConta(doc: JSONObject): Long {
        campoData(doc, "venceEm")?.let { return it }
        val dias = campoNum(doc, "dias") ?: 0L
        if (dias <= 0) return 0
        val inicio = campoData(doc, "inicio") ?: campoData(doc, "criadaEm") ?: return 0
        return inicio + dias * 86_400_000L
    }

    private fun souAdmin(t: String) =
        get("https://firestore.googleapis.com/v1/$DOCS/admins/$uid", t).first == 200

    /** guarda a diferença entre o relógio do celular e o do servidor (para ninguém voltar o relógio) */
    private fun guardaHora(ed: android.content.SharedPreferences.Editor) {
        if (horaServidor > 0) ed.putLong("diferenca", horaServidor - System.currentTimeMillis())
    }

    /** usa a chave nesta conta. Com renovar = true, troca a chave de uma conta que já existe (acesso vencido).
     *  Devolve null se deu certo, ou a mensagem de erro */
    fun usarChave(digitada: String, renovar: Boolean = false): String? {
        val chave = normaliza(digitada)
        if (!Regex("[A-Z0-9-]{4,40}").matches(chave)) return "Essa chave não parece certa. Confere as letras e números."
        val t = token() ?: return if (temInternet()) "Sua sessão acabou. Entra de novo." else "Sem internet. Confere a conexão e tenta de novo."

        // 1) a chave existe e está livre?
        val (cod, j) = get("https://firestore.googleapis.com/v1/$DOCS/chaves/$chave", t)
        when {
            cod == -1 -> return "Sem internet. Confere a conexão e tenta de novo."
            cod == 404 -> return "Essa chave não existe. Confere as letras e números."
            cod == 403 -> {
                // o banco recusa ler uma chave usada por outra pessoa, mas também recusa tudo se as regras não foram publicadas
                val (cc, _) = get("https://firestore.googleapis.com/v1/$DOCS/contas/$uid", t)
                return if (cc == 403) BANCO_FECHADO
                else "Essa chave já foi usada por outra conta, ou foi criada com algum campo errado. Pede uma chave nova."
            }
            cod != 200 -> return "Não deu para conferir a chave agora. Tenta de novo."
            campoBool(j, "usada") == true -> return "Essa chave já foi usada por outra conta."
        }
        val dias = campoNum(j, "dias") ?: 0L

        // 2) marca a chave como usada e libera a conta, as duas coisas juntas
        fun s(v: String) = JSONObject().put("stringValue", v)
        fun b(v: Boolean) = JSONObject().put("booleanValue", v)
        fun n(v: Long) = JSONObject().put("integerValue", v.toString())
        fun hora(campo: String) = JSONObject().put("fieldPath", campo).put("setToServerValue", "REQUEST_TIME")
        val agora = JSONArray().put(hora("usadaEm"))
        val conta = if (!renovar) JSONObject()
            .put("update", JSONObject().put("name", "$DOCS/contas/$uid")
                .put("fields", JSONObject().put("email", s(email)).put("chave", s(chave)).put("ativa", b(true)).put("dias", n(dias))))
            .put("updateTransforms", JSONArray().put(hora("criadaEm")).put(hora("inicio")))
            .put("currentDocument", JSONObject().put("exists", false))
        else JSONObject()
            // venceEm fica de fora dos campos, então é apagado: o prazo novo conta a partir de agora
            .put("update", JSONObject().put("name", "$DOCS/contas/$uid")
                .put("fields", JSONObject().put("chave", s(chave)).put("dias", n(dias))))
            .put("updateMask", JSONObject().put("fieldPaths", JSONArray().put("chave").put("dias").put("venceEm")))
            .put("updateTransforms", JSONArray().put(hora("inicio")))
            .put("currentDocument", JSONObject().put("exists", true))
        val escritas = JSONArray()
            .put(JSONObject()
                .put("update", JSONObject().put("name", "$DOCS/chaves/$chave")
                    .put("fields", JSONObject().put("usada", b(true)).put("uid", s(uid)).put("email", s(email))))
                .put("updateMask", JSONObject().put("fieldPaths", JSONArray().put("usada").put("uid").put("email")))
                .put("updateTransforms", agora)
                .put("currentDocument", JSONObject().put("exists", true)))
            .put(conta)
        val (c2, _) = post("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", escritas), t)
        return when (c2) {
            200 -> {
                val ed = p().edit(); guardaHora(ed)
                val base = if (horaServidor > 0) horaServidor else System.currentTimeMillis()
                ed.putBoolean("liberada", true).putLong("checou", System.currentTimeMillis())
                    .putLong("vence", if (dias > 0) base + dias * 86_400_000L else 0).apply()
                null
            }
            -1 -> "Sem internet. Confere a conexão e tenta de novo."
            403, 409, 400 -> "Essa chave não pôde ser usada (talvez outra pessoa usou agora). Pede outra chave."
            else -> "Não deu para usar a chave agora. Tenta de novo."
        }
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
