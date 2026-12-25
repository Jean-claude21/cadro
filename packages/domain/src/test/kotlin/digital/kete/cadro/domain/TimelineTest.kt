package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private fun section(name: String, ms: Long, text: String = "") = Take(kind = TakeKind.FILMED, file = name, lengthMs = 20_000, startMs = 1_000, keptMs = ms).let {
        Section(id = name, name = name, text = text, takes = listOf(it), takeId = it.id)
    }
    private val project = Project(title = "T", createdAt = 0, sections = listOf(section("a", 2_000, "Hello"), Section(name = "empty"), section("b", 3_000, "To do …")))

    @Test fun onlyFilledSectionsFollowEachOther() {
        val line = Timeline.of(project)
        assertEquals(listOf(0L, 2_000L), line.shots.map { it.atMs })
        assertEquals(5_000L, line.lengthMs)
        assertEquals(listOf("Hello", ""), line.shots.map { it.text })
        assertEquals("b", line.shotAt(2_000)!!.section.id)
        assertEquals(listOf("", ""), Timeline.of(project, withTexts = false).shots.map { it.text })
    }

    @Test fun mutedSectionsAndSilencedMomentsAreQuiet() {
        val said = project.sections[0].let { it.copy(takes = listOf(it.take!!.copy(silences = listOf(Span(1_500, 2_000))))) }
        val line = Timeline.of(project.copy(sections = listOf(said, project.sections[2])).apply(Edit.Mute("b", true)))
        assertEquals(1f, line.filmedGain(400))
        assertEquals(0f, line.filmedGain(700))
        assertEquals(1f, line.filmedGain(1_000))
        assertEquals(0f, line.filmedGain(2_500))
    }

    @Test fun soundsStopWithTheVideoAndGoDownUnderTheVoice() {
        val line = Timeline.of(
            project.apply(Edit.PutSound(Sound(role = SoundRole.VOICE, file = "v", lengthMs = 9_000, speech = listOf(Span(1_000, 2_000)))))
                .apply(Edit.PutSound(Sound(role = SoundRole.MUSIC, file = "m", lengthMs = 90_000, fromMs = 4_000, volume = 50, lowerUnderVoice = true, fadeOut = true))),
        )
        val music = line.layers.single { it.sound.role == SoundRole.MUSIC }
        assertEquals(5_000L, music.lengthMs)
        assertEquals(.5f, line.layerGain(music, 0), .001f)
        assertEquals(.1f, line.layerGain(music, 1_500), .001f)
        assertEquals(.2f, line.filmedGain(1_500), .001f)
        assertEquals(.25f, line.layerGain(music, 4_250), .001f)
        assertEquals(0f, line.layerGain(music, 5_000))
    }

    @Test fun speechIsFoundAndJoined() {
        val levels = List(100) { if (it in 10..20 || it in 24..30 || it == 80) .2f else .001f }
        assertEquals(listOf(Span(1_000, 3_100)), speechSpans(levels, 100).filter { it.toMs - it.fromMs > 150 })
    }

    @Test fun textsToReview() {
        assertEquals(TextIssue.TO_COMPLETE, project.sections[2].textIssue)
        assertEquals(TextIssue.TOO_LONG, section("x", 1_000, "Much too long to read").textIssue)
        assertNull(project.sections[0].textIssue)
    }

    @Test fun templatesGiveAReadyProjectAndComeBack() {
        assertEquals(5, Template.shipped.size)
        Template.shipped.forEach { t ->
            listOf(true, false).forEach { short ->
                listOf("fr", "en").forEach { language ->
                    val p = t.start(short, language, 0)
                    assertEquals(t.seconds(short) * SECOND, p.totalMs)
                    assertTrue(p.sections.all { it.name.isNotBlank() && it.tip.isNotBlank() })
                }
            }
            assertTrue(t.seconds(true) < t.seconds(false))
        }
        val mine = Template.from(project, "Mine", keepTips = false, keepTexts = true)
        assertEquals(listOf(2, 5, 3), mine.steps.map { it.seconds })
        assertEquals("Hello", mine.start(false, "fr", 0).sections[0].text)
        assertTrue(mine.start(false, "en", 0).files().isEmpty())
    }
}
