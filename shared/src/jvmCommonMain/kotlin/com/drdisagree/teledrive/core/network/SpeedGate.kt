package com.drdisagree.teledrive.core.network

import com.drdisagree.teledrive.core.telegram.TelegramProxy
import com.drdisagree.teledrive.core.telegram.TelegramProxyType
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Telegram's library cannot be told to go slower, but it can be told to use a proxy. This is one
 * that only this app can use: it listens on the device itself, asks for a password made up for this
 * run, and passes the still encrypted traffic on at the wanted speed.
 */
class SpeedGate(private val connect: (host: String, port: Int) -> Socket = ::dial) {

    private val up = SpeedLimiter()
    private val down = SpeedLimiter()
    private val user = secret()
    private val password = secret()
    private val open = ConcurrentHashMap.newKeySet<Socket>()
    private var server: ServerSocket? = null

    /** What to connect through, or null when nothing is limited. Limits also change under way. */
    @Synchronized
    fun use(uploadKb: Int, downloadKb: Int): TelegramProxy? {
        up.rate = uploadKb.coerceAtLeast(0) * KB
        down.rate = downloadKb.coerceAtLeast(0) * KB
        if (uploadKb <= 0 && downloadKb <= 0) {
            // Connections that are still under way finish at full speed.
            server?.runCatching { close() }
            server = null
            return null
        }
        val listening = server ?: listen().also { server = it }
        return TelegramProxy(TelegramProxyType.SOCKS5, HOST, listening.localPort, user, password)
    }

    private fun listen(): ServerSocket {
        val socket = ServerSocket(0, BACKLOG, InetAddress.getByName(HOST))
        thread(isDaemon = true, name = "speed-gate") {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: continue
                if (open.size >= MAX_SOCKETS) client.close() else thread(isDaemon = true, name = "speed-gate-client") { serve(client) }
            }
        }
        return socket
    }

    private fun serve(client: Socket) {
        open += client
        var target: Socket? = null
        try {
            client.soTimeout = GREETING_MS
            val input = DataInputStream(client.getInputStream())
            val output = client.getOutputStream()
            if (!greet(input, output)) return
            val (host, port) = destination(input, output) ?: return
            target = runCatching { connect(host, port) }.getOrNull()
            if (target == null) {
                output.write(reply(HOST_UNREACHABLE))
                return
            }
            open += target
            output.write(reply(OK))
            client.soTimeout = 0
            client.tcpNoDelay = true
            target.tcpNoDelay = true
            val far = target
            val back = thread(isDaemon = true, name = "speed-gate-down") { pour(far, client, down) }
            pour(client, far, up)
            back.join()
        } catch (_: IOException) {
        } finally {
            listOfNotNull(client, target).forEach {
                open -= it
                runCatching { it.close() }
            }
        }
    }

    private fun greet(input: DataInputStream, output: OutputStream): Boolean {
        if (input.read() != VERSION) return false
        val methods = ByteArray(input.readUnsignedByte()).also(input::readFully)
        if (BY_PASSWORD !in methods) {
            output.write(byteArrayOf(VERSION.toByte(), 0xFF.toByte()))
            return false
        }
        output.write(byteArrayOf(VERSION.toByte(), BY_PASSWORD))
        input.readUnsignedByte()
        val name = ByteArray(input.readUnsignedByte()).also(input::readFully)
        val word = ByteArray(input.readUnsignedByte()).also(input::readFully)
        val known = MessageDigest.isEqual(name, user.encodeToByteArray()) and
                MessageDigest.isEqual(word, password.encodeToByteArray())
        output.write(byteArrayOf(1, if (known) 0 else 1))
        return known
    }

    private fun destination(input: DataInputStream, output: OutputStream): Pair<String, Int>? {
        input.readUnsignedByte()
        val command = input.readUnsignedByte()
        input.readUnsignedByte()
        val host = when (input.readUnsignedByte()) {
            IPV4 -> InetAddress.getByAddress(ByteArray(4).also(input::readFully)).hostAddress
            IPV6 -> InetAddress.getByAddress(ByteArray(16).also(input::readFully)).hostAddress
            NAME -> ByteArray(input.readUnsignedByte()).also(input::readFully).decodeToString()
            else -> null
        }
        val port = input.readUnsignedShort()
        if (command != CONNECT || host == null) {
            output.write(reply(NOT_SUPPORTED))
            return null
        }
        return host to port
    }

    private fun pour(from: Socket, to: Socket, limiter: SpeedLimiter) {
        val buffer = ByteArray(BUFFER)
        try {
            val input = from.getInputStream()
            val output = to.getOutputStream()
            while (true) {
                val read = input.read(buffer, 0, limiter.chunk(buffer.size))
                if (read < 0) break
                limiter.take(read)
                output.write(buffer, 0, read)
            }
            to.shutdownOutput()
        } catch (_: IOException) {
            // One broken direction ends the other too.
            runCatching { from.close() }
            runCatching { to.close() }
        }
    }

    private fun reply(code: Int) = byteArrayOf(VERSION.toByte(), code.toByte(), 0, IPV4.toByte(), 0, 0, 0, 0, 0, 0)

    private companion object {
        const val HOST = "127.0.0.1"
        const val KB = 1024L
        const val BACKLOG = 50
        const val MAX_SOCKETS = 200
        const val GREETING_MS = 10_000
        const val CONNECT_MS = 15_000
        const val BUFFER = 16 * 1024
        const val VERSION = 5
        const val BY_PASSWORD: Byte = 2
        const val CONNECT = 1
        const val IPV4 = 1
        const val NAME = 3
        const val IPV6 = 4
        const val OK = 0
        const val HOST_UNREACHABLE = 4
        const val NOT_SUPPORTED = 7

        fun dial(host: String, port: Int): Socket =
            Socket().apply { connect(InetSocketAddress(host, port), CONNECT_MS) }

        fun secret(): String = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
