package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// How a step of signing in went.
enum class Step { OK, EXPIRED, LIMIT, REFUSED, NOT_READY, OFFLINE, WRONG, TAKEN }

fun Step.say(done: T) = when (this) {
    Step.OK -> done
    Step.EXPIRED -> T("Code ran out. Try again.", "कोडको म्याद सकियो। फेरि गर्नुहोस्।")
    Step.LIMIT -> T("Too many. Try in an hour.", "धेरै भयो। १ घण्टापछि गर्नुहोस्।")
    Step.REFUSED -> T("Did not work. Try again.", "भएन। फेरि गर्नुहोस्।")
    Step.NOT_READY -> T("Not set up yet.", "अझै तयार छैन।")
    Step.OFFLINE -> T("No internet.", "इन्टरनेट छैन।")
    Step.WRONG -> T("Email or password is wrong.", "इमेल वा पासवर्ड मिलेन।")
    Step.TAKEN -> T("Email has an account. Log in.", "यो इमेलको खाता छ। लग इन गर्नुहोस्।")
}

// Signing in, which nobody has to do: every protection works without it. There are two ways.
// With an email and a password it is the same account as on the Kavach website. With an emailed
// link or Google it is one at Supabase, where the family's names can be kept as well, never a
// full number. See supabase/auth-family.sql.
object Account {
    const val CALLBACK = "kavach://auth-callback"
    private const val KEY_NAME = "kavach-account"
    private val lock = Mutex()
    private val state = MutableStateFlow<String?>(null)

    // The email address of whoever is signed in.
    val email: StateFlow<String?> = state.asStateFlow()
    private val onSite = MutableStateFlow(false)

    // Signed in with the account of the website.
    val web: StateFlow<Boolean> = onSite.asStateFlow()
    internal var site = "https://kavach.zectra.app"

