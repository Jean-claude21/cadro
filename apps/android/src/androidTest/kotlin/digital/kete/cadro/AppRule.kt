package digital.kete.cadro

import android.app.LocaleManager
import android.graphics.Bitmap
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import digital.kete.cadro.domain.Project
import digital.kete.cadro.storage.ProjectStore
import digital.kete.cadro.storage.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File

/** Starts the real app on an empty phone, in English, and gives short words to drive it. */
class AppRule : TestRule {
    val compose: ComposeTestRule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app get() = instrumentation.targetContext.applicationContext as CadroApp
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    var scenario: ActivityScenario<MainActivity>? = null
    private var name = ""

    override fun apply(base: Statement, description: Description): Statement = compose.apply(
        object : Statement() {
            override fun evaluate() {
                name = "${description.testClass.simpleName}.${description.methodName}"
                // A slow machine makes the system complain over the app, and take what is touched.
                device.executeShellCommand("settings put global hide_error_dialogs 1")
                // The keyboard of the phone would hide the screens and move them while they are touched.
                val keyboards = device.executeShellCommand("ime list -s").lines().filter { it.isNotBlank() }
                keyboards.forEach { device.executeShellCommand("ime disable $it") }
                try { base.evaluate() } catch (e: Throwable) { shot("failed"); throw e } finally {
                    keyboards.forEach { device.executeShellCommand("ime enable $it") }
                    scenario?.close()
                }
            }
        },
        description,
    )

    fun start(welcomed: Boolean = true, language: String = "en", settings: (Settings) -> Settings = { it }, prepare: suspend ProjectStore.() -> Unit = {}) {
        runBlocking {
            projects().forEach { app.tools.store.delete(it.id) }
            app.tools.store.templates.first().forEach { app.tools.store.deleteTemplate(it.id) }
            app.tools.store.ideas.first().forEach { app.tools.store.deleteIdea(it.id) }
            app.tools.store.brands.first().forEach { app.tools.store.deleteBrand(it.id) }
            app.tools.settings.change { settings(Settings(welcomed = welcomed, voice = false, voiceTried = true, guideAsked = true, hints = false, check = false)) }
            app.tools.store.prepare()
        }
        if (Build.VERSION.SDK_INT >= 33) app.getSystemService(LocaleManager::class.java).run {
            applicationLocales = LocaleList.forLanguageTags(language)
            // The system tells the app a little later.
            val end = System.currentTimeMillis() + 5_000
            while (app.resources.configuration.locales[0].language != language && System.currentTimeMillis() < end) Thread.sleep(50)
        }
        else instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language)) }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        // A change of size or of letters made just before can make the system forget the language: ask again.
        if (Build.VERSION.SDK_INT >= 33) repeat(20) {
            var spoken = ""
            scenario!!.onActivity { spoken = it.resources.configuration.locales[0].language }
            if (spoken == language) return
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(if (it % 2 == 0) "" else language)
            Thread.sleep(500)
        }
    }

    fun projects(): List<Project> = runBlocking { app.tools.store.projects.first() }
    fun settings(): Settings = runBlocking { app.tools.settings.get() }
    fun text(id: Int, vararg args: Any): String {
        var text = ""
        scenario!!.onActivity { text = it.getString(id, *args) }
        return text
    }

    fun until(seconds: Int = 10, ready: ComposeTestRule.() -> Boolean) = compose.waitUntil(seconds * 1_000L) { compose.ready() }
    fun see(text: String, seconds: Int = 10) = until(seconds) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    fun see(id: Int, seconds: Int = 10) = see(text(id), seconds)
    /** The first of several, once there is one. */
    fun tapFirst(which: SemanticsMatcher) { until { onAllNodes(which).fetchSemanticsNodes().isNotEmpty() }; compose.onAllNodes(which).onFirst().performClick() }
    fun tap(text: String) { see(text); compose.onNodeWithText(text).touch() }
    fun tap(id: Int) = tap(text(id))
    fun tapIcon(id: Int, vararg args: Any) {
        val label = text(id, *args)
        until { onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(label).touch()
    }

    /** The check before filming goes on by itself when all is well; otherwise one of its two buttons does. */
    fun passCheck() {
        val ready = text(R.string.film_touch_here)
        val ways = listOf(text(R.string.check_skip), text(R.string.check_anyway))
        until(30) {
            onAllNodesWithText(ready).fetchSemanticsNodes().isNotEmpty().also { there -> if (!there) ways.any { way -> runCatching { onNodeWithText(way).performClick() }.isSuccess } }
        }
    }

    /** A button that keeps only its picture when letters are large. */
    fun tapEither(id: Int) {
        val label = text(id)
        until { onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() || onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithText(label).touch() else compose.onNodeWithContentDescription(label).touch()
    }

    /** What is lower in the page is brought into view first. */
    private fun SemanticsNodeInteraction.touch() { runCatching { performScrollTo() }; performClick() }

    /** Keeps a picture of the screen with the reports. */
    /** Complaints of the system that were there before they were forbidden: somebody else's, never ours. */
    private fun clear() {
        val wait = device.findObject(By.res("android", "aerr_wait")) ?: return
        if (!device.hasObject(By.pkg("android").textStartsWith("Cadro"))) wait.click()
    }
    fun pressBack() { clear(); device.pressBack() }
    fun pressHome() { clear(); device.pressHome() }

    fun shot(label: String) {
        clear()
        // One screen fades into the next.
        runCatching { compose.waitForIdle() }
        Thread.sleep(400)
        // In a test the screen is only drawn again when asked: a picture read meanwhile would not show.
        runCatching { compose.waitForIdle() }
        Thread.sleep(150)
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File) ?: app.externalCacheDir ?: return
        instrumentation.uiAutomation.takeScreenshot()?.let { picture -> File(folder.apply { mkdirs() }, "$name.$label.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }
}
