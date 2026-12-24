package com.krishna.ai

import com.krishna.ai.live.SimpleWebSocketClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SimpleWebSocketClientTest {

    @Test
    fun computesRfc6455AcceptKeyCorrectly() {
        // RFC 6455 Section 1.3 official test vector
        assertEquals(
            "s3pPLMBiTxaQ9kYGzzhZRbK+xOo=",
            SimpleWebSocketClient.computeAcceptKey("dGhlIHNhbXBsZSBub25jZQ==")
        )
    }

    @Test
    fun connectsHandshakesAndExchangesTextFramesOverLocalSocket() {
        val server = ServerSocket(0)
        val port = server.localPort
        val receivedOnServer = StringBuilder()
        val receivedOnClient = StringBuilder()
        val clientGotMsg = CountDownLatch(1)

        val serverThread = Thread {
            server.accept().use { sock ->
                val ins = sock.getInputStream()
                val reader = BufferedReader(InputStreamReader(ins, Charsets.ISO_8859_1))
                var wsKey = ""
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Sec-WebSocket-Key:", ignoreCase = true)) {
                        wsKey = line.substringAfter(":").trim()
                    }
                }
                val accept = SimpleWebSocketClient.computeAcceptKey(wsKey)
                val resp = "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: $accept\r\n\r\n"
                sock.getOutputStream().write(resp.toByteArray(Charsets.ISO_8859_1))
                sock.getOutputStream().flush()

                // Send unmasked server text frame "hi-live" immediately to client
                val msgBytes = "hi-live".toByteArray(Charsets.UTF_8)
                val frame = ByteArray(2 + msgBytes.size)
                frame[0] = 0x81.toByte()
                frame[1] = msgBytes.size.toByte()
                System.arraycopy(msgBytes, 0, frame, 2, msgBytes.size)
                sock.getOutputStream().write(frame)
                sock.getOutputStream().flush()

                // Keep socket open briefly so client receives and replies
                Thread.sleep(300)
                receivedOnServer.append("ok")
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val client = SimpleWebSocketClient(
            onTextMessage = {
                receivedOnClient.append(it)
                clientGotMsg.countDown()
            }
        )
        try {
            client.connect("ws://127.0.0.1:$port/ws")
            assertTrue(client.isOpen)
            assertTrue(clientGotMsg.await(3, TimeUnit.SECONDS))
            assertEquals("hi-live", receivedOnClient.toString())
            assertTrue(client.sendText("""{"ping":true}"""))
        } finally {
            client.close()
            server.close()
        }
    }
}