    // The key lives in the phone's secure storage and cannot be read out. Tests put another one
    // here.
    internal var secret: () -> SecretKey = {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(KEY_NAME, null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(KEY_NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
            generateKey()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("account", Context.MODE_PRIVATE)
    private val url64 = Base64.getUrlEncoder().withoutPadding()

    private fun put(context: Context, name: String, value: String?) = prefs(context).edit(commit = true) {
        if (value == null) remove(name) else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
            putString(name, Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(value.toByteArray())))
        }
    }

    // Null when there is nothing, or when it can no longer be opened, for example after the
    // phone was reset.
    private fun read(context: Context, name: String): String? = prefs(context).getString(name, null)?.let { saved ->
        runCatching {
            val bytes = Base64.getDecoder().decode(saved)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, 12)) }
            String(cipher.doFinal(bytes, 12, bytes.size - 12))
        }.getOrNull()
    }

    // Finds out who is signed in, from what is saved on this phone.
    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        val session = read(context, "session")?.let { runCatching { JSONObject(it) }.getOrNull() }
        onSite.value = session?.has("web") == true
        state.value = session?.optString("email")?.ifEmpty { null }
    }

    // Sends the email. Only this phone can use the link in it: it keeps a secret and sends its
    // scrambled form along (PKCE).
    suspend fun send(context: Context, email: String): Step = lock.withLock {
        val challenge = challenge(context)
        val body = JSONObject().put("email", email.trim()).put("create_user", true).put("code_challenge", challenge).put("code_challenge_method", "s256")
        call("POST", "/auth/v1/otp?redirect_to=${Uri.encode(CALLBACK)}", body).step
    }

    private suspend fun challenge(context: Context): String {
        val verifier = url64.encodeToString(ByteArray(48).also(SecureRandom()::nextBytes))
        withContext(Dispatchers.IO) { put(context, "verifier", verifier) }
        return url64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
    }

    // Whether the owner of the project has switched Google on. Until then its page would be one
    // full of code, so the button asks here first.
    suspend fun hasGoogle(): Boolean = Shared.available && call("GET", "/auth/v1/settings", null).let { reply ->
        reply.step == Step.OK && runCatching { JSONObject(reply.text).getJSONObject("external").getBoolean("google") }.getOrDefault(false)
    }

    // The page where Google asks who it is. It opens in the browser and leads back to [open],
    // like the link in an email.
    suspend fun google(context: Context): Uri = lock.withLock {
        Uri.parse("${Shared.address}/auth/v1/authorize?provider=google&redirect_to=${Uri.encode(CALLBACK)}&code_challenge=${challenge(context)}&code_challenge_method=s256")
    }

    // The account of the website, made new when there is a [name]. The password goes to the
    // site and is not kept on the phone.
    suspend fun password(context: Context, email: String, password: String, name: String? = null): Step = lock.withLock {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        if (name != null) body.put("name", name.trim())
        val reply = call("POST", if (name != null) "/api/auth/register" else "/api/auth/login", body, base = site)
        if (reply.step != Step.OK) return when (reply.code) { 401 -> Step.WRONG; 409 -> Step.TAKEN; 400 -> Step.REFUSED; else -> reply.step }
        val key = reply.cookie?.let { Regex("^kavach_session=([\\w-]+)").find(it)?.groupValues?.get(1) } ?: return Step.REFUSED
        val who = runCatching { JSONObject(reply.text).getJSONObject("user").getString("email") }.getOrNull() ?: return Step.REFUSED
        withContext(Dispatchers.IO) { put(context, "session", JSONObject().put("web", key).put("email", who).toString()); put(context, "verifier", null) }
        onSite.value = true
        state.value = who
        Step.OK
    }

    // How many checks and numbers this account holds on the website. Null without an answer.
    // Refused means signed out there.
    suspend fun onWebsite(context: Context): Pair<Int, Int>? = lock.withLock {
        val key = withContext(Dispatchers.IO) { read(context, "session") }?.let { runCatching { JSONObject(it).getString("web") }.getOrNull() } ?: return null
        val reply = call("GET", "/api/state", null, base = site, key = key)
        if (reply.code == 401) { withContext(Dispatchers.IO) { put(context, "session", null) }; onSite.value = false; state.value = null }
        if (reply.step != Step.OK) return null
        runCatching { JSONObject(reply.text).let { it.getJSONArray("checks").length() to it.getJSONArray("blocked").length() } }.getOrNull()
    }

    suspend fun enter(context: Context, email: String, code: String): Step = lock.withLock {
        keep(context, call("POST", "/auth/v1/verify", JSONObject().put("type", "email").put("email", email.trim()).put("token", code.filter { it.isDigit() })))
    }

    // The link in the email, or Google, led back to the app. Any app may send such a link, so
    // it only counts with the secret from [send] or [google].
    suspend fun open(context: Context, link: Uri): Step = lock.withLock {
        // Somebody pressed Cancel at Google. A link that ran out carries an error_code as well.
        if (runCatching { link.getQueryParameter("error") != null && link.getQueryParameter("error_code") == null }.getOrDefault(false)) return Step.REFUSED
        val code = runCatching { link.getQueryParameter("code") }.getOrNull()?.takeIf { it.length in 8..200 } ?: return Step.EXPIRED
        val verifier = withContext(Dispatchers.IO) { read(context, "verifier") } ?: return Step.EXPIRED
        keep(context, call("POST", "/auth/v1/token?grant_type=pkce", JSONObject().put("auth_code", code).put("code_verifier", verifier)))
    }

    // Signs this phone out, also without a connection.
    suspend fun leave(context: Context) = lock.withLock {
        val session = withContext(Dispatchers.IO) { read(context, "session") }?.let { runCatching { JSONObject(it) }.getOrNull() }
        val token = session?.optString("access")?.ifEmpty { null }
        val key = session?.optString("web")?.ifEmpty { null }
        withContext(Dispatchers.IO) { prefs(context).edit(commit = true) { clear() } }
        state.value = null
        onSite.value = false
        if (key != null) call("POST", "/api/auth/logout", JSONObject(), base = site, key = key)
        if (token != null) call("POST", "/auth/v1/logout?scope=local", JSONObject(), token)
        Unit
    }

    // Keeps the names of the family and the last two digits of their numbers. The numbers
    // themselves never leave the phone.
    suspend fun sync(context: Context, family: Family, lang: Lang): Step = lock.withLock {
        if (onSite.value) return Step.NOT_READY
        val (token, user) = token(context) ?: return if (state.value == null) Step.EXPIRED else Step.OFFLINE
        val device = prefs(context).getString("device", null) ?: UUID.randomUUID().toString().also { prefs(context).edit { putString("device", it) } }
        val now = java.time.Instant.now().toString()
        val members = JSONArray()
        family.inOrder.take(Family.MAX).forEachIndexed { i, one ->
            members.put(JSONObject().put("user_id", user).put("slot", i + 1).put("name", one.name.take(60)).put("number_hint", hint(one.number)).put("is_primary", i == 0).put("updated_at", now))
        }
        val steps = sequenceOf<suspend () -> Reply>(
            { call("POST", "/rest/v1/profiles?on_conflict=id", JSONObject().put("id", user).put("lang", lang.name.lowercase()).put("updated_at", now), token) },
            { call("POST", "/rest/v1/devices?on_conflict=id", JSONObject().put("id", device).put("user_id", user).put("label", "Android ${Build.VERSION.RELEASE}").put("app_version", BuildConfig.VERSION_NAME).put("last_seen", now), token) },
            { call("DELETE", "/rest/v1/family_members?slot=gt.${members.length()}", null, token) },
            { if (members.length() == 0) Reply(200, "") else call("POST", "/rest/v1/family_members?on_conflict=user_id,slot", members, token) },
        )
        for (step in steps) step().step.let { if (it != Step.OK) return it }
        Step.OK
    }

    // *******67 for 9841234567.
    internal fun hint(number: String) = number.filter { it.isDigit() }.let { "*".repeat((it.length - 2).coerceIn(2, 12)) + it.takeLast(2) }

    // A token that still works and whose it is. An old one is exchanged first.
    private suspend fun token(context: Context): Pair<String, String>? {
        val session = withContext(Dispatchers.IO) { read(context, "session") }?.let(::JSONObject) ?: return null.also { state.value = null }
        if (session.getLong("until") > System.currentTimeMillis() + 60_000) return session.getString("access") to session.getString("user")
        val reply = call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", session.getString("refresh")))
        if (keep(context, reply) == Step.OK) return token(context)
        // Refused means signed out somewhere else. Without a connection the session stays.
        if (reply.code in 400..499 && reply.code != 429) {
            withContext(Dispatchers.IO) { put(context, "session", null) }
            state.value = null
        }
        return null
    }

    private suspend fun keep(context: Context, reply: Reply): Step {
        if (reply.step != Step.OK) return reply.step
        return runCatching {
            val all = JSONObject(reply.text)
            val user = all.getJSONObject("user")
            val session = JSONObject().put("access", all.getString("access_token")).put("refresh", all.getString("refresh_token"))
                .put("until", System.currentTimeMillis() + all.getLong("expires_in") * 1000).put("user", UUID.fromString(user.getString("id")).toString()).put("email", user.getString("email"))
            withContext(Dispatchers.IO) { put(context, "session", session.toString()); put(context, "verifier", null) }
            onSite.value = false
            state.value = session.getString("email")
            Step.OK
        }.getOrDefault(Step.REFUSED)
    }

    private class Reply(val code: Int, val text: String, val cookie: String? = null) {
        val step
            get() = when {
                code in 200..299 -> Step.OK
                code == 0 || code >= 500 -> Step.OFFLINE
                code == 429 -> Step.LIMIT
                "email_address_not_authorized" in text -> Step.NOT_READY
                "PGRST205" in text || "42P01" in text -> Step.NOT_READY // The tables are not there yet.
                code in 400..404 -> Step.EXPIRED
                else -> Step.REFUSED
            }
    }

    private suspend fun call(method: String, path: String, body: Any?, token: String? = null, base: String = Shared.address, key: String? = null): Reply = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(base + path).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            if (base != site) connection.setRequestProperty("apikey", Shared.key)
            if (key != null) connection.setRequestProperty("Cookie", "kavach_session=$key")
            connection.setRequestProperty("User-Agent", "kavach")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (path.startsWith("/rest")) connection.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            try {
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = connection.responseCode
                val stream = if (code < 400) connection.inputStream else connection.errorStream
                Reply(code, stream?.use { String(it.readNBytesUpTo(2_000_000)) }.orEmpty(), connection.getHeaderField("Set-Cookie"))
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(Reply(0, ""))
    }

    private fun java.io.InputStream.readNBytesUpTo(most: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val part = ByteArray(8192)
        while (out.size() < most) { val read = read(part); if (read < 0) break; out.write(part, 0, read) }
        return out.toByteArray()
    }
}
