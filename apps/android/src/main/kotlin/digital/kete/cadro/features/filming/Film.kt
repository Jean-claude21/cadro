package digital.kete.cadro.features.filming

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import digital.kete.cadro.R
import digital.kete.cadro.camera.CameraPicture
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Ask
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Huge
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Small
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Thumb
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.filming.Advice
import digital.kete.cadro.domain.voice.Order
import digital.kete.cadro.domain.voice.Phrases
import digital.kete.cadro.ui.DarkScreen
import digital.kete.cadro.ui.GuideSheet
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.language
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.number
import digital.kete.cadro.ui.short
import kotlinx.coroutines.launch

/** Where filming can lead. */
interface FilmPaths {
    fun leave()
    fun finished(chained: Boolean)
    fun fill(section: String)
    fun addMedia()
}

@Composable
fun Film(id: String, section: String?, blank: Boolean, interrupted: Boolean, paths: FilmPaths, batch: Batched? = null) = DarkScreen {
    val tools = LocalTools.current
    val language = language()
    val resources = LocalContext.current.resources
    val locale = locale()
    val model = viewModel { FilmingModel(tools, id, section, blank, interrupted, language, { resources.getString(R.string.section_n, it) }, batch) { line, side -> spoken(resources, locale, line, side) } }
    val session = model.session.collectAsStateWithLifecycle().value
    val around by model.around.collectAsStateWithLifecycle()
    val asked by model.asked.collectAsStateWithLifecycle()
    val guide by model.guide.collectAsStateWithLifecycle()
    val director by model.director.collectAsStateWithLifecycle()
    val directing = director?.state?.collectAsStateWithLifecycle()?.value ?: Directing()
    val owner = LocalLifecycleOwner.current
    val activity = LocalActivity.current
    val scope = tools.scope
    LifecycleStartEffect(Unit) {
        scope.launch { model.cameraReady(model.camera.open(owner)); model.session.value?.refresh() }
        model.listen()
        model.touch()
        onStopOrDispose { model.session.value?.interrupt(); model.deafen() }
    }
    Awake(activity, around.asleep)
    if (session == null) return@DarkScreen Box(Modifier.fillMaxSize().background(Color.Black))
    val state by session.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.stage) { if (state.stage == Stage.Finished) paths.finished(director?.chained == true) }
    Turning(activity, state.project?.format == Format.HORIZONTAL, state.live) { model.camera.turned = it }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var guiding by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var placing by rememberSaveable { mutableStateOf(false) }
    var ghost by rememberSaveable { mutableStateOf<String?>(null) }
    var strength by rememberSaveable { mutableFloatStateOf(.45f) }
    BackHandler(placing) { placing = false }
    BackHandler(state.live) { if (state.stage is Stage.Counting) session.cancel() else session.stop() }

    Box(Modifier.fillMaxSize().background(palette.panel).clickable(null, null) { model.touch() }) {
        val dim = (state.stage == Stage.Ready && directing.gap != null) || state.stage is Stage.Counting || state.stage == Stage.Interrupted || state.stage == Stage.Full || state.stage == Stage.Failed
        val byTouch = state.stage == Stage.Ready && around.hearing != Hearing.ON && around.hearing != Hearing.STARTING
        val textFrom = if (LocalDensity.current.fontScale > 1.3f) .16f else if (byTouch) .33f else .42f
        CameraPicture(model.camera, Modifier.fillMaxSize())
        // Help to take place: gone as soon as the action is filmed.
        if (state.stage == Stage.Ready || state.stage is Stage.Counting) ghost?.let { GhostPicture(it, strength, model.camera.front) }
        Box(
            Modifier.fillMaxSize().background(
                if (dim) Brush.verticalGradient(listOf(Color(0xAD000000), Color(0xAD000000)))
                else veil(textFrom),
            ),
        )
        val view = View(state, around, session, model, paths, batch, guide, directing, { director?.hold() }) { choosing = true }
        val wide = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
        val large = LocalDensity.current.fontScale > 1.3f || wide
        view.wide = wide
        if (large) view.helps = { Helps(guide.on, ghost != null, { guiding = true }, { picking = true }, compact = true) }
        when (val stage = state.stage) {
            Stage.Ready -> if (asked == false) AskGuide(paths::leave, model::answer)
            else if (directing.check != null) Checking(directing.check, paths::leave, { director?.check() }) { director?.pass() }
            else if (placing) PlaceGhost(strength, { strength = it }, { picking = true }) { placing = false }
            else if (directing.gap != null) view.Between(directing.gap)
            else if (around.hearing == Hearing.ON || around.hearing == Hearing.STARTING) view.Ready() else view.ByTouch()
            is Stage.Counting -> view.Counting(stage.left)
            is Stage.Recording -> view.Recording(stage.leftSeconds)
            is Stage.Kept -> view.Kept(stage.canContinue)
            is Stage.Over -> view.Over(stage.seconds)
            Stage.Interrupted -> view.Interrupted()
            Stage.Full -> view.Full()
            Stage.Failed -> view.Failed { scope.launch { model.cameraReady(model.camera.open(owner)); session.choose(state.sectionId) } }
            Stage.Finished -> Unit
        }
        if (state.stage == Stage.Ready && asked == true && directing.check == null && !placing) {
            if (directing.advice != null) Marks(directing.advice, model.tilt.collectAsStateWithLifecycle().value)
            if (directing.gap == null && !large) Helps(guide.on, ghost != null, { guiding = true }, { picking = true }, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(top = 62.dp, end = 12.dp))
        }
        // Between the lens and the face, and only on the screen.
        val script = state.section?.script.orEmpty()
        if (guide.prompter && script.isNotBlank() && !placing && directing.check == null && directing.gap == null && asked == true && (state.stage == Stage.Ready || state.stage is Stage.Counting || state.stage is Stage.Recording))
            Prompter(script, state.stage is Stage.Recording, state.section!!.plannedMs, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 60.dp, start = 16.dp, end = if (state.stage == Stage.Ready) 88.dp else 16.dp))
        if (around.asleep) view.Asleep()
    }
    if (guiding) GuideSheet { guiding = false; model.touch() }
    if (picking) PickGhost(model.ghosts.collectAsStateWithLifecycle().value, ghost, { picking = false }) { picking = false; ghost = it?.file; placing = it != null; model.touch() }
    if (choosing) Choosing(state, { choosing = false }, { choosing = false; session.choose(it) }) { choosing = false; paths.addMedia() }
}

