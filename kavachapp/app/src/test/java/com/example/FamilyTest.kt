package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Family
import com.example.data.FamilyNumber
import com.example.data.FamilyStore
import com.example.data.Relation
import com.example.data.Saved
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.Skin
import com.example.data.Typed
import com.example.guard.Newest
import com.example.guard.PanelWindow
import com.example.guard.Trace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowSettings

// Family numbers: from the finger on the screen to the phone's storage, and from there to the
// widget's call button.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h760dp-xhdpi")
class FamilyTest : AppBase() {
    private val store get() = FamilyStore.get(context)
    private fun reboot() { FamilyStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null) }
    private fun nepal(digits: String) = Typed("977", digits)
    private fun button(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onLast()
    private fun press(text: String) { button(text).let { node -> runCatching { node.performScrollTo() }; node.performClick() }; compose.waitForIdle() }
    private val name get() = compose.onNode(hasSetTextAction() and hasContentDescription("Naam"))
    private val number get() = compose.onNode(hasSetTextAction() and hasContentDescription("Phone number"))
    private fun open(skin: Skin = Skin.LIGHT) { start(Settings(onboarded = true, skin = skin)); model { it.target = "family" }; waitFor("People you trust") }
    private fun form() { press("Family add garnu"); waitFor("Kasari add garne?"); press("Number lekhnu") }
    private fun started(): Intent? = shadowOf(context as android.app.Application).nextStartedActivity
    private fun drain() { while (started() != null) Unit }

    @Test fun numbersAreUnderstoodTheWayPeopleWriteThem() {
        val good = mapOf(
            "9841234567" to "+9779841234567", "9741234567" to "+9779741234567", "9801234567" to "+9779801234567", "9771234567" to "+9779771234567", "9611234567" to "+9779611234567",
            "984-1234567" to "+9779841234567", "98 4123 4567" to "+9779841234567", "+977 9841234567" to "+9779841234567", "+977-984-1234567" to "+9779841234567", "(+977) 9841234567" to "+9779841234567",
            "9779841234567" to "+9779841234567", "00977 9841234567" to "+9779841234567", "09841234567" to "+9779841234567", "\u202a+977 984\u00a01234567\u202c" to "+9779841234567", "९८४१२३४५६७" to "+9779841234567", "+९७७ ९८४१२३४५६७" to "+9779841234567",
            "tel:9841234567" to "+9779841234567", "01-4567890" to "+97714567890", "+977 1 4567890" to "+97714567890", "+977-1-4567890" to "+97714567890", "021-456789" to "+97721456789",
            "+91 98765 43210" to "+919876543210", "+974 5512 3456" to "+97455123456", "+44 7700 900123" to "+447700900123", "+1 202 555 0143" to "+12025550143",
        )
        good.forEach { (typed, saved) -> assertEquals(typed, saved, FamilyNumber.complete(FamilyNumber.read(typed))) }
        listOf("", "984123456", "98412345678", "9241234567", "1234567890", "+977 984123", "Aama", "100", "+").forEach { assertNull(it, FamilyNumber.complete(FamilyNumber.read(it))) }
        // Key by key, also when somebody starts with the country.
        listOf("9841234567", "9779841234567", "09841234567", "014567890").forEach { all ->
            var typed = nepal("")
            all.forEach { typed = FamilyNumber.read(typed.digits + it, typed.code) }
            assertTrue(all, FamilyNumber.complete(typed) in listOf("+9779841234567", "+97714567890"))
        }
        good.values.forEach { assertEquals("Opened for a change and saved again", it, FamilyNumber.complete(FamilyNumber.read(it))) }
    }

    @Test fun onlyWhatIsReallyStoredCountsAsSaved() {
        assertEquals(Saved.NO_NAME, store.save("  ", Relation.AAMA, nepal("9841234567")))
        assertEquals(Saved.BAD_NUMBER, store.save("Sita", Relation.AAMA, nepal("98412")))
        assertEquals(Family(), store.now)
        assertEquals(Saved.OK, store.save(" Sita  Devi ", Relation.AAMA, nepal("9841234567")))
        assertEquals(Saved.DUPLICATE, store.save("Ram", Relation.DAI, FamilyNumber.read("+977 984-1234567")))
        assertEquals(Saved.OK, store.save("Ram", Relation.DAI, nepal("9801234567")))
        reboot()
        assertEquals(listOf("Sita Devi", "Ram"), store.now.members.map { it.name })
        assertEquals("Sita Devi", store.now.primary!!.name)
        val (sita, ram) = store.now.members
        assertEquals("The same number may stay when the name changes", Saved.OK, store.save("Sita", Relation.AAMA, nepal("9841234567"), sita.id))
        assertEquals(Saved.DUPLICATE, store.save("Sita", Relation.AAMA, nepal("9801234567"), sita.id))
        assertTrue(store.makePrimary(ram.id)); reboot()
        assertEquals("Ram", store.now.primary!!.name)
        assertTrue(store.remove(ram.id)); reboot()
        assertEquals("Somebody is always first", "Sita", store.now.primary!!.name)
        assertTrue(store.restore(ram, true)); reboot()
        assertEquals("Ram", store.now.primary!!.name); assertEquals(ram.slot, store.now.primary!!.slot)
        listOf("9811111111", "9822222222", "9833333333").forEachIndexed { i, digits -> assertEquals(Saved.OK, store.save("Person $i", Relation.OTHER, nepal(digits))) }
        assertEquals(Saved.FULL, store.save("Sixth", Relation.OTHER, nepal("9844444444")))
        assertEquals((0..4).toSet(), store.now.members.map { it.slot }.toSet())
        val said = store.report() + store.now + Trace.report(context)
        listOf("9841234567", "9801234567", "984", "Sita", "Ram").forEach { assertFalse(it, it in said.replace("977****", "")) }
    }

    @Test fun theOldNumberIsTakenOver() {
        val old = context.getSharedPreferences("kavach", Context.MODE_PRIVATE)
        old.edit().putString("family", "+9779841234567").commit(); reboot()
        assertEquals("+9779841234567", store.now.primary!!.number)
        assertFalse(old.contains("family"))
        assertTrue(store.remove(store.now.members[0].id))
        old.edit().putString("family", "98412").commit(); reboot()
        assertEquals("An unfinished number was never a number", emptyList<Any>(), store.now.members)
    }

    @Test fun addingByHandFromTheProtectPage() {
        start(Settings(onboarded = true, skin = Skin.LIGHT))
        tap("Protect"); compose.waitForIdle()
        button("Family add garnu").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); waitFor("Kasari add garne?"); compose.mainClock.advanceTimeBy(600); picture("family-add-sheet")
        press("Number lekhnu"); compose.mainClock.advanceTimeBy(800)
        press("Save"); waitFor("Naam lekhnu")
        name.performTextInput("Sita")
        press("Save"); waitFor("Number milena"); picture("family-invalid")
        assertEquals("Nothing is stored by mistake", 0, store.now.members.size)
        assertEquals(0, compose.onAllNodesWithText("Family add bhayo").fetchSemanticsNodes().size)
        "9841234567".forEach { number.performTextInput(it.toString()) }
        compose.onNodeWithText("Number milena").assertDoesNotExist()
        press("Aama"); picture("family-valid")
        // The keyboard is open: Save has to stand above it.
        val keyboard = (300 * context.resources.displayMetrics.density).toInt()
        scenario.onActivity { ViewCompat.dispatchApplyWindowInsets(it.window.decorView, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard)).setVisible(WindowInsetsCompat.Type.ime(), true).build()) }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(500); picture("family-keyboard")
        val save = button("Save").fetchSemanticsNode().boundsInRoot
        var high = 0; scenario.onActivity { high = it.window.decorView.height }
        assertTrue("Save ends at ${save.bottom}, the keyboard starts at ${high - keyboard}", save.bottom <= high - keyboard && save.height > 90)
        assertEquals(emptyList<String>(), cut("keyboard"))
        button("Save").performClick()
        waitFor("Family add bhayo")
        assertEquals("+9779841234567", store.now.primary!!.number)
        reboot(); assertEquals("Sita", store.now.primary!!.name)
        compose.onNodeWithContentDescription("Sita, Aama, first to call").assertExists()
        // The app is closed and opened again.
        scenario.close(); reboot(); open()
        compose.onNodeWithText("Aama, 984-1234567").performScrollTo().assertIsDisplayed()
        press("Family add garnu"); press("Number lekhnu")
        name.performTextInput("Hari"); number.performTextInput("984-123 4567"); press("Save"); waitFor("Pahilai chha")
        assertEquals(1, store.now.members.size)
    }

    @Test fun pastingACompleteNumber() {
        open(); form()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "+977 985-1234567"))
        name.performTextInput("Ram"); press("Dai"); press("Paste"); compose.waitForIdle()
        press("Save"); waitFor("Family add bhayo")
        assertEquals("+9779851234567" to Relation.DAI, store.now.primary!!.let { it.number to it.relation })
        // Another country, chosen by hand.
        press("Family add garnu"); press("Number lekhnu"); name.performTextInput("Gita"); press("+977 Nepal"); compose.mainClock.advanceTimeBy(600)
        press("Qatar +974"); number.performTextInput("55123456"); press("Save"); waitFor("Family add bhayo")
        assertEquals("+97455123456", store.now.members.last().number)
    }

    class Contacts : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) = MatrixCursor(columns).apply { addRow(arrayOf("Aama Ghar", "+977 984-1112223")) }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    @Test fun fromTheContacts() {
        open(); press("Family add garnu"); press("Contacts bata")
        fun answer(code: Int, data: Intent?) = scenario.onActivity { activity ->
            val asked = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_PICK, asked.intent.action); assertEquals(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, asked.intent.data)
            shadowOf(activity).receiveResult(asked.intent, code, data)
        }
        // Going back without choosing changes nothing, and the choice is still there.
        answer(Activity.RESULT_CANCELED, null); compose.waitForIdle()
        compose.onNodeWithText("Kasari add garne?").assertExists(); assertEquals(0, store.now.members.size)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Contacts())
        press("Contacts bata"); answer(Activity.RESULT_OK, Intent().setData(Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, "7")))
        waitFor("Thik chha?"); compose.mainClock.advanceTimeBy(1500); picture("family-contact")
        assertEquals("Nothing is saved before the person says so", 0, store.now.members.size)
        press("Save"); waitFor("Family add bhayo")
        assertEquals("Aama Ghar" to "+9779841112223", store.now.primary!!.let { it.name to it.number })
        val asked = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
        assertTrue(asked.none { "WRITE_CONTACTS" in it || "CALL_PHONE" in it || "SEND_SMS" in it })
        // The caller card may show saved names if somebody switches that on. Choosing a family member never needs it.
        assertFalse(com.example.guard.CallWatch.seesContacts(context))
    }

    private fun three() { store.save("Sita", Relation.AAMA, nepal("9841000001")); store.save("Ram", Relation.DAI, nepal("9801000002")); store.save("Gita", Relation.DIDI, nepal("9851000003")) }

    @Test fun changeFirstRemoveAndUndo() {
        three(); open()
        fun more(who: String) {
            val card = compose.onNodeWithText(who).performScrollTo().fetchSemanticsNode().positionInRoot.y
            compose.onAllNodesWithText("Aru").fetchSemanticsNodes().withIndex().filter { it.value.positionInRoot.y > card }.minBy { it.value.positionInRoot.y }.index.let { compose.onAllNodesWithText("Aru")[it].performScrollTo().performClick() }
            compose.waitForIdle(); compose.mainClock.advanceTimeBy(600)
        }
        more("Ram"); press("Pahilo phone banaunu"); reboot(); assertEquals("Ram", store.now.primary!!.name)
        scenario.close(); open()
        more("Gita"); press("Edit"); name.performTextClearance(); name.performTextInput("Gita Didi"); press("Save"); waitFor("Save bhayo")
        assertEquals("Gita Didi", store.now.members.last().name); assertEquals(3, store.now.members.size)
        scenario.close(); open()
        more("Ram"); compose.mainClock.advanceTimeBy(600); picture("family-list")
        press("Remove"); waitFor("Ram lai hataunu?"); press("Rakhnu"); assertEquals(3, store.now.members.size)
        press("Remove"); press("Hataunu"); waitFor("Ram hatyo"); picture("family-undo")
        reboot(); assertEquals(listOf("Sita", "Gita Didi"), store.now.members.map { it.name }); assertEquals("Sita", store.now.primary!!.name)
    }

    @Test fun undoBringsBackTheSamePlace() {
        three(); store.makePrimary(2); val before = store.now
        open(); compose.onAllNodesWithText("Aru").onFirst().performScrollTo().performClick(); compose.waitForIdle()
        press("Remove"); press("Hataunu"); waitFor("Ram hatyo"); assertEquals(2, store.now.members.size)
        press("Undo"); compose.waitForIdle()
        reboot(); assertEquals(before.members.toSet(), store.now.members.toSet()); assertEquals("Ram", store.now.primary!!.name)
    }

    @Test fun callMessageAndTestAlert() {
        three(); open(); drain()
        compose.onAllNodes(hasText("Phone") and hasClickAction()).onFirst().performScrollTo().performClick(); assertEquals("tel:+9779841000001", started()!!.also { assertEquals(Intent.ACTION_DIAL, it.action) }.data.toString())
        compose.onAllNodesWithText("Aru").onFirst().performScrollTo().performClick(); compose.waitForIdle()
        press("Message")
        started()!!.let { assertEquals("com.whatsapp", it.`package`); assertEquals("9779841000001", it.data!!.getQueryParameter("phone")) }
        press("Test alert"); waitFor("Demo matra"); picture("family-test")
        compose.onNodeWithText("Pahila sodha").assertExists()
        button("Go").assertDoesNotExist2()
        compose.mainClock.advanceTimeBy(61_000); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61)); compose.waitForIdle()
        button("Go").assertIsEnabled()
        press("Sita lai phone"); assertEquals("tel:+9779841000001", started()!!.data.toString())
    }
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExist2() = assertTrue("Go is not there before the minute is over", runCatching { assertIsEnabled() }.isFailure)

    @Test fun askingAboutAScamCallsTheFamily() {
        three(); start(Settings(onboarded = true)); drain()
        model { it.check("Your account will be blocked today: esewa-kyc.top") }
        waitFor("Ask family"); press("Ask family"); waitFor("Sita lai sodha"); picture("family-pause")
        press("Message"); val sent = started()!!.data!!.getQueryParameter("text")!!
        assertTrue(sent, "esewa-kyc[.]top" in sent)
        press("Stop"); compose.waitForIdle(); compose.onNodeWithText("Sita lai sodha").assertDoesNotExist()
    }

    private val SCAM = "Your account will be blocked today. Verify: esewa-kyc.top"
    private fun widget(): PanelWindow { ShadowSettings.setCanDrawOverlays(true); drain(); return PanelWindow(context, false, Newest(SCAM, "Viber", outcome = Scanner.scan(SCAM))) {} }

    @Test fun theWidgetWithoutFamilyOpensTheFormAndThenCallsWhoWasAdded() {
        start(Settings(onboarded = true, skin = Skin.LIGHT))
        widget(); waitFor("YO SCAM HO"); press("Family add garnu")
        val open = started()!!; assertEquals(MainActivity::class.java.name, open.component!!.className)
        scenario.onActivity { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(it, open) }
        waitFor("Kasari add garne?"); press("Number lekhnu")
        name.performTextInput("Sita"); number.performTextInput("9841234567"); press("Save"); waitFor("Family add bhayo")
        compose.mainClock.advanceTimeBy(3000); compose.waitForIdle()
        widget(); waitFor("Sita lai phone"); press("Sita lai phone")
        started()!!.let { assertEquals(Intent.ACTION_DIAL, it.action); assertEquals("tel:+9779841234567", it.data.toString()) }
    }

    @Test fun theWidgetAsksWhomToCallWhenThereAreSeveral() {
        three(); store.makePrimary(3); start(Settings(onboarded = true))
        widget(); waitFor("Family Lai Sodha"); press("Family Lai Sodha"); waitFor("Kaslai phone?")
        val order = listOf("Gita", "Sita", "Ram").map { button(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals("The first to call is on top", order.sorted(), order)
        press("Ram"); assertEquals("tel:+9779801000002", started()!!.data.toString())
    }

    private fun joinFilm(skin: Skin, tag: String) {
        store.save("Ram", Relation.DAI, nepal("9801000002")); store.save("Gita", Relation.DIDI, nepal("9851000003"))
        open(skin); form(); name.performTextInput("Sita"); compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        "9841234567".forEachIndexed { i, digit -> number.performTextInput(digit.toString()); film("$tag-1type$i", 4) }
        button("Save").performClick(); film("$tag-2join", 75)
        assertEquals(3, store.now.members.size)
    }
    @Test fun filmLight() = joinFilm(Skin.LIGHT, "light")
    @Test fun filmDark() = joinFilm(Skin.DARK, "dark")

    @Test fun aTapEndsTheAnimationAndNothingWaitsForIt() {
        open(); form(); name.performTextInput("Sita"); number.performTextInput("9841234567")
        compose.mainClock.autoAdvance = false
        button("Save").performClick(); compose.mainClock.advanceTimeBy(300)
        // The first tap ends it, wherever it lands. The next one works as always.
        repeat(2) { compose.onNodeWithContentDescription("Sita, Aama, first to call").performClick(); compose.mainClock.advanceTimeBy(100) }
        assertEquals("tel:+9779841234567", generateSequence { started() }.last().data.toString())
        compose.mainClock.autoAdvance = true
    }
}
