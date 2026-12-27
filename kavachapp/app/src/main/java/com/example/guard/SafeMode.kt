package com.example.guard

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AdList
import com.example.data.BlockedBy
import com.example.data.BlockedSite
import com.example.data.Blocklist
import com.example.data.Decision
import com.example.data.Kind
import com.example.data.Outcome
import com.example.data.Reason
import com.example.data.SafeSites
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.ui.SiteCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.FileDescriptor
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

// What stands between the person and Safe Mode.
enum class Hitch(val label: T) {
    PERMISSION(T("Permission chainchha", "अनुमति चाहिन्छ")),
    OTHER_VPN(T("Arko VPN chha", "अर्को VPN छ")),
    PRIVATE_DNS(T("Private DNS chha", "Private DNS छ")),
    PAUSED(T("Rokeko chha", "रोकिएको छ")),
    FAILED(T("Suru bhayena", "सुरु भएन")),
}

// [on] is only true while Android really sends the questions through Kavach. [seen] is how many
// came through since then.
data class SafeState(val on: Boolean = false, val starting: Boolean = false, val hitch: Hitch? = null, val since: Long = 0, val seen: Int = 0) {
    // Protecting right now, with nothing in the way.
    val shields get() = on && hitch == null
}

// Switches Safe Mode on and off, for the button on Home, the side tab and the quick settings
// alike.
object SafeMode {
    internal val state = MutableStateFlow(SafeState())
    val flow: StateFlow<SafeState> = state.asStateFlow()
    val now get() = state.value
    // When the demo site was last stopped. The test on the Safe Mode page waits for this.
    val proved = MutableStateFlow(0L)

    // The phone's own question whether Kavach may do this, or null when it was answered before.
    fun consent(context: Context): Intent? = runCatching { VpnService.prepare(context) }.getOrNull()

    // Another app has the only place Android has for this.
    fun otherVpn(context: Context): Boolean {
        if (now.on || now.starting) return false
        val net = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        return runCatching { net.allNetworks.any { net.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true } }.getOrDefault(false)
    }

    // Call it after the consent. False when Android still says no.
    fun start(context: Context): Boolean {
        SettingsStore.get(context).update { it.copy(safe = true) }
        if (consent(context) != null) { refused(context); return false }
        state.value = SafeState(starting = true)
        return runCatching { ContextCompat.startForegroundService(context, Intent(context, SafeService::class.java)) }
            .onFailure { state.value = SafeState(hitch = Hitch.FAILED); tell(context) }.isSuccess.also { SiteUpdate.sync(context) }
    }

    // The person said no to the phone's question, or took the permission back.
    fun refused(context: Context) {
        state.value = SafeState(hitch = if (otherVpn(context)) Hitch.OTHER_VPN else Hitch.PERMISSION)
        tell(context)
    }

    fun stop(context: Context) {
        SettingsStore.get(context).update { it.copy(safe = false) }
        state.value = SafeState()
        SafeService.end()
        SiteUpdate.sync(context)
        tell(context)
    }

    // After a restart of the phone, if the person asked for it and Android still allows it.
    fun awake(context: Context) {
        val settings = SettingsStore.get(context).now
        if (!settings.safe || now.on || now.starting) return
        if (settings.safeBoot && consent(context) == null) start(context) else tell(context)
    }

    // Kavach was opened. Who switched Safe Mode on finds it on, unless Android needs an answer
    // first.
    fun resume(context: Context) {
        if (SettingsStore.get(context).now.safe && !now.on && !now.starting && now.hitch != Hitch.FAILED && consent(context) == null && !otherVpn(context)) start(context)
    }

    fun pause(context: Context, on: Boolean) = SafeService.pause(context, on)

    internal fun forget() { state.value = SafeState(); proved.value = 0 }

    // Everybody who shows the state looks again.
    internal fun tell(context: Context) {
        BubbleService.repaint()
        runCatching { TileService.requestListeningState(context, ComponentName(context, SafeTile::class.java)) }
    }

    // Whether Safe Mode would stop [host] now. The message guard asks this about links it
    // reads.
    fun stops(context: Context, host: String): Boolean = now.shields && SafeSites.get(context).decide(host.lowercase()) is Decision.Stop
}

