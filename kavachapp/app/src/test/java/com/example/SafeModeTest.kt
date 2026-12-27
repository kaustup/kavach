package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.BlockedBy
import com.example.data.BlockedSite
import com.example.data.Blocklist
import com.example.data.Decision
import com.example.data.SafeSites
import com.example.data.Scanner
import com.example.data.SiteList
import com.example.data.Source
import com.example.data.Update
import com.example.data.Verdict
import com.example.guard.Dns
import com.example.guard.SafeMode
import com.example.guard.SafeState
import com.example.guard.Upstream
import com.example.guard.siteCheck
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

// The list, the rules and the packets of Safe Mode. The tunnel itself only exists on a phone.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SafeModeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fetch = Blocklist.fetch

    @Before fun fresh() {
        listOf("safe", "sites").forEach { context.getSharedPreferences(it, 0).edit().clear().commit() }
        File(context.filesDir, "sites.kvl").delete()
        SafeSites::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        SafeMode.forget(); Blocklist.forget()
        runBlocking { Blocklist.load(context) }
    }
    @After fun done() { Blocklist.fetch = fetch; Blocklist.forget(); SafeMode.forget() }

    private val sites get() = SafeSites.get(context)
    private fun stops(host: String) = sites.decide(host) as? Decision.Stop

    private fun question(name: String, type: Int = 1, id: Int = 0x1234): ByteArray = byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
        name.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }.toByteArray() + byteArrayOf(0, 0, type.toByte(), 0, 1)
    private fun udp(payload: ByteArray) = byteArrayOf(0x9C.toByte(), 0x40, 0, 53, ((payload.size + 8) shr 8).toByte(), (payload.size + 8).toByte(), 0, 0) + payload
    private val phone4 = byteArrayOf(10, 111, 77, 1)
    private val filter4 = byteArrayOf(10, 111, 77, 2)
    private val phone6 = ByteArray(16) { it.toByte() }
    private val filter6 = ByteArray(16) { (it + 1).toByte() }

    @Test fun theStarterListIsRealAndSortedAndCounted() {
        val list = Blocklist.now
        assertEquals(listOf(387_826, 129_884), list.lists.map { it.codes.size })
        assertTrue("both together, each name once: ${list.count}", list.count in 517_000..517_710)
        assertTrue(list.starter)
        list.lists.forEach { one -> for (i in 1 until one.codes.size) assertTrue(one.codes[i] > one.codes[i - 1]) }
    }

    @Test fun itFindsScamSitesAndEverythingUnderThem() {
        val bad = File("src/test/resources/listed.txt").readLines()
        assertEquals(40, bad.size)
        bad.forEach { assertNotNull(it, Blocklist.find(it)); assertEquals(it, Blocklist.find("login.a.$it")?.domain) }
        assertEquals(BlockedBy.LIST, stops(bad[0])?.by)
    }

    @Test fun realSitesAlwaysOpen() {
        listOf("esewa.com.np", "www.esewa.com.np", "khalti.com", "nabilbank.com", "nrb.org.np", "ntc.net.np", "police.gov.np", "www.google.com", "sites.google.com", "docs.google.com", "youtube.com", "facebook.com", "whatsapp.net", "github.io", "telegra.ph", "com.np", "wikipedia.org", "ekantipur.com", "onlinekhabar.com", "daraz.com.np", "play.googleapis.com")
            .forEach { assertNull(it, stops(it)) }
    }

    @Test fun thePersonHasTheLastWord() {
        val bad = File("src/test/resources/listed.txt").readLines()[1]
        assertNotNull(stops(bad))
        sites.once(bad)
        assertEquals(Decision.Pass, sites.decide("www.$bad"))
        assertNotNull("Ten minutes later it is stopped again", sites.decide(bad, System.currentTimeMillis() + SafeSites.ONCE + 1000) as? Decision.Stop)
        sites.forget(bad); assertNotNull(stops(bad))
        sites.allow(bad); assertEquals(Decision.Pass, sites.decide(bad))
        sites.block("shop.example"); assertEquals(BlockedBy.YOU, stops("a.shop.example")?.by)
        assertNull(stops("othershop.example"))
        SafeSites::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        assertEquals("Kept after a restart", setOf(bad), sites.now.allowed); assertEquals(setOf("shop.example"), sites.now.mine)
    }

    @Test fun onlyRealStopsAreCountedAndTheDemoNever() {
        val bad = File("src/test/resources/listed.txt").readLines()[2]
        fun stop(host: String, by: BlockedBy, time: Long) = sites.stopped(BlockedSite(time, host, host, by, emptyList()))
        val now = System.currentTimeMillis()
        assertTrue(stop(bad, BlockedBy.LIST, now)); assertFalse("The phone asks twice for one tap", stop(bad, BlockedBy.LIST, now + 900))
        assertEquals(1, sites.now.today)
        assertTrue(stop(bad, BlockedBy.LIST, now + 61_000)); assertEquals(2, sites.now.today)
        assertEquals(BlockedBy.DEMO, stops("kavach1.example.net")?.by)
        stop(SafeSites.DEMO, BlockedBy.DEMO, now); assertEquals(2, sites.now.total); assertEquals(3, sites.now.history.size)
        sites.clear(); assertEquals(0, sites.now.total); assertTrue(sites.now.history.isEmpty())
    }

    @Test fun aSiteDressedUpAsABankOnlyWarns() {
        val doubt = sites.decide("esewa-reward-kyc.shop") as Decision.Doubt
        assertEquals("Pretends to be eSewa", doubt.reason.title.en)
        assertEquals("Fake eSewa", SafeSites.fake("esewa-reward-kyc.shop")?.first?.en)
        listOf("a.b.c.d.example.com", "my-long-shop-name.com", "bit.ly", "fonts.gstatic.com", "graph.facebook.com").forEach { assertEquals(it, Decision.Pass, sites.decide(it)) }
    }

    @Test fun aQuestionIsReadAndAnswered() {
        for ((from, to) in listOf(phone4 to filter4, phone6 to filter6)) {
            val packet = Dns.wrap(from, to, Dns.UDP, udp(question("Login.Bad-Site.COM", 28)))
            val asked = Dns.question(packet)!!
            assertEquals("login.bad-site.com", asked.name); assertEquals(28, asked.type)
            val answer = asked.packet(asked.nothing(3))
            val head = if (from.size == 4) 20 else 40
            if (head == 20) assertEquals("The checksum of the packet", 0, Dns.sum(answer.copyOf(20), 0))
            val body = answer.copyOfRange(head, answer.size)
            assertEquals("The checksum of what is in it", 0, Dns.sum(body, Dns.pseudo(to, from, Dns.UDP, body.size)))
            assertArrayEquals("It comes from the filter", to, answer.copyOfRange(head - to.size * 2, head - to.size))
            assertArrayEquals("and goes to the phone", from, answer.copyOfRange(head - from.size, head))
            assertEquals(53, body[1].toInt()); assertEquals(0x9C40, (body[2].toInt() and 255 shl 8) or (body[3].toInt() and 255))
            assertEquals(0x12, body[8].toInt()); assertEquals("An answer", 0x81, body[10].toInt() and 255); assertEquals("No such site", 0x83, body[11].toInt() and 255)
        }
    }

    @Test fun somebodyWhoWantsToTalkTcpIsToldNoAtOnce() {
        val hello = ByteArray(20).apply { this[0] = 0x9C.toByte(); this[1] = 0x40; this[2] = 3; this[3] = 0x55; this[7] = 9; this[12] = 0x50; this[13] = 2 }
        val no = Dns.refuse(Dns.wrap(phone4, filter4, Dns.TCP, hello))!!.copyOfRange(20, 40)
        assertEquals("Reset", 0x14, no[13].toInt()); assertEquals("The next number", 10, no[11].toInt()); assertEquals(0, Dns.sum(no, Dns.pseudo(filter4, phone4, Dns.TCP, 20)))
        assertNull("Never an answer to a no", Dns.refuse(Dns.wrap(phone4, filter4, Dns.TCP, hello.also { it[13] = 4 })))
    }

    @Test fun rubbishNeverBreaksIt() {
        val dice = java.util.Random(3)
        repeat(60_000) { i ->
            val packet = if (i % 2 == 0) ByteArray(dice.nextInt(120)).also(dice::nextBytes) else Dns.wrap(phone4, filter4, Dns.UDP, udp(question("abc.example.org"))).also { p -> repeat(1 + dice.nextInt(4)) { p[dice.nextInt(p.size)] = dice.nextInt().toByte() } }
            Dns.question(packet)?.let { it.packet(it.nothing(2)) }; Dns.refuse(packet)
        }
    }

    // A name server on this computer that knows one address, first in one packet and then, when
    // it is too long, over TCP.
    @Test fun goodQuestionsAreAskedFurtherAndLongAnswersFetched() {
        val tcp = ServerSocket(0)
        val server = DatagramSocket(tcp.localPort, InetAddress.getLoopbackAddress())
        fun reply(to: ByteArray, cut: Boolean) = to.copyOf().also { it[2] = (0x81 or if (cut) 2 else 0).toByte(); it[3] = 0x80.toByte(); it[7] = 1 } + byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4)
        val a = thread(isDaemon = true) { runCatching { while (true) { val p = DatagramPacket(ByteArray(600), 600); server.receive(p); val got = p.data.copyOf(p.length); val out = reply(got, got.size > 40)
            server.send(DatagramPacket(byteArrayOf(9, 9) + out.drop(2).toByteArray(), out.size, p.socketAddress)); server.send(DatagramPacket(out, out.size, p.socketAddress)) } } }
        val b = thread(isDaemon = true) { runCatching { tcp.accept().use { s -> val from = DataInputStream(s.getInputStream()); val got = ByteArray(from.readUnsignedShort()).also(from::readFully); val out = reply(got, false) + ByteArray(900); s.getOutputStream().write(byteArrayOf((out.size shr 8).toByte(), out.size.toByte()) + out) } } }
        val here = listOf(InetAddress.getLoopbackAddress())
        val short = Upstream.ask(question("ok.example"), here, false, port = server.localPort)!!
        assertEquals("The forged one was not taken", 0x12, short[0].toInt()); assertEquals(4, short.last().toInt())
        assertTrue(Upstream.ask(question("a-very-long-name-that-needs-more-room.example"), here, false, port = server.localPort)!!.size > 900)
        server.close(); tcp.close(); a.join(1000); b.join(1000)
        assertNull("Nobody there", Upstream.ask(question("ok.example"), emptyList(), false))
    }

    private fun names(count: Int, word: String) = (1..count).joinToString("\n") { "$word$it.example" }
    private fun sum(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun serve(first: String, second: String, checksum: String = sum(first), code: Int = 200) {
        Blocklist.fetch = { url, _ ->
            val text = when (url) { Source.PHISHING_DB.url -> first; Source.CERT_PL.url -> second; else -> "$checksum  file" }
            Blocklist.Answer(code, if (code == 200) text.byteInputStream() else null, text.length.toLong(), 1_800_000_000_000, "\"tag\"")
        }
    }

    @Test fun aNewListReplacesTheOldOneAndSurvivesARestart() = runBlocking<Unit> {
        serve(names(300_000, "a") + "\nhttp://not-a-name/x\nsites.google.com\nesewa.com.np\n", names(90_000, "b") + "\na1.example")
        assertTrue(Blocklist.refresh(context))
        assertEquals(390_000, Blocklist.now.count); assertFalse(Blocklist.now.starter); assertTrue(Blocklist.now.checked > 0)
        assertEquals(2, Blocklist.find("x.a1.example")?.sources?.size); assertNull(Blocklist.find("esewa.com.np")); assertNull(Blocklist.find("sites.google.com"))
        assertTrue((Blocklist.update.value as Update.Done).now == 390_000)
        Blocklist.forget(); Blocklist.load(context); assertEquals(390_000, Blocklist.now.count)
        // The file breaks: the list that came with the app takes over.
        File(context.filesDir, "sites.kvl").let { it.writeBytes(it.readBytes().also { b -> b[5000] = (b[5000] + 1).toByte() }) }
        Blocklist.forget(); Blocklist.load(context); assertTrue(Blocklist.now.starter); assertTrue(Blocklist.now.count > 517_000)
    }

    @Test fun aBrokenOrStrangeListNeverReplacesTheOldOne() = runBlocking<Unit> {
        val before = Blocklist.now.count
        serve(names(300_000, "a"), names(90_000, "b"), checksum = sum("something else"))
        assertFalse(Blocklist.refresh(context)); assertNull("Checksum", Blocklist.find("a1.example")); assertNotNull("The other list is still good", Blocklist.find("b1.example"))
        Blocklist.forget(); File(context.filesDir, "sites.kvl").delete(); Blocklist.load(context)
        for ((first, second) in listOf(names(500, "a") to names(500, "b"), "<html>Sorry</html>" to "")) {
            serve(first, second); assertFalse(Blocklist.refresh(context)); assertEquals(before, Blocklist.now.count); assertTrue(Blocklist.update.value is Update.Failed)
        }
        serve("", "", code = 503); assertFalse(Blocklist.refresh(context)); assertEquals(before, Blocklist.now.count)
        Blocklist.fetch = { _, _ -> throw java.io.IOException("no internet") }; assertFalse(Blocklist.refresh(context)); assertEquals(before, Blocklist.now.count); assertEquals(0L, Blocklist.now.checked)
    }

    @Test fun packedAndUnpackedIsTheSame() {
        val codes = longArrayOf(0, 1, 127, 128, 300, 1L shl 40, (1L shl 48) - 1)
        val list = Blocklist.unpack(Blocklist.pack(listOf(SiteList(Source.CERT_PL, 5, codes))))!!.single()
        assertArrayEquals(codes, list.codes); assertEquals(5, list.listed); assertNull(Blocklist.unpack(ByteArray(40))); assertNull(Blocklist.unpack(ByteArray(0)))
    }

    @Test fun aMessageWithAStoppedLinkIsRed() {
        val bad = File("src/test/resources/listed.txt").readLines()[0]
        val text = "Hello, please look at https://$bad/a"
        val plain = Scanner.scan(text)
        assertEquals("Off it says nothing", plain, siteCheck(context, text, plain))
        SafeMode.state.value = SafeState(on = true)
        siteCheck(context, text, plain).let { assertEquals(Verdict.DANGER, it.verdict); assertEquals("Site block chha", it.reasons[0].title.en) }
        val fine = "See https://esewa.com.np"; assertEquals(Scanner.scan(fine).verdict, siteCheck(context, fine, Scanner.scan(fine)).verdict)
    }

    @Test fun oneLookupTakesNoTimeAtAll() {
        val names = List(20_000) { "www.site$it.example.com" }
        names.forEach { sites.decide(it) }
        val start = System.nanoTime(); names.forEach { sites.decide(it) }
        val each = (System.nanoTime() - start) / names.size / 1000.0
        println("KAVACH decide: %.1f microseconds".format(each)); assertTrue("$each", each < 1500)
    }
}