/** White text must be readable over any picture, even a white wall: the veil is thick from where the text begins. */
private fun veil(from: Float) = Brush.verticalGradient(0f to Color(0xB8000000), from * .5f to Color(0x33000000), from * .75f to Color(0x33000000), from to Color(0x94000000), .74f to Color(0xD9000000))

/** A lying video is filmed with the phone lying, on either side. Nothing turns while the camera records. */
@Composable
private fun Turning(activity: Activity?, lying: Boolean, live: Boolean, onTurned: (Int) -> Unit) {
    val context = LocalContext.current
    if (activity == null) return
    DisposableEffect(activity, lying, live) {
        activity.requestedOrientation = if (!lying) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else if (live) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { }
    }
    fun read() = onTurned(ContextCompat.getDisplayOrDefault(context).rotation)
    // The screen can say it turned before this window did, and answer the old side: read again once the window has turned.
    val turned = LocalConfiguration.current
    LaunchedEffect(turned, lying) { read() }
    DisposableEffect(activity) {
        val screens = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = Unit
            override fun onDisplayChanged(id: Int) = read()
        }
        read()
        screens.registerDisplayListener(listener, null)
        onDispose { screens.unregisterDisplayListener(listener); activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
}

/** The screen stays on while filming, and goes nearly dark while waiting. */
@Composable
private fun Awake(activity: Activity?, asleep: Boolean) {
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(activity, asleep) {
        fun light(value: Float) = activity?.window?.run { attributes = attributes.apply { screenBrightness = value } }
        if (asleep) light(0.05f)
        onDispose { light(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
}

/** Where a session over several videos is: [title] is the video being filmed. */
data class Batched(val title: String, val at: Int, val of: Int, val chained: Boolean)

private class View(val state: Filming, val around: Around, val session: Session, val model: FilmingModel, val paths: FilmPaths, val batch: Batched?, val guide: Guide, val directing: Directing, val onHold: () -> Unit, val onChoose: () -> Unit) {
    /** With large letters, there is no room beside the words: the helps go to the top. */
    var helps: (@Composable () -> Unit)? = null
    /** The phone lies: words on one side, what is touched on the other. */
    var wide = false
    private val project get() = state.project
    private val section get() = state.section

    @Composable private fun words() = Phrases.of(language())
    @Composable private fun name() = section?.name ?: stringResource(R.string.section_n, (project?.sections?.size ?: 0) + 1)

    @Composable
    private fun Top() = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 20.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        IconAction(Icon.Close, stringResource(R.string.film_leave), paths::leave)
        val project = project
        val helps = helps?.takeIf { state.stage == Stage.Ready && directing.gap == null }
        if (helps != null) { Spacer(Modifier.weight(1f)); helps(); if (batch != null) Figure(stringResource(R.string.film_progress, batch.at, batch.of), Modifier.padding(start = 6.dp)) else if (project != null) Figure(stringResource(R.string.film_progress, project.filled.size, project.sections.size), Modifier.padding(start = 6.dp)) }
        else if (batch != null) {
            Text(batch.title, Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Figure(stringResource(R.string.film_progress, batch.at, batch.of), Modifier.padding(start = 6.dp))
        } else if (project != null && project.sections.isNotEmpty()) {
            Band(project, Modifier.weight(1f), 26.dp, state.sectionId)
            Figure(stringResource(R.string.film_progress, project.filled.size, project.sections.size), Modifier.padding(start = 6.dp))
        }
    }

    /** [hands]: what is touched, under the words, or beside them when the phone lies. */
    @Composable private fun Screen(hands: @Composable () -> Unit, words: @Composable ColumnScope.() -> Unit) =
        if (wide) Row(Modifier.fillMaxSize().safeDrawingPadding(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = 14.dp), content = words)
            Column(Modifier.width(300.dp)) { hands() }
        } else Column(Modifier.fillMaxSize().safeDrawingPadding()) { Column(Modifier.weight(1f), content = words); hands() }
    @Composable private fun big() = if (wide) Modifier.heightIn(max = 130.dp) else Modifier
    @Composable private fun ColumnScope.Space() = Spacer(Modifier.weight(1f))
    @Composable private fun Text1(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(text, modifier.padding(top = 6.dp), style = Type.info, textAlign = align)

    @Composable
    fun Ready() = Screen({ Controls() }) {
        Top(); Space()
        val advice = directing.advice
        val line = directing.line
        if (advice != null) Column(Modifier.padding(horizontal = 20.dp)) {
            Tell(model.phrase(Line.Fix(advice)), true, guide.on)
            Text1(stringResource(R.string.advice_anyway, words().film))
        } else if (line is Line.Announce || line == Line.Gaze) Tell(model.phrase(line), false, guide.on, Modifier.padding(horizontal = 20.dp))
        else Column(Modifier.padding(horizontal = 20.dp)) {
            Text(name(), style = Type.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val planned = section
            if (planned != null) {
                Text1(long(planned.plannedMs))
                if (planned.tip.isNotEmpty()) Text(planned.tip, style = Type.info)
            }
            val phrase = if (planned != null) words().film else words().film(5).let { it.replace(it.split(" ")[1], "5") }
            if (line == Line.Framed) Tell(model.phrase(line), false, guide.on, Modifier.padding(top = 14.dp))
            else Row(Modifier.padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Glyph(Icon.Mic, 26.dp)
                Text(if (around.hearing == Hearing.STARTING) stringResource(R.string.try_starting) else if (around.unclear) stringResource(R.string.unclear) else stringResource(R.string.say, phrase), style = Type.say)
            }
            if (planned == null) { Text1(stringResource(R.string.film_or_touch)); Times() }
            else if (planned.pictureFits) Action(stringResource(R.string.film_picture_instead), { paths.fill(planned.id) }, Modifier.padding(top = 14.dp), icon = Icon.Photo, fill = palette.soft)
        }
    }

    @Composable
    private fun Times() = Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(6.dp)) {
        listOf(3, 5, 8, 10).forEach { seconds ->
            val on = seconds == state.pick
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(Small).background(if (on) Color.White else Color(0x73000000)).border(1.dp, if (on) Color.White else palette.dash, Small)
                    .selectable(on, role = Role.RadioButton) { session.pick(seconds) },
                Alignment.Center,
            ) { Figure(short(seconds * SECOND), color = if (on) Color(0xFF111111) else Color.White) }
        }
    }

    @Composable
    private fun Controls() = Row(Modifier.fillMaxWidth().padding(14.dp, 14.dp, 14.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Side(Icon.List, stringResource(R.string.sections), onChoose)
        val label = stringResource(R.string.film_shoot)
        Box(Modifier.size(80.dp).border(4.dp, Color.White, CircleShape).clip(CircleShape).clickable(role = Role.Button) { session.film() }.semantics { contentDescription = label }.padding(9.dp).clip(CircleShape).background(palette.red))
        val tools = LocalTools.current
        val owner = LocalLifecycleOwner.current
        if (around.cameraReady && model.camera.canFlip) Side(Icon.Flip, stringResource(R.string.film_flip)) { tools.scope.launch { model.camera.open(owner, !model.camera.front) } } else Spacer(Modifier.width(84.dp))
    }

    @Composable
    private fun Side(icon: Icon, label: String, onClick: () -> Unit) = Column(Modifier.widthIn(min = 84.dp).heightIn(min = 54.dp).clip(Small).clickable(role = Role.Button, onClick = onClick), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(icon, 24.dp)
        Text(label, style = Type.tiny)
    }

    /** The next section starts by itself, unless somebody says stop. */
    @Composable
    fun Between(left: Int) = Screen({
        Foot(line = false) { SideBySide({ Action(stringResource(R.string.between_wait), onHold, it, icon = Icon.Pause, fill = palette.soft) }) { Action(stringResource(R.string.video_film), { session.film() }, it, Look.PRIMARY) } }
    }) {
        Top()
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text1(stringResource(R.string.between_next))
            Text(name(), style = Type.name, textAlign = TextAlign.Center)
            Huge("$left", modifier = big().padding(vertical = if (wide) 2.dp else 12.dp))
            directing.advice?.let { Tell(model.phrase(Line.Fix(it)), true, guide.on) } ?: section?.tip?.takeIf { it.isNotEmpty() }?.let { Text1(it, align = TextAlign.Center) }
        }
    }

    /** The voice cannot be used: the button takes the place, to be hit with an elbow, without looking. */
    @Composable
    fun ByTouch() = Screen({
        Foot(Modifier.padding(top = 8.dp), line = false) {
            val label = stringResource(R.string.film_touch_here)
            Box(Modifier.fillMaxWidth().heightIn(min = 170.dp).clip(Small).background(palette.red).clickable(role = Role.Button) { session.film() }, Alignment.Center) { Text(label, color = Color.White, style = Type.page, textAlign = TextAlign.Center) }
            Action(stringResource(R.string.film_choose), onChoose, Modifier.fillMaxWidth(), Look.GHOST, Icon.List)
        }
    }) {
        Top(); Space()
        Column(Modifier.padding(horizontal = 20.dp)) {
            directing.advice?.let { Tell(model.phrase(Line.Fix(it)), true, guide.on, Modifier.padding(bottom = 14.dp)) }
            Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Glyph(Icon.Micoff, 24.dp)
                Text(stringResource(when (around.hearing) { Hearing.NOISE -> R.string.film_noise; Hearing.FAILED -> R.string.film_voice_failed; else -> R.string.film_voice_off }), style = Type.info)
            }
            Text(name(), style = Type.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            section?.let { planned -> Text1(long(planned.plannedMs)); if (planned.tip.isNotEmpty()) Text(planned.tip, style = Type.info) } ?: Times()
            section?.takeIf { it.pictureFits }?.let { Action(stringResource(R.string.film_picture_instead), { paths.fill(it.id) }, Modifier.padding(top = 14.dp), icon = Icon.Photo, fill = palette.soft) }
        }
    }

    @Composable
    fun Counting(left: Int) = Screen({ Foot(line = false) { Action(stringResource(R.string.cancel), session::cancel, Modifier.fillMaxWidth(), fill = palette.soft) } }) {
        Top()
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Huge("$left", modifier = big().semantics { liveRegion = LiveRegionMode.Assertive })
            Text(name(), Modifier.padding(top = if (wide) 6.dp else 24.dp), style = Type.name, textAlign = TextAlign.Center)
            section?.let { Text1(long(it.plannedMs)) }
        }
    }

    @Composable
    fun Recording(left: Int) = Running(palette.red, Color.White, stringResource(R.string.film_recording), "$left", name(), stringResource(R.string.film_stop_now), Color.White)

    @Composable
    fun Over(seconds: Int) = Running(Color(0xFFF3B36B), Color(0xFF2A1804), stringResource(R.string.film_over), "+$seconds", stringResource(R.string.film_were_planned, long(section?.plannedMs ?: 0)), stringResource(R.string.film_stop), Color(0xFFF3B36B))

    @Composable
    private fun Running(color: Color, ink: Color, title: String, figure: String, info: String, stop: String, figureColor: Color) = Box(Modifier.fillMaxSize().border(8.dp, color)) {
        Screen({ Foot(Modifier.padding(horizontal = 4.dp), line = false) { Action(stop, session::stop, Modifier.fillMaxWidth(), if (figureColor == Color.White) Look.PLAIN else Look.PRIMARY, fill = if (figureColor == Color.White) palette.soft else null) } }) {
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).clip(Small).background(color).padding(14.dp, 7.dp).semantics(true) { liveRegion = LiveRegionMode.Assertive }, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(ink))
                Text(title, color = ink, style = Type.title)
            }
            Space()
            Huge(figure, figureColor, big().fillMaxWidth())
            Text(info, Modifier.fillMaxWidth().padding(20.dp, 10.dp), style = Type.info.copy(fontWeight = Type.strong.fontWeight), textAlign = TextAlign.Center)
        }
    }

    @Composable
    fun Kept(canContinue: Boolean) = Screen({
        Foot(line = false) {
            SideBySide({ Action(stringResource(R.string.film_retake), session::again, it, icon = Icon.Undo, fill = palette.soft) }) { Action(stringResource(R.string.film_next), { session.next() }, it, Look.PRIMARY) }
        }
    }) {
        if (!wide) Top()
        Space()
        val voice = around.hearing == Hearing.ON
        val words = words()
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icon.Check, 34.dp)
                // The take being written is not in its section yet.
                val count = (section?.takes?.size ?: 0) + if (canContinue) 1 else 0
                Text(if (count > 1) stringResource(R.string.film_kept_n, count) else stringResource(R.string.film_kept), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.name)
            }
            if (directing.away) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Glyph(Icon.Eye, 24.dp); Text(stringResource(R.string.gaze_seen), style = Type.info) }
            section?.takeIf { it.overMs >= SECOND / 2 }?.let {
                Tag(stringResource(R.string.film_planned_filmed, number(it.plannedMs, locale()), number(it.lengthMs, locale())), warn = true, modifier = Modifier.padding(top = 8.dp))
            }
            // The take is not in its section yet while the camera runs: look past the current one.
            val following = project?.sections?.let { all -> project!!.copy(sections = all.map { if (it.id == state.sectionId) it.copy(filmLast = true) else it }).nextToFill(state.sectionId)?.takeIf { it.id != state.sectionId } }
            val then = following?.name ?: stringResource(if (project?.isComplete == true && !state.freeEnd) R.string.film_see_video else R.string.film_new_section)
            Column(Modifier.padding(top = 8.dp)) {
                Choice(voice, words.word(Order.NEXT), stringResource(R.string.film_next), then) { session.next() }
                Line()
                Choice(voice, words.word(Order.AGAIN), stringResource(R.string.film_retake), stringResource(R.string.film_old_kept), session::again)
                if (canContinue) { Line(); Choice(voice, words.word(Order.CONTINUE), stringResource(R.string.film_continue), stringResource(R.string.try_continue), session::carryOn) }
            }
        }
    }

    @Composable
    private fun Choice(voice: Boolean, word: String, label: String, meaning: String, onClick: () -> Unit) =
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (voice) Glyph(Icon.Mic, 20.dp)
            Text(if (voice) stringResource(R.string.quote, word) else label, style = Type.title)
            Text(meaning, Modifier.weight(1f), style = Type.small, textAlign = TextAlign.End)
        }

    @Composable
    fun Interrupted() = Screen({
        Foot(Modifier.padding(top = 14.dp), line = false) {
            Action(stringResource(R.string.film_cut_again), session::again, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Undo)
            Action(stringResource(R.string.film_later), paths::leave, Modifier.fillMaxWidth(), Look.GHOST)
        }
    }) {
        Space()
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.film_cut_title), style = Type.big)
            Text1(stringResource(R.string.film_cut_text, name()), Modifier.padding(bottom = 18.dp))
            project?.let { Band(it, height = 40.dp, now = state.sectionId) }
        }
    }

    @Composable
    fun Full() {
        val activity = LocalActivity.current
        Ask(stringResource(R.string.film_full_title), stringResource(R.string.film_full_text), paths::leave) {
            Action(stringResource(R.string.film_erase_old), { model.freeSpace { session.choose(state.sectionId) } }, Modifier.fillMaxWidth(), Look.PRIMARY)
            Action(stringResource(R.string.film_open_storage), { runCatching { activity?.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }; paths.leave() }, Modifier.fillMaxWidth(), Look.GHOST)
        }
    }

    @Composable
    fun Failed(onRetry: () -> Unit) = Ask(stringResource(R.string.film_failed_title), stringResource(R.string.film_failed_text), paths::leave) {
        Action(stringResource(R.string.film_try_again), onRetry, Modifier.fillMaxWidth(), Look.PRIMARY)
        Action(stringResource(R.string.denied_back), paths::leave, Modifier.fillMaxWidth(), Look.GHOST)
    }

    @Composable
    fun Asleep() = Column(Modifier.fillMaxSize().background(Color.Black).clickable(role = Role.Button) { model.touch() }.safeDrawingPadding().padding(18.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Glyph(Icon.Mic, 40.dp)
        Text1(stringResource(R.string.try_listening))
        Text(name(), Modifier.padding(top = if (wide) 12.dp else 34.dp, bottom = 8.dp), style = Type.name, textAlign = TextAlign.Center)
        Text(stringResource(R.string.say, if (section != null) words().film else words().film(5).let { it.replace(it.split(" ")[1], "5") }), style = Type.info)
        Text(stringResource(R.string.film_asleep), Modifier.padding(top = if (wide) 12.dp else 56.dp), color = palette.text2)
    }
}

