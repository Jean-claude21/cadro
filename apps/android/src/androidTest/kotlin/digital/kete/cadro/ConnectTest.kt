package digital.kete.cadro

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.News
import digital.kete.cadro.domain.Post
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Step
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.Words
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The phone, the real server and an assistant, together. The server runs beside the emulator. */
class ConnectTest {
    @get:Rule val app = AppRule()
    private val server = InstrumentationRegistry.getArguments().getString("server") ?: "http://10.0.2.2:4300"
    private val tools get() = app.app.tools

    @Before fun apart() { tools.link.server = server; forget() }
    @After fun away() { forget(); tools.link.server = server }
    private fun forget() = runBlocking { tools.exchanges.leave(); app.app.getSharedPreferences("exchange", 0).edit().clear().commit(); Unit }

    /** A browser that only knows forms and cookies. */
    private inner class Browser {
        private val jar = mutableMapOf<String, String>()
        inner class Answer(val status: Int, val to: String?, val refresh: String?, val text: String)
        fun go(path: String, form: Map<String, String>? = null, json: String? = null, key: String? = null): Answer {
            val line = URL(if (path.startsWith("http")) path else server + path).openConnection() as HttpURLConnection
            line.instanceFollowRedirects = false
            line.setRequestProperty("Origin", server)
            if (jar.isNotEmpty()) line.setRequestProperty("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
            if (key != null) line.setRequestProperty("Authorization", "Bearer $key")
            (json ?: form?.entries?.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" })?.let { body ->
                line.requestMethod = "POST"; line.doOutput = true
                line.setRequestProperty("Content-Type", if (json != null) "application/json" else "application/x-www-form-urlencoded")
                line.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = line.responseCode
            line.headerFields.filterKeys { it.equals("set-cookie", true) }.values.flatten().forEach { set -> set.substringBefore(';').split("=", limit = 2).let { jar[it[0]] = it[1] } }
            return Answer(status, line.getHeaderField("Location"), line.getHeaderField("Refresh"), (if (status < 400) line.inputStream else line.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty())
        }

        /** Says yes on the page that asks, and gives back where the browser is sent. */
        fun allow(address: String): Uri {
            val asked = go(address).to!!
            assertEquals(200, go(asked).status)
            val said = go("/connect", mapOf("r" to asked.substringAfter("r="), "answer" to "yes"))
            return Uri.parse(said.to ?: said.refresh!!.substringAfter("url="))
        }
    }

    private fun person(name: String) = Browser().also {
        val made = it.go("/sign-up", mapOf("email" to "$name-${System.nanoTime()}@example.com", "password" to PASSWORD, "again" to PASSWORD, "terms" to "on"))
        assertEquals(made.text, 303, made.status)
    }

    private fun open(address: Uri) = app.app.startActivity(Intent(Intent.ACTION_VIEW, address).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app.app.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun link(browser: Browser) { open(browser.allow(tools.link.begin().toString())); app.until(20) { tools.link.linked.value?.email?.contains("@") == true } }

    private inner class Assistant(private val browser: Browser, name: String) {
        private val key: String
        init {
            val back = "https://assistant.example/back"
            val client = JSONObject(browser.go("/oauth/register", json = """{"client_name":"$name","redirect_uris":["$back"]}""").text).getString("client_id")
            val proof = "p".repeat(50)
            val challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(proof.toByteArray()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val code = browser.allow("/oauth/authorize?response_type=code&client_id=$client&redirect_uri=${Uri.encode(back)}&code_challenge=$challenge&code_challenge_method=S256").getQueryParameter("code")!!
            key = JSONObject(browser.go("/oauth/token", mapOf("grant_type" to "authorization_code", "code" to code, "client_id" to client, "redirect_uri" to back, "code_verifier" to proof)).text).getString("access_token")
        }
        fun status() = browser.go("/mcp", json = """{"jsonrpc":"2.0","id":1,"method":"ping"}""", key = key).status
        fun use(tool: String, input: String = "{}"): String {
            val answer = JSONObject(browser.go("/mcp", json = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$tool","arguments":$input}}""", key = key).text).getJSONObject("result")
            val text = answer.getJSONArray("content").getJSONObject(0).getString("text")
            assertFalse(text, answer.getBoolean("isError"))
            return text
        }
    }

    private fun exchange() = runBlocking { tools.exchanges.exchange() }

    @Test fun anAssistantPreparesChangesAndThePersonTakesBack() {
        val take = Take(kind = TakeKind.FILMED, file = "/secret/place.mp4", lengthMs = 4 * SECOND, keptMs = 4 * SECOND)
        val filmed = Section(name = "Open", takes = listOf(take), takeId = take.id, tip = "Close to the lid")
        val other = Section(name = "Close")
        app.start { add(Project(title = "My garden", createdAt = 1, sections = listOf(filmed, other))) }
        app.tap(R.string.tab_settings); app.tap(R.string.account); app.see(R.string.account_begin); app.shot("alone")
        val me = person("maker"); link(me)
        app.see(R.string.account_done, 20); app.shot("linked")
        val helper = Assistant(me, "Helper")
        // What it reads: words, never a file.
        assertTrue(helper.use("list_videos").contains("My garden"))
        val id = app.projects().single().id
        helper.use("read_video", """{"id":"$id"}""").let { read -> assertTrue(read, "Close to the lid" in read && "\"filmed\":true" in read); assertFalse(read, "secret" in read || "mp4" in read) }
        // What it prepares arrives ready to film.
        helper.use("create_video", """{"title":"Three knots","sections":[{"name":"The rope","seconds":4,"tip":"From above"},{"name":"The loop","seconds":7,"script":"Turn it once"}]}""")
        helper.use("add_idea", """{"text":"Show the tools one by one"}""")
        app.tap(R.string.account_now); app.until(20) { app.projects().size == 2 }
        val made = app.projects().first { it.title == "Three knots" }
        assertEquals(listOf("The rope", "The loop"), made.sections.map { it.name }); assertEquals(listOf(4 * SECOND, 7 * SECOND), made.sections.map { it.plannedMs }); assertEquals("Turn it once", made.sections[1].script)
        assertEquals(listOf("Show the tools one by one"), runBlocking { tools.store.ideas.first() }.map { it.text })
        app.pressBack(); app.tap(R.string.tab_videos); app.tap("Three knots"); app.see(app.text(R.string.news_made, "Helper")); app.shot("made")
        app.tapIcon(R.string.news_seen); app.until { app.projects().first { it.id == made.id }.news == null }; app.pressBack()
        // A change, with a section that is gone meanwhile, then taken back in one gesture.
        helper.use("change_video", """{"id":"$id","title":"My small garden","sections":[{"id":"${filmed.id}","seconds":9,"text":"Hello"},{"id":"${other.id}","name":"Goodbye"}],"add":[{"name":"Water","after":"${filmed.id}"}]}""")
        runBlocking { tools.store.edit(id, Edit.RemoveSection(other.id)) }
        exchange()
        val changed = app.projects().first { it.id == id }
        assertEquals("My small garden", changed.title); assertEquals(listOf("Open", "Water"), changed.sections.map { it.name }); assertEquals("Hello", changed.sections[0].text)
        assertEquals("the take is untouched", take, changed.sections[0].take); assertEquals(News("Helper", lost = 1), changed.news)
        app.tap("My small garden"); app.see(app.text(R.string.news_changed, "Helper")); app.shot("changed")
        app.tapFirst(hasText(app.text(R.string.cancel)) and hasClickAction())
        app.until { app.projects().first { it.id == id }.title == "My garden" }
        app.projects().first { it.id == id }.let { assertEquals(listOf("Open"), it.sections.map { s -> s.name }); assertNull(it.news) }
        // Taken once: asking again brings nothing back.
        exchange(); assertEquals("My garden", app.projects().first { it.id == id }.title)
        assertTrue("the assistant sees what was taken back", helper.use("list_videos").let { "\"My garden\"" in it && "My small garden" !in it })
        // Unlinked, it is stopped at once.
        assertEquals(200, helper.status())
        val grants = Regex("""name="id" value="([^"]+)"""").findAll(me.go("/account/assistant").text).map { it.groupValues[1] }.toList()
        assertEquals(2, grants.size)
        grants.forEach { me.go("/account/disconnect", mapOf("id" to it)) }
        assertEquals(401, helper.status())
        // This phone was unlinked too: it says so, and keeps every video.
        exchange(); assertNull(tools.link.linked.value); assertEquals(2, app.projects().size)
    }

    @Test fun titleAndDescriptionAreReadCorrectedAndCopied() {
        app.start { add(Project(title = "My garden", createdAt = 1, sections = listOf(Section(name = "Open")))) }
        val me = person("writer"); link(me); app.see(R.string.account_done, 20); app.tapIcon(R.string.back)
        val id = app.projects().single().id
        Assistant(me, "Helper").use("write_post", """{"id":"$id","title":"A garden in one minute","description":"What grows, and when."}""")
        exchange()
        assertEquals(Post("A garden in one minute", "What grows, and when."), app.projects().single().post)
        app.tap("My garden"); app.tapIcon(R.string.video_options); app.tap(R.string.post); app.see(R.string.post_text); app.shot("post")
        app.compose.onNodeWithContentDescription(app.text(R.string.post_title)).performTextReplacement("My garden in one minute")
        app.until { app.projects().single().post?.title == "My garden in one minute" }
        app.tap(R.string.post_copy_title)
        var copied = ""
        app.until { app.scenario!!.onActivity { copied = it.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString() }; copied == "My garden in one minute" }
    }

    @Test fun aTemplateSentByALinkOpensWithoutAnAccount() {
        val template = Template(id = "mine", name = Words("Mes nœuds", "My knots"), steps = listOf(Step(Words("La corde", "The rope"), seconds = 4)), mine = true)
        app.start { save(template) }
        val me = person("sender"); link(me); app.see(R.string.account_done, 20)
        // Back from the browser, the window may not listen to the system yet: its own arrow does.
        app.tapIcon(R.string.back); app.tap(R.string.tab_templates); app.tap("My knots"); app.tapIcon(R.string.template_share); app.see(R.string.template_link); app.shot("share"); app.pressBack()
        val address = runBlocking { tools.link.share(template) }
        val id = address.substringAfterLast('/')
        // Somebody else: no account on this phone.
        forget(); runBlocking { tools.store.deleteTemplate("mine") }
        val page = Browser().go(address)
        assertEquals(200, page.status); assertTrue("My knots" in page.text && "${app.app.packageName}://template/$id" in page.text)
        open(Uri.parse("${app.app.packageName}://template/$id"))
        app.see(R.string.template_use, 20); app.see("The rope"); app.shot("received")
        val received = runBlocking { tools.store.templates.first() }.single()
        assertEquals("My knots", received.name.en); assertTrue(received.mine); assertNull(tools.link.linked.value)
        // Withdrawn, it opens nothing any more.
        me.go("/account/links", mapOf("id" to id))
        assertNull(runBlocking { tools.link.template(id) })
    }

    @Test fun itSpeaksOnlyWhenOpenedOrLeft() {
        app.start { add(Project(title = "My garden", createdAt = 1, sections = listOf(Section(name = "Open")))) }
        val me = person("quiet"); link(me); app.see(R.string.account_done, 20)
        val helper = Assistant(me, "Helper")
        runBlocking { tools.store.edit(app.projects().single().id, Edit.Rename("My balcony")) }
        Thread.sleep(3_000)
        assertTrue("nothing leaves while the app is used", "My garden" in helper.use("list_videos"))
        app.pressHome()
        app.until(20) { "My balcony" in helper.use("list_videos") }
        // Deleted here, gone there.
        runBlocking { tools.store.delete(app.projects().single().id) }
        exchange(); assertEquals("[]", helper.use("list_videos"))
        // Its words are erased with the account, the phone keeps its own.
        runBlocking { tools.store.add(Project(title = "Kept", createdAt = 1)) }
        assertTrue(me.go("/account/erase", mapOf("mine" to PASSWORD)).status in 200..303)
        exchange(); assertNull(tools.link.linked.value); assertEquals("Kept", app.projects().single().title)
    }

    @Test fun withoutAnAccountNothingIsSaid() {
        ServerSocket(0).use { ear ->
            ear.soTimeout = 4_000
            tools.link.server = "http://127.0.0.1:${ear.localPort}"
            app.start { add(Project(title = "My garden", createdAt = 1, sections = listOf(Section(name = "Open")))) }
            app.tap("My garden"); app.see("Open"); app.pressBack()
            app.tap(R.string.tab_settings); app.tap(R.string.account); app.see(R.string.account_begin)
            app.pressHome()
            assertThrowsTimeout { ear.accept() }
        }
    }

    @Test fun withoutNetworkEverythingElseStillWorks() {
        app.start(language = "fr") { add(Project(title = "Mon jardin", createdAt = 1, sections = listOf(Section(name = "Ouvrir")))) }
        val me = person("away"); link(me); app.see(R.string.account_done, 20); app.shot("linked-fr")
        // Nobody answers there.
        tools.link.server = "http://127.0.0.1:9"
        app.tap(R.string.account_now); app.see(R.string.account_failed, 30); app.shot("offline-fr")
        app.pressBack(); app.tap(R.string.tab_videos); app.tap("Mon jardin"); app.see("Ouvrir")
        runBlocking { tools.store.edit(app.projects().single().id, Edit.Rename("Mon balcon")) }
        // Back, everything goes at once.
        tools.link.server = server
        exchange(); assertTrue("Mon balcon" in Assistant(me, "Aide").use("list_videos"))
        // An answer this phone did not ask for opens nothing.
        forget(); assertFalse(runBlocking { tools.exchanges.linked(Uri.parse("${app.app.packageName}://back?code=stolen&state=x")) }); assertNull(tools.link.linked.value)
    }

    private fun assertThrowsTimeout(work: () -> Unit) { try { work() } catch (_: SocketTimeoutException) { return }; throw AssertionError("somebody called") }

    private companion object { const val PASSWORD = "a good password" }
}
