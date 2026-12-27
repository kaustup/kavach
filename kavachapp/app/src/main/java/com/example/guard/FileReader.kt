package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import com.example.data.AppFacts
import com.example.data.FileCheck
import com.example.data.FileFacts
import com.example.data.FileKind
import com.example.data.Outcome
import com.example.data.T
import com.example.data.judge
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.Inflater
import java.util.zip.ZipFile

// The four steps of a check, as the card shows them.
enum class Stage(val label: T) {
    FILE(T("File", "फाइल")), PERMISSION(T("Permission", "अनुमति")), LINK(T("Link", "लिंक")), RESULT(T("Result", "नतिजा")),
}

// The names and flags in the list at the end of a ZIP. Read by hand, because some fake apps
// break the usual reader on purpose.
internal class ZipList(val names: List<String>, val locked: Boolean) {
    companion object {
        fun of(file: File): ZipList? = runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val tail = ByteArray(minOf(raf.length(), 65_557L).toInt())
                raf.seek(raf.length() - tail.size)
                raf.readFully(tail)
                fun ByteArray.two(at: Int) = (this[at].toInt() and 255) or (this[at + 1].toInt() and 255 shl 8)
                fun ByteArray.four(at: Int) = two(at).toLong() or (two(at + 2).toLong() shl 16)
                val end = (tail.size - 22 downTo 0).firstOrNull { tail.four(it) == 0x06054b50L } ?: return null
                val size = tail.four(end + 12)
                if (size > 32_000_000) return null
                val list = ByteArray(size.toInt())
                raf.seek(tail.four(end + 16))
                raf.readFully(list)
                val names = mutableListOf<String>()
                var locked = false
                var at = 0
                while (at + 46 <= list.size && list.four(at) == 0x02014b50L) {
                    val length = list.two(at + 28)
                    if (at + 46 + length > list.size) break
                    names += String(list, at + 46, length, Charsets.UTF_8)
                    if (list.two(at + 8) and 1 != 0) locked = true
                    at += 46 + length + list.two(at + 30) + list.two(at + 32)
                }
                ZipList(names, locked)
            }
        }.getOrNull()
    }
}

// Collects the facts about one file for [FileCheck]. Everything is read on the phone and
// nothing in the file is started.
object FileReader {
    private const val MOST = 48_000_000L
    private const val LONGEST = 5_000L
    // Reads the words in a picture. Tests put their own here.
    internal var words: suspend (Context, File) -> Outcome? = { context, file -> withTimeoutOrNull(6_000) { readPicture(context, Uri.fromFile(file)) }?.takeIf(String::isNotBlank)?.let { judge(context, it) } }

    suspend fun read(context: Context, file: File, name: String = file.name, source: String = "", site: String? = null, onStep: suspend (Stage) -> Unit = {}): FileFacts {
        onStep(Stage.FILE)
        val head = file.inputStream().use { input -> ByteArray(4096).let { it.copyOf(maxOf(0, input.read(it))) } }
        val list = if (head.size > 3 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()) ZipList.of(file) else null
        val kind = FileKind.ofBytes(head, list?.names)
        val sha = hash(file)

        onStep(Stage.PERMISSION)
        val app = if (kind == FileKind.APK) app(context, file) else null

        onStep(Stage.LINK)
        val inside = if (kind == FileKind.APK) emptyList() else list?.names.orEmpty().filter { FileKind.ofEnding(FileCheck.ending(it))?.let { k -> k == FileKind.APK || k == FileKind.PROGRAM && FileCheck.ending(it) != "js" } == true }.take(20)
        val found = links(file, kind, list)
        val picture = if (kind == FileKind.PICTURE) runCatching { words(context, file) }.getOrNull() else null
        onStep(Stage.RESULT)
        return FileFacts(
            name = name, size = file.length(), kind = kind, sha256 = sha, app = app, broken = kind == FileKind.APK && app == null, links = found.links, inside = inside,
            locked = list?.locked == true, active = found.active || list?.names.orEmpty().any { it.endsWith("vbaProject.bin") }, asksPassword = found.password,
            source = source, site = site, words = picture, partly = found.partly,
        )
    }

