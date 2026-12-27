package com.example.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// One thing that was checked. [source] is the app a caught message came from, or empty if the
// person checked it.
@Entity(tableName = "checks")
data class Check(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val verdict: Verdict,
    val source: String = "",
    val time: Long = System.currentTimeMillis(),
)

@Entity(tableName = "blocked")
data class Blocked(@PrimaryKey val key: String, val display: String, val time: Long = System.currentTimeMillis())

@Entity(tableName = "reports")
data class Report(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val name: String,
    val phone: String,
    val what: String,
    val date: String,
    val amount: String,
    val contact: String,
    val evidence: String,
    val sent: Boolean = false,
    val time: Long = System.currentTimeMillis(),
)

@Dao
interface KavachDao {
    @Query("SELECT * FROM checks ORDER BY time DESC LIMIT 200")
    fun checks(): Flow<List<Check>>

    @Insert
    suspend fun add(check: Check)

    @Query("DELETE FROM checks WHERE id = :id")
    suspend fun deleteCheck(id: Long)

    @Query("DELETE FROM checks")
    suspend fun clearChecks()

    @Query("SELECT * FROM blocked ORDER BY time DESC")
    fun blocked(): Flow<List<Blocked>>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked WHERE `key` = :key)")
    suspend fun isBlocked(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(number: Blocked)

    @Query("DELETE FROM blocked WHERE `key` = :key")
    suspend fun unblock(key: String)

    @Query("SELECT * FROM reports ORDER BY time DESC")
    fun reports(): Flow<List<Report>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(report: Report): Long

    @Query("DELETE FROM reports WHERE id = :id")
    suspend fun deleteReport(id: Long)
}

@Database(entities = [Check::class, Blocked::class, Report::class], version = 1, exportSchema = false)
abstract class KavachDatabase : RoomDatabase() {
    abstract fun dao(): KavachDao

    companion object {
        @Volatile private var instance: KavachDatabase? = null

        fun get(context: Context): KavachDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, KavachDatabase::class.java, "kavach.db").build().also { instance = it }
        }
    }
}

// How Kavach looks.
enum class Skin(val label: T) { LIGHT(T("Light", "उज्यालो")), DARK(T("Dark", "अँध्यारो")), SYSTEM(T("Auto", "अटो")) }

data class Settings(
    val lang: Lang = Lang.EN,
    val onboarded: Boolean = false,
    // The login was shown once at the start. Whether somebody used or skipped it makes no
    // difference to the protection.
    val asked: Boolean = false,
    val keepHistory: Boolean = true,
    val messageGuard: Boolean = true,
    val blockHidden: Boolean = false,
    val silenceForeign: Boolean = false,
    // Also warn about messages that are only suspicious.
    val warnCareful: Boolean = false,
    // Download the list of scams other people reported.
    val shared: Boolean = false,
    // Cover the screen when a code arrives during a call from a stranger.
    val pause: Boolean = true,
    val bubble: Boolean = false,
    // The person paused screen reading. The permission itself is given in the phone's settings,
    // after Kavach has said what it reads.
    val screenPaused: Boolean = false,
    // Says the warning aloud when a scam arrives. Silent when the phone is.
    val speak: Boolean = true,
    val habits: Set<String> = emptySet(),
    val bestQuiz: Int = 0,
    val skin: Skin = Skin.SYSTEM,
    // Less motion: nothing moves by itself.
    val calm: Boolean = false,
    // Download Guard: look at every new file in the download folders.
    val files: Boolean = false,
    // Caller card: say who is calling, and ask afterwards how it was.
    val callers: Boolean = true,
    // Volume up, down, up starts the panic page.
    val panicKeys: Boolean = true,
    // The person agreed once that the microphone may listen during calls. It still only starts
    // when they tap Transcript.
    val listens: Boolean = false,
    // The phone has no voice recogniser of its own, and the person agreed that Google's may be
    // used, which can send the sound to Google.
    val google: Boolean = false,
    // Look at the phone once a week and say what has changed.
    val weekly: Boolean = false,
    // Safe Mode: the person wants it on. Whether it really runs says SafeMode.flow.
    val safe: Boolean = false,
    // Start it again by itself after the phone restarts.
    val safeBoot: Boolean = false,
    // Fetch newer lists once a day over Wi-Fi.
    val safeUpdate: Boolean = true,
    // Ask an encrypted DNS service instead of the one of the network.
    val safeDns: Boolean = false,
    // Safe Mode also stops ad and tracking servers.
    val ads: Boolean = true,
)

