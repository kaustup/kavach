package com.example.guard

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.view.accessibility.AccessibilityManager
import com.example.data.T
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.coroutines.resume

/** One result of the phone check-up. [fix] opens the phone's settings page where it can be changed. */
class Finding(val id: String, val ok: Boolean, val title: T, val detail: T, val fix: Intent? = null)

/** Looks at the phone itself. Every line comes from what Android reports right now. */
object PhoneCheck {
    private val STORES = setOf(
        "com.android.vending", "com.sec.android.app.samsungapps", "com.xiaomi.mipicks", "com.xiaomi.market", "com.huawei.appmarket",
        "com.oppo.market", "com.heytap.market", "com.vivo.appstore", "com.amazon.venezia", "org.fdroid.fdroid",
    )
    private val REMOTE = setOf(
        "com.anydesk.anydeskandroid", "com.teamviewer.quicksupport.market", "com.teamviewer.teamviewer.market.application",
        "com.teamviewer.host.market", "com.carriez.flutter_hbb", "com.rsupport.mvagent",
    )

    suspend fun run(context: Context): List<Finding> = withContext(Dispatchers.IO) {
        val apps = installedApps(context)
        listOf(screenLock(context), patch(), remoteApps(context, apps), smsReaders(context, apps), accessibility(context), sideloaded(context, apps), debugging(context))
            .sortedBy { it.ok }
    }

    private fun screenLock(context: Context): Finding {
        val ok = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
        return Finding(
            "lock", ok,
            if (ok) T("Screen lock is on", "स्क्रिन लक चालु छ") else T("No screen lock", "स्क्रिन लक छैन"),
            if (ok) T("A stranger cannot just open your phone.", "अपरिचितले सजिलै फोन खोल्न सक्दैन।") else T("Anyone who picks up your phone can open your wallet and read your codes.", "फोन उठाउने जोसुकैले तपाईंको वालेट खोल्न र कोड पढ्न सक्छ।"),
            Intent(Settings.ACTION_SECURITY_SETTINGS).takeUnless { ok },
        )
    }

    fun patchAge(patch: String, today: LocalDate = LocalDate.now()): Long? =
        runCatching { ChronoUnit.DAYS.between(LocalDate.parse(patch), today) }.getOrNull()

    private fun patch(): Finding {
        val days = patchAge(Build.VERSION.SECURITY_PATCH)
        val ok = days != null && days <= 180
        val months = (days ?: 0) / 30
        return Finding(
            "patch", ok,
            if (ok) T("Security updates are recent", "सुरक्षा अपडेट ताजा छ") else T("Security updates are old", "सुरक्षा अपडेट पुरानो छ"),
            when {
                days == null -> T("This phone does not say when it was last updated.", "यो फोनले अन्तिम अपडेट कहिले भएको हो बताउँदैन।")
                ok -> T("Last one: ${Build.VERSION.SECURITY_PATCH}.", "पछिल्लो: ${Build.VERSION.SECURITY_PATCH}।")
                else -> T("The last one is $months months old. Check for a system update.", "पछिल्लो अपडेट $months महिना पुरानो छ। सिस्टम अपडेट जाँच्नुहोस्।")
            },
            Intent("android.settings.SYSTEM_UPDATE_SETTINGS").takeUnless { ok },
        )
    }

