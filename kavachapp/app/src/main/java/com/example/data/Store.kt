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

/** One thing that was checked. [source] is the app a caught message came from, or empty if the person checked it. */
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

data class Settings(
    val lang: Lang = Lang.EN,
    val onboarded: Boolean = false,
    val keepHistory: Boolean = true,
    val messageGuard: Boolean = true,
    val blockHidden: Boolean = false,
    val silenceForeign: Boolean = false,
    /** Also warn about messages that are only suspicious. */
    val warnCareful: Boolean = false,
    /** Download the list of scams other people reported. */
    val shared: Boolean = false,
    /** Cover the screen when a code arrives during a call from a stranger. */
    val pause: Boolean = true,
    /** The phone number to call from that screen. */
    val family: String = "",
    val bubble: Boolean = false,
    val habits: Set<String> = emptySet(),
    val bestQuiz: Int = 0,
)

/** How strict the guard is. Each mode sets the same three switches a person can also set one by one. */
enum class Mode(val label: T, val detail: T, val hidden: Boolean, val foreign: Boolean, val careful: Boolean) {
    CALM(T("Calm", "शान्त"), T("Warns about clear scams only.", "स्पष्ट ठगीमा मात्र सचेत गराउँछ।"), false, false, false),
    BALANCED(T("Balanced", "सन्तुलित"), T("Also blocks hidden numbers.", "लुकाइएका नम्बर पनि रोक्छ।"), true, false, false),
    STRICT(T("Strict", "कडा"), T("Also silences foreign calls and warns about anything suspicious.", "विदेशी कल मौन गर्छ र शंकास्पद सबैमा सचेत गराउँछ।"), true, true, true),
    ;

    fun put(settings: Settings) = settings.copy(blockHidden = hidden, silenceForeign = foreign, warnCareful = careful)

    companion object {
        /** The mode the switches match, or null when the person mixed their own. */
        fun of(settings: Settings) = entries.find { it.put(settings) == settings }
    }
}

/** Small settings, readable straight away by the services as well as the screens. */
class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("kavach", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        Settings(
            lang = if (prefs.getString("lang", null) == "NE") Lang.NE else Lang.EN,
            onboarded = prefs.getBoolean("onboarded", false),
            keepHistory = prefs.getBoolean("keepHistory", true),
            messageGuard = prefs.getBoolean("messageGuard", true),
            blockHidden = prefs.getBoolean("blockHidden", false),
            silenceForeign = prefs.getBoolean("silenceForeign", false),
            warnCareful = prefs.getBoolean("warnCareful", false),
            shared = prefs.getBoolean("shared", false),
            pause = prefs.getBoolean("pause", true),
            family = prefs.getString("family", null).orEmpty(),
            bubble = prefs.getBoolean("bubble", false),
            habits = prefs.getStringSet("habits", emptySet()).orEmpty().toSet(),
            bestQuiz = prefs.getInt("bestQuiz", 0),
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
            putBoolean("keepHistory", next.keepHistory)
            putBoolean("messageGuard", next.messageGuard)
            putBoolean("blockHidden", next.blockHidden)
            putBoolean("silenceForeign", next.silenceForeign)
            putBoolean("warnCareful", next.warnCareful)
            putBoolean("shared", next.shared)
            putBoolean("pause", next.pause)
            putString("family", next.family)
            putBoolean("bubble", next.bubble)
            putStringSet("habits", next.habits)
            putInt("bestQuiz", next.bestQuiz)
        }
    }

    companion object {
        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
