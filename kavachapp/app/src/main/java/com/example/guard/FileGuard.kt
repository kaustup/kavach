package com.example.guard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.data.AppFacts
import com.example.data.Engine
import com.example.data.FileCheck
import com.example.data.FileFacts
import com.example.data.FileKind
import com.example.data.FileReport
import com.example.data.Reason
import com.example.data.Records
import com.example.data.SavedFile
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.T
import com.example.data.Tally
import com.example.data.Verdict
import com.example.ui.FileCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// A check that is running, or its result.
data class Scan(val name: String, val step: Stage = Stage.FILE, val saved: SavedFile? = null, val failed: T? = null)

// Download Guard. It notices a new file in the download folders and checks it at once with
// [FileCheck], before anybody opens it. Android lets an app see the files of other apps only
// with "All files access", which the person has to give. Files that an app keeps to itself (a
// chat that was never saved, for example) stay invisible, and Kavach cannot stop an
// installation: it can only warn, and delete the file when it is told to.
object FileGuard {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val busy = Mutex()
    private var watchers: List<FileObserver> = emptyList()
    private var observer: ContentObserver? = null
    private var timer: Job? = null
    private var checking: Job? = null
    val live = MutableStateFlow(false)
    // The check on Kavach's own page.
    val shown = MutableStateFlow<Scan?>(null)

    // Where files from outside land. Tests put their own folder here.
    internal var root: File = runCatching { Environment.getExternalStorageDirectory() }.getOrDefault(File("/sdcard"))
    private val PLACES = listOf(
        "Download" to "Downloads", "Documents" to "Documents", "Bluetooth" to "Bluetooth", "Telegram/Telegram Documents" to "Telegram",
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents" to "WhatsApp", "WhatsApp/Media/WhatsApp Documents" to "WhatsApp",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Documents" to "WhatsApp",
    )
    private val UNFINISHED = setOf("crdownload", "part", "partial", "tmp", "temp", "download", "opdownload", "nomedia")

    fun hasAccess(context: Context) = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    // The phone's own page for it. Before Android 11 it is an ordinary question, see the page
    // of Download Guard.
    @SuppressLint("InlinedApi")
    fun page(context: Context): Intent = Uri.fromParts("package", context.packageName, null).let { me ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, me) else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("files", Context.MODE_PRIVATE)