    private fun debugging(context: Context): Finding {
        val ok = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 0
        return Finding(
            "adb", ok,
            if (ok) T("USB debugging is off", "USB डिबगिङ बन्द छ") else T("USB debugging is on", "USB डिबगिङ चालु छ"),
            if (ok) T("A computer cannot control your phone by cable.", "केबलबाट कम्प्युटरले फोन नियन्त्रण गर्न सक्दैन।") else T("Meant for developers. Turn it off if you did not turn it on.", "यो डेभलपरका लागि हो। आफैंले खोल्नुभएको होइन भने बन्द गर्नुहोस्।"),
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).takeUnless { ok },
        )
    }

    private fun installedApps(context: Context): List<PackageInfo> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct()
            .mapNotNull { runCatching { pm.getPackageInfo(it, PackageManager.GET_PERMISSIONS) }.getOrNull() }
            .filter { it.packageName != context.packageName && (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
    }

    private fun PackageInfo.label(context: Context) = applicationInfo?.loadLabel(context.packageManager)?.toString() ?: packageName
    private fun List<PackageInfo>.names(context: Context) = take(4).joinToString(", ") { it.label(context) } + if (size > 4) " +${size - 4}" else ""

    private fun PackageInfo.has(vararg wanted: String) = requestedPermissions.orEmpty().withIndex().any { (i, name) ->
        name in wanted && (requestedPermissionsFlags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
    }

    private fun installer(context: Context, name: String) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.packageManager.getInstallSourceInfo(name).installingPackageName
        else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(name)
    }.getOrNull()

    private fun details(name: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", name, null))

    private fun smsReaders(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { it.packageName != Telephony.Sms.getDefaultSmsPackage(context) && it.has(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS) }
        return Finding(
            "sms", found.isEmpty(),
            if (found.isEmpty()) T("No extra app reads your SMS", "अरू एपले SMS पढ्दैन") else T("Apps that can read your SMS", "तपाईंको SMS पढ्न सक्ने एप"),
            if (found.isEmpty()) T("Your bank codes arrive by SMS, so this matters.", "बैंकका कोड SMS मा आउने भएकाले यो महत्त्वपूर्ण छ।") else T("${found.names(context)}. They can see your bank codes. Take the permission away from any you do not trust.", "${found.names(context)}। यिनले बैंकका कोड देख्न सक्छन्। भरोसा नभएकाको अनुमति हटाउनुहोस्।"),
            found.firstOrNull()?.let { details(it.packageName) },
        )
    }

    private fun remoteApps(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { it.packageName in REMOTE }
        return Finding(
            "remote", found.isEmpty(),
            if (found.isEmpty()) T("No remote-control app", "रिमोट कन्ट्रोल एप छैन") else T("Remote-control app installed", "रिमोट कन्ट्रोल एप राखिएको छ"),
            if (found.isEmpty()) T("Fake support staff ask people to install these.", "नक्कली सहायता कर्मचारीले यस्ता एप राख्न लगाउँछन्।") else T("${found.names(context)}. If a caller told you to install it, remove it now.", "${found.names(context)}। फोन गर्नेले राख्न लगाएको हो भने अहिल्यै हटाउनुहोस्।"),
            found.firstOrNull()?.let { details(it.packageName) },
        )
    }

    private fun accessibility(context: Context): Finding {
        val found = context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { it.resolveInfo?.serviceInfo?.applicationInfo }
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }.distinctBy { it.packageName }
        val names = found.joinToString(", ") { it.loadLabel(context.packageManager) }
        return Finding(
            "access", found.isEmpty(),
            if (found.isEmpty()) T("No app can press buttons for you", "कुनै एपले तपाईंको ठाउँमा थिच्न सक्दैन") else T("Apps that can see and press everything", "सबै देख्न र थिच्न सक्ने एप"),
            if (found.isEmpty()) T("Accessibility access is what banking malware wants most.", "बैंकिङ मालवेयरले सबैभन्दा बढी खोज्ने यही पहुँच हो।") else T("$names. Turn off any you do not use yourself.", "$names। आफैंले नचलाएका बन्द गर्नुहोस्।"),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).takeIf { found.isNotEmpty() },
        )
    }

    private fun sideloaded(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { installer(context, it.packageName) !in STORES }
        return Finding(
            "store", found.isEmpty(),
            if (found.isEmpty()) T("Your apps came from a store", "तपाईंका एप स्टोरबाट आएका हुन्") else T("Apps from outside a store", "स्टोरबाहिरबाट आएका एप"),
            if (found.isEmpty()) T("Files sent by chat or link are how fake apps spread.", "च्याट वा लिंकबाट पठाइएका फाइलबाट नक्कली एप फैलिन्छन्।") else T("${found.names(context)}. Remove any you do not recognise.", "${found.names(context)}। नचिनेका हटाउनुहोस्।"),
            found.firstOrNull()?.let { details(it.packageName) },
        )
    }
}

/**
 * How often a password shows up in known leaks. Only the first 5 characters of its SHA-1 code are sent to
 * haveibeenpwned.com, which answers with every leaked code that starts the same way.
 */
object LeakCheck {
    fun hash(password: String) = MessageDigest.getInstance("SHA-1").digest(password.toByteArray()).joinToString("") { "%02X".format(it) }

    fun count(answer: String, hash: String) =
        answer.lineSequence().find { it.startsWith(hash.drop(5) + ":") }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0

    /** Returns null when the list could not be reached. */
    suspend fun timesLeaked(password: String): Int? = withContext(Dispatchers.IO) {
        val hash = hash(password)
        runCatching {
            val connection = URL("https://api.pwnedpasswords.com/range/${hash.take(5)}").openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Add-Padding", "true") // Hides the size of the answer from anyone watching.
            connection.setRequestProperty("User-Agent", "password-leak-check")
            try {
                count(connection.inputStream.bufferedReader().readText(), hash)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}

/** Reads the words and any QR code in a picture, on the phone. Returns null when the picture cannot be opened. */
suspend fun readPicture(context: Context, picture: Uri): String? = withContext(Dispatchers.IO) {
    val image = runCatching { InputImage.fromFilePath(context, picture) }.getOrNull() ?: return@withContext null
    val words = suspendCancellableCoroutine { next ->
        val reader = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        reader.process(image).addOnCompleteListener { task ->
            next.resume(if (task.isSuccessful) task.result.text else "")
            reader.close()
        }
    }
    val codes = suspendCancellableCoroutine { next ->
        val reader = BarcodeScanning.getClient()
        reader.process(image).addOnCompleteListener { task ->
            next.resume(if (task.isSuccessful) task.result.mapNotNull { it.rawValue } else emptyList())
            reader.close()
        }
    }
    (codes + words).filter { it.isNotBlank() }.joinToString("\n")
}
