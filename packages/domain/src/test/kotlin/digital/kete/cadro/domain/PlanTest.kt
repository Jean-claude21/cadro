package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTest {
    private fun Plan.line() = sections.map { it.name to (it.plannedMs / SECOND).toInt() }

    @Test fun aListWithTimes() {
        val plan = readPlan("Mon nouveau sac\n1. L'accroche (3 s) : montre le sac de près\n2. Les poches - 5 secondes - ouvre-les une par une\n- Porté dans la rue 8s\n- La fin")
        assertEquals("Mon nouveau sac", plan.title)
        assertEquals(listOf("L'accroche" to 3, "Les poches" to 5, "Porté dans la rue" to 8, "La fin" to 5), plan.line())
        assertEquals("montre le sac de près", plan.sections[0].tip); assertEquals("ouvre-les une par une", plan.sections[1].tip)
        assertEquals(21, plan.seconds)
    }

    @Test fun momentsBecomeLengths() = assertEquals(listOf("Hook" to 3, "Problem" to 5, "Call to action" to 7), readPlan("[0:00-0:03] Hook\n0:03 - 0:08: Problem\n(0:08–0:15) Call to action").line())

    @Test fun aTableFromAnAssistant() {
        val plan = readPlan("## Video plan\n\n| Name | Time | Tip | Text | Say |\n|---|---|---|---|---|\n| Intro | 4 s | Dress at the lens | \"Three tips\" | Hello everyone |\n| Detail | 6 s | Get close | - | |")
        assertEquals("Video plan", plan.title)
        assertEquals(listOf("Intro" to 4, "Detail" to 6), plan.line())
        plan.sections[0].let { assertEquals("Dress at the lens", it.tip); assertEquals("Three tips", it.text); assertEquals("Hello everyone", it.script) }
        plan.sections[1].let { assertEquals("Get close", it.tip); assertEquals("", it.text) }
    }

    @Test fun theFormAskedToAnAssistantIsUnderstood() {
        val plan = readPlan("L'ouverture | 4 s | Face à la caméra | Trois idées | Bonjour à tous\nLe geste | 6 s | De près | | ")
        assertEquals(listOf("L'ouverture" to 4, "Le geste" to 6), plan.line())
        assertEquals("Bonjour à tous", plan.sections[0].script); assertEquals("De près", plan.sections[1].tip); assertEquals("", plan.sections[1].text)
    }

    @Test fun namedLinesBelongToTheSectionAbove() {
        val plan = readPlan("**Plan 1 : La porte** (4 s)\nVisuel : elle s'ouvre lentement\nTexte : « Bienvenue »\nVoix off : Entrez donc\nLieu : L'entrée\nLumière douce le matin\nPlan 2 : Le salon 6 s")
        assertEquals(listOf("La porte" to 4, "Le salon" to 6), plan.line())
        plan.sections[0].let { assertEquals("elle s'ouvre lentement Lumière douce le matin", it.tip); assertEquals("Bienvenue", it.text); assertEquals("Entrez donc", it.script); assertEquals("L'entrée", it.place) }
    }

    @Test fun aSpokenIdeaIsCutWhereItMovesOn() {
        assertEquals(listOf("Je montre la table", "Je coupe le bois", "On voit le résultat"), readPlan("je montre la table ensuite je coupe le bois et puis on voit le résultat").sections.map { it.name })
        assertEquals(listOf("Show the box", "Open it", "Smile"), readPlan("First show the box, then open it. Finally smile").sections.map { it.name })
    }

    @Test fun nothingIsLostNorInvented() {
        val long = "Une phrase vraiment très longue qui explique tout ce qu'il faut faire devant la caméra"
        readPlan("- $long").sections.single().let { assertTrue(it.name.length <= 44); assertTrue(long in it.tip) }
        assertTrue(readPlan("").sections.isEmpty()); assertTrue(readPlan(" \n - \n").sections.all { it.name.isNotBlank() })
        assertEquals(60, readPlan(List(200) { "- ligne $it" }.joinToString("\n")).sections.size)
        readPlan("Titre\nIl faut de la lumière\nÀ filmer :\n- Un").let { assertEquals("Titre", it.title); assertEquals("Il faut de la lumière", it.sections[0].tip) }
        assertEquals("a time out of bounds is brought back", 60, readPlan("- Long 90 s").line()[0].second)
    }

    @Test fun aRequestGivesItsRulesAndItsSections() {
        val text = """
            Campagne gourde Aqua
            Durée : 20 à 30 secondes maximum
            À montrer :
            - Ouvrir la gourde d'une main
            - La remplir à la fontaine
            - La glisser dans un sac
            Phrase obligatoire : « Elle garde le froid toute la journée »
            Ne pas montrer d'autres marques.
            #aqua @aqua.officiel
        """.trimIndent()
        val plan = readBrief(text)
        assertEquals("Campagne gourde Aqua", plan.title)
        assertEquals(listOf("Ouvrir la gourde d'une main", "La remplir à la fontaine", "La glisser dans un sac"), plan.sections.map { it.name })
        assertEquals(30, plan.seconds)
        val brief = plan.brief!!
        assertEquals(20, brief.minSeconds); assertEquals(30, brief.maxSeconds)
        assertEquals(listOf("Elle garde le froid toute la journée"), brief.say); assertEquals(listOf("Ne pas montrer d'autres marques"), brief.avoid)
        assertEquals(listOf("#aqua", "@aqua.officiel"), brief.tags); assertEquals(text, brief.text)
        assertTrue("the sentence is ready to be said", "Elle garde le froid" in plan.sections.last().script || "Elle garde le froid" in plan.sections.last().tip)
    }

    @Test fun aTemplateTravels() {
        val mine = Template("x", Words.same("Le mien"), listOf(Step(Words.same("Un"), seconds = 4, script = Words.same("Bonjour"), place = Words.same("Table"), part = Part.START), Step(Words.same("Deux"), Words.same("De près"), seconds = 6)), mine = true)
        val read = TemplateFile.read(TemplateFile.write(mine))!!
        assertNotEquals(mine.id, read.id); assertEquals(mine.copy(id = read.id), read)
        val project = read.start(false, "en", 0)
        assertEquals(Part.START, project.sections[0].part); assertEquals("Bonjour", project.sections[0].script)
    }

    @Test fun aStrangeFileIsRefused() {
        listOf("", "hello", "{}", "[1]", """{"cadro":9,"template":{"id":"a","name":{"fr":"x"},"steps":[{"name":{},"seconds":3}]}}""", """{"cadro":1,"template":{"id":"a","name":{"fr":"x"},"steps":[]}}""",
            """{"cadro":1,"template":{"id":"a","name":{"fr":"x"},"steps":[{"name":{},"seconds":9000}]}}""", " ".repeat(300_000)).forEach { assertNull(it.take(80), TemplateFile.read(it)) }
    }
}