    // Starts or stops watching, to match the switch and the permission.
    @Synchronized
    fun sync(context: Context) {
        val app = context.applicationContext
        val on = SettingsStore.get(app).now.files && hasAccess(app)
        if (on == live.value) return
        live.value = on
        if (!on) {
            watchers.forEach { runCatching { it.stopWatching() } }
            watchers = emptyList()
            observer?.let(app.contentResolver::unregisterContentObserver)
            observer = null
            timer?.cancel()
            prefs(app).edit { remove("last") }
            return
        }
        // What lies there already was not downloaded under this guard. Only what comes later is looked at by itself.
        if (!prefs(app).contains("last")) prefs(app).edit { putLong("last", System.currentTimeMillis()) }
        val changes = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE
        watchers = folders().map { folder ->
            object : FileObserver(folder.path, changes) { override fun onEvent(event: Int, path: String?) = soon(app) }.also { runCatching { it.startWatching() } }
        }
        observer = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(self: Boolean) = soon(app) }
            .also { runCatching { app.contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, it) } }
        soon(app)
    }

    private fun folders() = PLACES.map { File(root, it.first) }.filter { it.isDirectory }.flatMap { top -> listOf(top) + top.listFiles { f -> f.isDirectory && !f.isHidden }.orEmpty().take(30) }

    private fun source(file: File) = PLACES.firstOrNull { file.path.startsWith(File(root, it.first).path + "/") }?.second.orEmpty().let { if (it == "Downloads" && "/Telegram/" in file.path) "Telegram" else it }

    // A download reports many changes. It is looked at once they stop.
    @Synchronized
    private fun soon(context: Context) {
        timer?.cancel()
        timer = scope.launch { delay(700); runCatching { look(context) } }
    }

    // Checks every file that came since the last look and is finished.
    internal suspend fun look(context: Context) { busy.withLock {
        val since = prefs(context).getLong("last", Long.MAX_VALUE)
        val known = prefs(context).getStringSet("seen", emptySet()).orEmpty()
        val now = System.currentTimeMillis()
        fun File.mark() = "$path|${length()}|${lastModified()}"
        val fresh = folders().flatMap { it.listFiles { f -> f.isFile && !f.isHidden && f.length() > 0 }.orEmpty().toList() }.distinctBy { it.path }
            .filter { FileCheck.ending(it.name) !in UNFINISHED && arrived(it) >= since && it.mark() !in known }
        if (fresh.isEmpty()) return
        val sizes = fresh.map { it.length() }
        delay(500)
        val (done, growing) = fresh.zip(sizes).partition { (file, size) -> file.length() == size }
        // Marked first, so that a file that cannot be read does not come back again and again.
        prefs(context).edit { putStringSet("seen", (known + done.map { it.first.mark() }).toList().takeLast(400).toSet()); if (growing.isEmpty()) putLong("last", now - 60_000) }
        if (growing.isNotEmpty()) soon(context)
        done.map { it.first }.sortedBy { it.lastModified() }.takeLast(12).forEach { file -> auto(context, file, quiet = done.size > 2) }
    } }

    // When it came to this phone. Its own date can be years old, the one of the folder entry
    // cannot.
    private fun arrived(file: File) = maxOf(file.lastModified(), runCatching { android.system.Os.stat(file.path).st_ctime * 1000 }.getOrDefault(0))

    private suspend fun auto(context: Context, file: File, quiet: Boolean) {
        val scan = MutableStateFlow(Scan(file.name))
        var job: Job? = null
        // One file at a time shows its check. When many come at once only the bad ones speak up.
        val card = !quiet && canShow(context) && withContext(Dispatchers.Main) { card(context, scan) { job?.cancel() } }
        val saved = try {
            var result: SavedFile? = null
            job = scope.launch { result = check(context, file, file.name, source(file), file.path) { scan.value = scan.value.copy(step = it) } }
            job.join()
            result
        } catch (stop: CancellationException) { throw stop }
        if (saved == null) { if (card) scan.value = scan.value.copy(failed = CANNOT) ; return }
        scan.value = scan.value.copy(step = Stage.RESULT, saved = saved)
        tell(context, saved, card)
    }

    private fun canShow(context: Context) = Settings.canDrawOverlays(context)

    private fun card(context: Context, scan: MutableStateFlow<Scan>, cancel: () -> Unit) = Cards.show(context, call = false) { window ->
        FileCard(scan, onClose = { cancel(); window.remove() }, actions = actions(context, window))
    }

    // What the buttons of a card do.
    internal fun actions(context: Context, window: SideWindow) = FileActions(
        delete = { delete(context, it) },
        family = { dialFamily(context); window.remove() },
        open = { go(context, "file/${it.time}"); window.remove() },
        stop = { runCatching { context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; window.remove() },
        rest = window::rest,
    )

    private fun dialFamily(context: Context) {
        val person = com.example.data.FamilyStore.get(context).now.primary
        if (person == null || !dialFrom(context, person.number)) go(context, "family/add")
    }

    private fun go(context: Context, page: String) { runCatching { context.startActivity(MainActivity.open(context, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    private suspend fun tell(context: Context, saved: SavedFile, card: Boolean) {
        val report = saved.report
        val lang = SettingsStore.get(context).now.lang
        if (report.verdict == Verdict.CLEAR) return BubbleService.checked()
        BubbleService.alarm(context, Newest(report.facts.name, report.facts.source, verdict = report.verdict, seen = Route.FILE, outcome = report.outcome, page = "file/${saved.time}"))
        if (card) return
        val shown = canShow(context) && withContext(Dispatchers.Main) { card(context, MutableStateFlow(Scan(report.facts.name, Stage.RESULT, saved))) {} }
        if (!shown) Alerts.show(context, saved.time.toInt(), "${report.headline[lang]}: ${report.facts.name}", report.advice[lang], MainActivity.open(context, "file/${saved.time}"))
    }

    // Checks [file] and writes the result down. Null when it cannot be read.
    suspend fun check(context: Context, file: File, name: String, source: String, path: String, onStep: suspend (Stage) -> Unit = {}): SavedFile? = withContext(Dispatchers.IO) {
        try {
            val site = if (path.isEmpty()) null else site(context, path)
            val facts = FileReader.read(context, file, name, source, site?.let { Uri.parse(it).host }, onStep)
            val records = Records.get(context)
            val from = site?.let { Uri.parse(it).host }?.let { listOf("https://$it") }.orEmpty()
            val report = FileCheck.check(with(facts, from), Shared.reported(context), records.scams)
            Trace.note(Link.ENGINE, true, "file ${facts.kind} ${report.verdict} ${report.score}")
            Tally.get(context).checked(name, report.verdict, source)
            SavedFile(System.currentTimeMillis(), path, report).also(records::add)
        } catch (stop: CancellationException) {
            throw stop
        } catch (_: Exception) {
            null
        }
    }

    private fun with(f: FileFacts, more: List<String>) = if (more.isEmpty()) f else FileFacts(f.name, f.size, f.kind, f.sha256, f.app, f.broken, f.links + more, f.inside, f.locked, f.active, f.asksPassword, f.source, f.site, f.words, f.partly)

    // The web address a download came from, when the browser told Android.
    private fun site(context: Context, path: String): String? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) null else runCatching {
        context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads.DOWNLOAD_URI, MediaStore.Downloads.REFERER_URI), "_data = ?", arrayOf(path), null)
            ?.use { row -> if (row.moveToFirst()) (0..1).firstNotNullOfOrNull { i -> row.getString(i)?.takeIf { it.startsWith("http") } } else null }
    }.getOrNull()

    // Checks a file that somebody picked or shared. It is copied first, because Android can
    // only read an app file from a real place.
    fun open(context: Context, uri: Uri) {
        checking?.cancel()
        shown.value = Scan("")
        checking = scope.launch(Dispatchers.IO) {
            var name = "file"
            var size = 0L
            runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) { it.getString(0)?.let { n -> name = n }; size = it.getLong(1) } } }
            if (name == "file") uri.lastPathSegment?.let { name = it.substringAfterLast('/') }
            shown.value = Scan(name)
            val folder = File(context.cacheDir, "check").apply { deleteRecursively(); mkdirs() }
            val copy = File(folder, "file")
            val saved = try {
                if (size > folder.usableSpace - 50_000_000) return@launch shown.emit(Scan(name, failed = T("Not enough space.", "ठाउँ पुगेन।")))
                context.contentResolver.openInputStream(uri)?.use { from -> copy.outputStream().use { from.copyTo(it) } }
                if (copy.length() > 0) check(context, copy, name, "", "") { step -> shown.value = shown.value?.copy(step = step) } else null
            } catch (stop: CancellationException) {
                throw stop
            } catch (_: Exception) {
                null
            } finally {
                folder.deleteRecursively()
            }
            shown.value = if (saved == null) Scan(name, failed = CANNOT) else Scan(name, Stage.RESULT, saved)
        }
    }

    fun cancel() { checking?.cancel(); shown.value = null }

    // Deletes the file itself. True only when it is really gone.
    fun delete(context: Context, saved: SavedFile): Boolean {
        if (saved.path.isEmpty()) return false
        val file = File(saved.path)
        val gone = !file.exists() || runCatching { file.delete() }.getOrDefault(false) && !file.exists()
        if (gone) {
            Records.get(context).gone(saved.time)
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(saved.path), null, null) }
        }
        return gone
    }

    // Bad files that are still there. Null when Kavach may not look.
    fun risky(context: Context): Int? = if (!hasAccess(context)) null else Records.get(context).now.files.count { !it.gone && it.report.verdict == Verdict.DANGER && it.path.isNotEmpty() && File(it.path).exists() }

    // Two harmless files for a demonstration, clearly named as such. They come in like any
    // download.
    fun demo(context: Context, bad: Boolean): Boolean = runCatching {
        val folder = File(root, "Download").apply { mkdirs() }
        val file = File(folder, if (bad) "KAVACH-DEMO-electricity-bill.pdf.apk" else "KAVACH-DEMO-notice.pdf")
        file.delete()
        file.writeBytes(if (bad) "KAVACH DEMO. This is a harmless text file. Only its name is dressed up like a scam.\nhttp://esewa-kyc-demo.example/login\n".toByteArray() else DEMO_PDF.toByteArray())
        soon(context.applicationContext)
        true
    }.getOrDefault(false)

    private const val DEMO_PDF = "%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 300 200]/Resources<</Font<</F1 4 0 R>>>>/Contents 5 0 R>>endobj\n4 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj\n5 0 obj<</Length 60>>stream\nBT /F1 16 Tf 30 100 Td (Kavach demo: a harmless notice) Tj ET\nendstream endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n"

    val CANNOT = T("Cannot read this file.", "फाइल पढ्न मिलेन।")

    // Tests start from nothing.
    internal fun forget() { timer?.cancel(); checking?.cancel(); watchers = emptyList(); observer = null; live.value = false; shown.value = null }
}

