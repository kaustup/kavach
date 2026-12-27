package com.example

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Bundle
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.data.Relation
import com.example.guard.*
import com.example.ui.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// The rules of the file check, without a phone.
class FileRulesTest {
    private fun kind(vararg bytes: Int, names: List<String>? = null) = FileKind.ofBytes(ByteArray(bytes.size) { bytes[it].toByte() }, names)
    private fun check(name: String, kind: FileKind, app: AppFacts? = null, links: List<String> = emptyList(), inside: List<String> = emptyList()) = FileCheck.check(FileFacts(name, 1000, kind, "a".repeat(64), app, links = links, inside = inside))
    private fun FileReport.says(text: String) = reasons.any { it.title.en == text }

    @Test fun `a file is what its bytes say and not what its name says`() {
        assertEquals(FileKind.PDF, FileKind.ofBytes("%PDF-1.7".toByteArray(), null))
        assertEquals(FileKind.PICTURE, kind(0xFF, 0xD8, 0xFF, 0xE0))
        assertEquals(FileKind.PICTURE, kind(0x89, 0x50, 0x4E, 0x47, 0x0D))
        assertEquals(FileKind.APK, kind(0x50, 0x4B, 3, 4, names = listOf("AndroidManifest.xml", "classes.dex")))
        assertEquals(FileKind.OFFICE, kind(0x50, 0x4B, 3, 4, names = listOf("[Content_Types].xml", "word/document.xml")))
        assertEquals(FileKind.ARCHIVE, kind(0x50, 0x4B, 3, 4, names = listOf("a.txt")))
        assertEquals(FileKind.PROGRAM, FileKind.ofBytes("MZ\u0000\u0003".toByteArray(), null))
        assertEquals(FileKind.WEB, FileKind.ofBytes("<!DOCTYPE html><html>".toByteArray(), null))
        assertEquals(FileKind.UNKNOWN, FileKind.ofBytes(ByteArray(0), null))
    }

    @Test fun `ordinary files are green`() {
        listOf("notice.pdf" to FileKind.PDF, "IMG_2031.jpg" to FileKind.PICTURE, "report.v2.docx" to FileKind.OFFICE, "song.mp3" to FileKind.MEDIA, "photos.zip" to FileKind.ARCHIVE, "marks.csv" to FileKind.TEXT, "bill 12.10.2026.pdf" to FileKind.PDF).forEach { (name, kind) ->
            assertEquals(name, Verdict.CLEAR, check(name, kind).verdict)
        }
    }

    @Test fun `a name with two endings is caught`() {
        val report = check("electricity-bill.pdf.apk", FileKind.APK, AppFacts("com.a.b", "Bill"))
        assertEquals(Verdict.DANGER, report.verdict)
        assertTrue(report.says("Two endings"))
        assertTrue(check("photo.jpg", FileKind.APK, AppFacts("com.a.b", "Photo")).says("Hides what it is"))
        assertTrue(check("bill\u202Efdp.apk", FileKind.APK, AppFacts("com.a.b", "Bill")).says("Name is reversed"))
    }

    @Test fun `a fake wallet app is red and says why`() {
        val sms = setOf("android.permission.READ_SMS", "android.permission.SYSTEM_ALERT_WINDOW")
        val report = check("eSewa_update.apk", FileKind.APK, AppFacts("com.update.pay", "eSewa", permissions = sms, controlsScreen = true))
        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals(100, report.score)
        listOf("Fake eSewa", "OTP permission", "Unknown source", "Dangerous mix").forEach { assertTrue(it, report.says(it)) }
    }

    @Test fun `no app file from outside a store is green, and a real update is`() {
        assertEquals(Verdict.CAREFUL, check("notes.apk", FileKind.APK, AppFacts("org.notes", "Notes")).verdict)
        assertEquals(Verdict.CLEAR, check("notes.apk", FileKind.APK, AppFacts("org.notes", "Notes", sameMaker = true)).verdict)
        assertTrue(check("notes.apk", FileKind.APK, AppFacts("org.notes", "Notes", sameMaker = false)).says("Another maker"))
    }

