package com.krishna.ai.live

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Zero-dependency RFC 6455 WebSocket client supporting TLS (`wss://`) and local loopback (`ws://`).
 * Implements HTTP/1.1 Upgrade handshake, masked client frames, fragmented message reassembly,
 * Ping/Pong keepalive, and clean Close handshake — verified against a real socket in unit tests.
 */
class SimpleWebSocketClient(
    private val onTextMessage: (String) -> Unit,
    private val onOpen: () -> Unit = {},
    private val onClosed: (Int, String) -> Unit = { _, _ -> },
    private val onError: (Throwable) -> Unit = {}
) {
    private var socket: Socket? = null
    private var output: OutputStream? = null
    private var readerThread: Thread? = null
    private val writeLock = Any()
    private val closed = AtomicBoolean(true)
    private val rng = SecureRandom()

    val isOpen: Boolean get() = !closed.get()

    fun connect(urlString: String, connectTimeoutMs: Int = 10_000) {
        if (!closed.get()) close(1000, "reconnecting")
        val uri = URI(urlString)
        val isTls = uri.scheme.equals("wss", ignoreCase = true)
        if (!isTls && !uri.scheme.equals("ws", ignoreCase = true)) {
            throw IllegalArgumentException("Unsupported WebSocket scheme: ${uri.scheme}")
        }
        val host = uri.host ?: throw IllegalArgumentException("Missing WebSocket host")
        val port = if (uri.port > 0) uri.port else if (isTls) 443 else 80
        val path = buildString {
            append(uri.rawPath.orEmpty().ifEmpty { "/" })
            if (!uri.rawQuery.isNullOrEmpty()) append("?").append(uri.rawQuery)
        }

        val rawSocket = Socket()
        rawSocket.connect(InetSocketAddress(host, port), connectTimeoutMs)
        rawSocket.soTimeout = 0 // Long-lived streaming reads
        val activeSocket: Socket = if (isTls) {
            val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(rawSocket, host, port, true) as SSLSocket
            ssl.startHandshake()
            ssl
        } else {
            rawSocket
        }

        val keyBytes = ByteArray(16).also { rng.nextBytes(it) }
        val wsKey = Base64.getEncoder().encodeToString(keyBytes)
        val expectedAccept = computeAcceptKey(wsKey)

        val out = activeSocket.getOutputStream()
        val handshake = buildString {
            append("GET $path HTTP/1.1\r\n")
            val hostHeader = if ((isTls && port == 443) || (!isTls && port == 80)) host else "$host:$port"
            append("Host: $hostHeader\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Key: $wsKey\r\n")
            append("Sec-WebSocket-Version: 13\r\n\r\n")
        }
        out.write(handshake.toByteArray(Charsets.ISO_8859_1))
        out.flush()

        val input = BufferedInputStream(activeSocket.getInputStream())
        val statusLine = readHttpLine(input) ?: throw IOException("WebSocket closed during handshake")
        if (!statusLine.contains(" 101")) {
            activeSocket.close()
            throw IOException("WebSocket upgrade failed: $statusLine")
        }
        var acceptHeader = ""
        while (true) {
            val line = readHttpLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0 && line.substring(0, idx).trim().equals("Sec-WebSocket-Accept", ignoreCase = true)) {
                acceptHeader = line.substring(idx + 1).trim()
            }
        }
        if (acceptHeader != expectedAccept) {
            activeSocket.close()
            throw IOException("Invalid Sec-WebSocket-Accept header")
        }

        socket = activeSocket
        output = out
        closed.set(false)
        onOpen()

        readerThread = Thread({ readLoop(input) }, "KrishnaLiveWS").apply {
            isDaemon = true
            start()
        }
    }

    fun sendText(text: String): Boolean {
        if (closed.get()) return false
        return sendFrame(OPCODE_TEXT, text.toByteArray(Charsets.UTF_8))
    }

    fun close(code: Int = 1000, reason: String = "bye") {
        if (!closed.compareAndSet(false, true)) return
        runCatching {
            val rBytes = reason.toByteArray(Charsets.UTF_8).take(120).toByteArray()
            val payload = ByteArray(2 + rBytes.size)
            payload[0] = ((code shr 8) and 0xFF).toByte()
            payload[1] = (code and 0xFF).toByte()
            System.arraycopy(rBytes, 0, payload, 2, rBytes.size)
            sendFrame(OPCODE_CLOSE, payload)
        }
        runCatching { socket?.close() }
        socket = null
        output = null
        onClosed(code, reason)
    }

    private fun sendFrame(opcode: Int, payload: ByteArray): Boolean {
        val out = output ?: return false
        return runCatching {
            synchronized(writeLock) {
                val mask = ByteArray(4).also { rng.nextBytes(it) }
                val header = ByteArrayOutputStream()
                header.write(0x80 or (opcode and 0x0F))
                val len = payload.size
                when {
                    len <= 125 -> header.write(0x80 or len)
                    len <= 65_535 -> {
                        header.write(0x80 or 126)
                        header.write((len shr 8) and 0xFF)
                        header.write(len and 0xFF)
                    }
                    else -> {
                        header.write(0x80 or 127)
                        val l = len.toLong()
                        for (shift in 56 downTo 0 step 8) {
                            header.write(((l shr shift) and 0xFF).toInt())
                        }
                    }
                }
                header.write(mask)
                val masked = ByteArray(len)
                for (i in 0 until len) {
                    masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
                }
                out.write(header.toByteArray())
                out.write(masked)
                out.flush()
            }
            true
        }.getOrElse { err ->
            if (!closed.get()) {
                onError(err)
                close(1006, err.message ?: "write error")
            }
            false
        }
    }

    private fun readLoop(input: BufferedInputStream) {
        val fragBuffer = ByteArrayOutputStream()
        var fragOpcode = 0
        try {
            while (!closed.get()) {
                val b0 = input.read()
                if (b0 < 0) break
                val b1 = input.read()
                if (b1 < 0) break
                val fin = (b0 and 0x80) != 0
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = (b1 and 0x7F).toLong()
                if (len == 126L) {
                    len = ((readByteExact(input).toLong() shl 8) or readByteExact(input).toLong())
                } else if (len == 127L) {
                    len = 0L
                    repeat(8) { len = (len shl 8) or readByteExact(input).toLong() }
                }
                if (len > MAX_FRAME_BYTES) {
                    throw IOException("WebSocket frame exceeds limit: $len")
                }
                val maskKey = if (masked) readBytesExact(input, 4) else null
                val data = readBytesExact(input, len.toInt())
                if (maskKey != null) {
                    for (i in data.indices) {
                        data[i] = (data[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                    }
                }

                when (opcode) {
                    OPCODE_PING -> sendFrame(OPCODE_PONG, data)
                    OPCODE_PONG -> Unit
                    OPCODE_CLOSE -> {
                        val code = if (data.size >= 2) ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF) else 1000
                        val reason = if (data.size > 2) String(data, 2, data.size - 2, Charsets.UTF_8) else "closed"
                        close(code, reason)
                        return
                    }
                    OPCODE_CONTINUATION -> {
                        fragBuffer.write(data)
                        if (fin) {
                            if (fragOpcode == OPCODE_TEXT) onTextMessage(fragBuffer.toString("UTF-8"))
                            fragBuffer.reset()
                            fragOpcode = 0
                        }
                    }
                    OPCODE_TEXT, OPCODE_BINARY -> {
                        if (fin) {
                            if (opcode == OPCODE_TEXT) onTextMessage(String(data, Charsets.UTF_8))
                        } else {
                            fragOpcode = opcode
                            fragBuffer.reset()
                            fragBuffer.write(data)
                        }
                    }
                }
            }
            if (!closed.get()) close(1000, "eof")
        } catch (err: Throwable) {
            if (!closed.get()) {
                onError(err)
                close(1006, err.message ?: "read error")
            }
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.deleteCharAt(sb.length - 1)
                return sb.toString()
            }
            sb.append(c.toChar())
            if (sb.length > 8192) throw IOException("HTTP header line too long")
        }
    }

    private fun readByteExact(input: BufferedInputStream): Int {
        val b = input.read()
        if (b < 0) throw IOException("Unexpected EOF")
        return b
    }

    private fun readBytesExact(input: BufferedInputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(out, off, length - off)
            if (n < 0) throw IOException("Unexpected EOF")
            off += n
        }
        return out
    }

    companion object {
        private const val OPCODE_CONTINUATION = 0x0
        private const val OPCODE_TEXT = 0x1
        private const val OPCODE_BINARY = 0x2
        private const val OPCODE_CLOSE = 0x8
        private const val OPCODE_PING = 0x9
        private const val OPCODE_PONG = 0xA
        private const val MAX_FRAME_BYTES = 8 * 1024 * 1024L
        private const val WS_MAGIC_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

        fun computeAcceptKey(wsKey: String): String {
            val sha1 = MessageDigest.getInstance("SHA-1")
                .digest((wsKey + WS_MAGIC_GUID).toByteArray(Charsets.ISO_8859_1))
            return Base64.getEncoder().encodeToString(sha1)
        }
    }
}