// What the buttons on a file card lead to. [delete] says whether the file is gone.
class FileActions(val delete: (SavedFile) -> Boolean = { true }, val family: () -> Unit = {}, val open: (SavedFile) -> Unit = {}, val stop: () -> Unit = {}, /** Nobody touched the card. */ val rest: () -> Unit = {})

// Notices the phone's own "Do you want to install this app?" page. Android hides ordinary
// windows there and nobody but the person can press Cancel, so Kavach shows a card through its
// accessibility service and says what the file check found.
object InstallWatch {
    private val INSTALL = Regex("(?<![a-z])install|इन्स्टल|इंस्टॉल|स्थापना", RegexOption.IGNORE_CASE)
    private val REMOVE = Regex("uninstall|अनइन्स्टल|अनइंस्टॉल|delete app", RegexOption.IGNORE_CASE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timer: Job? = null
    private val told = HashMap<String, Long>()

    // The packages that show this page on different phones.
    val APPS = setOf("com.google.android.packageinstaller", "com.android.packageinstaller", "com.miui.packageinstaller", "com.samsung.android.packageinstaller", "com.oplus.packageinstaller", "com.coloros.packageinstaller", "com.vivo.packageinstaller")

    // The page changed. [read] gives its words once it has settled.
    fun changed(service: Context, read: () -> List<String>) {
        if (!SettingsStore.get(service).now.files) return
        timer?.cancel()
        timer = scope.launch {
            delay(450)
            val saved = decide(runCatching(read).getOrDefault(emptyList()), Records.get(service).now.files) ?: return@launch
            if (saved.report.verdict == Verdict.CLEAR) return@launch
            val label = saved.report.facts.app?.label ?: saved.report.facts.name
            val now = System.currentTimeMillis()
            if (now - (told[label] ?: 0) < 60_000) return@launch
            told[label] = now
            val shown = Cards.show(service, call = false, trusted = true) { window -> FileCard(MutableStateFlow(Scan(saved.report.facts.name, Stage.RESULT, saved)), onClose = window::remove, actions = FileGuard.actions(service, window), installing = true) }
            Trace.note(Link.TAB, shown, "install page, ${saved.report.verdict}")
            BubbleService.alarm(service, Newest(saved.report.facts.name, saved.report.facts.source, verdict = saved.report.verdict, seen = Route.FILE, outcome = saved.report.outcome, page = if (saved.time > 0) "file/${saved.time}" else "files"))
            if (!shown) SettingsStore.get(service).now.lang.let { lang -> Alerts.show(service, 79, "${saved.report.headline[lang]}: $label", T("Tap Cancel. Do not install.", "Cancel थिच्नुहोस्। इन्स्टल नगर्नुहोस्।")[lang], MainActivity.open(service, "files"), onLockScreen = false) }
        }
    }

    // What is being installed, from the words on the page. Null when it is another page, such
    // as the one for removing an app.
    fun decide(words: List<String>, files: List<SavedFile>, now: Long = System.currentTimeMillis()): SavedFile? {
        if (words.isEmpty() || words.any(REMOVE::containsMatchIn)) return null
        val known = files.filter { it.report.facts.app != null && now - it.time < 7 * 86_400_000L }.firstOrNull { saved -> saved.report.facts.app!!.label.trim().let { label -> label.length > 1 && words.any { it.trim().equals(label, true) || label.length > 3 && it.contains(label, true) } } }
        if (known != null) return known
        if (words.none(INSTALL::containsMatchIn)) return null
        val label = words.firstOrNull { it.trim().length in 2..40 && !INSTALL.containsMatchIn(it) && !it.contains('?') && it.trim().lowercase() !in setOf("cancel", "ok", "settings", "open", "done") }?.trim().orEmpty()
        val brand = FileCheck.brand(label)
        val reasons = listOfNotNull(
            Reason(Engine.SUSPICIOUS, T("Unknown source", "स्रोत थाहा छैन"), T("Kavach has not seen the file of this app, so it cannot say what is in it.", "कवचले यो एपको फाइल देखेको छैन, त्यसैले भित्र के छ भन्न सक्दैन।")),
            brand?.let { Reason(25, T("Uses the name ${it.name}", "${it.name} को नाम"), T("The real app of ${it.name} comes from the Play Store.", "${it.name} को साँचो एप Play Store बाट आउँछ।")) },
        )
        val facts = FileFacts(label.ifEmpty { "App" }, 0, FileKind.APK, app = AppFacts("", label.ifEmpty { "App" }))
        return SavedFile(0, "", FileReport(facts, reasons.sumOf { it.points }, reasons))
    }

    internal fun forget() { timer?.cancel(); told.clear() }
}