// Answers the questions "where is this site?" on the phone itself. Android sends it nothing
// else: the only address that leads here is the one of the name service, and every page,
// picture and message goes its usual way around Kavach.
class SafeService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(24))
    private val main = Handler(Looper.getMainLooper())
    private val networks = LinkedHashMap<Network, Pair<NetworkCapabilities?, LinkProperties?>>()
    private var tunnel: ParcelFileDescriptor? = null
    private var stopper: FileDescriptor? = null
    private val seen = AtomicInteger()
    private var carded = 0L
    @Volatile private var pausedUntil = 0L
    @Volatile private var servers: List<InetAddress> = emptyList()
    @Volatile private var network: Network? = null
    private val resume = Runnable { pause(false) }
    private val sites by lazy { SafeSites.get(this) }
    private val settings by lazy { SettingsStore.get(this) }

    private val watcher = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = change { networks[network] = caps to networks[network]?.second }
        override fun onLinkPropertiesChanged(network: Network, link: LinkProperties) = change { networks[network] = networks[network]?.first to link }
        override fun onLost(network: Network) = change { networks -= network }
    }

    // Which network is in use now, and who answers questions there.
    private fun change(what: () -> Unit) {
        val hidden = synchronized(networks) {
            what()
            val best = networks.entries.sortedByDescending { (_, about) ->
                val caps = about.first
                fun has(kind: Int) = caps?.hasTransport(kind) == true
                (if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) 10 else 0) + if (has(NetworkCapabilities.TRANSPORT_ETHERNET)) 3 else if (has(NetworkCapabilities.TRANSPORT_WIFI)) 2 else 1
            }.firstOrNull { it.value.second?.dnsServers?.isNotEmpty() == true }
            network = best?.key
            servers = best?.value?.second?.dnsServers.orEmpty().sortedBy { if (it is Inet4Address) 0 else 1 }.take(3)
            // With a named Private DNS the phone asks that server itself, and Kavach sees nothing.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && best?.value?.second?.privateDnsServerName != null
        }
        main.post { hitch(hidden) }
    }

    private var hidden = false
    private fun hitch(privateDns: Boolean) {
        hidden = privateDns
        val hitch = if (privateDns) Hitch.PRIVATE_DNS else if (pausedUntil > System.currentTimeMillis()) Hitch.PAUSED else null
        if (!SafeMode.now.on || SafeMode.now.hitch == hitch) return
        SafeMode.state.value = SafeMode.now.copy(hitch = hitch)
        show()
        SafeMode.tell(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = this
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (runCatching { ServiceCompat.startForeground(this, ID, notification(), type) }.isFailure) { fail(Hitch.FAILED); return START_NOT_STICKY }
        when (intent?.action) {
            OFF -> { SafeMode.stop(this); return START_NOT_STICKY }
            PAUSE -> { pause(pausedUntil == 0L); return START_STICKY }
            // Android itself starts it when somebody chose "always-on" in the phone's settings.
            SERVICE_INTERFACE -> settings.update { it.copy(safe = true) }
        }
        if (!settings.now.safe) { end(); return START_NOT_STICKY }
        if (tunnel == null) open()
        return if (tunnel != null) START_STICKY else START_NOT_STICKY
    }

    private fun open() {
        val made = runCatching {
            Builder().setSession("Kavach Safe Mode").setBlocking(false).setMtu(MTU)
                .addAddress(HERE4, 32).addDnsServer(FILTER4).addRoute(FILTER4, 32)
                .apply { runCatching { addAddress(HERE6, 128); addDnsServer(FILTER6); addRoute(FILTER6, 128) } }
                .allowFamily(OsConstants.AF_INET).allowFamily(OsConstants.AF_INET6)
                .allowBypass()
                .setConfigureIntent(PendingIntent.getActivity(this, 60, MainActivity.open(this, "safe"), PendingIntent.FLAG_IMMUTABLE))
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setMetered(false) }
                .apply { sites.now.around.forEach { runCatching { addDisallowedApplication(it) } } }
                .establish()
        }.getOrNull() ?: return fail(if (SafeMode.otherVpn(this)) Hitch.OTHER_VPN else if (SafeMode.consent(this) != null) Hitch.PERMISSION else Hitch.FAILED)
        tunnel = made
        val pipe = Os.pipe()
        stopper = pipe[1]
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        runCatching { getSystemService(ConnectivityManager::class.java).registerNetworkCallback(request, watcher) }
        seen.set(0)
        SafeMode.state.value = SafeState(on = true, since = System.currentTimeMillis())
        SafeMode.tell(this)
        show()
        scope.launch { Blocklist.load(this@SafeService); AdList.load(this@SafeService); SiteUpdate.soon(this@SafeService) }
        scope.launch { sites.flow.map { it.around }.distinctUntilChanged().collect { around -> if (around != opened) main.post(::reopen) } }
        opened = sites.now.around
        Thread({ read(made, pipe[0]) }, "kavach-dns").start()
    }

    private var opened: Set<String> = emptySet()

    // The list of apps that go around can only be given when the tunnel is made.
    private fun reopen() { if (tunnel != null) { shut(); scope.coroutineContext.cancelChildren(); open() } }

    private fun read(tunnel: ParcelFileDescriptor, stop: FileDescriptor) {
        val fd = tunnel.fileDescriptor
        val packet = ByteArray(MTU)
        val waits = arrayOf(StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }, StructPollfd().apply { this.fd = stop; events = OsConstants.POLLIN.toShort() })
        fun write(bytes: ByteArray) { runCatching { synchronized(tunnel) { Os.write(fd, bytes, 0, bytes.size) } } }
        try {
            while (true) {
                Os.poll(waits, -1) // Sleeps until somebody asks something, so it costs nothing in between.
                if (waits[1].revents.toInt() != 0) break
                if (waits[0].revents.toInt() and OsConstants.POLLIN.inv() != 0) break
                while (true) {
                    val length = runCatching { Os.read(fd, packet, 0, packet.size) }.getOrDefault(0)
                    if (length <= 0) break
                    val question = Dns.question(packet, length)
                    if (question == null) { Dns.refuse(packet, length)?.let(::write); continue }
                    scope.launch { write(question.packet(answer(question))) }
                }
            }
        } catch (_: Exception) {
        }
        runCatching { Os.close(stop) }
        runCatching { tunnel.close() }
    }

    private suspend fun answer(question: Question): ByteArray {
        val count = seen.incrementAndGet()
        if (count < 20 || count % 25 == 0) main.post { if (SafeMode.now.on) SafeMode.state.value = SafeMode.now.copy(seen = seen.get()) }
        if (pausedUntil == 0L) {
            Blocklist.load(this) // Nothing slips through in the first moment.
            if (settings.now.ads) AdList.load(this)
            when (val decision = sites.decide(question.name)) {
                is Decision.Stop -> { stopped(question, decision); return question.nothing(3) }
                is Decision.Ad -> { AdList.stopped(this, decision.domain); return question.nothing(3) }
                is Decision.Doubt -> doubt(question, decision.reason)
                Decision.Pass -> Unit
            }
        }
        return Upstream.ask(question.payload, servers, settings.now.safeDns, ::free) ?: question.nothing(2)
    }

    // The question itself has to leave through the real network.
    private fun free(socket: Any) {
        when (socket) { is DatagramSocket -> { protect(socket); runCatching { network?.bindSocket(socket) } }; is Socket -> { protect(socket); runCatching { network?.bindSocket(socket) } } }
    }

    private fun asker(question: Question): String? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) null else runCatching {
        val uid = getSystemService(ConnectivityManager::class.java).getConnectionOwnerUid(OsConstants.IPPROTO_UDP, question.asker, question.asked)
        if (uid < Process.FIRST_APPLICATION_UID) null else packageManager.getPackagesForUid(uid)?.firstOrNull()
    }.getOrNull()

    private fun stopped(question: Question, stop: Decision.Stop) {
        if (stop.by == BlockedBy.DEMO) SafeMode.proved.value = System.currentTimeMillis()
        val app = asker(question)
        val site = BlockedSite(System.currentTimeMillis(), question.name, stop.domain, stop.by, stop.sources.map { it.title }, app?.let { PhoneCheck.label(this, it) })
        if (!sites.stopped(site)) return
        Trace.note(Link.ENGINE, true, "site stopped, ${stop.by}")
        main.post { show(); tell(site, app) }
    }

    // The side tab turns red and says so. When many come at once only the first gets a card.
    private fun tell(site: BlockedSite, app: String?) {
        // The site is blocked and counted in any case. A card only comes when somebody opened it, not when an app asks behind their back.
        if (site.by != BlockedBy.DEMO && !opened(app, sure = true)) return
        val now = System.currentTimeMillis()
        if (now - carded < 8_000) return
        val found = siteFound(site)
        if (BubbleService.alarm(this, found) != Quiet.Say.POP) return
        carded = now
        val lang = settings.now.lang
        val shown = Settings.canDrawOverlays(this) && Cards.show(this, call = false) { window -> SiteCard(site, siteActions(this, site) { BubbleService.seen(); window.remove() }.let { does -> SiteActions(does.family, does.open, { Quiet.snooze(this, found); does.close() }, window::rest) }.also { window.onSwipe = it.close }) }
        if (!shown) Alerts.show(this, 61, T("Site block: ${site.domain}", "साइट ब्लक: ${site.domain}")[lang], T("Scam site stopped.", "ठगी साइट रोकियो।")[lang], MainActivity.open(this, "site/${site.time}"))
    }

    // Whether a person opened the page, as far as the phone can say. Apps ask for dozens of
    // addresses in the background. When Android does not say who asked, the app in front
    // decides, and when nobody knows that either, [sure] does.
    private fun opened(app: String?, sure: Boolean): Boolean {
        val front = ScreenGuard.front()
        if (Quiet.home || front != null && Quiet.isSystem(this, front)) return false
        return (app ?: front)?.let { it in Places.PAGES || it in MessageGuard.CHAT_APPS } ?: sure
    }

    // Not on a list, so it opens. The tab only says something when the page was opened by a
    // person and two things are wrong with its address.
    private fun doubt(question: Question, reason: Reason) {
        val host = question.name
        val app = asker(question)
        main.post {
            if (!opened(app, sure = false)) return@post
            val outcome = com.example.data.Scanner.scan("https://$host").let { all -> all.copy(verdict = Verdict.CAREFUL, score = minOf(all.score, 69), reasons = listOf(reason) + all.reasons.filter { it.title != reason.title }) }
            BubbleService.alarm(this, Newest("https://$host", "Safe Mode", verdict = Verdict.CAREFUL, seen = Route.SITE, outcome = outcome))
        }
    }

    private fun pause(on: Boolean) {
        main.removeCallbacks(resume)
        pausedUntil = if (on) System.currentTimeMillis() + PAUSED else 0
        if (on) main.postDelayed(resume, PAUSED)
        hitch(hidden)
    }

    // Another app took the place, or the person ended it in the phone's settings.
    override fun onRevoke() {
        shut()
        main.postDelayed({ SafeMode.refused(this); end() }, 300)
    }

    private fun fail(why: Hitch) {
        end()
        SafeMode.state.value = SafeState(hitch = why)
        SafeMode.tell(this)
    }

    private fun shut() {
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(watcher) }
        synchronized(networks) { networks.clear() }
        stopper?.let { runCatching { Os.close(it) } } // The reader wakes up, sees the end and closes the tunnel.
        stopper = null
        tunnel = null
    }

    private fun end() {
        shut()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        shut()
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        if (running === this) running = null
        // Android stopped it. Nobody may go on believing that it still protects.
        if (SafeMode.now.on || SafeMode.now.starting) { SafeMode.state.value = SafeState(); SafeMode.tell(this) }
        super.onDestroy()
    }

    private fun show() { runCatching { getSystemService(NotificationManager::class.java).notify(ID, notification()) } }

    private fun notification(): Notification {
        val lang = settings.now.lang
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Safe Mode", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        fun act(name: String, code: Int) = PendingIntent.getService(this, code, Intent(this, SafeService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)
        val hitch = SafeMode.now.hitch
        val today = sites.now.today
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_shield).setOngoing(true).setSilent(true)
            .setContentTitle((if (hitch == null) T("Safe Mode ON", "Safe Mode चालु") else T("Safe Mode: ${hitch.label.en}", "Safe Mode: ${hitch.label.ne}"))[lang])
            .setContentText((if (today == 1) T("1 scam site blocked today", "आज १ ठगी साइट रोकियो") else T("$today scam sites blocked today", "आज ${today.ne} ठगी साइट रोकिए"))[lang])
            .setContentIntent(PendingIntent.getActivity(this, 63, MainActivity.open(this, "safe"), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, (if (pausedUntil > 0) T("Start again", "फेरि चलाउने") else T("Pause 10 min", "१० मिनेट रोक्ने"))[lang], act(PAUSE, 64))
            .addAction(0, T("OFF", "बन्द")[lang], act(OFF, 65)).build()
    }

    companion object {
        private const val ID = 60
        private const val CHANNEL = "safe"
        private const val OFF = "com.example.SAFE_OFF"
        private const val PAUSE = "com.example.SAFE_PAUSE"
        private const val PAUSED = 10 * 60_000L
        private const val MTU = 16_384 // Long answers fit into one packet. It never leaves the phone.
        private const val HERE4 = "10.111.77.1"
        private const val FILTER4 = "10.111.77.2"
        private const val HERE6 = "fd6b:6176:6163:6800::1"
        private const val FILTER6 = "fd6b:6176:6163:6800::2"
        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var running: SafeService? = null

        internal fun end() { running?.let { it.main.post { it.end() } } }
        internal fun pause(context: Context, on: Boolean) { running?.let { it.main.post { it.pause(on) } } }
    }
}

