package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Account
import com.example.data.Family
import com.example.data.Lang
import com.example.data.Member
import com.example.data.Relation
import com.example.data.Shared
import com.example.data.Step
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AccountTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = FakeServer()
    private val user = "11111111-0000-4000-8000-000000000000"
    private fun session(access: String = "access-one", seconds: Int = 3600) = """{"access_token":"$access","refresh_token":"refresh-one","expires_in":$seconds,"user":{"id":"$user","email":"asha@example.com"}}"""
    private val family = Family(listOf(Member(1, "Sita", Relation.AAMA, "+9779841000067"), Member(2, "Ram", Relation.DAI, "+9779801000012")), 2)

    @Before fun connect() {
        context.getSharedPreferences("account", Context.MODE_PRIVATE).edit().clear().commit()
        val key = SecretKeySpec(ByteArray(32) { 7 }, "AES")
        Account.secret = { key }
        Shared.address = server.address
        Shared.key = "sb_publishable_test"
        runBlocking { Account.load(context) }
    }

    @After fun disconnect() { server.close(); Shared.address = "" }

    @Test fun `the link in the email signs in, only with the secret of this phone`() = runBlocking {
        server.answer = { 200 to if ("token" in it.line) session() else "{}" }
        assertEquals("nobody asked for a link", Step.EXPIRED, Account.open(context, Uri.parse("kavach://auth-callback?code=stolen-code-1")))
        assertTrue(server.requests.isEmpty())

        assertEquals(Step.OK, Account.send(context, " asha@example.com "))
        val asked = JSONObject(server.requests.last().body)
        assertEquals("asha@example.com", asked.getString("email"))
        assertTrue(server.requests.last().line.contains("redirect_to=kavach%3A%2F%2Fauth-callback"))
        assertEquals(Step.OK, Account.open(context, Uri.parse("kavach://auth-callback?code=good-code-1")))
        val verifier = JSONObject(server.requests.last().body).getString("code_verifier")
        assertEquals(asked.getString("code_challenge"), Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
        assertEquals("asha@example.com", Account.email.value)

        val saved = context.getSharedPreferences("account", Context.MODE_PRIVATE).all.values.joinToString()
        for (word in listOf("access-one", "refresh-one", "asha", verifier)) assertFalse("$word is readable", word in saved)
        Account.load(context)
        assertEquals("still signed in after a restart", "asha@example.com", Account.email.value)
        assertEquals("a link works once", Step.EXPIRED, Account.open(context, Uri.parse("kavach://auth-callback?code=good-code-1")))
    }

    @Test fun `Google is offered once it is switched on, and leads back with the same secret`() = runBlocking {
        server.answer = { 200 to if ("settings" in it.line) """{"external":{"google":false}}""" else session() }
        assertFalse(Account.hasGoogle())
        server.answer = { 200 to if ("settings" in it.line) """{"external":{"google":true}}""" else session() }
        assertTrue(Account.hasGoogle())
        val page = Account.google(context)
        assertEquals("/auth/v1/authorize" to "google", page.path to page.getQueryParameter("provider"))
        assertEquals("kavach://auth-callback" to "s256", page.getQueryParameter("redirect_to") to page.getQueryParameter("code_challenge_method"))
        assertEquals("cancelled at Google", Step.REFUSED, Account.open(context, Uri.parse("kavach://auth-callback?error=access_denied")))
        assertEquals(Step.EXPIRED, Account.open(context, Uri.parse("kavach://auth-callback?error=access_denied&error_code=otp_expired")))
        assertEquals(Step.OK, Account.open(context, Uri.parse("kavach://auth-callback?code=google-code-1")))
        val verifier = JSONObject(server.requests.last().body).getString("code_verifier")
        assertEquals(page.getQueryParameter("code_challenge"), Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
        assertEquals("asha@example.com", Account.email.value)
        server.answer = { 503 to "" }
        assertFalse("no answer, no button", Account.hasGoogle())
    }

    @Test fun `the family goes without its numbers`() = runBlocking {
        server.answer = { 200 to if ("verify" in it.line) session() else "" }
        assertEquals(Step.OK, Account.enter(context, "asha@example.com", "123 456"))
        assertEquals(Step.OK, Account.sync(context, family, Lang.NE))
        val sent = server.requests.last { "family_members" in it.line && it.line.startsWith("POST") }
        val rows = JSONArray(sent.body)
        assertEquals(listOf("Ram", "Sita"), (0 until rows.length()).map { rows.getJSONObject(it).getString("name") })
        assertTrue(Regex("\\*{2,12}[0-9]{2}").matches(rows.getJSONObject(1).getString("number_hint")))
        assertEquals("Bearer access-one", sent.headers["authorization"])
        val all = server.requests.joinToString { it.line + it.body }
        assertFalse("a number left the phone", "9841000067" in all || "9801000012" in all || "984" in sent.body)
        assertTrue(server.requests.any { it.line.startsWith("DELETE") && "slot=gt.2" in it.line })
    }

    @Test fun `an old session is renewed, a refused one ends, and no internet keeps it`() = runBlocking {
        server.answer = { 200 to if ("verify" in it.line) session(seconds = 1) else if ("refresh_token" in it.line) session("access-two") else "" }
        Account.enter(context, "asha@example.com", "123456")
        assertEquals(Step.OK, Account.sync(context, family, Lang.EN))
        assertEquals("Bearer access-two", server.requests.last().headers["authorization"])

        server.answer = { if ("verify" in it.line) 200 to session(seconds = 1) else 503 to "" }
        Account.enter(context, "asha@example.com", "123456")
        assertEquals(Step.OFFLINE, Account.sync(context, family, Lang.EN))
        assertEquals("asha@example.com", Account.email.value)
        server.answer = { 400 to """{"error_code":"refresh_token_not_found"}""" }
        assertEquals(Step.EXPIRED, Account.sync(context, family, Lang.EN))
        assertNull(Account.email.value)
    }

    @Test fun `signing out leaves nothing, and problems are told apart`() = runBlocking {
        server.answer = { 200 to session() }
        Account.enter(context, "asha@example.com", "123456")
        Account.leave(context)
        assertNull(Account.email.value)
        assertTrue(context.getSharedPreferences("account", Context.MODE_PRIVATE).all.isEmpty())
        assertTrue("logout" in server.requests.last().line)
        server.answer = { 429 to "" }
        assertEquals(Step.LIMIT, Account.send(context, "a@example.com"))
        server.answer = { 400 to """{"error_code":"email_address_not_authorized"}""" }
        assertEquals(Step.NOT_READY, Account.send(context, "a@example.com"))
        Shared.address = "http://127.0.0.1:1"
        assertEquals(Step.OFFLINE, Account.send(context, "a@example.com"))
    }

    @Test fun `the account of the website works in the app, and the password is not kept`() = runBlocking {
        val before = Account.site
        Account.site = server.address // The same made-up server plays the website.
        try {
            server.extra = "Set-Cookie: kavach_session=site-key_1; Path=/; HttpOnly\r\n"
            server.answer = { 200 to """{"user":{"id":"1","name":"Asha","email":"asha@example.com"}}""" }
            assertEquals(Step.OK, Account.password(context, " asha@example.com ", "four random long words", "Asha"))
            val asked = server.requests.last()
            assertTrue("/api/auth/register" in asked.line); assertEquals("Asha", JSONObject(asked.body).getString("name"))
            assertEquals("asha@example.com" to true, Account.email.value to Account.web.value)
            val saved = context.getSharedPreferences("account", Context.MODE_PRIVATE).all.values.joinToString()
            for (word in listOf("site-key_1", "asha", "random")) assertFalse("$word is readable", word in saved)
            Account.load(context); assertEquals("after a restart", "asha@example.com" to true, Account.email.value to Account.web.value)

            server.answer = { 200 to """{"checks":[{},{}],"blocked":[{}],"incidents":[],"safety":{}}""" }
            assertEquals(2 to 1, Account.onWebsite(context))
            assertEquals("kavach_session=site-key_1", server.requests.last().headers["cookie"])
            assertEquals("The family stays out of it", Step.NOT_READY, Account.sync(context, family, Lang.EN))
            Account.leave(context); assertTrue("/api/auth/logout" in server.requests.last().line)
            assertEquals(null to false, Account.email.value to Account.web.value)

            server.answer = { 401 to "{}" }; assertEquals(Step.WRONG, Account.password(context, "asha@example.com", "wrong"))
            server.answer = { 409 to "{}" }; assertEquals(Step.TAKEN, Account.password(context, "asha@example.com", "four random long words", "Asha"))
            server.answer = { 429 to "{}" }; assertEquals(Step.LIMIT, Account.password(context, "asha@example.com", "wrong"))
            assertNull(Account.email.value)
            server.answer = { 200 to """{"user":{"email":"asha@example.com"}}""" }; Account.password(context, "asha@example.com", "right one")
            server.answer = { 401 to "{}" }; assertNull(Account.onWebsite(context)); assertNull("Signed out on the website", Account.email.value)
        } finally { Account.site = before }
    }
}
