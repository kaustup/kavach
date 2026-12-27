package com.example.guard

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.provider.Telephony
import android.text.format.Formatter
import android.view.accessibility.AccessibilityManager
import com.example.data.CallKind
import com.example.data.FamilyStore
import com.example.data.KavachDatabase
import com.example.data.Records
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.learn.LearnStore
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// One result of the phone check-up. [fix] opens the phone's settings page where it can be
// changed.
class Finding(
    val id: String, val ok: Boolean, val title: T, val detail: T, val fix: Intent? = null,
    // False when the phone does not say. Then it is shown as "cannot check" and does not count.
    val known: Boolean = true,
    // The page of Kavach where it can be changed.
    val page: String? = null,
    // The apps it is about, by package.
    val apps: List<String> = emptyList(),
) {
    // How much it counts in the score. Zero means good to know, but no risk.
    val weight get() = PhoneCheck.WEIGHTS[id] ?: 0
    val on get() = ok.takeIf { known }
    // Something that should be looked at.
    val bad get() = known && !ok && weight > 0
}

// Looks at the phone itself. Every line comes from what Android reports right now.
object PhoneCheck {
    // What counts how much. The score is the weight of what is fine out of the weight of
    // everything that is known.
    val WEIGHTS = mapOf(
        "lock" to 25, "patch" to 15, "remote" to 15, "access" to 10, "sms" to 10, "store" to 10, "wifi" to 10, "files" to 10, "adb" to 5, "admin" to 5, "install" to 5, "overlay" to 5, "calllog" to 3,
        "g_messages" to 5, "g_screen" to 5, "g_tab" to 3, "g_calls" to 3, "g_files" to 4, "family" to 2,
    )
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
        val all = listOf(
            screenLock(context), patch(), remoteApps(context, apps), smsReaders(context, apps), accessibility(context), sideloaded(context, apps), admins(context),
            allowed(context, apps, "install", Manifest.permission.REQUEST_INSTALL_PACKAGES, "android:request_install_packages"), allowed(context, apps, "overlay", Manifest.permission.SYSTEM_ALERT_WINDOW, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW),
            callReaders(context, apps), files(context), debugging(context), wifi(context),
        ) + guards(context) + facts(context, apps)
        all.sortedBy { if (it.bad) 0 else if (!it.known) 2 else 1 }
    }

    // The guards of Kavach itself. One that is off is a gap in the protection of this phone.
    private fun guards(context: Context): List<Finding> {
        fun guard(id: String, right: Right, name: T, page: String): Finding {
            val on = Access.now(context, right).let { it == Standing.ON || it == Standing.WAKING }
            return Finding(id, on, if (on) T("${name.en} is on", "${name.ne} चालु छ") else T("${name.en} is OFF", "${name.ne} बन्द छ"), if (on) T("Kavach is allowed and working.", "कवचलाई अनुमति छ र चलिरहेको छ।") else T("Permission chainchha. Until then this part protects nothing.", "अनुमति चाहिन्छ। नदिएसम्म यो भागले केही जोगाउँदैन।"), page = page)
        }
        return listOfNotNull(
            guard("g_messages", Right.MESSAGES, T("Message warnings", "सन्देशको चेतावनी"), "messages"),
            guard("g_screen", Right.SCREEN, T("Screen guard", "स्क्रिन रक्षक"), "screen"),
            guard("g_tab", Right.OVERLAY, T("Side tab", "किनारको ट्याब"), "protect"),
            if (CallBlocking.isAvailable(context)) guard("g_calls", Right.CALLS, T("Caller check", "कलर जाँच"), "callers") else null,
            guard("g_files", Right.FILES, T("Download Guard", "डाउनलोड रक्षक"), "files"),
            FamilyStore.get(context).now.members.isNotEmpty().let { Finding("family", it, if (it) T("Family is one tap away", "परिवार एक थिचाइमा") else T("No family number yet", "परिवारको नम्बर छैन"), T("Somebody to ask before you pay.", "पैसा तिर्नुअघि सोध्ने मान्छे।"), page = "family") },
        )
    }

    // Good to know, and never part of the score.
    private suspend fun facts(context: Context, apps: List<PackageInfo>): List<Finding> = buildList {
        val finger = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) @Suppress("DEPRECATION") context.getSystemService(BiometricManager::class.java).canAuthenticate() else null
        }.getOrNull()
        when (finger) {
            0 -> add(Finding("finger", true, T("Fingerprint or face is set", "औँठाछाप वा अनुहार राखिएको छ"), T("Quick to open for you, hard for others.", "तपाईंलाई छिटो, अरूलाई गाह्रो।")))
            11 -> add(Finding("finger", false, T("No fingerprint or face yet", "औँठाछाप वा अनुहार राखेको छैन"), T("It keeps people from watching you type your PIN.", "PIN हालेको अरूले हेर्न पाउँदैनन्।"), Intent(Settings.ACTION_SECURITY_SETTINGS)))
            else -> add(Finding("finger", true, T("Fingerprint or face", "औँठाछाप वा अनुहार"), T("The phone does not say.", "फोनले बताउँदैन।"), known = false))
        }
        runCatching { StatFs(Environment.getDataDirectory().path).let { it.availableBytes to it.totalBytes } }.getOrNull()?.takeIf { it.second > 0 }?.let { (free, all) ->
            val part = (free * 100 / all).toInt()
            val room = Formatter.formatShortFileSize(context, free)
            add(Finding("space", part >= 5, if (part >= 5) T("Enough free space", "खाली ठाउँ पर्याप्त छ") else T("Almost full", "भरिन लाग्यो"), T("$room free. Security updates need some room.", "$room खाली छ। सुरक्षा अपडेटलाई ठाउँ चाहिन्छ।"), Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).takeIf { part < 5 }))
        }
        val health = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) }.getOrNull() ?: 0
        add(when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> Finding("battery", true, T("Battery reports good", "ब्याट्री ठीक छ"), T("As the phone itself reports it.", "फोन आफैंले बताए अनुसार।"))
            BatteryManager.BATTERY_HEALTH_OVERHEAT, BatteryManager.BATTERY_HEALTH_DEAD, BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> Finding("battery", false, T("Battery reports a problem", "ब्याट्रीमा समस्या छ"), T("Stop charging it and show it to a repair shop.", "चार्ज नगर्नुहोस्, मर्मत पसलमा देखाउनुहोस्।"))
            else -> Finding("battery", true, T("Battery health", "ब्याट्रीको अवस्था"), T("The phone does not say.", "फोनले बताउँदैन।"), known = false)
        })
        val vpn = runCatching { context.getSystemService(ConnectivityManager::class.java).let { net -> net.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } }.getOrNull()
        if (vpn == true) add(Finding("vpn", false, T("A VPN is on", "VPN चालु छ"), T("Somebody's server sees where you connect. Fine if you set it up yourself.", "तपाईं कहाँ जोडिनुहुन्छ त्यो सर्भरले देख्छ। आफैंले राखेको भए ठीक छ।"), Intent(Settings.ACTION_VPN_SETTINGS)))
        val readers = apps.filter { it.has(Manifest.permission.READ_CONTACTS) }
        if (readers.isNotEmpty()) add(Finding("contacts", true, T(if (readers.size == 1) "1 app reads your contacts" else "${readers.size} apps read your contacts", "${readers.size.ne} एपले सम्पर्क पढ्छन्"), T("${readers.names(context)}. Chat apps need this, a torch does not.", "${readers.names(context)}। च्याट एपलाई चाहिन्छ, टर्चलाई चाहिँदैन।"), apps = readers.map { it.packageName }))
        val week = System.currentTimeMillis() - 7 * 86_400_000L
        val saved = Records.get(context).now
        val strangers = saved.calls.count { it.time > week && (it.kind == CallKind.UNKNOWN || it.kind == CallKind.FOREIGN || it.kind == CallKind.HIDDEN) }
        if (CallBlocking.isOn(context)) add(Finding("strangers", true, T(if (strangers == 1) "1 unknown call this week" else "$strangers unknown calls this week", "यो हप्ता ${strangers.ne} अपरिचित कल"), T("Counted on this phone by the caller check.", "यही फोनमा गनिएको।"), page = "callers"))
        val scams = KavachDatabase.get(context).dao().checks().first().count { it.time > week && it.verdict == Verdict.DANGER }
        add(Finding("scams", true, T(if (scams == 1) "1 scam caught this week" else "$scams scams caught this week", "यो हप्ता ${scams.ne} ठगी भेटियो"), T("From your history in Kavach.", "कवचको इतिहासबाट।"), page = "check"))
        val done = LearnStore.get(context).now.stars.size
        add(Finding("learn", true, T(if (done == 1) "1 lesson done" else "$done lessons done", "${done.ne} पाठ सकियो"), T("Knowing the tricks protects better than any app.", "चाल थाहा पाउनु कुनै पनि एपभन्दा राम्रो सुरक्षा हो।"), page = "learn"))
    }

    private fun files(context: Context): Finding {
        val risky = FileGuard.risky(context)
        return Finding(
            "files", risky == null || risky == 0,
            when (risky) { null -> T("Risky downloads", "जोखिमपूर्ण डाउनलोड"); 0 -> T("No scam file in downloads", "डाउनलोडमा ठगी फाइल छैन"); 1 -> T("1 scam file is still here", "१ ठगी फाइल अझै यहीँ छ"); else -> T("$risky scam files are still here", "${risky.ne} ठगी फाइल अझै यहीँ छन्") },
            when (risky) { null -> T("Cannot check without file access.", "फाइल अनुमति बिना जाँच्न मिल्दैन।"); 0 -> T("Among the files Kavach has checked.", "कवचले जाँचेका फाइलमध्ये।"); else -> T("Delete it before somebody opens it.", "कसैले खोल्नुअघि मेट्नुहोस्।") },
            known = risky != null, page = "files",
        )
    }

    private fun wifi(context: Context): Finding {
        val safe = Health.wifi(context)
        return Finding(
            "wifi", safe != false,
            when (safe) { true -> T("The Wi-Fi has a password", "वाइफाइमा पासवर्ड छ"); false -> T("The Wi-Fi is open", "वाइफाइ खुला छ"); null -> T("Wi-Fi security", "वाइफाइ सुरक्षा") },
            when (safe) { true -> T("Strangers cannot simply join it.", "अपरिचित सजिलै जोडिन सक्दैन।"); false -> T("Anybody can join. Do not pay over it.", "जो पनि जोडिन सक्छ। यसबाट पैसा नतिर्नुहोस्।"); null -> T("Cannot check. You are not on Wi-Fi, or the phone does not say.", "जाँच्न मिलेन। वाइफाइमा हुनुहुन्न, वा फोनले बताउँदैन।") },
            Intent(Settings.ACTION_WIFI_SETTINGS).takeIf { safe == false }, known = safe != null,
        )
    }

    private fun admins(context: Context): Finding {
        val found = runCatching { context.getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().map { it.packageName }.distinct() }.getOrNull()
        val names = found.orEmpty().filter { name -> name != context.packageName && runCatching { context.packageManager.getApplicationInfo(name, 0).flags and ApplicationInfo.FLAG_SYSTEM == 0 }.getOrDefault(true) }
        val says = names.joinToString(", ") { label(context, it) }
        return Finding(
            "admin", names.isEmpty(),
            if (found == null) T("Device admin apps", "डिभाइस एड्मिन एप") else if (names.isEmpty()) T("No app is device admin", "कुनै एप डिभाइस एड्मिन छैन") else T("Apps that can lock your phone", "फोन लक गर्न सक्ने एप"),
            if (found == null) T("The phone does not say.", "फोनले बताउँदैन।") else if (names.isEmpty()) T("Bad apps use this so they cannot be removed.", "नराम्रा एपले आफू नहटोस् भनेर यो लिन्छन्।") else T("$says. Turn this off first if you want to remove one.", "$says। हटाउनुपरे पहिले यो बन्द गर्नुहोस्।"),
            Intent(Settings.ACTION_SECURITY_SETTINGS).takeIf { names.isNotEmpty() }, known = found != null, apps = names,
        )
    }

    // Apps that really hold one of the special permissions a person gives on a page of its own.
    @Suppress("DEPRECATION")
    private fun allowed(context: Context, apps: List<PackageInfo>, id: String, permission: String, op: String): Finding {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val found = runCatching {
            apps.filter { app -> permission in app.requestedPermissions.orEmpty() && installer(context, app.packageName).let { id != "overlay" || it !in STORES } }.filter { app ->
                val uid = app.applicationInfo!!.uid
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ops.unsafeCheckOpNoThrow(op, uid, app.packageName) else ops.checkOpNoThrow(op, uid, app.packageName)
                mode == AppOpsManager.MODE_ALLOWED
            }
        }.getOrNull()
        val names = found.orEmpty().names(context)
        val none = found != null && found.isEmpty()
        val page = if (id == "install") Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES else Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        return if (id == "install") Finding(
            id, found.isNullOrEmpty(), if (none) T("No app may install others", "कुनै एपले अरू एप राख्न पाउँदैन") else if (found == null) T("Apps allowed to install other apps", "अरू एप राख्न पाउने एप") else T("Apps allowed to install other apps", "अरू एप राख्न पाउने एप"),
            if (none) T("Files from chat and browser cannot install at once.", "च्याट र ब्राउजरका फाइल सिधै इन्स्टल हुँदैनन्।") else if (found == null) T("The phone does not say. Look at the list yourself.", "फोनले बताउँदैन। सूची आफैं हेर्नुहोस्।") else T("$names. Turn it off when you do not need it.", "$names। नचाहिँदा बन्द राख्नुहोस्।"),
            Intent(page).takeUnless { none }, known = found != null, apps = found.orEmpty().map { it.packageName },
        ) else Finding(
            id, found.isNullOrEmpty(), if (none) T("No doubtful app draws over others", "शंकास्पद एप अरूमाथि देखिँदैन") else T("Apps that draw over others", "अरू एपमाथि देखिने एप"),
            if (none) T("Only apps from outside a store are named here.", "यहाँ स्टोरबाहिरका एप मात्र भनिन्छ।") else if (found == null) T("The phone does not say. Look at the list yourself.", "फोनले बताउँदैन। सूची आफैं हेर्नुहोस्।") else T("$names, from outside a store. They can cover your bank app with a false page.", "$names, स्टोरबाहिरबाट। यिनले बैंक एपमाथि नक्कली पेज राख्न सक्छन्।"),
            Intent(page).takeUnless { none }, known = found != null, apps = found.orEmpty().map { it.packageName },
        )
    }

    private fun callReaders(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { it.has(Manifest.permission.READ_CALL_LOG) }
        return Finding(
            "calllog", found.isEmpty(), if (found.isEmpty()) T("No extra app reads your calls", "अरू एपले कल सूची पढ्दैन") else T("Apps that read your calls", "कल सूची पढ्ने एप"),
            if (found.isEmpty()) T("Who you call stays private.", "कसलाई फोन गर्नुहुन्छ गोप्य रहन्छ।") else T("${found.names(context)}. They can see who you talk to.", "${found.names(context)}। तपाईं कोसँग बोल्नुहुन्छ देख्न सक्छन्।"),
            found.firstOrNull()?.let { details(it.packageName) }, apps = found.map { it.packageName },
        )
    }

    fun label(context: Context, name: String) = runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(name, 0)).toString() } }.getOrDefault(name)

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
        val ok = days == null || days <= 180
        val months = (days ?: 0) / 30
        return Finding(
            "patch", ok,
            if (days == null) T("Security updates", "सुरक्षा अपडेट") else if (ok) T("Security updates are recent", "सुरक्षा अपडेट ताजा छ") else T("Security updates are old", "सुरक्षा अपडेट पुरानो छ"),
            when {
                days == null -> T("This phone does not say when it was last updated.", "यो फोनले अन्तिम अपडेट कहिले भएको हो बताउँदैन।")
                ok -> T("Last one: ${Build.VERSION.SECURITY_PATCH}.", "पछिल्लो: ${Build.VERSION.SECURITY_PATCH}।")
                else -> T("The last one is $months months old. Check for a system update.", "पछिल्लो अपडेट $months महिना पुरानो छ। सिस्टम अपडेट जाँच्नुहोस्।")
            },
            Intent("android.settings.SYSTEM_UPDATE_SETTINGS").takeUnless { ok }, known = days != null,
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
        // Every app, because the ones that hide their icon are the most interesting.
        return (runCatching { pm.getInstalledApplications(0).map { it.packageName } }.getOrDefault(emptyList()) + pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }).distinct()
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
            found.firstOrNull()?.let { details(it.packageName) }, apps = found.map { it.packageName },
        )
    }

    private fun remoteApps(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { it.packageName in REMOTE }
        return Finding(
            "remote", found.isEmpty(),
            if (found.isEmpty()) T("No remote-control app", "रिमोट कन्ट्रोल एप छैन") else T("Remote-control app installed", "रिमोट कन्ट्रोल एप राखिएको छ"),
            if (found.isEmpty()) T("Fake support staff ask people to install these.", "नक्कली सहायता कर्मचारीले यस्ता एप राख्न लगाउँछन्।") else T("${found.names(context)}. If a caller told you to install it, remove it now.", "${found.names(context)}। फोन गर्नेले राख्न लगाएको हो भने अहिल्यै हटाउनुहोस्।"),
            found.firstOrNull()?.let { details(it.packageName) }, apps = found.map { it.packageName },
        )
    }

    private fun accessibility(context: Context): Finding {
        val found = context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { it.resolveInfo?.serviceInfo?.applicationInfo }
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != context.packageName }.distinctBy { it.packageName }
        val names = found.joinToString(", ") { it.loadLabel(context.packageManager) }
        return Finding(
            "access", found.isEmpty(),
            if (found.isEmpty()) T("No app can press buttons for you", "कुनै एपले तपाईंको ठाउँमा थिच्न सक्दैन") else T("Apps that can see and press everything", "सबै देख्न र थिच्न सक्ने एप"),
            if (found.isEmpty()) T("Accessibility access is what banking malware wants most.", "बैंकिङ मालवेयरले सबैभन्दा बढी खोज्ने यही पहुँच हो।") else T("$names. Turn off any you do not use yourself.", "$names। आफैंले नचलाएका बन्द गर्नुहोस्।"),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).takeIf { found.isNotEmpty() }, apps = found.map { it.packageName },
        )
    }

    private fun sideloaded(context: Context, apps: List<PackageInfo>): Finding {
        val found = apps.filter { installer(context, it.packageName) !in STORES }
        val hidden = found.filter { context.packageManager.getLaunchIntentForPackage(it.packageName) == null }
        return Finding(
            "store", found.isEmpty(),
            if (found.isEmpty()) T("Your apps came from a store", "तपाईंका एप स्टोरबाट आएका हुन्") else if (hidden.isNotEmpty()) T("Hidden app from outside a store", "स्टोरबाहिरको लुकेको एप") else T("Apps from outside a store", "स्टोरबाहिरबाट आएका एप"),
            if (found.isEmpty()) T("Files sent by chat or link are how fake apps spread.", "च्याट वा लिंकबाट पठाइएका फाइलबाट नक्कली एप फैलिन्छन्।") else (hidden.ifEmpty { found }).names(context).let { if (hidden.isEmpty()) T("$it. Remove any you do not recognise.", "$it। नचिनेका हटाउनुहोस्।") else T("$it. It has no icon, so you would not notice it.", "$it। यसको आइकन छैन, त्यसैले तपाईंले थाहा पाउनुहुन्न।") },
            (hidden + found).firstOrNull()?.let { details(it.packageName) }, apps = (hidden + found).map { it.packageName }.distinct(),
        )
    }
}

// How often a password shows up in known leaks. Only the first 5 characters of its SHA-1 code
// are sent to haveibeenpwned.com, which answers with every leaked code that starts the same
// way.
object LeakCheck {
    fun hash(password: String) = MessageDigest.getInstance("SHA-1").digest(password.toByteArray()).joinToString("") { "%02X".format(it) }

    fun count(answer: String, hash: String) =
        answer.lineSequence().find { it.startsWith(hash.drop(5) + ":") }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0

    // Returns null when the list could not be reached.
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

// Reads a picture that somebody picked or shared, on the phone. It goes through the same
// [ScreenGuardPipeline] as the live screen, so both give the same answer. Returns null when the
// picture cannot be opened.
suspend fun readPicture(context: Context, picture: Uri): String? = withContext(Dispatchers.IO) {
    val image = runCatching { InputImage.fromFilePath(context, picture) }.getOrNull() ?: return@withContext null
    val eyes = PhoneEyes()
    try {
        val seen = eyes.read(image)
        // A QR code that is small, dark or blurred gets a few more tries, larger and with more contrast.
        ScreenGuardPipeline().upload(if (seen.any { it.code }) seen else eyes.hardCodes(context, picture) + seen)
    } finally {
        eyes.close()
    }
}
