package digital.kete.cadro.features.brands

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Ask
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Frame
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.Slides
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Corner
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.TextStyle
import digital.kete.cadro.domain.inkOn
import digital.kete.cadro.media.LogoOnVideo
import digital.kete.cadro.media.TextOnVideo
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.date
import digital.kete.cadro.ui.filled
import digital.kete.cadro.ui.project
import java.io.File
import kotlinx.coroutines.launch

/** Where a brand can lead. */
interface BrandPaths {
    fun back()
    fun video(id: String)
    fun film(brand: Brand)
}

/** One folder per brand: whom the videos are for, and how they look. */
@Composable
fun Brands(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val tools = LocalTools.current
    val brands by remember { tools.store.brands }.collectAsStateWithLifecycle(null)
    val projects by remember { tools.store.projects }.collectAsStateWithLifecycle(emptyList())
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val list = brands ?: return
    Page {
        TopLine(stringResource(R.string.brands), onBack, stringResource(R.string.back))
        if (list.isEmpty()) Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Message(stringResource(R.string.brands_empty), stringResource(R.string.brands_empty_text)) }
        else LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            items(list, { it.id }) { brand ->
                Column(Modifier.animateItem()) {
                    val count = projects.count { it.brandId == brand.id }
                    Item(brand.name, detail = if (count == 0) stringResource(R.string.brand_no_video) else pluralStringResource(R.plurals.videos_count, count, count), onClick = { onOpen(brand.id) }, minHeight = 72.dp, lead = { Badge(brand) })
                    Line()
                }
            }
        }
        Foot { Action(stringResource(R.string.brand_new), { name = ""; naming = true }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Plus) }
    }
    if (naming) Sheet({ naming = false }) {
        Field(name, { name = it }, stringResource(R.string.brand_name), maxLength = 60)
        Action(stringResource(R.string.brand_create), {
            val brand = Brand(name = name.trim(), createdAt = System.currentTimeMillis())
            naming = false
            tools.scope.launch { tools.store.save(brand); onOpen(brand.id) }
        }, Modifier.fillMaxWidth().padding(top = 14.dp), Look.PRIMARY, enabled = name.isNotBlank())
    }
}

/** The logo of a brand, or the first letter of its name on its colour. */
@Composable
private fun Badge(brand: Brand) {
    val tint = brand.dress.tint
    Box(Modifier.size(48.dp).clip(Medium).background(if (brand.dress.logo != null) palette.soft else tint?.let(::colour) ?: palette.accent), Alignment.Center) {
        val logo = brand.dress.logo
        if (logo != null) Picture(File(logo), Modifier.fillMaxSize().padding(7.dp), scale = ContentScale.Fit)
        else Text(brand.name.take(1).uppercase(), color = tint?.let { colour(inkOn(it)) } ?: palette.onAccent, style = Type.title)
    }
}

private fun colour(rgb: Int) = Color(0xFF000000.toInt() or rgb)

private val TINTS = listOf(0x161617, 0xD92D20, 0xE8590C, 0xF5C518, 0x2F9E44, 0x0B7285, 0x1C4ED8, 0x6D28D9, 0xD6336C, 0x7A4A2B)