    @Test fun `scam links and hidden programs inside count`() {
        assertEquals(Verdict.CAREFUL, check("form.pdf", FileKind.PDF, links = listOf("http://esewa-kyc.top/login")).verdict)
        assertEquals(Verdict.CLEAR, check("form.pdf", FileKind.PDF, links = listOf("https://esewa.com.np/help")).verdict)
        assertTrue(check("photos.zip", FileKind.ARCHIVE, inside = listOf("photo.jpg.exe")).says("Two endings inside"))
    }

    @Test fun `a file somebody reported stays red`() {
        val code = Subject("file", "a".repeat(64)).code
        val facts = FileFacts("notice.pdf", 10, FileKind.PDF, "a".repeat(64))
        assertEquals(Verdict.DANGER, FileCheck.check(facts, mapOf(code to 3)).verdict)
        assertEquals(Verdict.DANGER, FileCheck.check(facts, mine = setOf(code)).verdict)
    }

    @Test fun `the install page is told from other pages`() {
        val fake = SavedFile(1000, "/x", check("eSewa.apk", FileKind.APK, AppFacts("com.update.pay", "eSewa Update", permissions = setOf("android.permission.READ_SMS"))))
        assertEquals(fake, InstallWatch.decide(listOf("eSewa Update", "Do you want to install this app?", "Cancel", "Install"), listOf(fake), 2000))
        assertNull(InstallWatch.decide(listOf("eSewa Update", "Do you want to uninstall this app?", "Cancel", "OK"), listOf(fake), 2000))
        assertNull(InstallWatch.decide(emptyList(), listOf(fake), 2000))
        assertNull(InstallWatch.decide(listOf("App info", "Storage"), emptyList(), 2000))
        // An app whose file Kavach never saw: careful, never red and never green.
        assertEquals(Verdict.CAREFUL, InstallWatch.decide(listOf("Notes", "Do you want to install this app?", "Cancel", "Install"), emptyList(), 2000)!!.report.verdict)
    }
}

class CallRulesTest {
    private val someone = PhoneNumber.parse("9812345678")

    @Test fun `the caller card says only what is known`() {
        assertEquals("Unknown call" to Verdict.CAREFUL, Caller(someone, CallKind.UNKNOWN).let { it.title.en to it.verdict })
        assertEquals("Scam call" to Verdict.DANGER, Caller(someone, CallKind.UNKNOWN, people = 4).let { it.title.en to it.verdict })
        assertEquals("Scam call" to Verdict.DANGER, Caller(someone, CallKind.UNKNOWN, mark = Mark.SCAM).let { it.title.en to it.verdict })
        assertEquals("Saved contact" to Verdict.CLEAR, Caller(someone, CallKind.SAVED, "Ram", people = 4).let { it.title.en to it.verdict })
        assertEquals("You said safe" to Verdict.CLEAR, Caller(someone, CallKind.UNKNOWN, people = 2, mark = Mark.SAFE).let { it.title.en to it.verdict })
        assertEquals("Hidden number", Caller(null, CallKind.HIDDEN).title.en)
    }

    @Test fun `an official number is a question, because numbers can be faked`() {
        val khalti = Directory.find(PhoneNumber.parse("9801165561"))
        assertEquals("Khalti", khalti?.name?.en)
        val caller = Caller(PhoneNumber.parse("9801165561"), CallKind.OFFICIAL, official = khalti)
        assertEquals("Khalti?", caller.title.en)
        assertEquals(Verdict.CAREFUL, caller.verdict)
        assertTrue(caller.chips.any { it.en == "Number can be faked" })
        assertNull("one digit off is not official", Directory.find(PhoneNumber.parse("9801165562")))
    }
}

class PowersTest : AppBase() {
    // The demo app files of the team. Robolectric cannot open an app file the way Android does,
    // so what aapt2 reads out of these two is handed to it here. Everything after that is the
    // real check.
    private fun resource(name: String) = File(context.cacheDir, name).apply {
        writeBytes(PowersTest::class.java.getResourceAsStream("/$name")!!.readBytes())
        val fake = "fake" in name
        val info = PackageInfo().apply {
            packageName = if (fake) "app.zectra.kavach.demo.fake" else "app.zectra.kavach.demo.plain"; versionName = "demo"
            applicationInfo = ApplicationInfo().also { it.packageName = packageName; it.nonLocalizedLabel = if (fake) "eSewa Update DEMO" else "Kavach Demo Plain"; it.metaData = Bundle().apply { putBoolean("kavach.demo", true) } }
            if (fake) {
                requestedPermissions = listOf("READ_SMS", "RECEIVE_SMS", "SYSTEM_ALERT_WINDOW", "INTERNET").map { "android.permission.$it" }.toTypedArray()
                services = arrayOf(ServiceInfo().apply { permission = "android.permission.BIND_ACCESSIBILITY_SERVICE" })
            }
        }
        shadowOf(context.packageManager).setPackageArchiveInfo(path, info)
    }
    private fun file(name: String, text: String) = File(context.cacheDir, name).apply { writeText(text) }
    private fun scan(file: File, name: String = file.name) = runBlocking { val steps = mutableListOf<Stage>(); FileGuard.check(context, file, name, "Downloads", file.path) { steps += it }.also { assertEquals(Stage.entries.toList(), steps) } }!!

