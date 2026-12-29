package digital.kete.cadro.domain

import digital.kete.cadro.domain.voice.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTest {
    private fun words(vararg w: Triple<String, Double, Double>) = w.map { Word(it.first, 1.0, it.second, it.third) }
    private fun take(kept: Long = 10_000, start: Long = 0) = Take(id = "t", kind = TakeKind.FILMED, file = "f", lengthMs = 12_000, startMs = start, keptMs = kept)
    private fun project(take: Take, text: String = "", sounds: List<Sound> = emptyList()) = Project(id = "p", title = "", createdAt = 0, sounds = sounds,
        sections = listOf(Section(id = "a", name = "a", text = text, takes = listOf(take), takeId = "t"), Section(id = "b", name = "b", takes = listOf(Take(id = "i", kind = TakeKind.PICTURE, file = "i", lengthMs = 0, keptMs = 2_000)), takeId = "i")))

    @Test fun wordsBecomeShortLinesThatBreakWithTheVoice() {
        val lines = captions(words(Triple("on", .5, .7), Triple("commence", .7, 1.2), Triple("maintenant", 2.5, 3.1)), offsetMs = 1_000)
        assertEquals(listOf("On commence", "Maintenant"), lines.map { it.text })
        assertEquals(Caption(1_500, 2_500, "On commence", listOf(1_500, 1_700)), lines[0])
        val long = captions(List(20) { Word("mot$it", 1.0, it * .3, it * .3 + .3) })
        assertTrue(long.all { it.text.length <= 34 })
        assertTrue("lines never overlap", long.zipWithNext().all { (a, b) -> a.toMs <= b.fromMs })
        assertTrue("a line in the middle of a sentence has no capital", long[1].text[0].isLowerCase())
        assertTrue(captions(emptyList()).isEmpty())
    }

    private fun levels(vararg parts: Pair<Long, Float>) = parts.flatMap { (ms, level) -> List((ms / 50).toInt()) { level } }

    @Test fun silencesAreFoundAroundWordsAndABreathIsKept() {
        val heard = levels(1_000L to .005f, 2_000L to .2f, 1_500L to .006f, 1_000L to .15f, 200L to .005f)
        assertEquals(listOf(Span(0, 820), Span(3_180, 4_320)), silentParts(heard, 50, 0, 5_700))
        assertEquals("only what is kept", listOf(Span(3_180, 4_320)), silentParts(heard, 50, 1_000, 5_000))
    }

    @Test fun nobodySpeaksNothingIsProposed() {
        assertTrue(silentParts(levels(5_000L to .004f), 50, 0, 5_000).isEmpty())
        assertTrue("steady noise", silentParts(levels(2_500L to .10f, 2_500L to .12f), 50, 0, 5_000).isEmpty())
        assertTrue(silentParts(emptyList(), 50, 0, 5_000).isEmpty())
    }

    @Test fun aCutMakesShotsThatFollowEachOther() {
        val p = project(take()).apply(Edit.CutSilences("a", listOf(Span(2_000, 3_000), Span(6_000, 8_000))))
        val line = Timeline.of(p)
        assertEquals(listOf(0L to 2_000L, 3_000L to 3_000L, 8_000L to 2_000L, 0L to 2_000L), line.shots.map { it.take.startMs to it.lengthMs })
        assertEquals(listOf(0L, 2_000L, 5_000L, 7_000L), line.shots.map { it.atMs })
        assertEquals(9_000L, line.lengthMs); assertEquals(line.lengthMs, p.totalMs)
        assertEquals(12_000L, Timeline.of(p.apply(Edit.CutSilences("a", emptyList()))).lengthMs)
    }

    @Test fun cuttingEverythingIsRefused() {
        assertEquals(10_000L, project(take()).apply(Edit.CutSilences("a", listOf(Span(0, 20_000)))).section("a")!!.lengthMs)
    }

    @Test fun theLengthChosenIsTheLengthSeen() {
        val p = project(take(8_000)).apply(Edit.CutSilences("a", listOf(Span(2_000, 3_000))))
        assertEquals(7_000L, p.section("a")!!.lengthMs)
        assertEquals(8_000L, p.apply(Edit.SetLength("a", 8_000)).section("a")!!.lengthMs)
    }

    @Test fun captionsFollowTheTakeThroughTrimsAndCuts() {
        val said = listOf(Caption(1_000, 2_000, "One"), Caption(2_200, 2_900, "gone"), Caption(3_500, 4_500, "Two"), Caption(5_000, 5_500, " "))
        val p = project(take(9_000, 500)).apply(Edit.PutCaptions("a", "t", said)).apply(Edit.CutSilences("a", listOf(Span(2_100, 3_000))))
        val shots = Timeline.of(p).shots
        assertEquals(listOf(Caption(500, 1_500, "One")), shots[0].captions)
        assertEquals(listOf(Caption(500, 1_500, "Two")), shots[1].captions)
        assertTrue(Timeline.of(p.apply(Edit.ShowCaptions(false))).shots.all { it.captions.isEmpty() })
        assertTrue(Timeline.of(p, withTexts = false).shots.all { it.captions.isEmpty() })
        assertTrue("a muted section says nothing", Timeline.of(p.apply(Edit.Mute("a", true))).shots.all { it.captions.isEmpty() })
    }

    @Test fun aStoryToldAfterwardsWins() {
        val voice = Sound(id = "v", role = SoundRole.VOICE, file = "v", lengthMs = 12_000, captions = listOf(Caption(9_500, 11_000, "Told")))
        val p = project(take(), sounds = listOf(voice)).apply(Edit.PutCaptions("a", "t", listOf(Caption(0, 1_000, "Said"))))
        val shots = Timeline.of(p).shots
        assertEquals(listOf(Caption(9_500, 10_000, "Told")), shots[0].captions)
        assertEquals("the line goes on over the next shot", listOf(Caption(0, 1_000, "Told")), shots[1].captions)
    }

    @Test fun captionsAndTextNeverShareAPlace() {
        val line = Timeline.of(project(take(), text = "Hello"))
        assertEquals(TextPosition.TOP, line.captionPlace(line.shots[0])); assertEquals(TextPosition.BOTTOM, line.captionPlace(line.shots[1]))
    }

    @Test fun aSentenceHasALength() { assertEquals(4_000L, sayingMs("Un deux trois quatre cinq, six sept huit neuf dix !")); assertEquals(0L, sayingMs("  ")) }

    @Test fun theWordBeingSaidIsKnown() {
        val line = captions(words(Triple("on", .5, .7), Triple("commence", .7, 1.2), Triple("ici", 1.3, 1.6))).single()
        assertEquals(listOf(500L, 700L, 1_300L), line.words)
        assertEquals(listOf(0, 0, 1, 1, 2), listOf(400L, 600, 700, 1_250, 1_900).map(line::wordAt))
        // Corrected by hand, or written before words had a time: shared by length.
        val fixed = line.copy(text = "On commence tout de suite")
        assertEquals(0, fixed.wordAt(line.fromMs)); assertEquals(4, fixed.wordAt(line.toMs)); assertEquals(1, fixed.wordAt((line.fromMs + line.toMs) / 2 - 200))
        // Cut and slowed down, the words follow.
        val p = Project(title = "p", createdAt = 0, captionMotion = CaptionMotion.WORD, sections = listOf(Take(id = "t", kind = TakeKind.FILMED, file = "/a", lengthMs = 4_000, startMs = 500, keptMs = 2_000, speed = 50, captions = listOf(line)).let { Section(id = "a", name = "a", takes = listOf(it), takeId = "t") }))
        assertEquals(listOf(0L, 400L, 1_600L), Timeline.of(p).shots.single().captions.single().words)
        assertEquals(CaptionMotion.WORD, Timeline.of(p).captionMotion)
    }
}