// How strict the guard is. Each mode sets the same three switches a person can also set one by
// one.
enum class Mode(val label: T, val detail: T, val hidden: Boolean, val foreign: Boolean, val careful: Boolean) {
    CALM(T("Calm", "शान्त"), T("Clear scams only", "स्पष्ट ठगी मात्र"), false, false, false),
    BALANCED(T("Balanced", "सन्तुलित"), T("Also blocks hidden numbers.", "लुकाइएका नम्बर पनि रोक्छ।"), true, false, false),
    STRICT(T("Strict", "कडा"), T("Warns about anything odd", "शंकास्पद सबै"), true, true, true),
    ;

    fun put(settings: Settings) = settings.copy(blockHidden = hidden, silenceForeign = foreign, warnCareful = careful)

    companion object {
        // The mode the switches match, or null when the person mixed their own.
        fun of(settings: Settings) = entries.find { it.put(settings) == settings }
    }
}

// Small settings, readable straight away by the services as well as the screens.
class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("kavach", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        Settings(
            lang = if (prefs.getString("lang", null) == "NE") Lang.NE else Lang.EN,
            onboarded = prefs.getBoolean("onboarded", false),
            asked = prefs.getBoolean("asked", false),
            keepHistory = prefs.getBoolean("keepHistory", true),
            messageGuard = prefs.getBoolean("messageGuard", true),
            blockHidden = prefs.getBoolean("blockHidden", false),
            silenceForeign = prefs.getBoolean("silenceForeign", false),
            warnCareful = prefs.getBoolean("warnCareful", false),
            shared = prefs.getBoolean("shared", false),
            pause = prefs.getBoolean("pause", true),
            bubble = prefs.getBoolean("bubble", false),
            screenPaused = prefs.getBoolean("screenPaused", false),
            speak = prefs.getBoolean("speak", true),
            habits = prefs.getStringSet("habits", emptySet()).orEmpty().toSet(),
            bestQuiz = prefs.getInt("bestQuiz", 0),
            skin = Skin.entries.find { it.name == prefs.getString("skin", null) } ?: Skin.SYSTEM,
            calm = prefs.getBoolean("calm", false),
            files = prefs.getBoolean("files", false),
            callers = prefs.getBoolean("callers", true),
            panicKeys = prefs.getBoolean("panicKeys", true),
            listens = prefs.getBoolean("listens", false),
            google = prefs.getBoolean("google", false),
            weekly = prefs.getBoolean("weekly", false),
            safe = prefs.getBoolean("safe", false),
            safeBoot = prefs.getBoolean("safeBoot", false),
            safeUpdate = prefs.getBoolean("safeUpdate", true),
            safeDns = prefs.getBoolean("safeDns", false),
            ads = prefs.getBoolean("ads", true),
        ),
    )
    val flow: StateFlow<Settings> = state.asStateFlow()
    val now get() = state.value

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        state.value = next
        prefs.edit {
            putString("lang", next.lang.name)
            putBoolean("onboarded", next.onboarded)
            putBoolean("asked", next.asked)
            putBoolean("keepHistory", next.keepHistory)
            putBoolean("messageGuard", next.messageGuard)
            putBoolean("blockHidden", next.blockHidden)
            putBoolean("silenceForeign", next.silenceForeign)
            putBoolean("warnCareful", next.warnCareful)
            putBoolean("shared", next.shared)
            putBoolean("pause", next.pause)
            putBoolean("bubble", next.bubble)
            putBoolean("screenPaused", next.screenPaused)
            putBoolean("speak", next.speak)
            putStringSet("habits", next.habits)
            putInt("bestQuiz", next.bestQuiz)
            putString("skin", next.skin.name)
            putBoolean("calm", next.calm)
            putBoolean("files", next.files)
            putBoolean("callers", next.callers)
            putBoolean("panicKeys", next.panicKeys)
            putBoolean("listens", next.listens)
            putBoolean("google", next.google)
            putBoolean("weekly", next.weekly)
            putBoolean("safe", next.safe)
            putBoolean("safeBoot", next.safeBoot)
            putBoolean("safeUpdate", next.safeUpdate)
            putBoolean("safeDns", next.safeDns)
            putBoolean("ads", next.ads)
        }
    }

    companion object {
        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