    @Test fun `the demo app files are read and judged`() {
        val plain = scan(resource("demo-plain.apk")).report
        assertEquals("app.zectra.kavach.demo.plain", plain.facts.app?.name)
        assertEquals(Verdict.CAREFUL, plain.verdict)
        val fake = scan(resource("demo-fake-esewa.apk")).report
        assertEquals(Verdict.DANGER, fake.verdict)
        assertTrue(fake.facts.app!!.demo)
        assertTrue(fake.facts.app!!.controlsScreen)
        assertTrue(fake.reasons.map { it.title.en }.toString(), fake.reasons.any { it.title.en == "Fake eSewa" } && fake.reasons.any { it.title.en == "OTP permission" })
        assertEquals(64, fake.facts.sha256.length)
    }

    @Test fun `real files on the phone, from start to deleted`() {
        assertEquals(Verdict.CLEAR, scan(file("notice.pdf", "%PDF-1.4\nhello")).report.verdict)
        assertEquals(Verdict.CLEAR, scan(file("photo.png", "").apply { val picture = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888); outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }).report.verdict)
        val bad = scan(file("bill.pdf.apk", "KAVACH DEMO http://esewa-kyc-demo.example/login"))
        assertTrue(bad.report.verdict != Verdict.CLEAR)
        assertTrue(FileGuard.delete(context, bad))
        assertFalse(File(bad.path).exists())
        assertTrue(Records.get(context).now.files.first { it.time == bad.time }.gone)
    }

    @Test fun `a zip that breaks the usual reader does not stop the check`() {
        val zip = ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { it.putNextEntry(ZipEntry("photo.jpg.exe")); it.write(1); it.closeEntry() } }.toByteArray()
        val whole = File(context.cacheDir, "a.zip").apply { writeBytes(zip) }
        assertTrue(scan(whole).report.reasons.any { it.title.en == "Two endings inside" })
        listOf(4, 20, zip.size / 2, zip.size - 5).forEach { cut -> assertNotNull(scan(File(context.cacheDir, "cut$cut.zip").apply { writeBytes(zip.copyOf(cut)) })) }
        assertNotNull(scan(File(context.cacheDir, "big.pdf").apply { writeBytes("%PDF-1.4 stream\n".toByteArray() + ByteArray(200_000) { (it * 31).toByte() }) }))
    }

    @Test fun `what was written down is there after a restart, and not when history is off`() {
        val records = Records.get(context)
        val number = PhoneNumber.parse("9812345678")!!
        records.add(SavedCall(5, number, null, CallKind.UNKNOWN))
        records.mark(Subject.number(number)!!, Mark.SCAM, Topic.OTP)
        scan(resource("demo-fake-esewa.apk"))
        fun again(): Records { Records::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null); return Records.get(context) }
        again().let {
            assertEquals(Mark.SCAM, it.now.calls.single().mark); assertEquals(Topic.OTP, it.now.calls.single().topic)
            assertEquals("Fake eSewa", it.now.files.single().report.reasons.first { r -> r.title.en.startsWith("Fake") }.title.en)
        }
        // The next call from the number is red at once.
        assertEquals(Verdict.DANGER, CallWatch.who(context, "9812345678", 0).verdict)
        SettingsStore.get(context).update { it.copy(keepHistory = false) }
        Records.get(context).add(SavedCall(6, number, null, CallKind.UNKNOWN))
        again().let { assertTrue(it.now.calls.isEmpty()); assertEquals(Mark.SCAM, it.mark(Subject.number(number))) }
    }

    @Test fun `family is known, strangers are not named`() {
        FamilyStore.get(context).save("Sita", Relation.AAMA, Typed("977", "9841000001"))
        assertEquals("Sita" to CallKind.FAMILY, CallWatch.who(context, "+9779841000001", 0).let { it.name to it.kind })
        assertNull(CallWatch.who(context, "9812345678", 0).name)
        assertEquals(CallKind.HIDDEN, CallWatch.who(context, "", 0).kind)
        assertEquals(CallKind.FOREIGN, CallWatch.who(context, "+442071234567", 0).kind)
    }

    @Test fun `the phone score is what is fine out of what is known`() {
        val T = T("a", "a")
        fun one(id: String, ok: Boolean, known: Boolean = true) = Finding(id, ok, T, T, known = known)
        assertEquals(100, Health.phone(listOf(one("lock", true), one("patch", true))).percent)
        assertEquals(63, Health.phone(listOf(one("lock", true), one("patch", false))).percent)
        assertEquals("what cannot be known does not count", 100, Health.phone(listOf(one("lock", true), one("patch", false, known = false))).percent)
        assertNull(Health.phone(emptyList()).percent)
        val off = runBlocking { PhoneCheck.run(context) }
        guardRuns(true); turnEverythingOn()
        val on = runBlocking { PhoneCheck.run(context) }
        assertTrue("${Health.phone(off).percent} then ${Health.phone(on).percent}", Health.phone(on).percent!! > Health.phone(off).percent!!)
    }

    private fun card(name: String, dark: Boolean, lang: Lang = Lang.EN, content: @Composable () -> Unit) {
        start()
        scenario.onActivity { it.setContent { KavachTheme(lang, dark = dark) { Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF20262E) else Color(0xFF9FB4C4)).padding(12.dp), contentAlignment = Alignment.CenterEnd) { content() } } } }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(2500)
        picture(name)
        assertEquals(emptyList<String>(), cut(name))
    }

    @Test fun `the cards of the side tab, light and dark, both languages`() {
        val fake = scan(resource("demo-fake-esewa.apk"))
        val fine = scan(file("notice.pdf", "%PDF-1.4\nhello"))
        val stranger = Caller(PhoneNumber.parse("9812345678"), CallKind.UNKNOWN, today = 3)
        val scam = Caller(PhoneNumber.parse("9812345678"), CallKind.UNKNOWN, people = 4)
        val saved = Caller(PhoneNumber.parse("9841000001"), CallKind.SAVED, "Ram Shrestha")
        val site = BlockedSite(1_790_000_000_000, "esewa-kyc.top", "esewa-kyc.top", BlockedBy.LIST, listOf("Phishing.Database"))
        listOf(false to Lang.EN, true to Lang.NE).forEach { (dark, lang) ->
            val tag = if (dark) "dark" else "light"
            card("card-file-red-$tag", dark, lang) { FileCard(MutableStateFlow(Scan("eSewa_update.apk", Stage.RESULT, fake)), {}, FileActions()) }
            card("card-file-install-$tag", dark, lang) { FileCard(MutableStateFlow(Scan("eSewa_update.apk", Stage.RESULT, fake)), {}, FileActions(), installing = true) }
            card("card-file-green-$tag", dark, lang) { FileCard(MutableStateFlow(Scan("notice.pdf", Stage.RESULT, fine)), {}, FileActions()) }
            card("card-file-busy-$tag", dark, lang) { FileCard(MutableStateFlow(Scan("eSewa_update.apk", Stage.LINK)), {}, FileActions()) }
            card("card-call-unknown-$tag", dark, lang) { CallCard(stranger, MutableStateFlow(Phase.RINGING), CallActions(), {}) }
            card("card-call-scam-$tag", dark, lang) { CallCard(scam, MutableStateFlow(Phase.RINGING), CallActions(), {}) }
            card("card-coach-$tag", dark, lang) { CallCard(stranger, MutableStateFlow(Phase.TALKING), CallActions(), {}) }
            card("card-coach-red-$tag", dark, lang) { com.example.ui.CoachCard(com.example.guard.Talk(signs = setOf(com.example.data.CallSign.OTP)), com.example.ui.CoachActions(), {}) }
            card("card-call-saved-$tag", dark, lang) { CallCard(saved, MutableStateFlow(Phase.RINGING), CallActions(), {}) }
            card("card-call-after-$tag", dark, lang) { CallCard(stranger, MutableStateFlow(Phase.OVER), CallActions(), {}) }
            card("card-site-$tag", dark, lang) { SiteCard(site, SiteActions({}, {}, {})) }
        }
    }

    @Test fun `the file page shows reasons and deletes after a second yes`() {
        val fake = scan(resource("demo-fake-esewa.apk"))
        start()
        model { it.target = "file/${fake.time}" }
        waitFor("Fake eSewa"); compose.mainClock.advanceTimeBy(1500)
        picture("file-page")
        compose.onAllNodes(hasText("Delete", substring = true) and hasClickAction()).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue("nothing is deleted without asking", File(fake.path).exists())
        compose.onNodeWithText("Yes, delete").performScrollTo().performClick()
        compose.waitUntil(5000) { !File(fake.path).exists() }
    }

    // Animations may never stand in the way: with the clock stopped in the middle of them every
    // tap must still count.
    @Test fun `taps count while things are still moving`() {
        start()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onAllNodes(hasText("Learn") and hasClickAction()).onFirst().performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onAllNodes(hasText("Protect") and hasClickAction()).onFirst().performClick()
        compose.mainClock.advanceTimeBy(96)
        compose.onAllNodes(hasText("Home") and hasClickAction()).onFirst().performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("SAFE MODE", ignoreCase = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `the theme opens in a circle and leaves nothing behind`() {
        start(Settings(onboarded = true, skin = Skin.LIGHT))
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500)
        compose.mainClock.autoAdvance = false
        compose.onNode(hasContentDescription("dark", substring = true, ignoreCase = true) and hasClickAction()).performClick()
        listOf(120, 260).forEach { compose.mainClock.advanceTimeBy(140); frame("theme-circle-$it") }
        compose.mainClock.advanceTimeBy(900); frame("theme-circle-end")
        compose.mainClock.autoAdvance = true
        assertEquals(Skin.DARK, SettingsStore.get(context).now.skin)
    }

    private fun frame(name: String) = scenario.onActivity { activity ->
        val view = activity.window.decorView
        save(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }, name)
    }

    // What the pictures show is the real screen. Only the VPN itself is missing in this
    // simulated phone, so its state is set by hand.
    private fun safeFilm(skin: Skin, tag: String) {
        start(Settings(onboarded = true, skin = skin)); compose.waitForIdle(); compose.mainClock.advanceTimeBy(2000)
        film("$tag-safe-off", 10)
        SafeMode.state.value = SafeState(on = true, since = 1); film("$tag-safe-on", 48)
        SafeMode.state.value = SafeState(); film("$tag-safe-out", 24)
        compose.onAllNodes(hasText("Protect") and hasClickAction()).onFirst().performClick(); film("$tag-tabs", 16)
        compose.onAllNodes(hasText("Home") and hasClickAction()).onFirst().performClick(); film("$tag-tabs2", 14)
        val saved = scan(resource("demo-fake-esewa.apk"))
        val site = BlockedSite(1_790_000_000_000, "esewa-kyc.example", "esewa-kyc.example", BlockedBy.LIST, listOf("Demo"))
        val flow = MutableStateFlow(Scan("KAVACH-DEMO-fake-eSewa-app.apk"))
        fun show(content: @Composable () -> Unit) = scenario.onActivity { it.setContent { KavachTheme(Lang.EN, dark = skin == Skin.DARK) { Box(Modifier.fillMaxSize().background(if (skin == Skin.DARK) Color(0xFF20262E) else Color(0xFF9FB4C4)).padding(12.dp), contentAlignment = Alignment.CenterEnd) { content() } } } }
        compose.mainClock.autoAdvance = false
        show { FileCard(flow, {}, FileActions()) }
        Stage.entries.forEach { step -> flow.value = flow.value.copy(step = step, saved = saved.takeIf { step == Stage.RESULT }); film("$tag-file-${step.ordinal}", if (step == Stage.RESULT) 50 else 12) }
        compose.mainClock.autoAdvance = false
        show { SiteCard(site, SiteActions({}, {}, {})) }; film("$tag-site", 45)
    }
    @Test fun filmLight() = safeFilm(Skin.LIGHT, "light")
    @Test fun filmDark() = safeFilm(Skin.DARK, "dark")
}
