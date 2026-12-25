package id.azzura.test.pictures

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.gif.GifDrawable
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/** The other side: draws a picture for every name. */
class Server : NanoHTTPD("127.0.0.1", 0) {
    val hits = AtomicInteger()
    private fun picture(n: Int, f: Bitmap.CompressFormat): ByteArray {
        val b = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(color(n))
        return ByteArrayOutputStream().also { b.compress(f, 95, it) }.toByteArray()
    }
    override fun serve(s: IHTTPSession): Response {
        hits.incrementAndGet()
        val name = s.uri.substring(1).substringBefore('.')
        val b = when {
            name == "gone" -> return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "gone")
            name == "broken" -> "this is not a picture".toByteArray()
            s.uri.endsWith(".gif") -> GIF
            s.uri.endsWith(".jpg") -> picture(name.toInt(), Bitmap.CompressFormat.JPEG)
            else -> picture(name.toInt(), Bitmap.CompressFormat.PNG)
        }
        return newFixedLengthResponse(Response.Status.OK, "image/x", ByteArrayInputStream(b), b.size.toLong())
    }
    companion object {
        fun color(n: Int) = Color.rgb(n * 37 % 256, n * 91 % 256, n * 53 % 256)
        /** Two frames of 2 x 2, red and then blue, 50 ms each. */
        val GIF = "47494638396102000200910000ff00000000ffffffff00000021ff0b4e45545343415045322e30030100000021f90400050000002c000000000200020000020284510021f90400050000002c0000000002000200000202 8c53003b".replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}

/** Pictures from a web server through Glide, and without it. The server is in the app. */
class MainActivity : Activity() {
    private val wrong = StringBuilder()
    private var count = 0
    private val main = Handler(Looper.getMainLooper())
    private lateinit var view: TextView
    private lateinit var image: ImageView
    private lateinit var list: ListView
    private val server = Server()
    private lateinit var base: String
    private val begin = SystemClock.elapsedRealtime()
    private val steps = ArrayDeque<() -> Unit>()

