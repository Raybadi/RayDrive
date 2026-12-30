package com.drdisagree.teledrive.core.cloud

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeCloudServer(
    private val respond: FakeCloudServer.(HttpExchange, ByteArray) -> Reply
) : AutoCloseable {

    class Reply(val code: Int, val body: String = "", val headers: Map<String, String> = emptyMap())

    class Call(val method: String, val path: String, val query: String, val headers: Map<String, String>, val body: ByteArray)

    val calls = CopyOnWriteArrayList<Call>()

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes()
            calls += Call(
                exchange.requestMethod,
                exchange.requestURI.path,
                exchange.requestURI.query.orEmpty(),
                exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() },
                body
            )
            val reply = respond(exchange, body)
            reply.headers.forEach { (key, value) -> exchange.responseHeaders.add(key, value) }
            val bytes = reply.body.encodeToByteArray()
            exchange.sendResponseHeaders(reply.code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.write(bytes)
            exchange.close()
        }
        start()
    }

    val base: String = "http://127.0.0.1:${server.address.port}"

    override fun close() = server.stop(0)
}
