package com.drdisagree.teledrive.core.network

import com.drdisagree.teledrive.core.telegram.TelegramProxy
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedGateTest {

    private val far = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val gate = SpeedGate()

    @After
    fun close() {
        gate.use(0, 0)
        far.close()
    }

    private fun client(proxy: TelegramProxy, password: String? = proxy.password): Pair<Socket, Int> {
        val socket = Socket(proxy.host, proxy.port).apply { soTimeout = 20_000 }
        val out = socket.getOutputStream()
        val input = DataInputStream(socket.getInputStream())
        out.write(byteArrayOf(5, 1, 2))
        assertEquals(5, input.read())
        assertEquals(2, input.read())
        val name = proxy.username!!.encodeToByteArray()
        val word = password!!.encodeToByteArray()
        out.write(byteArrayOf(1, name.size.toByte()) + name + word.size.toByte() + word)
        input.read()
        if (input.read() != 0) return socket to -1
        out.write(byteArrayOf(5, 1, 0, 1, 127, 0, 0, 1, (far.localPort shr 8).toByte(), far.localPort.toByte()))
        val answer = ByteArray(10).also(input::readFully)
        return socket to answer[1].toInt()
    }

    private fun echo() = thread(isDaemon = true) {
        runCatching {
            far.accept().use { it.getInputStream().copyTo(it.getOutputStream(), 4096) }
        }
    }

    @Test
    fun `what goes through arrives whole and no faster than allowed`() {
        val proxy = gate.use(uploadKb = 200, downloadKb = 0)!!
        echo()
        val (socket, answer) = client(proxy)
        assertEquals(0, answer)
        val sent = Random(1).nextBytes(200 * 1024)
        val began = System.nanoTime()
        thread(isDaemon = true) {
            socket.getOutputStream().write(sent)
            socket.shutdownOutput()
        }
        val got = socket.getInputStream().readBytes()
        val seconds = (System.nanoTime() - began) / 1e9
        assertArrayEquals(sent, got)
        assertTrue("took $seconds s", seconds in 0.8..4.0)
    }

    @Test
    fun `the way back is slowed on its own`() {
        val proxy = gate.use(uploadKb = 0, downloadKb = 100)!!
        thread(isDaemon = true) { far.accept().use { it.getOutputStream().write(ByteArray(100 * 1024)) } }
        val (socket, _) = client(proxy)
        val began = System.nanoTime()
        assertEquals(100 * 1024, socket.getInputStream().readBytes().size)
        assertTrue((System.nanoTime() - began) / 1e9 > 0.8)
    }

    @Test
    fun `another app on the device cannot use it`() {
        val proxy = gate.use(uploadKb = 100, downloadKb = 100)!!
        assertEquals(-1, client(proxy, password = "guess").second)
        Socket(proxy.host, proxy.port).use { socket ->
            socket.getOutputStream().write(byteArrayOf(5, 1, 0))
            assertEquals(5, socket.getInputStream().read())
            assertEquals(0xFF, socket.getInputStream().read())
        }
    }

    @Test
    fun `changing the speed keeps the address and no limit needs no proxy`() {
        val first = gate.use(100, 0)
        assertEquals(first, gate.use(300, 50))
        assertNull(gate.use(0, 0))
    }
}
