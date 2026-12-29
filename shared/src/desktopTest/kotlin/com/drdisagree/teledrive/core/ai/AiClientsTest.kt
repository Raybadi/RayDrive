package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.AiException.Reason
import com.drdisagree.teledrive.core.ai.tools.tool
import com.drdisagree.teledrive.core.ai.tools.Prepared
import com.drdisagree.teledrive.core.ai.tools.ToolOutput
import com.drdisagree.teledrive.core.cloud.FakeCloudServer
import com.drdisagree.teledrive.domain.model.AiProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiClientsTest {

    private val spec = tool("find", "Finds", { text("word", "Word", need = true) }) {
        Prepared(AiAction(AiActionKind.SEARCH)) { ToolOutput("") }
    }.spec

    private fun server(code: Int = 200, answer: String) =
        FakeCloudServer { _, _ -> FakeCloudServer.Reply(code, answer) }

    private fun FakeCloudServer.sent(): JsonObject =
        Json.parseToJsonElement(calls.last().body.decodeToString()).jsonObject

    private fun failure(code: Int, body: String, provider: AiProvider = AiProvider.CUSTOM): Reason = server(code, body).use { server ->
        runBlocking {
            try {
                clientFor(AiAccount(provider, "key", "m", server.base)).models()
                error("no failure")
            } catch (e: AiException) {
                e.reason
            }
        }
    }

    @Test
    fun `an OpenAI answer keeps the call exactly as it was signed`() = runBlocking {
        server(
            answer = """{"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,
                "annotations":[],"tool_calls":[{"id":"c1","type":"function",
                "extra_content":{"google":{"thought_signature":"SIG"}},
                "function":{"name":"find","arguments":"{\"word\":\"struk\"}"}}]}}]}"""
        ).use { server ->
            val client = OpenAiClient(AiAccount(AiProvider.CUSTOM, "secret", "m1", server.base + "/"))

            val answer = client.complete("sys", listOf(AiTurn.User("hi")), listOf(spec))

            assertEquals("find", answer.reply.calls.single().name)
            assertEquals("struk", answer.reply.calls.single().arguments["word"]!!.jsonPrimitive.content)
            assertTrue("SIG" in answer.raw.toString())
            assertFalse("annotations" in answer.raw)
            assertEquals("Bearer secret", server.calls.single().headers["authorization"])
            assertEquals("/chat/completions", server.calls.single().path)

            client.complete(
                "sys",
                listOf(AiTurn.User("hi"), answer, AiTurn.Results(listOf(AiToolResult("c1", "ok", images = listOf(byteArrayOf(1)))))),
                listOf(spec)
            )
            val messages = server.sent()["messages"]!!.jsonArray.map { it.jsonObject }
            assertEquals(listOf("system", "user", "assistant", "tool", "user"), messages.map { it["role"]!!.jsonPrimitive.content })
            assertTrue("SIG" in messages[2].toString())
            assertTrue("data:image/jpeg;base64,AQ==" in messages[4].toString())
        }
    }

    @Test
    fun `a Claude answer returns its thinking and tool results in order`() {
        val client = ClaudeClient(AiAccount(AiProvider.CLAUDE, "k", "m"))
        val raw = Json.parseToJsonElement(
            """{"role":"assistant","content":[{"type":"thinking","thinking":"x","signature":"S"},
                {"type":"tool_use","id":"t1","name":"find","input":{"word":"a"}}]}"""
        ).jsonObject
        val turn = AiTurn.Assistant(AiReply("", emptyList()), raw)

        val body = client.request(
            "sys",
            listOf(AiTurn.User("hi"), turn, AiTurn.Results(listOf(AiToolResult("t1", "no", failed = true)))),
            listOf(spec)
        )

        val messages = body["messages"]!!.jsonArray
        assertEquals(raw, messages[1])
        val result = messages[2].jsonObject["content"]!!.jsonArray.single().jsonObject
        assertEquals("t1", result["tool_use_id"]!!.jsonPrimitive.content)
        assertEquals("true", result["is_error"]!!.jsonPrimitive.content)
        val schema = body["tools"]!!.jsonArray.single().jsonObject["input_schema"]!!.jsonObject
        assertEquals("word", schema["required"]!!.jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun `failures say what the user can do about them`() {
        assertEquals(Reason.KEY_REFUSED, failure(401, """{"error":{"message":"bad key"}}"""))
        assertEquals(Reason.KEY_REFUSED, failure(400, """[{"error":{"message":"API key not valid. Please pass a valid API key."}}]"""))
        assertEquals(Reason.NO_CREDIT, failure(429, """{"error":{"code":"insufficient_quota","message":"x"}}"""))
        assertEquals(Reason.NO_CREDIT, failure(400, """{"error":{"message":"Your credit balance is too low"}}"""))
        assertEquals(Reason.RATE_LIMITED, failure(429, "{}"))
        assertEquals(Reason.NETWORK, failure(529, "{}"))
        assertEquals(Reason.MODEL_MISSING, failure(404, "<html>"))
    }

    @Test
    fun `a key never goes out unprotected`() {
        fun reason(url: String) = runCatching { AiHttp.requireSafe(url) }.exceptionOrNull()?.let { (it as AiException).reason }
        assertEquals(Reason.UNSAFE_ADDRESS, reason("http://api.example.com/v1"))
        assertEquals(Reason.UNSAFE_ADDRESS, reason("http://10.evil.com/v1"))
        assertEquals(Reason.UNSAFE_ADDRESS, reason("http://192.168.1.5.evil.com"))
        assertEquals(Reason.UNSAFE_ADDRESS, reason("nonsense"))
        assertNull(reason("https://api.example.com/v1"))
        assertNull(reason("http://192.168.1.5:11434/v1"))
        assertNull(reason("http://localhost:1234"))
    }

    @Test
    fun `only models that can chat are offered`() = runBlocking {
        server(answer = """{"data":[{"id":"models/gemini-9-pro"},{"id":"models/gemini-embedding-1"},
            {"id":"models/gemini-9-flash"},{"id":"models/gemini-9-flash-image"}]}""").use { server ->
            assertEquals(
                listOf("gemini-9-pro", "gemini-9-flash"),
                clientFor(AiAccount(AiProvider.CUSTOM, "k", "", server.base)).models()
            )
        }
    }
}
