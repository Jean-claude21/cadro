package digital.kete.cadro

import android.Manifest
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.ui.clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Captions from a real voice (the phone's own), and the prompter. */
class SpeakTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()
    private fun only(): Project = app.projects().single()

    /** Null when this phone has no English voice of its own. */
    private fun spoken(text: String): File? {
        val ready = CountDownLatch(1); val done = CountDownLatch(1)
        var able = false
        val engine = TextToSpeech(app.app) { able = it == TextToSpeech.SUCCESS; ready.countDown() }
        try {
            if (!ready.await(20, TimeUnit.SECONDS) || !able || engine.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) return null
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) = Unit
                override fun onDone(id: String) = done.countDown()
                @Deprecated("Deprecated in Java") override fun onError(id: String) = done.countDown()
            })
            val file = File(app.app.filesDir, "spoken.wav")
            engine.synthesizeToFile(text, null, file, "one")
            return if (done.await(40, TimeUnit.SECONDS) && file.length() > 10_000) file else null
        } finally { engine.shutdown() }
    }

    private fun picture() = File(app.app.cacheDir, "p.jpg").also { f -> f.outputStream().use { android.graphics.Bitmap.createBitmap(540, 960, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }

    @Test fun whatIsSaidIsWrittenAndCorrected() {
        val file = spoken("Good morning everyone. Today we open the red door and look at the water.")
        assumeTrue("no voice on this phone", file != null)
        val still = Take(kind = TakeKind.PICTURE, file = picture().path, lengthMs = 0, keptMs = 6 * SECOND)
        app.start { add(Project(title = "Story", createdAt = 1, sections = listOf(Section(name = "One", takes = listOf(still), takeId = still.id)), sounds = listOf(Sound(id = "v", role = SoundRole.VOICE, file = file!!.path, lengthMs = 6 * SECOND)))) }
        app.tap("Story"); app.tap(R.string.texts); app.tap(R.string.captions)
        app.see(R.string.captions_title); app.shot("before")
        app.tap(R.string.captions_write)
        app.compose.waitUntil(120_000) { only().sound(SoundRole.VOICE)!!.captions != null }
        val lines = only().sound(SoundRole.VOICE)!!.captions!!
        val all = lines.joinToString(" ") { it.text }.lowercase()
        assertTrue("heard: $all", listOf("morning", "door", "water").count { it in all } >= 2)
        app.see(R.string.captions_show); app.shot("lines")
        app.compose.onNodeWithContentDescription(app.text(R.string.captions_line, clock(lines[0].fromMs))).performTextReplacement("Hello")
        app.compose.waitUntil(5_000) { only().sound(SoundRole.VOICE)!!.captions!![0].text == "Hello" }
        assertEquals(lines.drop(1), only().sound(SoundRole.VOICE)!!.captions!!.drop(1))
    }

    @Test fun anUnreadableSoundIsSaidNotSuffered() {
        val file = File(app.app.filesDir, "broken.m4a").apply { writeText("nothing") }
        app.start { add(Project(title = "Broken", createdAt = 1, sounds = listOf(Sound(id = "v", role = SoundRole.VOICE, file = file.path, lengthMs = SECOND)))) }
        app.tap("Broken"); app.tap(R.string.texts); app.tap(R.string.captions); app.tap(R.string.captions_write)
        app.see(R.string.captions_failed, 60)
    }

    @Test fun thePrompterShowsTheSentenceAndItsLength() {
        val words = List(15) { "word$it" }.joinToString(" ")
        app.start(settings = { it.copy(countdown = 3) }) { add(Project(title = "Say", createdAt = 1, sections = listOf(Section(id = "a", name = "Speech", plannedMs = 3 * SECOND, script = words)))) }
        app.tap("Say")
        app.compose.onAllNodes(hasText("Speech") and hasClickAction()).onFirst().performClick()
        app.tap(app.text(R.string.script_fit, app.text(R.string.seconds_short, "6")))
        app.compose.waitUntil(5_000) { only().sections[0].plannedMs == 6 * SECOND }
        app.shot("section"); app.device.pressBack()
        app.tap(R.string.video_film); app.see(R.string.film_touch_here, 25); app.see(words); app.shot("ready")
        app.tap(R.string.film_touch_here); app.see(R.string.film_recording, 15); Thread.sleep(2_500); app.see(words); app.shot("filming")
        app.see(R.string.film_kept, 20)
        app.tapIcon(R.string.film_leave)
        app.compose.waitUntil(15_000) { only().sections[0].take != null }
        assertNotNull(only().sections[0].take)
    }
}
