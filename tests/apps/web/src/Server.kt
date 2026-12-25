package id.azzura.test.web

import android.util.Base64
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** The other side: a web server inside the app, so that these checks need nothing else. */
class Server : NanoHTTPD("127.0.0.1", 0) {
    val hits = AtomicInteger()
    private val users = """[{"id":1,"name":"Ani","email":"ani@example.com","created_at":"2026-01-02T03:04:05Z","tags":["a","b"],"address":{"city":"Metro","zip":"34111"}},{"id":2,"name":"Budi \u00e9\u4e2d","email":null,"tags":[]}]"""

    private fun json(s: String, st: Response.Status = Response.Status.OK) = newFixedLengthResponse(st, "application/json; charset=utf-8", s)
    private fun text(s: String) = newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", s)
    override fun useGzipWhenAccepted(r: Response) = r.mimeType == "text/zipped"

    override fun serve(s: IHTTPSession): Response {
        hits.incrementAndGet()
        val files = HashMap<String, String>()
        if (s.method == Method.POST || s.method == Method.PUT) s.parseBody(files)
        val q = s.parms
        return when {
            s.uri == "/users" && s.method == Method.POST -> json(files["postData"]!!.replaceFirst("{", "{\"id\":77,"), Response.Status.CREATED)
            s.uri == "/users" -> json(if (q["page"] == "2") "[]" else users).also { it.addHeader("X-Total", "2") }
            s.uri == "/users/1" && s.method == Method.DELETE -> newFixedLengthResponse(Response.Status.NO_CONTENT, null, "")
            s.uri == "/users/1" && s.method == Method.PUT -> json(File(files["content"]!!).readText())
            s.uri == "/users/1" -> json(users.substring(1, users.indexOf(",{\"id\":2")))
            s.uri.startsWith("/users/") -> json("""{"error":"no such user"}""", Response.Status.NOT_FOUND)
            s.uri == "/form" -> text(s.parameters.toSortedMap().entries.joinToString { "${it.key}=${it.value}" })
            s.uri == "/multipart" -> text("note=${q["note"] ?: File(files["note"]!!).readText()} file=${q["file"]} ${File(files["file"]!!).length()} ${digest(File(files["file"]!!).readBytes())}")
            s.uri == "/headers" -> json(s.headers.toSortedMap().entries.joinToString(",", "{", "}") { "\"${it.key}\":\"${it.value.replace("\"", "'")}\"" })
            s.uri == "/slow" -> { Thread.sleep(q["ms"]!!.toLong()); text("slow") }
            s.uri == "/zipped" -> newFixedLengthResponse(Response.Status.OK, "text/zipped", "zip me ".repeat(1000))
            s.uri == "/chunked" -> newChunkedResponse(Response.Status.OK, "text/plain", ByteArrayInputStream("chunk ".repeat(5000).toByteArray()))
            s.uri == "/big" -> { val n = q["n"]!!.toLong(); newFixedLengthResponse(Response.Status.OK, "application/octet-stream", Pattern(n), n) }
            s.uri == "/redirect" -> newFixedLengthResponse(Response.Status.REDIRECT, "text/plain", "").also { it.addHeader("Location", "/users/1") }
            s.uri == "/login" -> text("in").also { it.addHeader("Set-Cookie", "sid=abc123; Path=/; HttpOnly") }
            s.uri == "/cookies" -> text(s.headers["cookie"] ?: "none")
            s.uri == "/cached" -> text("made ${hits.get()}").also { it.addHeader("Cache-Control", "max-age=60") }
            s.uri == "/tagged" -> if (s.headers["if-none-match"] == "\"v1\"") newFixedLengthResponse(Response.Status.NOT_MODIFIED, null, "") else text("tagged").also { it.addHeader("ETag", "\"v1\""); it.addHeader("Cache-Control", "no-cache") }
            s.uri == "/secret" -> if (s.headers["authorization"] == "Basic " + Base64.encodeToString("me:pw".toByteArray(), Base64.NO_WRAP)) text("let in") else newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "who?").also { it.addHeader("WWW-Authenticate", "Basic realm=\"x\"") }
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "nothing here")
        }
    }
}

fun digest(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).take(6).joinToString("") { "%02x".format(it) }

/** So many bytes, each known from its place. */
class Pattern(private val size: Long) : InputStream() {
    private var at = 0L
    override fun read(): Int = if (at >= size) -1 else byteAt(at++).toInt() and 255
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (at >= size) return -1
        val n = minOf(len.toLong(), size - at).toInt()
        for (i in 0 until n) b[off + i] = byteAt(at + i)
        at += n
        return n
    }
    companion object { fun byteAt(i: Long) = (i * 31 + (i shr 8)).toByte() }
}

/** Says back what it is told, after a WebSocket's greeting. */
class Echo : Thread("echo") {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port get() = server.localPort
    init { isDaemon = true }
    override fun run() { while (true) { val s = server.accept(); Thread({ try { s.use { talk(it) } } catch (e: EOFException) { } }, "echo talk").start() } }

    private fun talk(s: Socket) {
        val from = DataInputStream(s.getInputStream().buffered())
        val to = DataOutputStream(s.getOutputStream().buffered())
        var key = ""
        while (true) { val l = from.readLine() ?: return; if (l.isEmpty()) break; if (l.startsWith("Sec-WebSocket-Key:", true)) key = l.substringAfter(":").trim() }
        val accept = Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()), Base64.NO_WRAP)
        to.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
        to.flush()
        while (true) {
            val first = from.readUnsignedByte()
            val second = from.readUnsignedByte()
            val n = when (val k = second and 127) { 126 -> from.readUnsignedShort(); 127 -> from.readLong().toInt(); else -> k }
            val mask = ByteArray(4).also { from.readFully(it) }
            val b = ByteArray(n).also { from.readFully(it) }
            for (i in b.indices) b[i] = (b[i].toInt() xor mask[i and 3].toInt()).toByte()
            val op = first and 15
            to.writeByte(first and 0xf0 or if (op == 9) 10 else op)
            when { n < 126 -> to.writeByte(n); n < 65536 -> { to.writeByte(126); to.writeShort(n) }; else -> { to.writeByte(127); to.writeLong(n.toLong()) } }
            to.write(b)
            to.flush()
            if (op == 8) return
        }
    }
}
