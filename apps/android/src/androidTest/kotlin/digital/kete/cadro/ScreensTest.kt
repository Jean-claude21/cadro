package digital.kete.cadro

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.News
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.TextStyle
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** Walks through the screens and photographs them: light and dark, both languages, small phone with large text. */
class ScreensTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun night(on: Boolean) = instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(if (on) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) }

    @After fun reset() {
        night(false)
        app.device.executeShellCommand("settings put system font_scale 1.0")
        app.device.executeShellCommand("wm density reset")
    }

    @Test fun frenchLight() = walk("fr")

    @Test fun englishDark() { night(true); walk("en") }

    @Test fun smallPhoneLargeText() {
        val width = app.device.displayWidth
        // 320 dp wide, letters twice as large.
        app.device.executeShellCommand("wm density ${width * 160 / 320}")
        app.device.executeShellCommand("settings put system font_scale 2.0")
        walk("fr")
    }

    private fun picture(n: Int): Uri = File(app.app.cacheDir, "s$n.jpg").also { file ->
        val bitmap = Bitmap.createBitmap(1080, 1400, Bitmap.Config.ARGB_8888)
        val tones = listOf(Color.rgb(176, 92, 58), Color.rgb(86, 116, 92), Color.rgb(206, 168, 96), Color.rgb(70, 84, 120))
        Canvas(bitmap).apply { drawColor(tones[n % 4]); drawCircle(540f, 700f, 330f, Paint().apply { color = Color.rgb(244, 236, 224) }); drawCircle(540f, 700f, 200f, Paint().apply { color = tones[(n + 1) % 4] }) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.let(Uri::fromFile)

    private fun music(): Uri = File(app.app.cacheDir, "music.wav").also { file ->
        val samples = 20 * 16_000
        val data = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16_000).putInt(32_000).putShort(2).putShort(16).put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { data.putShort((sin(2 * PI * 220 * it / 16_000) * (.2 + .7 * kotlin.math.abs(sin(it / 5_000.0))) * 30_000).toInt().toShort()) }
        file.writeBytes(data.array())
    }.let(Uri::fromFile)

    private fun icon(id: Int, vararg args: Any) = app.tapIcon(id, *args)
    private fun back() = icon(R.string.back)

    private fun walk(language: String) {
        app.start(language = language) {
            val template = Template.shipped.first().start(true, language, 0)
            val sections = template.sections.mapIndexed { i, section ->
                if (i > 3) section else app.app.tools.importer.take(picture(i), section.plannedMs)!!.let { section.copy(takes = listOf(it), takeId = it.id, text = if (i == 1) section.text.ifEmpty { "Dix minutes à feu doux, sans couvercle" } else section.text) }
            }
            val music = app.app.tools.importer.music(music())!!
            add(template.copy(sections = sections, sounds = listOf(music), textStyle = TextStyle.LABEL))
            val logo = File(app.app.cacheDir, "logo.png").also { file -> file.outputStream().use { out -> Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).drawRoundRect(0f, 0f, 300f, 120f, 30f, 30f, Paint().apply { color = Color.WHITE }) }.compress(Bitmap.CompressFormat.PNG, 100, out) } }
            save(Brand(id = "aqua", name = "Aqua", dress = Dress(app.app.tools.importer.logo(Uri.fromFile(logo)), tint = 0x1C4ED8), createdAt = 2))
            save(Brand(id = "moss", name = "Moss", dress = Dress(tint = 0x2F9E44), createdAt = 1))
            add(Project(title = "Atelier", createdAt = 1, sections = listOf(Section(name = "Ouverture", plannedMs = 4 * SECOND))))
        }
        val name = Template.shipped.first().name.of(language)
        app.see(name); app.shot("01-home")
        app.tap(R.string.home_new); app.see(R.string.new_blank_text); app.shot("02-new")
        app.tap(R.string.import_title); app.see(R.string.import_paste); app.shot("24-import")
        app.compose.onNodeWithContentDescription(app.text(R.string.import_text)).performTextInput(if (language == "fr") "Durée : 20 secondes maximum\n- Ouvrir la boîte\n- Montrer le détail\n« Elle tient toute la journée »\nNe pas montrer d’autres marques" else "Length: 20 seconds at most\n- Open the box\n- Show the detail\n\"It lasts all day long\"\nDo not show other brands")
        app.see(R.string.import_create); app.shot("25-understood"); back()
        icon(R.string.ideas); app.see(R.string.ideas_empty); app.shot("26-ideas-empty")
        app.compose.onNodeWithContentDescription(app.text(R.string.ideas_new)).performTextInput(if (language == "fr") "D’abord je montre la table, ensuite je coupe le bois, enfin le résultat" else "First I show the table, then I cut the wood, finally the result")
        // The keyboard is up and still: only then does a button stay where it is touched.
        app.shot("35-ideas-typing"); app.tap(R.string.ideas_keep); app.see(R.string.ideas_film); app.shot("27-ideas"); back()
        app.tap(R.string.tab_templates); app.see(R.string.templates_guides); app.shot("03-templates")
        app.tap(Template.shipped[1].name.of(language)); app.see(R.string.template_use); app.shot("04-template"); back()
        app.tap(R.string.tab_settings); app.see(R.string.settings_filming); app.shot("05-settings"); app.tap(R.string.account); app.see(R.string.account_begin); app.shot("36-account"); back()
        app.tap(R.string.tab_videos); app.tap(name); app.see(R.string.sections); app.shot("06-video")
        val project = app.projects().first { it.title == name }
        // The brand, what was asked, and the video against it.
        runBlocking { app.app.tools.store.run { edit(project.id, Edit.SetBrand(brand("aqua")), Edit.AddAsks(if (language == "fr") listOf("Début plus court", "Logo plus grand") else listOf("Shorter start", "Larger logo"))); get(project.id)!!.let { p -> edit(project.id, Edit.CheckAsk(p.asks[0].id, true)) } } }
        icon(R.string.video_options); app.see(R.string.asks); app.shot("28-options"); app.tap(R.string.asks); app.see(R.string.asks_new); app.shot("29-asks"); back()
        icon(R.string.video_options); app.tap(R.string.post); app.see(R.string.post_copy_title); app.shot("37-post"); back()
        runBlocking { app.app.tools.store.edit(project.id, Edit.Announce(News("ChatGPT", lost = 1))) }; app.see(app.text(R.string.news_changed, "ChatGPT")); app.shot("38-prepared")
        runBlocking { app.app.tools.store.edit(project.id, Edit.Announce(null)) }
        icon(R.string.video_export); app.see(R.string.control); app.shot("30-control"); back()
        app.compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(app.text(R.string.transition)))
        app.tap(R.string.transition); app.see(R.string.transition_flash_text); app.shot("31-transition"); app.device.pressBack(); back()
        app.see("Moss"); app.shot("32-home-brands"); icon(R.string.brands); app.see("Aqua"); app.shot("33-brands")
        app.compose.onAllNodes(hasText("Aqua") and hasClickAction()).onFirst().performClick(); app.see(R.string.brand_look); app.shot("34-brand"); back(); back()
        app.tap(name); app.see(R.string.sections)
        app.compose.onAllNodes(hasText(project.sections[0].name) and hasClickAction()).onFirst().performClick()
        app.see(R.string.section_name); app.shot("07-section")
        app.device.pressBack()
        app.tap(R.string.video_add); app.see(R.string.add_empty); app.shot("08-add"); app.device.pressBack()
        icon(R.string.video_options); app.see(R.string.options_duplicate); app.shot("09-options"); app.device.pressBack()
        app.tap(R.string.texts); app.see(R.string.texts_show); app.shot("10-texts")
        val second = app.text(R.string.texts_see, project.sections[1].name)
        app.compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription(second))
        icon(R.string.texts_see, project.sections[1].name); app.see(R.string.text_zone); app.shot("11-text")
        app.tap(R.string.texts_style); app.see(R.string.style_apply); app.shot("12-style"); back(); back()
        app.tap(R.string.sound); app.see(R.string.sound_sections); app.shot("13-sound")
        app.tap(R.string.sound_your_music); app.see(R.string.music_part); Thread.sleep(1_500); app.shot("14-music"); back()
        icon(R.string.video_play); Thread.sleep(2_500); app.shot("15-play"); icon(R.string.close)
        icon(R.string.video_export); app.see(R.string.export_start); app.shot("16-export"); back()
        app.compose.onAllNodes(hasText(app.text(R.string.sections)) and hasClickAction()).onFirst().performClick()
        app.compose.onAllNodes(hasText(project.sections[0].name) and hasClickAction()).onFirst().performClick()
        app.tap(R.string.section_crop); app.see(R.string.crop_drift); app.shot("17-crop"); back()
        // Every screen of the guide, in the same three looks.
        app.app.tools.let { tools -> runBlocking { tools.settings.change { it.copy(guideAsked = false, check = true, chain = true, guide = false) } } }
        app.tap(R.string.home_continue); app.see(R.string.guide_ask_title, 20); app.shot("18-ask"); app.tap(R.string.guide_no)
        app.see(R.string.check_now, 20); app.shot("19-check")
        app.tapAny(R.string.check_skip, R.string.check_anyway); app.see(R.string.film_touch_here, 20); app.shot("20-ready")
        app.tapEither(R.string.guide_silent); app.see(R.string.guide_gap); app.shot("21-guide"); app.device.pressBack()
        app.tapEither(R.string.ghost); app.see(R.string.ghost_before); app.shot("22-overlay-pick")
        app.tap(R.string.ghost_before); app.see(R.string.ghost_place); app.shot("23-overlay")
    }
}