    suspend fun hash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val part = ByteArray(1 shl 16)
            while (true) {
                currentCoroutineContext().ensureActive() // So that "cancel" works in the middle of a big file.
                val read = input.read(part)
                if (read < 0) break
                digest.update(part, 0, read)
            }
        }
        return digest.digest().hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures") // Only on phones that have no better way. It is shown, never trusted alone.
    private val signing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun PackageInfo.certificates(): List<ByteArray> =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else signatures).orEmpty().filterNotNull().map { it.toByteArray() }

    private fun app(context: Context, file: File): AppFacts? = runCatching {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS
        // Some Android versions give nothing at all when they are asked for the certificate of a file, so it is asked twice.
        val info = pm.getPackageArchiveInfo(file.path, flags or signing) ?: pm.getPackageArchiveInfo(file.path, flags) ?: return null
        val about = info.applicationInfo?.apply { sourceDir = file.path; publicSourceDir = file.path }
        val certificates = info.certificates()
        val first = certificates.lastOrNull()
        val installed = runCatching { pm.getPackageInfo(info.packageName, signing) }.getOrNull()?.certificates()?.map { it.hex() }.orEmpty()
        val icon = about?.let { runCatching { it.loadIcon(pm) }.getOrNull() }
        AppFacts(
            name = info.packageName, label = about?.let { runCatching { it.loadLabel(pm).toString() }.getOrNull() } ?: info.packageName, version = info.versionName.orEmpty(),
            permissions = info.requestedPermissions.orEmpty().filterNotNull().toSet(),
            signer = first?.let { MessageDigest.getInstance("SHA-256").digest(it).hex() },
            signedAs = first?.let { runCatching { (CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(it)) as X509Certificate).subjectX500Principal.name }.getOrNull() }?.let { name -> Regex("CN=([^,]+)").find(name)?.groupValues?.get(1) ?: name.take(80) },
            controlsScreen = info.services.orEmpty().any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" },
            readsNotifications = info.services.orEmpty().any { it.permission == "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" },
            admin = info.receivers.orEmpty().any { it.permission == "android.permission.BIND_DEVICE_ADMIN" },
            sameMaker = if (installed.isEmpty() || certificates.isEmpty()) null else certificates.any { it.hex() in installed },
            copiesIconOf = icon?.let { twin(context, info.packageName, it) },
            demo = about?.metaData?.getBoolean("kavach.demo") == true,
        )
    }.getOrNull()

    // A wallet or bank app on this phone whose icon looks the same, although it is another app.
    private fun twin(context: Context, name: String, icon: Drawable): String? {
        val pm = context.packageManager
        val mine = look(icon) ?: return null
        return runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList()).firstOrNull { app ->
            app.packageName != name && WalletWatch.isWallet(app.packageName, app.loadLabel(pm).toString()) && look(app.loadIcon(pm))?.let { java.lang.Long.bitCount(it xor mine) <= 5 } == true
        }?.loadLabel(pm)?.toString()
    }

    // 64 dots: is each spot of the icon brighter than the one next to it? Null for a plain or
    // empty icon.
    internal fun look(icon: Drawable): Long? = runCatching {
        val picture = Bitmap.createBitmap(9, 8, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 9, 8)
        icon.draw(Canvas(picture).apply { drawColor(-1) })
        val grey = Array(8) { y -> IntArray(9) { x -> picture.getPixel(x, y).let { (it shr 16 and 255) * 3 + (it shr 8 and 255) * 6 + (it and 255) } } }
        var dots = 0L
        for (y in 0..7) for (x in 0..7) if (grey[y][x] > grey[y][x + 1] + 40) dots = dots or (1L shl (y * 8 + x))
        dots.takeIf { java.lang.Long.bitCount(it) in 6..58 }
    }.getOrNull()

    internal class Found(val links: List<String>, val active: Boolean = false, val password: Boolean = false, val partly: Boolean = false)

    private suspend fun links(file: File, kind: FileKind, list: ZipList?): Found {
        val until = System.nanoTime() + LONGEST * 1_000_000
        val links = LinkedHashSet<String>()
        var active = false
        var password = false
        var partly = false
        var left = MOST
        suspend fun take(bytes: ByteArray) { currentCoroutineContext().ensureActive(); if (links.size < 3000) links += addresses(bytes) }
        when (kind) {
            FileKind.PDF -> {
                val all = file.inputStream().use { it.readUpTo(24_000_000) }
                partly = all.size < file.length()
                take(all)
                val text = String(all, Charsets.ISO_8859_1)
                active = START.containsMatchIn(text)
                if ("/Encrypt" in text) partly = true
                var at = 0
                var streams = 0
                while (streams++ < 400 && System.nanoTime() < until) {
                    at = text.indexOf("stream", at).takeIf { it >= 0 } ?: break
                    if (at >= 3 && text.startsWith("end", at - 3)) { at += 6; continue }
                    var from = at + 6
                    if (from < all.size && all[from] == 13.toByte()) from++
                    if (from < all.size && all[from] == 10.toByte()) from++
                    inflate(all, from)?.let { part -> take(part); if (!active) active = START.containsMatchIn(String(part, Charsets.ISO_8859_1)) }
                    at = from
                }
            }
            FileKind.WEB, FileKind.TEXT -> file.inputStream().use { it.readUpTo(4_000_000) }.let { bytes ->
                take(bytes)
                password = kind == FileKind.WEB && PASSWORD.containsMatchIn(String(bytes, Charsets.ISO_8859_1))
                partly = bytes.size < file.length()
            }
            FileKind.APK, FileKind.BUNDLE, FileKind.OFFICE, FileKind.ARCHIVE -> if (list != null) runCatching {
                ZipFile(file).use { zip ->
                    val worth = zip.entries().asSequence().filter { !it.isDirectory && it.size != 0L }.mapNotNull { entry -> rank(entry.name, kind)?.let { it to entry } }.sortedBy { it.first }.map { it.second }
                    for (entry in worth) {
                        if (left <= 0 || System.nanoTime() > until) { partly = true; break }
                        val bytes = zip.getInputStream(entry).use { it.readUpTo(minOf(left, 20_000_000L).toInt()) }
                        left -= bytes.size
                        take(bytes)
                    }
                }
            }.onFailure { partly = true }
            else -> Unit
        }
        return Found(links.toList(), active, password, partly)
    }

    // What to read first in a ZIP, or null for parts that hold no addresses.
    private fun rank(name: String, kind: FileKind) = when {
        kind == FileKind.OFFICE -> if (name.endsWith(".rels") || name.endsWith("document.xml")) 0 else null
        kind == FileKind.ARCHIVE -> if (FileCheck.ending(name) in setOf("html", "htm", "txt", "url", "js")) 0 else null
        name.startsWith("classes") && name.endsWith(".dex") -> 0
        name.startsWith("assets/") && FileCheck.ending(name) in setOf("js", "html", "htm", "json", "txt", "bundle", "properties", "xml") -> 1
        name == "resources.arsc" || name.startsWith("res/raw/") -> 2
        name.endsWith("libapp.so") -> 3
        else -> null
    }

    private fun java.io.InputStream.readUpTo(most: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val part = ByteArray(1 shl 16)
        while (out.size() < most) {
            val read = read(part, 0, minOf(part.size, most - out.size()))
            if (read < 0) break
            out.write(part, 0, read)
        }
        return out.toByteArray()
    }

    private fun inflate(all: ByteArray, from: Int): ByteArray? {
        if (from + 2 > all.size || (all[from].toInt() and 0x0F) != 8) return null
        val inflater = Inflater()
        return try {
            inflater.setInput(all, from, all.size - from)
            val out = java.io.ByteArrayOutputStream()
            val part = ByteArray(1 shl 14)
            while (!inflater.finished() && out.size() < 2_000_000) {
                val read = inflater.inflate(part)
                if (read == 0) break
                out.write(part, 0, read)
            }
            out.toByteArray()
        } catch (_: java.util.zip.DataFormatException) {
            null
        } finally {
            inflater.end()
        }
    }

    private val START = Regex("/(?:JavaScript|JS|Launch)(?![A-Za-z])")
    private val PASSWORD = Regex("type\\s*=\\s*[\"']?password", RegexOption.IGNORE_CASE)
    private val HTTP = "http".toByteArray()

    // Every web address that stands in [bytes] as plain letters.
    internal fun addresses(bytes: ByteArray): Set<String> {
        val found = LinkedHashSet<String>()
        var i = 0
        while (i < bytes.size - 10) {
            if (bytes[i] != HTTP[0] || bytes[i + 1] != HTTP[1] || bytes[i + 2] != HTTP[2] || bytes[i + 3] != HTTP[3]) { i++; continue }
            var at = i + 4
            if (bytes[at] == 's'.code.toByte()) at++
            if (bytes[at] != ':'.code.toByte() || bytes[at + 1] != '/'.code.toByte() || bytes[at + 2] != '/'.code.toByte()) { i++; continue }
            at += 3
            val start = at
            while (at < bytes.size && at - i < 300 && bytes[at] in 33..126 && bytes[at].toInt().toChar() !in "\"'<>()\\{}|^`") at++
            if (at - start > 3) found += String(bytes, i, at - i, Charsets.ISO_8859_1)
            i = at
        }
        return found
    }
}