// What the side tab shows for a stopped site.
internal fun siteFound(site: BlockedSite) = Newest(
    site.domain, "Safe Mode", verdict = Verdict.DANGER, seen = Route.SITE, page = "site/${site.time}", test = site.by == BlockedBy.DEMO,
    outcome = Outcome(
        Kind.LINK, Verdict.DANGER, T("Site block", "साइट ब्लक"),
        listOfNotNull(SafeSites.fake(site.host)?.first, site.by.label).map { Reason(50, it, it) }, listOf(T("The site was not opened.", "साइट खुलेन।")), score = 100,
    ),
)

// What the buttons of the card lead to.
class SiteActions(val family: () -> Unit = {}, val open: () -> Unit = {}, val close: () -> Unit = {}, /** Nobody touched the card. */ val rest: () -> Unit = {})

internal fun siteActions(context: Context, site: BlockedSite, close: () -> Unit): SiteActions {
    fun go(page: String) { runCatching { context.startActivity(MainActivity.open(context, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; close() }
    return SiteActions(
        family = { val person = com.example.data.FamilyStore.get(context).now.primary; if (person == null || !dialFrom(context, person.number)) go("family/add") else close() },
        open = { go(if (site.sources.isEmpty() && site.by == BlockedBy.LIST) "safe" else "site/${site.time}") }, close = close,
    )
}

// Asks somebody who knows where a site is.
object Upstream {
    private const val WAIT = 2_500
    internal var secure = "https://1.1.1.1/dns-query" // By number, because its name would have to be looked up first.

    // Asks the servers of the network one after the other, or with [encrypted] Cloudflare over
    // HTTPS first. [free] keeps the question from coming back to Kavach. Null when nobody
    // answers.
    fun ask(question: ByteArray, servers: List<InetAddress>, encrypted: Boolean, free: (Any) -> Unit = {}, port: Int = 53): ByteArray? {
        if (encrypted) runCatching { overHttps(question) }.getOrNull()?.takeIf { fits(question, it) }?.let { return it }
        repeat(2) { servers.forEach { server -> runCatching { overUdp(question, server, port, free) }.getOrNull()?.let { return if (Dns.isCut(it)) runCatching { overTcp(question, server, port, free) }.getOrNull() ?: it else it } } }
        return null
    }

    // Same number and same name, so nobody else's answer is passed on.
    private fun fits(question: ByteArray, answer: ByteArray) = answer.size >= 12 && answer[0] == question[0] && answer[1] == question[1] && answer[2] < 0 && (Dns.name(question)?.first == nameOf(answer))
    private fun nameOf(answer: ByteArray) = Dns.name(answer.copyOf().also { it[2] = (it[2].toInt() and 7).toByte() })?.first

    private fun overUdp(question: ByteArray, server: InetAddress, port: Int, free: (Any) -> Unit): ByteArray? = DatagramSocket().use { socket ->
        free(socket)
        socket.soTimeout = WAIT
        socket.connect(server, port)
        socket.send(DatagramPacket(question, question.size))
        val room = DatagramPacket(ByteArray(8192), 8192)
        repeat(3) { socket.receive(room); room.data.copyOf(room.length).let { if (fits(question, it)) return it } }
        null
    }

    private fun overTcp(question: ByteArray, server: InetAddress, port: Int, free: (Any) -> Unit): ByteArray? = Socket().use { socket ->
        socket.bind(null) // It has no number yet that Android could let through.
        free(socket)
        socket.soTimeout = WAIT
        socket.connect(InetSocketAddress(server, port), WAIT)
        socket.getOutputStream().write(byteArrayOf((question.size shr 8).toByte(), question.size.toByte()) + question)
        val from = DataInputStream(socket.getInputStream())
        ByteArray(from.readUnsignedShort()).also(from::readFully).takeIf { fits(question, it) }
    }

    private fun overHttps(question: ByteArray): ByteArray? {
        val call = URL(secure).openConnection() as HttpURLConnection
        call.requestMethod = "POST"
        call.connectTimeout = WAIT
        call.readTimeout = WAIT
        call.doOutput = true
        call.setRequestProperty("Content-Type", "application/dns-message")
        call.setRequestProperty("Accept", "application/dns-message")
        call.setRequestProperty("User-Agent", "dns") // Otherwise the kind of phone would be told.
        call.setFixedLengthStreamingMode(question.size)
        call.outputStream.use { it.write(question) }
        return if (call.responseCode == 200) call.inputStream.use { it.readBytes() } else null
    }
}

// Fetches newer lists: once a day over Wi-Fi while Safe Mode is on, and whenever somebody taps
// "Update".
class SiteUpdate : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(job: JobParameters): Boolean {
        scope.launch { val good = runCatching { Blocklist.refresh(this@SiteUpdate) and (!SettingsStore.get(this@SiteUpdate).now.ads || AdList.refresh(this@SiteUpdate)) }.getOrDefault(false); jobFinished(job, !good) }
        return true
    }

    override fun onStopJob(job: JobParameters): Boolean { scope.coroutineContext.cancelChildren(); return true }

    companion object {
        private const val DAILY = 11
        private const val SOON = 12
        private const val DAY = 86_400_000L

        fun sync(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            val settings = SettingsStore.get(context).now
            if (!settings.safe || !settings.safeUpdate) { jobs.cancel(DAILY); jobs.cancel(SOON); return }
            if (jobs.getPendingJob(DAILY) == null) jobs.schedule(job(context, DAILY).setPeriodic(DAY).setPersisted(true).build())
        }

        // Right after Safe Mode was switched on, if the list is older than a day.
        fun soon(context: Context) {
            val settings = SettingsStore.get(context).now
            val since = if (settings.ads) minOf(Blocklist.now.checked, AdList.now.checked) else Blocklist.now.checked
            if (settings.safeUpdate && System.currentTimeMillis() - since > DAY) context.getSystemService(JobScheduler::class.java).schedule(job(context, SOON).build())
        }

        private fun job(context: Context, id: Int) = JobInfo.Builder(id, ComponentName(context, SiteUpdate::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
    }
}

// Safe Mode in the quick settings, with the same state as everywhere else.
class SafeTile : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        val now = SafeMode.now
        tile.state = if (now.shields) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Safe Mode"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = if (now.shields) "ON" else now.hitch?.label?.get(SettingsStore.get(this).now.lang) ?: "OFF"
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (SafeMode.now.on) SafeMode.stop(this)
        else if (SafeMode.consent(this) == null && !SafeMode.otherVpn(this)) SafeMode.start(this)
        else {
            val intent = MainActivity.open(this, "safe/on").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(this, 66, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
        onStartListening()
    }
}

// A link in a message that Safe Mode already stops makes the message red as well.
internal fun siteCheck(context: Context, text: String, outcome: Outcome): Outcome {
    if (!SafeMode.now.shields) return outcome
    val host = com.example.data.Scanner.hosts(text).firstOrNull { SafeMode.stops(context, it) } ?: return outcome
    val reason = Reason(70, T("Site block chha", "साइट ब्लक छ"), T("$host is on the list of scam sites, so Safe Mode does not open it.", "$host ठगी साइटको सूचीमा छ, त्यसैले Safe Mode ले खोल्दैन।"))
    return outcome.copy(verdict = Verdict.DANGER, score = maxOf(outcome.score, 90), headline = if (outcome.verdict == Verdict.DANGER) outcome.headline else reason.title, reasons = listOf(reason) + outcome.reasons)
}
