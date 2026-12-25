package id.azzura.test.web

import android.content.Context
import okhttp3.*
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** What needs a server that speaks TLS and HTTP/2, which tests/web.py starts: its ports and its authority's certificate are in the app's files. */
class Outside(private val context: Context, private val ports: JSONObject) {
    private fun get(c: OkHttpClient, url: String) = c.newCall(Request.Builder().url(url).build()).execute().use { it.body!!.string() }
    private fun failure(f: () -> Unit): Throwable? = try { f(); null } catch (e: Throwable) { e }

    fun run(eq: (String, Any?, Any?) -> Unit) {
        val ca = File(context.filesDir, "ca.pem").inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate }
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null); setCertificateEntry("ca", ca) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }.trustManagers.single() as X509TrustManager
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        val c = OkHttpClient.Builder().sslSocketFactory(tls.socketFactory, trust).build()
        val port = ports.getInt("h2")
        c.newCall(Request.Builder().url("https://localhost:$port/hello").build()).execute().use {
            eq("h2", Protocol.HTTP_2, it.protocol); eq("h2 body", "hello from h2", it.body!!.string())
            eq("tls", TlsVersion.TLS_1_3, it.handshake?.tlsVersion); eq("server", "CN=localhost", (it.handshake!!.peerCertificates[0] as X509Certificate).subjectX500Principal.name)
        }
        c.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).build().newCall(Request.Builder().url("https://localhost:$port/hello").build()).execute().use { eq("h1 over tls", Protocol.HTTP_1_1, it.protocol); eq("h1 body", "hello from h1", it.body!!.string()) }
        c.newBuilder().connectionSpecs(listOf(ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).tlsVersions(TlsVersion.TLS_1_2).build())).build().newCall(Request.Builder().url("https://localhost:$port/hello").build()).execute().use { eq("tls 1.2", TlsVersion.TLS_1_2, it.handshake?.tlsVersion); it.body!!.string() }

        // Many streams on one connection, some of them slow, some of them large.
        val left = CountDownLatch(40); val bad = AtomicInteger()
        c.dispatcher.maxRequestsPerHost = 40
        c.connectionPool.evictAll()
        for (i in 0 until 40) c.newCall(Request.Builder().url("https://localhost:$port/" + if (i % 2 == 0) "slow?ms=${i * 5}" else "big?n=${i * 2000}").build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) { e.printStackTrace(); bad.incrementAndGet(); left.countDown() }
            override fun onResponse(call: Call, response: Response) { val n = response.use { it.body!!.bytes().size }; if (n != if (i % 2 == 0) 4 else i * 2000) bad.incrementAndGet(); left.countDown() }
        })
        eq("forty streams", true, left.await(30, TimeUnit.SECONDS)); eq("none bad", 0, bad.get()); eq("one connection", 1, c.connectionPool.connectionCount())
        val b = Pattern(2_000_000).readBytes()
        c.newCall(Request.Builder().url("https://localhost:$port/upload").post(b.toRequestBody()).build()).execute().use { eq("h2 upload", "${b.size} ${digest(b)}", it.body!!.string()) }
        c.newCall(Request.Builder().url("https://localhost:$port/big?n=2000000").build()).execute().use { eq("h2 download", digest(b), digest(it.body!!.bytes())) }

        val unknown = failure { get(OkHttpClient(), "https://localhost:$port/hello") }
        eq("unknown authority", SSLHandshakeException::class.java.name, unknown?.javaClass?.name); eq("unknown authority says", "java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.", unknown?.message)
        eq("wrong name", SSLPeerUnverifiedException::class.java.name, failure { get(c, "https://localhost:${ports.getInt("other")}/hello") }?.javaClass?.name)
        eq("expired", SSLHandshakeException::class.java.name, failure { get(c, "https://localhost:${ports.getInt("expired")}/hello") }?.javaClass?.name)
        val pin = CertificatePinner.pin(ca)
        eq("pinned", "hello from h2", get(c.newBuilder().certificatePinner(CertificatePinner.Builder().add("localhost", pin).build()).build(), "https://localhost:$port/hello"))
        eq("wrong pin", SSLPeerUnverifiedException::class.java.name, failure { get(c.newBuilder().certificatePinner(CertificatePinner.Builder().add("localhost", "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=").build()).build(), "https://localhost:$port/hello") }?.javaClass?.name)
        val careless = object : X509TrustManager { override fun checkClientTrusted(a: Array<X509Certificate>, b: String) {}; override fun checkServerTrusted(a: Array<X509Certificate>, b: String) {}; override fun getAcceptedIssuers() = arrayOf<X509Certificate>() }
        val all = SSLContext.getInstance("SSL").apply { init(null, arrayOf(careless), java.security.SecureRandom()) }
        eq("trusts everything", "hello from h2", get(OkHttpClient.Builder().sslSocketFactory(all.socketFactory, careless).hostnameVerifier { _, _ -> true }.build(), "https://localhost:${ports.getInt("expired")}/hello"))
    }
}
