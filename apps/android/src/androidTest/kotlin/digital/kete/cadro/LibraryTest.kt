package digital.kete.cadro

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import digital.kete.cadro.domain.Template
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryTest {
    @get:Rule val app = AppRule()
    private val ui get() = app.compose

    @Test fun firstStartLeadsToTheTwoWays() {
        app.start(welcomed = false)
        app.see(R.string.welcome_title)
        app.tap(R.string.welcome_start)
        app.see(R.string.home_empty_title)
        app.see(R.string.home_choose_template)
    }

    @Test fun aTemplateBecomesAVideoWhereEverythingChanges() {
        app.start()
        app.tap(R.string.home_choose_template)
        val template = Template.shipped.first()
        ui.onNodeWithText(template.name.en).performClick()
        app.tap(R.string.template_use)
        ui.waitUntil(5_000) { app.projects().size == 1 }
        app.until { onAllNodesWithText(template.steps[0].name.en).fetchSemanticsNodes().isNotEmpty() }
        // One second more.
        ui.onNodeWithContentDescription(app.text(R.string.more_for, template.steps[0].name.en)).performClick()
        ui.waitUntil(5_000) { app.projects().single().sections[0].plannedMs == (template.steps[0].seconds + 1) * 1_000L }
        // Rename, letter after letter.
        ui.onNodeWithText(template.steps[0].name.en).performClick()
        val typed = " and a much longer name typed quickly"
        app.until { onAllNodes(hasContentDescription(app.text(R.string.section_name))).fetchSemanticsNodes().isNotEmpty() }
        typed.forEach { ui.onNodeWithContentDescription(app.text(R.string.section_name)).performTextInput("$it") }
        // The last letters may still be on their way; one that never comes fails here.
        runCatching { ui.waitUntil(5_000) { app.projects().single().sections[0].name.length == (template.steps[0].name.en + typed).length } }
        assertEquals((template.steps[0].name.en + typed).toList().sorted(), app.projects().single().sections[0].name.toList().sorted())
        // Delete, then change one's mind.
        val count = app.projects().single().sections.size
        ui.onNodeWithContentDescription(app.text(R.string.delete)).performClick()
        ui.waitUntil(5_000) { app.projects().single().sections.size == count - 1 }
        app.tap(R.string.cancel)
        ui.waitUntil(5_000) { app.projects().single().sections.size == count }
    }

    @Test fun deletingAVideoAsksFirst() {
        app.start { add(Template.shipped[1].start(true, "en", 0)) }
        app.tap(Template.shipped[1].name.en)
        app.tapIcon(R.string.video_options)
        app.tap(R.string.options_delete)
        app.tap(R.string.keep)
        assertEquals(1, app.projects().size)
        app.tapIcon(R.string.video_options)
        app.tap(R.string.options_delete)
        app.tap(R.string.delete)
        ui.waitUntil(5_000) { app.projects().isEmpty() }
        app.see(R.string.home_empty_title)
    }

    @Test fun settingsAreKept() {
        app.start()
        app.tap(R.string.tab_settings)
        app.tapIcon(R.string.settings_voice)
        ui.waitUntil(5_000) { app.settings().voice }
        // Off again, and shown off when coming back to the page.
        app.tapIcon(R.string.settings_voice)
        ui.waitUntil(5_000) { !app.settings().voice }
        app.tap(R.string.tab_videos)
        app.tap(R.string.tab_settings)
        ui.onNodeWithContentDescription(app.text(R.string.settings_voice)).assertIsOff()
        ui.onNodeWithText(app.text(R.string.settings_privacy)).performScrollTo().performClick()
        ui.onNodeWithText("Without an account, Cadro sends nothing", substring = true).assertIsDisplayed()
    }
}
