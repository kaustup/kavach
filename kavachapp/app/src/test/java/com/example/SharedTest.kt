package com.example

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Kind
import com.example.data.PhoneNumber
import com.example.data.Scanner
import com.example.data.Sent
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.Verdict
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

// A tiny stand-in for Supabase that remembers what the app sent.
class FakeServer : AutoCloseable {
    class Request(val line: String, val headers: Map<String, String>, val body: String)

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val address = "http://127.0.0.1:${socket.localPort}"
    val requests = java.util.concurrent.CopyOnWriteArrayList<Request>()
    // More lines for the head of every answer.
    @Volatile var extra = ""
    @Volatile var answer: (Request) -> Pair<Int, String> = { 200 to "{}" }

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                socket.accept().use { client ->
                    val input = client.getInputStream().bufferedReader()
                    val line = input.readLine()
                    val headers = generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                    val body = CharArray(headers["content-length"]?.toInt() ?: 0).also { var at = 0; while (at < it.size) at += input.read(it, at, it.size - at) }
                    val request = Request(line, headers, String(body)).also(requests::add)
                    val (code, text) = answer(request)
                    client.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: ${text.toByteArray().size}\r\nConnection: close\r\n$extra\r\n$text".toByteArray())
                }
            }
        }
    }

    override fun close() = socket.close()
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SharedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = FakeServer()
    private val scam = Subject("link", "new-offer-nepal.com")

    @Before fun connect() = runBlocking {
        SettingsStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        SettingsStore.get(context).update { it.copy(shared = true) }
        Shared.forget(context)
        Shared.address = server.address
        Shared.key = "sb_publishable_test"
    }

    @After fun disconnect() = runBlocking {
        server.close()
        Shared.forget(context)
        Shared.address = ""
    }

    private fun subjects(text: String) = Scanner.scan(text).subjects.map { it.value }

    @Test fun `the app and the database make the same code`() {
        // The same value is checked in supabase/test.mjs.
        assertEquals("84c1495fb6dfece1dd607e4955dd3c702e1c49bde57e69284897c9f87a28d21e", Subject.number(PhoneNumber.parse("९८४१२३४५६७")!!)!!.code)
        val sql = File("../supabase/shared-reports.sql").readText()
        listOf("public.kavach_report(p_hash text, p_kind text, p_category text default null)", "public.kavach_scams()", "'kavach:' || p_kind || ':' || p_value").forEach { assertTrue(it, it in sql) }
    }

    @Test fun `the same scam always gives the same thing to report`() {
        listOf("http://New-Offer-Nepal.com/a?b=c", "www.new-offer-nepal.com", "Go to https://user@new-offer-nepal.com:8080/x now").forEach { assertEquals(it, listOf("new-offer-nepal.com"), subjects(it)) }
        assertEquals(listOf("bit.ly/3xYz"), subjects("https://bit.ly/3xYz?fbclid=1"))
        assertEquals(listOf("t.me/easyjobs"), subjects("join https://t.me/easyjobs"))
        assertEquals(listOf("+9779841234567"), subjects("+977 984-1234567"))
    }

    @Test fun `real sites and helplines cannot be reported`() = listOf(
        "https://esewa.com.np/x", "https://www.facebook.com/page", "https://m.youtube.com/watch?v=1", "https://moha.gov.np", "https://ku.edu.np", "https://bit.ly", "https://t.me/share/url?url=x",
        "https://docs.google.com/viewer?url=x", "https://google.com", "100", "01-5319044", "9851286770", "hello",
    ).forEach { assertEquals(it, emptyList<String>(), subjects(it)) }

    @Test fun `reports make a clean link suspicious and a suspicious one a scam`() {
        assertEquals(Verdict.CLEAR, Scanner.scan("https://new-offer-nepal.com").verdict)
        val clean = Scanner.scan("https://new-offer-nepal.com", reported = mapOf(scam.code to 3))
        assertEquals(Verdict.CAREFUL, clean.verdict)
        assertEquals("3 people reported this", clean.reasons.first().title.en)
        val bad = "https://bit.ly/3xYz"
        assertEquals(Verdict.CAREFUL, Scanner.scan(bad).verdict)
        assertEquals(Verdict.DANGER, Scanner.scan(bad, reported = mapOf(Subject("link", "bit.ly/3xYz").code to 1)).verdict)
        // A list that names a real address changes nothing.
        assertEquals(Verdict.CLEAR, Scanner.scan("https://esewa.com.np", reported = mapOf(Subject("link", "esewa.com.np").code to 99)).verdict)
    }

    @Test fun `a reported number warns but is not called blocked`() {
        val people = listOf("9841234567", "+923001234567").associate { Subject.number(PhoneNumber.parse(it)!!)!!.code to 4 }
        val local = Scanner.scan("9841234567", reported = people)
        assertEquals(Kind.NUMBER to Verdict.CAREFUL, local.kind to local.verdict)
        val foreign = Scanner.scan("+923001234567", reported = people)
        assertEquals("People reported this number", foreign.headline.en)
        assertFalse(foreign.blocked)
        assertEquals("You blocked this number", Scanner.scan("9841234567", setOf("+9779841234567"), people).headline.en)
    }

    @Test fun `a report sends the code and nothing else`() = runBlocking {
        server.answer = { 200 to "\"ok\"" }
        assertFalse(Shared.hasReported(context, scam))
        assertEquals(Sent.OK, Shared.report(context, scam))
        assertTrue(Shared.hasReported(context, scam))
        val sent = server.requests.single()
        assertEquals("POST /rest/v1/rpc/kavach_report HTTP/1.1", sent.line)
        assertEquals("sb_publishable_test", sent.headers["apikey"])
        assertEquals("kavach", sent.headers["user-agent"])
        assertNull(sent.headers["authorization"])
        val body = JSONObject(sent.body)
        assertEquals(setOf("p_hash", "p_kind"), body.keys().asSequence().toSet())
        assertEquals(scam.code, body.getString("p_hash"))
        assertFalse(Build.MODEL.isNotBlank() && Build.MODEL in sent.headers.toString())
    }

    @Test fun `a refused or lost report is not counted as sent`() = runBlocking {
        val other = Subject("link", "other.example")
        server.answer = { 200 to "\"limit\"" }
        assertEquals(Sent.LIMIT, Shared.report(context, other))
        server.answer = { 400 to "{\"message\":\"ok\"}" }
        assertEquals(Sent.FAILED, Shared.report(context, other))
        assertFalse(Shared.hasReported(context, other))
    }

    @Test fun `a report made offline is sent once, later`() = runBlocking {
        val other = Subject("link", "offline.example")
        Shared.address = "http://127.0.0.1:1"
        assertEquals(Sent.LATER, Shared.report(context, other))
        assertTrue(Shared.hasReported(context, other))
        assertEquals(1, context.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs.size)
        assertFalse(Shared.sendWaiting(context))
        Shared.address = server.address
        server.answer = { 200 to "\"ok\"" }
        assertTrue(Shared.sendWaiting(context))
        assertTrue(Shared.sendWaiting(context))
        assertEquals(other.code, JSONObject(server.requests.single().body).getString("p_hash"))
        assertTrue(Shared.hasReported(context, other))
    }

    @Test fun `the list is downloaded, kept for later and survives a broken server`() = runBlocking {
        server.answer = { 200 to "{\"${scam.code}\":3,\"rubbish\":9,\"${"a".repeat(64)}\":\"x\"}" }
        assertTrue(Shared.refresh(context))
        assertEquals("GET /rest/v1/rpc/kavach_scams HTTP/1.1", server.requests.single().line)
        assertEquals(mapOf(scam.code to 3), Shared.reported(context))
        assertTrue(Shared.refresh(context))
        assertEquals("A fresh copy is not fetched again", 1, server.requests.size)
        listOf(500 to "", 200 to "<html>", 302 to "").forEach { reply ->
            server.answer = { reply }
            assertFalse(Shared.refresh(context, now = true))
            assertEquals(mapOf(scam.code to 3), Shared.reported(context))
        }
        Shared::class.java.getDeclaredField("list").apply { isAccessible = true }.set(Shared, null)
        assertEquals("It is read back from the phone", mapOf(scam.code to 3), Shared.reported(context))
    }

    @Test fun `switched off means no traffic and no list`() = runBlocking {
        server.answer = { 200 to "{\"${scam.code}\":3}" }
        Shared.refresh(context)
        SettingsStore.get(context).update { it.copy(shared = false) }
        assertEquals(emptyMap<String, Int>(), Shared.reported(context))
        Shared.forget(context)
        Shared.refresh(context, now = true)
        assertEquals(1, server.requests.size)
        assertFalse(File(context.filesDir, "shared-scams.json").exists())
    }
}
