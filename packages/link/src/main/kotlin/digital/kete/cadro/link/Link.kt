package digital.kete.cadro.link

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import digital.kete.cadro.domain.Received
import digital.kete.cadro.domain.Sheet
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.TemplateFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/** The account this phone is linked to. [email] is empty until the server has said it. */
data class Linked(val email: String)

/** Why nothing came back. */
class Unlinked : IOException("the server no longer knows this phone")
class Refusal(val status: Int) : IOException("the server answered $status")

/**
 * The only door to the network. Without an account nobody goes through it, except to open a template
 * somebody sent. [server] can change so that tests talk to their own.
 */
class Link(context: Context, var server: String) {
    private val vault = Vault(context, "link")
    private val back = "${context.packageName}://back"
    private val renewing = Mutex()
    private var access: String? = null
    private val _linked = MutableStateFlow(if (vault.read(REFRESH) != null) Linked(vault.read(EMAIL).orEmpty()) else null)
    val linked: StateFlow<Linked?> = _linked

    /** Where the browser goes to open an account. The proof that this phone asked stays here. */
    fun begin(): Uri {
        val proof = random()
        val state = random()
        vault.write(PROOF, "$state $proof")
        val challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(proof.toByteArray()), FLAT)
        return Uri.parse(server).buildUpon().path("/oauth/authorize").appendQueryParameter("response_type", "code").appendQueryParameter("client_id", CLIENT).appendQueryParameter("redirect_uri", back)
            .appendQueryParameter("code_challenge", challenge).appendQueryParameter("code_challenge_method", "S256").appendQueryParameter("state", state).build()
    }

    /** The browser came back. False when the person refused, or when this phone did not ask. */
    suspend fun finish(answer: Uri): Boolean = withContext(Dispatchers.IO) {
        val (state, proof) = vault.read(PROOF)?.split(" ")?.takeIf { it.size == 2 } ?: return@withContext false
        if (answer.getQueryParameter("state") != state) return@withContext false
        vault.write(PROOF, null)
        val code = answer.getQueryParameter("code") ?: return@withContext false
        renewing.withLock { keep(tokens("grant_type" to "authorization_code", "code" to code, "client_id" to CLIENT, "redirect_uri" to back, "code_verifier" to proof)) }
        _linked.value = Linked("")
        true
    }

    /** Sends the sheets that changed and what was taken; brings back what waits for this phone. */
    suspend fun exchange(videos: List<Sheet>, gone: List<String>, taken: List<Long>, brands: List<String>): List<Received> {
        val answer = Sheet.wire.decodeFromString<Answer>(asked("/api/exchange", Sheet.wire.encodeToString(Exchange(videos, gone, taken, brands))))
        if (_linked.value != null && _linked.value?.email != answer.email) { vault.write(EMAIL, answer.email); _linked.value = Linked(answer.email) }
        return answer.changes
    }

    /** The address of a template anybody can open. */
    suspend fun share(template: Template): String = Sheet.wire.decodeFromString<Address>(asked("/api/links", TemplateFile.write(template))).url

    /** A template somebody sent by a link. Needs no account. Null when it was withdrawn or is not a template. */
    suspend fun template(id: String): Template? {
        if (!Regex("[\\w-]{6,30}").matches(id)) return null
        return try { TemplateFile.read(withContext(Dispatchers.IO) { send("/api/links/$id") }) } catch (e: Refusal) { if (e.status == 404) null else throw e }
    }

    /** Forgets the account here, and says so to the server when it can. */
    suspend fun leave() {
        try { asked("/api/leave", "{}") } catch (e: IOException) { Log.i(TAG, "left without telling the server", e) }
        forget()
    }

    private fun forget() { access = null; vault.clear(); _linked.value = null }

    private suspend fun asked(path: String, body: String): String = withContext(Dispatchers.IO) {
        val key = access ?: renew(null)
        try { send(path, body, key) } catch (e: Refusal) { if (e.status != 401) throw e else send(path, body, renew(key)) }
    }

    /** One renewal at a time: the server changes both keys at once. */
    private suspend fun renew(old: String?): String = renewing.withLock {
        access?.takeIf { it != old }?.let { return@withLock it }
        val refresh = vault.read(REFRESH) ?: run { forget(); throw Unlinked() }
        try { keep(tokens("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to CLIENT)) }
        catch (e: Refusal) { if (e.status !in 400..401) throw e; forget(); throw Unlinked() }
    }

    private fun keep(tokens: Tokens): String { vault.write(REFRESH, tokens.refresh); access = tokens.access; return tokens.access }

    private fun tokens(vararg form: Pair<String, String>): Tokens =
        Sheet.wire.decodeFromString(send("/oauth/token", form.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }, type = "application/x-www-form-urlencoded"))

    private fun send(path: String, body: String? = null, key: String? = null, type: String = "application/json"): String {
        val line = URL(server.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            line.connectTimeout = 10_000
            line.readTimeout = 20_000
            line.instanceFollowRedirects = false
            line.useCaches = false
            if (key != null) line.setRequestProperty("Authorization", "Bearer $key")
            if (body != null) {
                line.requestMethod = "POST"
                line.doOutput = true
                line.setRequestProperty("Content-Type", type)
                line.outputStream.use { it.write(body.toByteArray()) }
            }
            if (line.responseCode !in 200..299) throw Refusal(line.responseCode)
            return line.inputStream.bufferedReader().use { it.readText() }
        } finally { line.disconnect() }
    }

    private fun random() = ByteArray(32).also(SecureRandom()::nextBytes).let { Base64.encodeToString(it, FLAT) }

    @Serializable private data class Tokens(@SerialName("access_token") val access: String, @SerialName("refresh_token") val refresh: String)
    @Serializable private data class Exchange(val videos: List<Sheet>, val gone: List<String>, val taken: List<Long>, val brands: List<String>)
    @Serializable private data class Answer(val email: String, val changes: List<Received> = emptyList())
    @Serializable private data class Address(val url: String)

    private companion object {
        const val TAG = "CadroLink"
        const val CLIENT = "cadro-app"
        const val REFRESH = "refresh"
        const val EMAIL = "email"
        const val PROOF = "proof"
        const val FLAT = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    }
}
