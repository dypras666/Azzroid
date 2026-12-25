package id.azzura.test.web

import android.app.Activity
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.buffer
import okio.sink
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import retrofit2.http.Headers
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class Address(val city: String, val zip: String)
data class User(val id: Int, val name: String, val email: String? = null, @SerializedName("created_at") val created: String? = null, val tags: List<String> = emptyList(), val address: Address? = null)

interface Api {
    @GET("users") suspend fun users(@Query("page") page: Int, @Query("sort") sort: String? = null): List<User>
    @GET("users/{id}") suspend fun user(@Path("id") id: Int): User
    @GET("users/{id}") fun later(@Path("id") id: Int): retrofit2.Call<User>
    @GET("users/{id}") suspend fun whole(@Path("id") id: Int): retrofit2.Response<User>
    @POST("users") suspend fun create(@Body u: User): User
    @PUT("users/{id}") suspend fun change(@Path("id") id: Int, @Body u: User): User
    @DELETE("users/{id}") suspend fun delete(@Path("id") id: Int): retrofit2.Response<Unit>
    @FormUrlEncoded @POST("form") suspend fun form(@Field("a") a: String, @Field("b") b: List<String>): ResponseBody
    @Multipart @POST("multipart") suspend fun upload(@Part("note") note: RequestBody, @Part file: MultipartBody.Part): ResponseBody
    @Headers("X-Fixed: 1") @GET("headers") suspend fun headers(@Header("X-Own") own: String, @HeaderMap more: Map<String, String>): Map<String, String>
    @Streaming @GET suspend fun any(@Url url: String): ResponseBody
}

/** What apps use to talk to a server: OkHttp, Retrofit, Gson, coroutines, WebSockets. The server is in the app. */
class MainActivity : Activity() {
    private val wrong = StringBuilder()
    private var count = 0
    private var ticks = 0
    private lateinit var view: TextView
    private val scope = MainScope()

    @Synchronized private fun eq(what: String, want: Any?, got: Any?) { count++; if (want != got) { wrong.append("$what: wanted $want, got $got\n"); Log.w("web", "$what: wanted $want, got $got") } }
    private inline fun <reified T : Throwable> fails(what: String, text: String?, f: () -> Unit): T? {
        try { f() } catch (e: Throwable) { eq(what, T::class.java.name, e.javaClass.name); if (text != null) eq("$what says", text, e.message); return e as? T }
        eq(what, T::class.java.name, "nothing was thrown")
        return null
    }
    private fun now() = SystemClock.elapsedRealtime()
    private suspend fun part(name: String, f: suspend () -> Unit) { val t = now(); try { withTimeout(60_000) { f() } } catch (e: Throwable) { e.printStackTrace(); eq(name, "no exception", e.toString()) }; Log.i("web", "$name: ${now() - t} ms") }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        view = TextView(this).also { it.text = "running"; setContentView(it) }
        scope.launch { while (true) { delay(20); ticks++ } }
        scope.launch {
            val t = now()
            val server = Server()
            withContext(Dispatchers.IO) { server.start(5000, true) }
            val base = "http://127.0.0.1:${server.listeningPort}"
            part("okhttp") { withContext(Dispatchers.IO) { okhttp(base) } }
            part("bodies") { withContext(Dispatchers.IO) { bodies(base) } }
            part("trouble") { withContext(Dispatchers.IO) { trouble(base) } }
            part("cache") { withContext(Dispatchers.IO) { cache(base) } }
            part("retrofit") { retrofit(base) }
            part("coroutines") { coroutines(base) }
            part("websocket") { withContext(Dispatchers.IO) { websocket() } }
            part("connection") { withContext(Dispatchers.IO) { connection(base) } }
            val ports = File(filesDir, "ports.json")
            if (ports.exists()) part("outside") { withContext(Dispatchers.IO) { Outside(this@MainActivity, JSONObject(ports.readText())).run(::eq) } }
            server.stop()
            eq("the screen went on", true, ticks > (now() - t) / 200)
            view.text = (if (wrong.isEmpty()) "ALL $count CHECKS PASS" else wrong.toString()) + "\n${now() - t} ms, $ticks ticks"
        }
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun get(c: OkHttpClient, url: String, f: Request.Builder.() -> Unit = {}) = c.newCall(Request.Builder().url(url).apply(f).build()).execute().use { it.body!!.string() }