    private fun eq(what: String, want: Any?, got: Any?) { count++; if (want != got) { wrong.append("$what: wanted $want, got $got\n"); Log.w("pictures", "$what: wanted $want, got $got") } }
    private fun near(what: String, want: Int, got: Int, by: Int = 12) { count++; if (listOf(16, 8, 0).any { kotlin.math.abs((want shr it and 255) - (got shr it and 255)) > by }) { wrong.append("$what: wanted ${want.toString(16)}, got ${got.toUInt().toString(16)}\n") } }
    private fun next() { main.post { val s = steps.removeFirstOrNull(); if (s == null) finished() else try { s() } catch (e: Throwable) { e.printStackTrace(); eq("step", "no exception", e.toString()); next() } } }
    private fun middle(d: Drawable): Int { val b = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888); val o = d.copyBounds(); d.setBounds(0, 0, 20, 20); d.draw(Canvas(b)); d.bounds = o; return b.getPixel(10, 10) }
    private fun finished() { view.text = (if (wrong.isEmpty()) "ALL $count CHECKS PASS" else wrong.toString()) + "\n${SystemClock.elapsedRealtime() - begin} ms, ${server.hits.get()} requests" }

    /** Load it into the picture on the screen, then say from where it came, or what was wrong. */
    private fun load(r: RequestBuilder<Drawable>, then: (Drawable?, DataSource?, GlideException?) -> Unit) {
        val t = object : RequestListener<Drawable> {
            override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, first: Boolean): Boolean { main.post { then(image.drawable, null, e); next() }; return false }
            override fun onResourceReady(d: Drawable, model: Any, target: Target<Drawable>, from: DataSource, first: Boolean): Boolean { main.post { then(d, from, null); next() }; return false }
        }
        // Or Glide only begins the last request again, if this one is the same but for its listener.
        Glide.with(this).clear(image)
        r.listener(t).into(image)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        view = TextView(this).also { it.text = "running" }
        image = ImageView(this)
        list = ListView(this)
        setContentView(LinearLayout(this).also { it.orientation = LinearLayout.VERTICAL; it.addView(view, LinearLayout.LayoutParams(-1, 160)); it.addView(image, LinearLayout.LayoutParams(160, 120)); it.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)) })
        steps += {
            load(Glide.with(this).load("$base/1.png")) { d, from, e -> eq("png", null, e); eq("png from", DataSource.REMOTE, from); eq("png shown", true, image.drawable != null); near("png colour", Server.color(1), middle(d!!), 3) }
        }
        steps += { load(Glide.with(this).load("$base/1.png")) { _, from, _ -> eq("again from", DataSource.MEMORY_CACHE, from) } }
        steps += { Glide.with(this).clear(image); Glide.get(this).clearMemory(); load(Glide.with(this).load("$base/1.png")) { _, from, _ -> eq("from disk", true, from == DataSource.RESOURCE_DISK_CACHE || from == DataSource.DATA_DISK_CACHE); eq("asked once", 1, server.hits.get()) } }
        steps += { load(Glide.with(this).load("$base/2.jpg").placeholder(ColorDrawable(Color.GRAY))) { d, _, e -> eq("jpg", null, e); near("jpg colour", Server.color(2), middle(d!!)) }; near("placeholder", Color.GRAY, middle(image.drawable), 1) }
        steps += { load(Glide.with(this).load("$base/3.png").override(40, 40).centerCrop()) { d, _, _ -> val m = (d as BitmapDrawable).bitmap; eq("cropped", "40x40", "${m.width}x${m.height}"); near("cropped colour", Server.color(3), m.getPixel(1, 1), 3) } }
        steps += { load(Glide.with(this).load("$base/4.png").override(40, 40).circleCrop()) { d, _, _ -> val m = (d as BitmapDrawable).bitmap; eq("round corner", 0, m.getPixel(0, 0) ushr 24); near("round middle", Server.color(4), m.getPixel(20, 20), 3) } }
        steps += { load(Glide.with(this).load("$base/gone.png").error(ColorDrawable(Color.RED))) { _, _, e -> eq("404", true, e != null); main.post { near("error picture", Color.RED, middle(image.drawable), 1) } } }
        steps += { load(Glide.with(this).load("$base/broken.png").error(ColorDrawable(Color.BLUE))) { _, _, e -> eq("broken", true, e != null) } }
        steps += { load(Glide.with(this).load("$base/x.gif")) { d, _, e -> eq("gif", null, e); eq("gif moves", GifDrawable::class.java, d?.javaClass); eq("gif frames", 2, (d as? GifDrawable)?.frameCount) } }
        steps += {
            Thread {
                val m = try { Glide.with(applicationContext).asBitmap().load("$base/5.png").submit(80, 60).get() } catch (e: Exception) { e.printStackTrace(); null }
                val n = try { URL("$base/6.jpg").openStream().use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { e.printStackTrace(); null }
                main.post { near("submit", Server.color(5), m?.getPixel(3, 3) ?: 0, 3); eq("submit size", "80x60", "${m?.width}x${m?.height}"); near("without Glide", Server.color(6), n?.getPixel(3, 3) ?: 0); next() }
            }.start()
        }
        steps += {
            list.adapter = object : BaseAdapter() {
                override fun getCount() = 40
                override fun getItem(i: Int) = i
                override fun getItemId(i: Int) = i.toLong()
                override fun getView(i: Int, old: View?, parent: ViewGroup): View = ((old as? ImageView) ?: ImageView(this@MainActivity).also { it.layoutParams = android.widget.AbsListView.LayoutParams(-1, 60) }).also { Glide.with(this@MainActivity).load("$base/${100 + i}.png").into(it); it.tag = i }
            }
            main.postDelayed({
                eq("rows", true, list.childCount > 3)
                for (k in 0 until list.childCount) { val v = list.getChildAt(k) as ImageView; val d = v.drawable; if (d == null) eq("row ${v.tag}", "a picture", null) else near("row ${v.tag}", Server.color(100 + v.tag as Int), middle(d), 3) }
                list.setSelection(35)
                main.postDelayed({ val v = list.getChildAt(list.childCount - 1) as ImageView; eq("last row", 39, v.tag); near("last picture", Server.color(139), v.drawable?.let { middle(it) } ?: 0, 3); next() }, 2500)
            }, 2500)
        }
        Thread { server.start(5000, true); base = "http://127.0.0.1:${server.listeningPort}"; next() }.start()
    }
    override fun onDestroy() { server.stop(); super.onDestroy() }
}
