package digital.kete.cadro.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceTest {
    private fun said(text: String, confidence: Double = .95, from: Double = 0.0) =
        text.split(" ").mapIndexed { i, w -> Word(w, confidence, from + i * .3, from + i * .3 + .28) }

    @Test fun everyNumberIsUnderstoodInBothLanguages() {
        for (language in listOf("fr", "en")) {
            val phrases = Phrases.of(language)
            for (n in 1..60) assertEquals(Command(Order.FILM, n), Judge(phrases).judge(said(phrases.film(n)), 1.0)!!.command)
            Order.entries.forEach { assertEquals(Command(it), Judge(phrases).judge(said(phrases.word(it)), 1.0)!!.command) }
        }
        assertEquals("filme vingt et un secondes", Phrases.of("fr").film(21))
        assertEquals("record forty two seconds", Phrases.of("en").film(42))
    }

    @Test fun ordinaryTalkIsNotAnOrder() {
        val judge = Judge(Phrases.of("fr"))
        assertNull(judge.judge(said("[unk] filme cinq secondes"), 1.0)!!.command)
        assertNull(Judge(Phrases.of("fr")).judge(said("[unk] suivant"), 1.0)!!.command)
        assertNull(Judge(Phrases.of("en")).judge(said("keep [unk]"), 1.0)!!.command)
        assertNull(Judge(Phrases.of("fr")).judge(said("suivant", .8), 1.0)!!.command)
        assertNull(Judge(Phrases.of("fr")).judge(said("filme cinq secondes", .5), 1.0)!!.command)
    }

    @Test fun anOrderAfterAPauseCounts() {
        val words = said("[unk]") + said("filme dix secondes", from = .6)
        assertEquals(10, Judge(Phrases.of("fr")).judge(words, 2.0)!!.command!!.seconds)
    }

    @Test fun aSentenceCutInTwoIsJoinedButNotForLong() {
        val judge = Judge(Phrases.of("fr"))
        assertNull(judge.judge(said("filme cinq"), 1.0)!!.command)
        assertEquals(5, judge.judge(said("secondes", from = 1.5), 2.4)!!.command!!.seconds)
        assertNull(judge.judge(said("filme cinq"), 10.0)!!.command)
        assertNull(judge.judge(said("secondes", from = 14.0), 14.4)!!.command)
    }

    @Test fun aLoneFilmWaitsForANumber() {
        val judge = Judge(Phrases.of("en"))
        assertEquals(0.7, judge.patience("record")!!, 0.0)
        assertEquals(0.3, judge.patience("record five seconds")!!, 0.0)
        assertEquals(0.4, judge.patience("keep going")!!, 0.0)
        assertNull(judge.patience("record five"))
    }
}
