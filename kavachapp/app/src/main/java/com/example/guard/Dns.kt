package com.example.guard

import java.net.InetAddress

// One question an app asked: where is [name]? [payload] is the DNS message, the rest says where
// the answer has to go.
class Question(val name: String, val type: Int, val payload: ByteArray, private val end: Int, private val from: ByteArray, private val to: ByteArray, private val fromPort: Int, private val toPort: Int) {
    // The packet that brings [answer] back to the app.
    fun packet(answer: ByteArray): ByteArray {
        val udp = ByteArray(8 + answer.size)
        udp.put(0, toPort); udp.put(2, fromPort); udp.put(4, udp.size)
        answer.copyInto(udp, 8)
        udp.put(6, Dns.sum(udp, Dns.pseudo(to, from, Dns.UDP, udp.size)).let { if (it == 0) 0xFFFF else it })
        return Dns.wrap(to, from, Dns.UDP, udp)
    }

    // An answer without an address. 3 means "there is no such site", 2 "it did not work, ask
    // again".
    fun nothing(why: Int): ByteArray {
        val out = payload.copyOf(end)
        out[2] = (payload[2].toInt() and 0x79 or 0x80).toByte()
        out[3] = (0x80 or why).toByte()
        out.put(4, 1); out.put(6, 0); out.put(8, 0); out.put(10, 0)
        return out
    }

    // What the system needs to find out which app asked.
    val asker get() = java.net.InetSocketAddress(InetAddress.getByAddress(from), fromPort)
    val asked get() = java.net.InetSocketAddress(InetAddress.getByAddress(to), toPort)
}

private fun ByteArray.put(at: Int, value: Int) { this[at] = (value shr 8).toByte(); this[at + 1] = value.toByte() }
private fun ByteArray.two(at: Int) = (this[at].toInt() and 255 shl 8) or (this[at + 1].toInt() and 255)
private fun ByteArray.four(at: Int) = (two(at).toLong() shl 16) or two(at + 2).toLong()

// Reads and writes the few kinds of packets Safe Mode sees. Only questions about names come
// through here, never what a page holds.
object Dns {
    const val UDP = 17
    const val TCP = 6

    // The DNS question in [packet], or null when it is something else.
    fun question(packet: ByteArray, length: Int = packet.size): Question? = runCatching {
        val (protocol, start, from, to) = open(packet, length) ?: return null
        if (protocol != UDP || start + 20 > length || packet.two(start + 2) != 53) return null
        val end = minOf(length, start + packet.two(start + 4))
        val payload = packet.copyOfRange(start + 8, end)
        val (name, after) = name(payload) ?: return null
        Question(name, payload.two(after - 4), payload, after, from, to, packet.two(start), 53)
    }.getOrNull()

    // The name asked for in a DNS message and where the question ends.
    internal fun name(message: ByteArray): Pair<String, Int>? {
        if (message.size < 17 || message[2].toInt() and 0xF8 != 0 || message.two(4) != 1) return null
        val name = StringBuilder()
        var at = 12
        while (true) {
            val long = message[at].toInt() and 255
            if (long == 0) break
            if (long > 63 || at + 1 + long >= message.size || name.length > 253) return null
            if (name.isNotEmpty()) name.append('.')
            for (i in at + 1..at + long) name.append((message[i].toInt() and 255).toChar().lowercaseChar())
            at += 1 + long
        }
        return if (at + 5 > message.size) null else name.toString() to at + 5
    }

    // Somebody wants to talk TCP to the address of the filter. It only understands short
    // questions, so it says no at once instead of letting them wait. That also makes
    // "automatic" Private DNS fall back to questions it can see.
    fun refuse(packet: ByteArray, length: Int = packet.size): ByteArray? = runCatching {
        val (protocol, start, from, to) = open(packet, length) ?: return null
        if (protocol != TCP || packet[start + 13].toInt() and 4 != 0) return null
        val flags = packet[start + 13].toInt()
        val carried = length - start - (packet[start + 12].toInt() and 0xF0 shr 2)
        val tcp = ByteArray(20)
        tcp.put(0, packet.two(start + 2)); tcp.put(2, packet.two(start))
        if (flags and 16 != 0) packet.copyInto(tcp, 4, start + 8, start + 12)
        val seen = packet.four(start + 4) + carried + (flags and 1) + (flags shr 1 and 1)
        tcp.put(8, (seen shr 16).toInt()); tcp.put(10, seen.toInt())
        tcp[12] = 0x50; tcp[13] = 0x14
        tcp.put(16, sum(tcp, pseudo(to, from, TCP, 20)))
        wrap(to, from, TCP, tcp)
    }.getOrNull()

    private class Opened(val protocol: Int, val start: Int, val from: ByteArray, val to: ByteArray) {
        operator fun component1() = protocol
        operator fun component2() = start
        operator fun component3() = from
        operator fun component4() = to
    }

    private fun open(packet: ByteArray, length: Int): Opened? {
        if (length < 28) return null
        return when (packet[0].toInt() and 255 shr 4) {
            4 -> if (packet.two(6) and 0x3FFF != 0) null else Opened(packet[9].toInt() and 255, (packet[0].toInt() and 15) * 4, packet.copyOfRange(12, 16), packet.copyOfRange(16, 20))
            6 -> if (length < 48) null else Opened(packet[6].toInt() and 255, 40, packet.copyOfRange(8, 24), packet.copyOfRange(24, 40))
            else -> null
        }
    }

    internal fun wrap(from: ByteArray, to: ByteArray, protocol: Int, body: ByteArray): ByteArray = if (from.size == 4) {
        val ip = ByteArray(20)
        ip[0] = 0x45; ip.put(2, 20 + body.size); ip.put(6, 0x4000); ip[8] = 64; ip[9] = protocol.toByte()
        from.copyInto(ip, 12); to.copyInto(ip, 16)
        ip.put(10, sum(ip, 0))
        ip + body
    } else {
        val ip = ByteArray(40)
        ip[0] = 0x60; ip.put(4, body.size); ip[6] = protocol.toByte(); ip[7] = 64
        from.copyInto(ip, 8); to.copyInto(ip, 24)
        ip + body
    }

    internal fun pseudo(from: ByteArray, to: ByteArray, protocol: Int, size: Int) = add(from, add(to, (protocol + size).toLong()))

    private fun add(bytes: ByteArray, start: Long): Long {
        var all = start
        for (i in 0 until bytes.size - 1 step 2) all += bytes.two(i)
        if (bytes.size % 2 == 1) all += bytes.last().toInt() and 255 shl 8
        return all
    }

    internal fun sum(bytes: ByteArray, start: Long): Int {
        var all = add(bytes, start)
        while (all shr 16 != 0L) all = (all and 0xFFFF) + (all shr 16)
        return (all.inv() and 0xFFFF).toInt()
    }

    // The answer was too long for one packet.
    fun isCut(answer: ByteArray) = answer.size > 2 && answer[2].toInt() and 2 != 0
}
