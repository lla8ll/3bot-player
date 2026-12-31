package dev.bot3.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.mockwebserver.*
import okio.Buffer
import org.junit.*

class TelevisionTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val device = InstrumentationRegistry.getInstrumentation()
    private val calls = ConcurrentHashMap<String, AtomicInteger>()
    private val panel = MockWebServer()

    private fun art(): ByteArray {
        val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 420f, 320f, Color.rgb(8, 19, 78),
            Color.rgb(152, 40, 190), Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = Color.rgb(69, 245, 244)
        canvas.drawCircle(328f, 128f, 65f, paint)
        paint.color = Color.rgb(40, 50, 160)
        canvas.drawOval(-120f, 160f, 540f, 520f, paint)
        paint.color = Color.rgb(8, 12, 62)
        canvas.drawOval(50f, 195f, 820f, 520f, paint)
        return ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it); it.toByteArray() }
    }

    private fun catalogue(names: List<String>, id: String, image: String, cover: String) =
        names.mapIndexed { i, title ->
            """{"$id":${i+1},"name":"$title","$image":"$cover","category_id":"1"}"""
        }.joinToString(",", "[", "]")

    @Before fun start() {
        panel.start(java.net.InetAddress.getByName("127.0.0.1"), 0)
        val poster = art()
        val cover = "http://127.0.0.1:${panel.port}/poster.png"
        val clip = device.context.assets.open("sample.mp4").use { it.readBytes() }
        panel.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                val path = url.encodedPath
                val key = url.queryParameter("action") ?: path
                val count = calls.getOrPut(key) { AtomicInteger() }.incrementAndGet()
                if (path == "/poster.png") return MockResponse().setHeader("Content-Type","image/png").setBody(Buffer().write(poster))
                if (path == "/series/demo/demo/77.mp4") {
                    if (count == 1) return MockResponse().setResponseCode(406)
                    if (request.getHeader("Range") != "bytes=0-") return MockResponse().setResponseCode(406)
                    return MockResponse().setResponseCode(206).setHeader("Content-Type","video/mp4")
                        .setHeader("Content-Range","bytes 0-${clip.size-1}/${clip.size}").setBody(Buffer().write(clip))
                }
                if (path != "/player_api.php") return MockResponse().setResponseCode(404)
                val data = when (key) {
                    "/player_api.php" -> """{"user_info":{"auth":1}}"""
                    "get_live_streams" -> catalogue(listOf("أفق","الملعب","مشاهد","علوم","الرحّال","ألوان","الصغار"),"stream_id","stream_icon",cover)
                    "get_series" -> catalogue(listOf("ضوء الغروب","بين مدينتين","آخر الصيف","خلف الجبل","مرايا","شارع البحر"),"series_id","cover",cover)
                    "get_vod_streams" -> catalogue(listOf("طريق الشمال","أطياف","في الميناء","الجزيرة","وجه القمر","سفر"),"stream_id","stream_icon",cover)
                    "get_series_info" -> """{"info":{"name":"ضوء الغروب","plot":"رحلة عبر الساحل بحثًا عن قرية اختفت من الخرائط."},"episodes":{"1":[{"id":"77","episode_num":1,"title":"بداية الرحلة"},{"id":"78","episode_num":2,"title":"الرسالة"},{"id":"79","episode_num":3,"title":"على الساحل"}],"2":[{"id":"80","episode_num":1,"title":"العودة"}]}}"""
                    else -> listOf("عربي","وثائقي","رياضة","عائلي","منوّعات").mapIndexed { i, name ->
                        """{"category_id":"${i+1}","category_name":"$name"}"""
                    }.joinToString(",", "[", "]")
                }
                return MockResponse().setHeader("Content-Type","application/json").setBody(data)
            }
        }
    }

    @After fun stop() { panel.shutdown() }

    private fun waitText(label: String) {
        try {
            ui.waitUntil(20000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            capture("failure")
            throw AssertionError("Expected $label. Requests: $calls. " + ui.onRoot().printToString().take(5500), failure)
        }
        ui.waitForIdle()
    }

    private fun capture(name: String) {
        ui.waitForIdle()
        Thread.sleep(800)
        val dir = File(device.targetContext.filesDir, "screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            device.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun playing(view: View): Boolean {
        if (view is PlayerView) return view.player?.let { it.isPlaying && it.currentPosition > 200 && it.videoSize.width > 0 } == true
        return view is ViewGroup && (0 until view.childCount).any { playing(view.getChildAt(it)) }
    }

    @Test fun browseAndPlayEpisode() {
        waitText("تسجيل الدخول")
        capture("01-login")
        val fields = ui.onAllNodes(hasSetTextAction())
        val address = "http://127.0.0.1:${panel.port}"
        fields[0].performTextReplacement(address)
        fields[1].performTextReplacement("demo")
        fields[2].performTextReplacement("demo")
        ui.waitForIdle()
        ui.onNodeWithText("تسجيل الدخول").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("أفق")
        capture("02-live")
        ui.onNodeWithText("الأفلام").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("طريق الشمال")
        capture("03-movies")
        ui.onNodeWithText("المسلسلات").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("ضوء الغروب")
        ui.onNodeWithText("البث المباشر").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("أفق")
        ui.onNodeWithText("المسلسلات").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("الحلقات")
        capture("04-series")
        for (key in listOf("get_live_streams","get_vod_streams","get_series","get_live_categories","get_series_categories")) {
            Assert.assertEquals(key, 1, calls[key]?.get())
        }
        ui.onNodeWithText("الحلقات").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitText("بداية الرحلة")
        capture("05-episodes")
        ui.onNodeWithText("بداية الرحلة").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.waitUntil(25000) { ui.runOnUiThread { playing(ui.activity.window.decorView) } }
        Assert.assertEquals(2, calls["/series/demo/demo/77.mp4"]?.get())
        device.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        waitText("بداية الرحلة")
        Assert.assertEquals(1, calls["get_series_info"]?.get())
        device.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        waitText("الحلقات")
        ui.onNodeWithText("تحديث").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.waitUntil(15000) { calls["get_series"]?.get() == 2 }
        waitText("ضوء الغروب")
        Assert.assertEquals(2, calls["get_series_categories"]?.get())
    }
}
