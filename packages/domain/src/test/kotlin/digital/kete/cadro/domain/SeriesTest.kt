package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesTest {
    private val step = Step(Words.same("Show [nom]"), Words.same("Turn [Name] slowly"), Words.same("[nom]"), seconds = 4, script = Words.same("Here is [name]."))
    private val music = Sound(id = "m", role = SoundRole.MUSIC, file = "/m.mp3", lengthMs = 60_000)
    private val look = Dressing(Transition.ZOOM, Format.HORIZONTAL, 0x1C4ED8, "brand", music)
    private val template = Template("t", Words.same("Product"), listOf(step, Step(Words.same("Price"), seconds = 3)), mine = true, look = look)

    @Test fun aListIsUnderstoodAsItIsWritten() {
        assertEquals(Names(listOf("Red bag", "Blue bag", "2 kg pot")), namesIn("- Red bag\n\n2. Blue bag\n   2 kg pot  \n"))
        assertEquals(Names(listOf("Red bag"), repeated = 1), namesIn("Red bag\nred bag"))
        val many = namesIn((1..34).joinToString("\n") { "Item number $it" })
        assertEquals(30, many.names.size); assertEquals(4, many.beyond)
        assertEquals(Names(emptyList()), namesIn(" \n\n"))
    }

    @Test fun eachNameMakesItsOwnVideo() {
        val made = seriesOf(listOf("Red bag", "Cost \$1"), "Bags", 100) { template.start(false, "en", 100) }
        assertEquals(listOf("Red bag", "Cost \$1"), made.map { it.title })
        assertEquals("Show Red bag", made[0].sections[0].name)
        assertEquals("Turn Red bag slowly", made[0].sections[0].tip)
        assertEquals("Here is Cost \$1.", made[1].sections[0].script)
        assertEquals(1, made.mapNotNull { it.series }.distinct().size)
        assertEquals("every section is its own", 4, made.flatMap { it.sections }.map { it.id }.distinct().size)
        assertNotEquals(made[0].id, made[1].id)
        assertTrue(made.all { it.transition == Transition.ZOOM && it.format == Format.HORIZONTAL && it.dress.tint == 0x1C4ED8 && it.sound(SoundRole.MUSIC)!!.file == "/m.mp3" })
    }

    @Test fun aTemplateKeepsTheLookOnlyWhenAsked() {
        val project = template.start(false, "en", 0).copy(brandId = "brand")
        assertEquals("brand", Template.from(project, "Mine", true, true).look!!.brandId)
        assertEquals("/m.mp3", Template.from(project, "Mine", true, true).look!!.music!!.file)
        assertNull(Template.from(project, "Mine", true, true, keepLook = false).look)
    }

    @Test fun whatTravelsBelongsToNobody() {
        val text = TemplateFile.write(template)
        assertTrue("brand" !in text && "/m.mp3" !in text)
        assertEquals(Dressing(Transition.ZOOM, Format.HORIZONTAL, 0x1C4ED8), TemplateFile.read(text)!!.look)
        // A file made before looks existed.
        assertNull(TemplateFile.read(TemplateFile.write(template.copy(look = null)))!!.look)
    }

    @Test fun theHomeShowsASeriesOnce() {
        val made = seriesOf(listOf("A", "B"), "S", 10) { template.start(false, "en", 10) }
        val alone = Project(title = "Alone", createdAt = 5)
        val shown = entries(listOf(made[1], alone, made[0]))
        assertEquals(2, shown.size)
        val many = shown[0] as Entry.Many
        assertEquals(listOf("A", "B"), many.projects.map { it.title }); assertEquals(0, many.done); assertTrue(many.toExport.isEmpty())
        assertEquals(Entry.One(alone), shown[1])
    }
}