/** The exact words, the same aloud and on the screen. */
private fun spoken(resources: android.content.res.Resources, locale: java.util.Locale, line: Line, side: Int): String = when (line) {
    is Line.Announce -> listOf(
        if (line.next) resources.getString(R.string.say_next, line.section.name) else line.section.name,
        resources.getQuantityString(R.plurals.seconds_long, if (line.section.plannedMs < 2 * SECOND) 1 else 2, number(line.section.plannedMs, locale)),
        line.section.tip,
    ).filter { it.isNotBlank() }.joinToString(" ") { it.trimEnd('.') + "." }
    is Line.Fix -> resources.getString(when (line.advice) { Advice.TILT -> if (side < 0) R.string.advice_tilt_left else if (side > 0) R.string.advice_tilt_right else R.string.advice_tilt; Advice.HEAD -> R.string.advice_head; Advice.DARK -> R.string.advice_dark })
    Line.Framed -> resources.getString(R.string.say_framed)
    Line.Gaze -> resources.getString(R.string.say_gaze)
}

/** Film in any order, or add a section in the middle. */
@Composable
private fun Choosing(state: Filming, onClose: () -> Unit, onPick: (String?) -> Unit, onMedia: () -> Unit) = Sheet(onClose) {
    Text(stringResource(R.string.sections), Modifier.padding(bottom = 6.dp), style = Type.title)
    Item(stringResource(R.string.film_add_section), icon = Icon.Plus, onClick = { onPick(null) }, chevron = false)
    Line()
    Item(stringResource(R.string.film_add_media), icon = Icon.Photo, onClick = onMedia, chevron = false)
    val sections = state.project?.sections.orEmpty()
    sections.withIndex().sortedBy { it.value.take != null }.forEach { (i, section) ->
        Line()
        Item(
            section.name,
            detail = stringResource(when { section.take != null -> R.string.film_filled; section.id == state.sectionId -> R.string.film_now; section.filmLast -> R.string.section_last; else -> R.string.film_to_film }),
            onClick = { onPick(section.id) }, chevron = false, lead = { Thumb(section, i + 1) }, trail = { Figure(short(section.lengthMs)) },
        )
    }
}