    private fun okhttp(base: String) {
        val seen = Collections.synchronizedList(ArrayList<String>())
        val c = OkHttpClient.Builder().addInterceptor { val r = it.request().newBuilder().header("X-Added", "yes").build(); seen.add("app"); it.proceed(r) }.addNetworkInterceptor { seen.add("net"); it.proceed(it.request()) }.build()
        c.newCall(Request.Builder().url("$base/users/1").build()).execute().use {
            eq("code", 200, it.code); eq("message", "OK", it.message.trim()); eq("protocol", Protocol.HTTP_1_1, it.protocol); eq("type", "application/json; charset=utf-8", it.header("content-type")); eq("ok", true, it.isSuccessful)
            eq("body", "Ani", JSONObject(it.body!!.string()).getString("name"))
        }
        eq("interceptors", listOf("app", "net"), seen.toList())
        val h = JSONObject(get(c, "$base/headers") { header("Accept", "a/b"); addHeader("X-Two", "1"); addHeader("X-Three", "3") })
        eq("own header", "yes", h.getString("x-added")); eq("agent", "okhttp/4.12.0", h.getString("user-agent")); eq("accept", "a/b", h.getString("accept")); eq("encoding", "gzip", h.getString("accept-encoding")); eq("host", base.substring(7), h.getString("host"))
        c.newCall(Request.Builder().url("$base/redirect").build()).execute().use { eq("redirected", "/users/1", it.request.url.encodedPath); eq("prior", 301, it.priorResponse?.code); it.body!!.string() }
        c.newBuilder().followRedirects(false).build().newCall(Request.Builder().url("$base/redirect").build()).execute().use { eq("not redirected", 301, it.code); eq("location", "/users/1", it.header("Location")) }
        c.newCall(Request.Builder().url("$base/nowhere").build()).execute().use { eq("404", 404, it.code); eq("404 body", "nothing here", it.body!!.string()) }
        eq("one connection", 1, c.connectionPool.connectionCount()); eq("idle", 1, c.connectionPool.idleConnectionCount())
        val who = c.newBuilder().authenticator { _, r -> if (r.request.header("Authorization") != null) null else r.request.newBuilder().header("Authorization", Credentials.basic("me", "pw")).build() }.build()
        eq("authenticator", "let in", get(who, "$base/secret"))
        val jar = object : CookieJar { val all = ArrayList<Cookie>(); override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { all.addAll(cookies) }; override fun loadForRequest(url: HttpUrl) = all.filter { it.matches(url) } }
        val biscuit = c.newBuilder().cookieJar(jar).build()
        eq("login", "in", get(biscuit, "$base/login")); eq("cookie", "sid=abc123", get(biscuit, "$base/cookies")); eq("http only", true, jar.all[0].httpOnly)
        val u = "http://Example.com:81/a b/c?x=1&y=%20#f".toHttpUrl()
        eq("url", "http://example.com:81/a%20b/c?x=1&y=%20#f", u.toString()); eq("resolve", "http://example.com:81/a%20b/d?z=", u.resolve("d?z=").toString()); eq("query", " ", u.queryParameter("y")); eq("idn", "xn--bcher-kva.example", "http://b\u00fccher.example/".toHttpUrl().host)

        // Many at once, by callbacks.
        val left = CountDownLatch(30); val bad = AtomicInteger(); val threads = Collections.synchronizedSet(HashSet<String>())
        c.dispatcher.maxRequestsPerHost = 10
        for (i in 0 until 30) c.newCall(Request.Builder().url("$base/users?page=${i % 3}").build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { bad.incrementAndGet(); e.printStackTrace(); left.countDown() }
            override fun onResponse(call: Call, response: Response) { threads.add(Thread.currentThread().name.take(6)); if (Looper.myLooper() == Looper.getMainLooper() || response.use { it.body!!.string() }.length < 2) bad.incrementAndGet(); left.countDown() }
        })
        eq("thirty calls", true, left.await(20, TimeUnit.SECONDS)); eq("none bad", 0, bad.get()); eq("thread names", setOf("OkHttp"), threads.toSet())
        c.connectionPool.evictAll(); eq("evicted", 0, c.connectionPool.connectionCount())
    }

    private fun bodies(base: String) {
        val c = OkHttpClient()
        eq("gzip", "zip me ".repeat(1000), get(c, "$base/zipped"))
        c.newCall(Request.Builder().url("$base/zipped").header("Accept-Encoding", "gzip").build()).execute().use { eq("raw gzip", "gzip", it.header("Content-Encoding")); val b = it.body!!.bytes(); eq("raw bytes", true, b.size < 500 && b[0] == 0x1f.toByte()) }
        eq("chunked", 30000, get(c, "$base/chunked").length)
        val n = 3_000_000L; val t = now(); val f = File(cacheDir, "big")
        c.newCall(Request.Builder().url("$base/big?n=$n").build()).execute().use { r -> eq("length", n, r.body!!.contentLength()); f.sink().buffer().use { it.writeAll(r.body!!.source()) } }
        Log.i("web", "3 MB in ${now() - t} ms")
        eq("saved", n, f.length()); eq("content", digest(Pattern(n).readBytes()), digest(f.readBytes()))
        val up = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("note", "hello").addFormDataPart("file", "big.bin", f.asRequestBody("application/octet-stream".toMediaType())).build()
        c.newCall(Request.Builder().url("$base/multipart").post(up).build()).execute().use { eq("upload", "note=hello file=big.bin $n ${digest(f.readBytes())}", it.body!!.string()) }
        c.newCall(Request.Builder().url("$base/form").post(FormBody.Builder().add("a", "1 & 2").add("b", "\u00e9").build()).build()).execute().use { eq("form", "a=[1 & 2], b=[\u00e9]", it.body!!.string()) }
        c.newCall(Request.Builder().url("$base/users").post("""{"name":"x"}""".toRequestBody("application/json".toMediaType())).build()).execute().use { eq("post", 201, it.code); eq("posted", """{"id":77,"name":"x"}""", it.body!!.string()) }
        f.delete()
    }

    private fun trouble(base: String) {
        val c = OkHttpClient()
        val hasty = c.newBuilder().readTimeout(150, TimeUnit.MILLISECONDS).build()
        var t = now(); fails<SocketTimeoutException>("read timeout", "timeout") { get(hasty, "$base/slow?ms=1500") }; eq("read timeout in time", true, now() - t in 100..1200)
        t = now(); fails<InterruptedIOException>("call timeout", "timeout") { get(c.newBuilder().callTimeout(150, TimeUnit.MILLISECONDS).build(), "$base/slow?ms=1500") }; eq("call timeout in time", true, now() - t in 100..1200)
        val call = c.newCall(Request.Builder().url("$base/slow?ms=1500").build())
        Thread { Thread.sleep(100); call.cancel() }.start()
        t = now(); eq("cancelled", true, try { call.execute(); null } catch (e: IOException) { e } != null); eq("cancelled in time", true, now() - t in 50..1200); eq("is cancelled", true, call.isCanceled())
        fails<ConnectException>("nobody there", "Failed to connect to /127.0.0.1:1") { get(c, "http://127.0.0.1:1/") }
        fails<IllegalArgumentException>("bad url", "Expected URL scheme 'http' or 'https' but no scheme was found for nonsen...") { get(c, "nonsense") }
        fails<IllegalArgumentException>("bad header", null) { get(c, base) { header("X", "a\nb") } }
    }

    private fun cache(base: String) {
        val dir = File(cacheDir, "http"); dir.deleteRecursively()
        val c = OkHttpClient.Builder().cache(Cache(dir, 1_000_000)).build()
        val first = get(c, "$base/cached")
        c.newCall(Request.Builder().url("$base/cached").build()).execute().use { eq("from the cache", first, it.body!!.string()); eq("no network", null, it.networkResponse); eq("a cache answer", 200, it.cacheResponse?.code) }
        val last = get(c, "$base/cached") { cacheControl(CacheControl.FORCE_NETWORK) }; eq("asked anew", false, first == last)
        get(c, "$base/tagged"); c.newCall(Request.Builder().url("$base/tagged").build()).execute().use { eq("still good", "tagged", it.body!!.string()); eq("304", 304, it.networkResponse?.code); eq("200", 200, it.code) }
        eq("hits", 2, c.cache!!.hitCount()); c.cache!!.close()
        val again = OkHttpClient.Builder().cache(Cache(dir, 1_000_000)).build()
        eq("kept on disk", 504, again.newCall(Request.Builder().url("$base/never").cacheControl(CacheControl.FORCE_CACHE).build()).execute().use { it.code })
        eq("kept entry", last, get(again, "$base/cached") { cacheControl(CacheControl.FORCE_CACHE) }); eq("size", true, again.cache!!.size() > 0); again.cache!!.delete(); eq("deleted", 0, dir.list()!!.size)
    }

    private suspend fun retrofit(base: String) {
        val api = Retrofit.Builder().baseUrl("$base/").addConverterFactory(GsonConverterFactory.create(GsonBuilder().create())).build().create(Api::class.java)
        val all = api.users(1, "name")
        eq("on the main thread", true, Looper.myLooper() == Looper.getMainLooper())
        eq("users", listOf(User(1, "Ani", "ani@example.com", "2026-01-02T03:04:05Z", listOf("a", "b"), Address("Metro", "34111")), User(2, "Budi \u00e9\u4e2d", null)), all)
        eq("no users", emptyList<User>(), api.users(2)); eq("user", "Ani", api.user(1).name)
        val e = try { api.user(9); null } catch (e: HttpException) { e }
        eq("error", "HTTP 404 Not Found", e?.message()?.let { "HTTP ${e.code()} ${it.trim()}" }); eq("error body", """{"error":"no such user"}""", e?.response()?.errorBody()?.string())
        val r = api.whole(1); eq("whole", 200, r.code()); eq("whole header", "application/json; charset=utf-8", r.headers()["Content-Type"]); eq("raw", "/users/1", r.raw().request.url.encodedPath)
        eq("created", User(77, "Citra", tags = listOf("x")), api.create(User(0, "Citra", tags = listOf("x"))).copy(id = 77)); eq("changed", "Dedi", api.change(1, User(1, "Dedi")).name)
        val gone = api.delete(1); eq("deleted", 204, gone.code())
        eq("form", "a=[1&2], b=[x, y]", api.form("1&2", listOf("x", "y")).string())
        val bytes = Pattern(100_000).readBytes()
        eq("upload", "note=hi file=f.bin 100000 ${digest(bytes)}", api.upload("hi".toRequestBody("text/plain".toMediaType()), MultipartBody.Part.createFormData("file", "f.bin", bytes.toRequestBody("application/octet-stream".toMediaType()))).string())
        val h = api.headers("own", mapOf("X-M1" to "1", "X-M2" to "2")); eq("headers", listOf("1", "own", "1", "2"), listOf(h["x-fixed"], h["x-own"], h["x-m1"], h["x-m2"]))
        eq("streamed", 500_000, withContext(Dispatchers.IO) { api.any("$base/big?n=500000").use { it.byteStream().readBytes().size } })
        val done = CompletableDeferred<String>()
        api.later(1).enqueue(object : retrofit2.Callback<User> {
            override fun onResponse(call: retrofit2.Call<User>, response: retrofit2.Response<User>) { done.complete("${response.body()?.name} ${Looper.myLooper() == Looper.getMainLooper()}") }
            override fun onFailure(call: retrofit2.Call<User>, t: Throwable) { done.complete(t.toString()) }
        })
        eq("callback on the main thread", "Ani true", done.await())
        eq("side by side", 12, coroutineScope { (1..12).map { async { api.user(1).id } }.awaitAll() }.sum())
        eq("api text", true, api.toString().startsWith("retrofit2."))
    }

    private suspend fun coroutines(base: String) {
        val c = OkHttpClient()
        val job = scope.launch(Dispatchers.IO) { suspendCancellableCoroutine<String> { k -> val call = c.newCall(Request.Builder().url("$base/slow?ms=3000").build()); k.invokeOnCancellation { call.cancel() }; try { k.resumeWith(Result.success(call.execute().use { it.body!!.string() })) } catch (e: IOException) { k.resumeWith(Result.failure(e)) } } }
        val t = now(); delay(50); job.cancelAndJoin(); eq("cancelled", true, job.isCancelled && now() - t < 2500)
        val nap = scope.launch(Dispatchers.IO) { runInterruptible { Thread.sleep(3000) } }; val u = now(); delay(50); nap.cancelAndJoin(); eq("interrupted", true, now() - u < 2500)
        eq("flow", listOf(1, 4, 9), flow { for (i in 1..3) { delay(5); emit(i) } }.map { it * it }.flowOn(Dispatchers.Default).toList())
        val ch = Channel<Int>(2); val sum = scope.async(Dispatchers.Default) { var s = 0; for (x in ch) s += x; s }; for (i in 1..100) ch.send(i); ch.close(); eq("channel", 5050, sum.await())
        eq("timeout", null, withTimeoutOrNull(50) { withContext(Dispatchers.IO) { delay(5000); 1 } })
        val state = MutableStateFlow(0); val got = scope.async { state.first { it == 5 } }; for (i in 1..5) { state.value = i; yield() }; eq("state flow", 5, got.await())
    }

    private fun websocket() {
        val echo = Echo().also { it.start() }
        val c = OkHttpClient.Builder().pingInterval(100, TimeUnit.MILLISECONDS).build()
        val said = LinkedBlockingQueue<String>()
        val ws = c.newWebSocket(Request.Builder().url("ws://127.0.0.1:${echo.port}/").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { said.add("open ${response.code}") }
            override fun onMessage(webSocket: WebSocket, text: String) { said.add(if (text.length > 50) "long ${text.length}" else text) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { said.add("bytes ${bytes.hex()}") }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { said.add("closing $code $reason") }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { said.add("closed $code $reason") }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { t.printStackTrace(); said.add("failed $t") }
        })
        fun next() = said.poll(10, TimeUnit.SECONDS)
        eq("open", "open 101", next())
        ws.send("h\u00e9llo"); eq("text", "h\u00e9llo", next()); ws.send(byteArrayOf(1, 2, -1).toByteString()); eq("bytes", "bytes 0102ff", next()); ws.send("x".repeat(200_000)); eq("long", "long 200000", next())
        Thread.sleep(350); ws.send("after pings"); eq("after pings", "after pings", next())
        ws.close(1000, "bye"); eq("closing", "closing 1000 bye", next()); eq("closed", "closed 1000 bye", next()); eq("no more", false, ws.send("x"))
    }

    /** The same server by the platform's own client. */
    private fun connection(base: String) {
        val c = URL("$base/users").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write("""{"name":"y"}""".toByteArray()) }
        eq("post", 201, c.responseCode); eq("posted", """{"id":77,"name":"y"}""", c.inputStream.bufferedReader().readText())
        eq("readText", "zip me ".repeat(1000), URL("$base/zipped").readText())
        val gone = URL("$base/nowhere").openConnection() as HttpURLConnection; eq("404", 404, gone.responseCode); eq("404 body", "nothing here", gone.errorStream.bufferedReader().readText())
    }
}