/** Everything a brand puts on its videos, seen at once, and its videos. */
@Composable
fun BrandPage(id: String, paths: BrandPaths) {
    val tools = LocalTools.current
    val brands by remember { tools.store.brands }.collectAsStateWithLifecycle(null)
    val projects by remember { tools.store.projects }.collectAsStateWithLifecycle(emptyList())
    var erasing by rememberSaveable { mutableStateOf(false) }
    val brand = (brands ?: return).find { it.id == id } ?: return LaunchedEffect(Unit) { paths.back() }
    val videos = projects.filter { it.brandId == id }
    fun save(changed: Brand) { tools.scope.launch { tools.store.save(changed) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) tools.scope.launch { tools.importer.logo(uri)?.let { logo -> tools.store.brand(id)?.let { tools.store.save(it.copy(dress = it.dress.copy(logo = logo))) } } }
    }
    Page(Modifier.imePadding()) {
        TopLine(brand.name, paths::back, stringResource(R.string.back)) { IconAction(Icon.Trash, stringResource(R.string.brand_delete), { erasing = true }) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            val style = brand.textStyle ?: TextStyle.LABEL
            Frame(videos.firstNotNullOfOrNull { it.filled.firstOrNull()?.take }?.let { thumbOf(it.shownFile) }, 300.dp, Modifier.align(Alignment.CenterHorizontally), brand.format) {
                TextOnVideo(stringResource(R.string.style_sample), style, TextPosition.BOTTOM, dress = brand.dress)
                LogoOnVideo(brand.dress)
            }
            Heading(stringResource(R.string.brand_look))
            Field(brand.name, { if (it.isNotBlank()) save(brand.copy(name = it)) }, stringResource(R.string.brand_name), maxLength = 60)
            val logo = brand.dress.logo
            Item(
                stringResource(R.string.brand_logo), Modifier.padding(top = 8.dp), detail = stringResource(if (logo == null) R.string.brand_logo_none else R.string.brand_logo_text),
                trail = { if (logo == null) Action(stringResource(R.string.brand_logo_pick), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, look = Look.SMALL) else Action(stringResource(R.string.brand_logo_remove), { save(brand.copy(dress = brand.dress.copy(logo = null))) }, look = Look.SMALL) },
            )
            if (logo != null) Choice(listOf(Corner.LEFT to stringResource(R.string.brand_left), Corner.RIGHT to stringResource(R.string.brand_right)), brand.dress.corner, { save(brand.copy(dress = brand.dress.copy(corner = it))) })
            Text(stringResource(R.string.brand_tint), Modifier.padding(top = 14.dp), style = Type.strong)
            Quiet(stringResource(R.string.brand_tint_text), Modifier.padding(bottom = 6.dp))
            Tints(brand.dress.tint) { save(brand.copy(dress = brand.dress.copy(tint = it))) }
            Text(stringResource(R.string.texts_style), Modifier.padding(top = 14.dp, bottom = 6.dp), style = Type.strong)
            Slides(listOf(TextStyle.LABEL to stringResource(R.string.style_label), TextStyle.BAND to stringResource(R.string.style_band), TextStyle.CLEAN to stringResource(R.string.style_clean), TextStyle.LARGE to stringResource(R.string.style_large)), style, { save(brand.copy(textStyle = it)) })
            Text(stringResource(R.string.format), Modifier.padding(top = 14.dp, bottom = 6.dp), style = Type.strong)
            Choice(listOf(Format.VERTICAL to stringResource(R.string.format_vertical), Format.HORIZONTAL to stringResource(R.string.format_horizontal)), brand.format, { save(brand.copy(format = it)) })
            Quiet(stringResource(R.string.brand_format_text), Modifier.padding(top = 6.dp))
            if (videos.isNotEmpty()) Heading(stringResource(R.string.brand_videos))
            videos.forEachIndexed { i, project ->
                if (i > 0) Line()
                val last = project.history.firstOrNull()
                Item(project.title, detail = if (last != null) stringResource(R.string.delivery_on, last.delivery, date(last.at)) else filled(project), onClick = { paths.video(project.id) }, lead = { Picture(project.filled.firstOrNull()?.take?.let { thumbOf(it.shownFile) }, Modifier.size(44.dp, 56.dp).clip(Medium)) })
            }
        }
        Foot { Action(stringResource(R.string.brand_film), { paths.film(brand) }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Plus) }
    }
    if (erasing) Ask(stringResource(R.string.brand_delete_title, brand.name), stringResource(R.string.brand_delete_text), { erasing = false }) {
        Action(stringResource(R.string.keep), { erasing = false }, Modifier.fillMaxWidth())
        Action(stringResource(R.string.delete), { erasing = false; tools.scope.launch { tools.store.deleteBrand(id) } }, Modifier.fillMaxWidth(), Look.BAD)
    }
}

/** Usual colours, or the exact one of the brand. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tints(tint: Int?, onTint: (Int?) -> Unit) = Column {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
        (listOf(null) + TINTS).forEach { each ->
            val label = each?.let(::code) ?: stringResource(R.string.brand_no_tint)
            Box(Modifier.size(48.dp).clip(CircleShape).selectable(each == tint, role = Role.RadioButton) { onTint(each) }.semantics { contentDescription = label }, Alignment.Center) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(each?.let(::colour) ?: palette.panel).border(1.dp, palette.line2, CircleShape), Alignment.Center) {
                    if (each == tint) Glyph(Icon.Check, 18.dp, each?.let { colour(inkOn(it)) } ?: palette.text) else if (each == null) Glyph(Icon.Close, 14.dp, palette.text2)
                }
            }
        }
    }
    Field(tint?.let(::code).orEmpty(), { typed -> typed.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let(onTint) }, stringResource(R.string.brand_code), Modifier.padding(top = 8.dp), hint = "#1C4ED8", maxLength = 7)
}

private fun code(tint: Int) = "#%06X".format(tint)
