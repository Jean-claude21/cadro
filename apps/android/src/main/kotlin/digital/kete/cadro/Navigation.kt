package digital.kete.cadro

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import digital.kete.cadro.design.BottomTabs
import digital.kete.cadro.design.Icon
import digital.kete.cadro.domain.BatchOrder
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.batch
import digital.kete.cadro.domain.plan
import digital.kete.cadro.features.batch.BatchPage
import digital.kete.cadro.features.brands.BrandPage
import digital.kete.cadro.features.brands.BrandPaths
import digital.kete.cadro.features.brands.Brands
import digital.kete.cadro.features.connect.AccountPage
import digital.kete.cadro.features.connect.PostPage
import digital.kete.cadro.features.filming.Access
import digital.kete.cadro.features.filming.Batched
import digital.kete.cadro.features.filming.Film
import digital.kete.cadro.features.filming.FilmPaths
import digital.kete.cadro.features.filming.TryVoice
import digital.kete.cadro.features.finish.Asks
import digital.kete.cadro.features.finish.CoverPage
import digital.kete.cadro.features.finish.Finish
import digital.kete.cadro.features.finish.FinishPaths
import digital.kete.cadro.features.finish.Play
import digital.kete.cadro.features.finish.SaveTemplate
import digital.kete.cadro.features.home.Home
import digital.kete.cadro.features.home.Welcome
import digital.kete.cadro.features.media.AddMedia
import digital.kete.cadro.features.media.Adjust
import digital.kete.cadro.features.media.AdjustPaths
import digital.kete.cadro.features.media.Behind
import digital.kete.cadro.features.media.Compare
import digital.kete.cadro.features.media.FillSection
import digital.kete.cadro.features.media.Library
import digital.kete.cadro.features.media.Rework
import digital.kete.cadro.features.media.Takes
import digital.kete.cadro.features.media.TakesPaths
import digital.kete.cadro.features.prepare.Ideas
import digital.kete.cadro.features.prepare.Import
import digital.kete.cadro.features.series.NewSeries
import digital.kete.cadro.features.series.SeriesPage
import digital.kete.cadro.features.settings.Legal
import digital.kete.cadro.features.settings.LegalPage
import digital.kete.cadro.features.settings.SettingsPage
import digital.kete.cadro.features.settings.speak
import digital.kete.cadro.features.sound.Music
import digital.kete.cadro.features.sound.Narrate
import digital.kete.cadro.features.sound.SoundTab
import digital.kete.cadro.features.templates.TemplatePage
import digital.kete.cadro.features.templates.Templates
import digital.kete.cadro.features.texts.CaptionsPage
import digital.kete.cadro.features.texts.StylePage
import digital.kete.cadro.features.texts.TextPage
import digital.kete.cadro.features.texts.TextsTab
import digital.kete.cadro.features.video.Transitions
import digital.kete.cadro.features.video.Video
import digital.kete.cadro.features.video.VideoPaths
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.day
import digital.kete.cadro.ui.language
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable


@Serializable object WelcomeRoute
@Serializable object HomeRoute
@Serializable object TemplatesRoute
@Serializable object SettingsRoute
@Serializable object AccountRoute
@Serializable data class PostRoute(val id: String)
@Serializable data class CoverRoute(val id: String)
@Serializable data class TemplateRoute(val id: String)
@Serializable data class VideoRoute(val id: String)
@Serializable data class LegalRoute(val page: String)
@Serializable data class FilmRoute(val id: String, val section: String? = null, val blank: Boolean = false, val interrupted: Boolean = false)
/** A session: [ids] of the videos, and the sections already [handled], separated by commas. */
@Serializable data class BatchFilmRoute(val ids: String, val order: String, val id: String, val section: String, val title: String, val handled: String, val at: Int, val of: Int, val chained: Boolean = false)
@Serializable data class ImportRoute(val text: String = "")
@Serializable object IdeasRoute
/** [series]: only the videos of one series. */
@Serializable data class BatchRoute(val series: String? = null)
@Serializable data class NewSeriesRoute(val template: String, val short: Boolean)
@Serializable data class SeriesRoute(val id: String)
@Serializable data class TransitionRoute(val id: String, val section: String? = null)
@Serializable object BrandsRoute
@Serializable data class BrandRoute(val id: String)
@Serializable data class AsksRoute(val id: String)
@Serializable data class BehindRoute(val id: String, val section: String)
@Serializable data class LibraryRoute(val id: String, val section: String? = null)
@Serializable data class TryVoiceRoute(val id: String? = null, val section: String? = null, val blank: Boolean = false)
@Serializable data class AddMediaRoute(val id: String)
@Serializable data class FillRoute(val id: String, val section: String)
@Serializable data class AdjustRoute(val id: String, val section: String)
@Serializable data class ReworkRoute(val id: String, val section: String)
@Serializable data class TakesRoute(val id: String, val section: String)
@Serializable data class CompareRoute(val id: String, val section: String, val take: String)
@Serializable data class TextRoute(val id: String, val section: String)
@Serializable data class CaptionsRoute(val id: String)
@Serializable data class StyleRoute(val id: String, val section: String? = null)
@Serializable data class NarrateRoute(val id: String)
@Serializable data class MusicRoute(val id: String)
@Serializable data class PlayRoute(val id: String)
@Serializable data class FinishRoute(val id: String)
@Serializable data class SaveTemplateRoute(val id: String)

/** Every screen and what leads to it. Features never call each other: they meet here. */
@Composable
fun Navigation(welcomed: Boolean, jump: MutableStateFlow<Any?>, nav: NavHostController = rememberNavController()) {
    val tools = LocalTools.current
    val language = language()
    val blankTitle = stringResource(R.string.video_of, day(remember { System.currentTimeMillis() }))
    fun start(project: Project, then: (String) -> Unit) { tools.scope.launch { tools.store.add(project); then(project.id) } }
    /** The voice is tried once, before the first filming. */
    fun film(id: String, section: String? = null, blank: Boolean = false) {
        tools.scope.launch {
            val settings = tools.settings.get()
            if (settings.voice && !settings.voiceTried) nav.navigate(TryVoiceRoute(id, section, blank)) else nav.navigate(FilmRoute(id, section, blank)) { launchSingleTop = true }
        }
    }
    val blank = { start(Project(title = blankTitle, createdAt = System.currentTimeMillis())) { nav.navigate(VideoRoute(it)); film(it, blank = true) } }

    LaunchedEffect(nav) { jump.collect { route -> if (route != null) { jump.value = null; nav.navigate(route) { launchSingleTop = true } } } }

    NavHost(nav, if (welcomed) HomeRoute else WelcomeRoute, enterTransition = { fadeIn(tween(160)) }, exitTransition = { fadeOut(tween(120)) }) {
        composable<WelcomeRoute> {
            Welcome(
                onStart = {
                    tools.scope.launch { tools.settings.change { it.copy(welcomed = true) } }
                    nav.navigate(HomeRoute) { popUpTo(WelcomeRoute) { inclusive = true } }
                },
                onLanguage = { speak(if (language == "fr") "en" else "fr") },
                onTerms = { nav.navigate(LegalRoute(Legal.TERMS.name)) },
                onPrivacy = { nav.navigate(LegalRoute(Legal.PRIVACY.name)) },
            )
        }
        composable<HomeRoute> { Tabbed(nav, 0) { Home(blank, { nav.tab(1) }, { nav.navigate(ImportRoute()) }, { nav.navigate(IdeasRoute) }, { nav.navigate(BrandsRoute) }, { nav.navigate(BatchRoute()) }, { nav.navigate(VideoRoute(it)) }, { id -> nav.navigate(VideoRoute(id)); film(id) }, { nav.navigate(SeriesRoute(it)) }) } }
        composable<TemplatesRoute> { Tabbed(nav, 1) { Templates { nav.navigate(TemplateRoute(it)) } } }
        composable<ImportRoute> { entry ->
            Import(entry.toRoute<ImportRoute>().text, { nav.popBackStack() }) { plan -> start(plan.start(blankTitle, System.currentTimeMillis())) { nav.navigate(VideoRoute(it)) { popUpTo(HomeRoute) } } }
        }
        composable<BrandsRoute> { Brands({ nav.popBackStack() }) { nav.navigate(BrandRoute(it)) } }
        composable<BrandRoute> { entry ->
            BrandPage(entry.toRoute<BrandRoute>().id, remember {
                object : BrandPaths {
                    override fun back() { nav.popBackStack() }
                    override fun video(id: String) { nav.navigate(VideoRoute(id)) }
                    override fun film(brand: Brand) { start(Project(title = blankTitle, createdAt = System.currentTimeMillis()).apply(Edit.SetBrand(brand))) { nav.navigate(VideoRoute(it)) } }
                }
            })
        }
        composable<AsksRoute> { entry -> Asks(entry.toRoute<AsksRoute>().id) { nav.popBackStack() } }
        composable<BehindRoute> { entry -> entry.toRoute<BehindRoute>().let { Behind(it.id, it.section) { nav.popBackStack() } } }
        composable<IdeasRoute> {
            Ideas({ nav.popBackStack() }) { idea ->
                tools.scope.launch { start(idea.plan(tools.settings.get().newSection).start(blankTitle, System.currentTimeMillis())) { nav.navigate(VideoRoute(it)) { popUpTo(HomeRoute) } } }
            }
        }
        composable<SettingsRoute> { Tabbed(nav, 2) { SettingsPage({ nav.navigate(AccountRoute) }, { nav.navigate(TryVoiceRoute()) }, { nav.navigate(LegalRoute(it.name)) }) } }
        composable<AccountRoute> { AccountPage { nav.popBackStack() } }
        composable<PostRoute> { entry -> entry.toRoute<PostRoute>().id.let { id -> PostPage(id, { nav.popBackStack() }) { nav.navigate(CoverRoute(id)) } } }
        composable<CoverRoute> { entry -> CoverPage(entry.toRoute<CoverRoute>().id) { nav.popBackStack() } }
        composable<TemplateRoute> { entry ->
            val id = entry.toRoute<TemplateRoute>().id
            TemplatePage(id, { nav.popBackStack() }, { short -> nav.navigate(NewSeriesRoute(id, short)) }) { template, short ->
                tools.scope.launch { start(tools.store.start(template, short, language)) { nav.navigate(VideoRoute(it)) { popUpTo(HomeRoute) } } }
            }
        }
        composable<NewSeriesRoute> { entry ->
            entry.toRoute<NewSeriesRoute>().let { to -> NewSeries(to.template, to.short, { nav.popBackStack() }) { nav.navigate(SeriesRoute(it)) { popUpTo(HomeRoute) } } }
        }
        composable<TransitionRoute> { entry -> entry.toRoute<TransitionRoute>().let { Transitions(it.id, it.section) { nav.popBackStack() } } }
        composable<SeriesRoute> { entry ->
            val id = entry.toRoute<SeriesRoute>().id
            SeriesPage(id, { nav.popBackStack(HomeRoute, false) }, { nav.navigate(VideoRoute(it)) }) { nav.navigate(BatchRoute(id)) }
        }
        composable<VideoRoute> { entry ->
            val id = entry.toRoute<VideoRoute>().id
            val asked by entry.savedStateHandle.getStateFlow(TAB, -1).collectAsStateWithLifecycle()
            Video(
                id, remember(id) { Paths(nav, id) { section, blank -> film(id, section, blank) } }, asked, { entry.savedStateHandle[TAB] = -1 },
                texts = { TextsTab(it, { nav.navigate(PlayRoute(id)) }, { section -> nav.navigate(TextRoute(id, section)) }, { nav.navigate(StyleRoute(id)) }) { nav.navigate(CaptionsRoute(id)) } },
                sound = { SoundTab(it, { nav.navigate(PlayRoute(id)) }, { nav.navigate(NarrateRoute(id)) }) { nav.navigate(MusicRoute(id)) } },
            )
        }
        composable<TryVoiceRoute> { entry ->
            val to = entry.toRoute<TryVoiceRoute>()
            fun leave(voice: Boolean) {
                tools.scope.launch { tools.settings.change { it.copy(voiceTried = true, voice = voice) } }
                if (to.id == null) nav.popBackStack() else nav.navigate(FilmRoute(to.id, to.section, to.blank)) { popUpTo<TryVoiceRoute> { inclusive = true } }
            }
            Access({ nav.popBackStack() }) {
                // Without a microphone there is nothing to try.
                if (tools.canListen()) TryVoice({ nav.popBackStack() }, { leave(true) }, { leave(false) }) else LaunchedEffect(Unit) { if (to.id == null) nav.popBackStack() else nav.navigate(FilmRoute(to.id, to.section, to.blank)) { popUpTo<TryVoiceRoute> { inclusive = true } } }
            }
        }
        composable<FilmRoute> { entry ->
            val to = entry.toRoute<FilmRoute>()
            Access({ nav.popBackStack() }) {
                Film(to.id, to.section, to.blank, to.interrupted, remember(to) {
                    object : FilmPaths {
                        override fun leave() { nav.toVideo(to.id) }
                        override fun finished(chained: Boolean) { nav.toVideo(to.id) }
                        override fun fill(section: String) { nav.navigate(FillRoute(to.id, section)) { popUpTo<FilmRoute> { inclusive = true } } }
                        override fun addMedia() { nav.navigate(AddMediaRoute(to.id)) { popUpTo<FilmRoute> { inclusive = true } } }
                    }
                })
            }
        }
        composable<BatchRoute> { entry -> BatchPage(entry.toRoute<BatchRoute>().series, { nav.popBackStack() }) { ids, order -> tools.scope.launch { nav.filmNext(tools, ids, order, emptyList(), 1, false) } } }
        composable<BatchFilmRoute> { entry ->
            val to = entry.toRoute<BatchFilmRoute>()
            Access({ nav.popBackStack() }) {
                Film(to.id, to.section, false, false, remember(to) {
                    object : FilmPaths {
                        override fun leave() { nav.popBackStack() }
                        override fun finished(chained: Boolean) { tools.scope.launch { nav.filmNext(tools, to.ids.split(","), BatchOrder.valueOf(to.order), to.handled.split(",") + to.section, to.at + 1, chained) } }
                        override fun fill(section: String) { nav.navigate(FillRoute(to.id, section)) }
                        override fun addMedia() { nav.navigate(AddMediaRoute(to.id)) }
                    }
                }, Batched(to.title, to.at, to.of, to.chained))
            }
        }
        composable<LibraryRoute> { entry -> entry.toRoute<LibraryRoute>().let { Library(it.id, it.section) { nav.popBackStack() } } }
        composable<AddMediaRoute> { entry -> AddMedia(entry.toRoute<AddMediaRoute>().id) { nav.popBackStack() } }
        composable<FillRoute> { entry ->
            val to = entry.toRoute<FillRoute>()
            FillSection(to.id, to.section, { nav.popBackStack() }) { nav.navigate(AdjustRoute(to.id, to.section)) { popUpTo<FillRoute> { inclusive = true } } }
        }
        composable<AdjustRoute> { entry ->
            val to = entry.toRoute<AdjustRoute>()
            Adjust(to.id, to.section, remember(to) {
                object : AdjustPaths {
                    override fun back() { nav.popBackStack() }
                    override fun replace(section: String) { nav.navigate(FillRoute(to.id, section)) { popUpTo<AdjustRoute> { inclusive = true } } }
                    override fun retake(section: String) { nav.popBackStack(); film(to.id, section) }
                    override fun takes(section: String) { if (!nav.popBackStack(TakesRoute(to.id, section), false)) nav.navigate(TakesRoute(to.id, section)) }
                    override fun behind(section: String) { nav.navigate(BehindRoute(to.id, section)) }
                    override fun rework(section: String) { nav.navigate(ReworkRoute(to.id, section)) }
                }
            })
        }
        composable<ReworkRoute> { entry -> entry.toRoute<ReworkRoute>().let { to -> Rework(to.id, to.section, { nav.popBackStack() }) { nav.toVideo(to.id, 0) } } }
        composable<TakesRoute> { entry ->
            val to = entry.toRoute<TakesRoute>()
            Takes(to.id, to.section, remember(to) {
                object : TakesPaths {
                    override fun back() { nav.popBackStack() }
                    override fun compare(take: String) = nav.navigate(CompareRoute(to.id, to.section, take))
                    override fun adjust() { nav.navigate(AdjustRoute(to.id, to.section)) { popUpTo<AdjustRoute> { inclusive = true }; launchSingleTop = true } }
                    override fun retake() { nav.popBackStack(); film(to.id, to.section) }
                }
            })
        }
        composable<CompareRoute> { entry -> entry.toRoute<CompareRoute>().let { Compare(it.id, it.section, it.take) { nav.popBackStack() } } }
        composable<TextRoute> { entry -> entry.toRoute<TextRoute>().let { TextPage(it.id, it.section, { nav.popBackStack() }) { nav.navigate(StyleRoute(it.id, it.section)) } } }
        composable<CaptionsRoute> { entry -> entry.toRoute<CaptionsRoute>().let { CaptionsPage(it.id, { nav.popBackStack() }) { nav.navigate(PlayRoute(it.id)) } } }
        composable<StyleRoute> { entry -> entry.toRoute<StyleRoute>().let { StylePage(it.id, it.section) { nav.popBackStack() } } }
        composable<NarrateRoute> { entry -> Narrate(entry.toRoute<NarrateRoute>().id) { nav.popBackStack() } }
        composable<MusicRoute> { entry -> Music(entry.toRoute<MusicRoute>().id) { nav.popBackStack() } }
        composable<PlayRoute> { entry -> entry.toRoute<PlayRoute>().id.let { id -> Play(id, { nav.popBackStack() }, { nav.toVideo(id, 1) }, { nav.toVideo(id, 2) }) } }
        composable<FinishRoute> { entry ->
            val id = entry.toRoute<FinishRoute>().id
            Finish(id, remember(id) {
                object : FinishPaths {
                    override fun back() { nav.popBackStack() }
                    override fun home() { nav.popBackStack(HomeRoute, false) }
                    override fun sound() { nav.toVideo(id, 2) }
                    override fun text(section: String) { nav.navigate(TextRoute(id, section)) }
                    override fun adjust(section: String) { nav.navigate(AdjustRoute(id, section)) }
                    override fun film() { nav.toVideo(id, 0) }
                    override fun saveAsTemplate() { nav.navigate(SaveTemplateRoute(id)) }
                    override fun captions() { nav.navigate(CaptionsRoute(id)) }
                    override fun asks() { nav.navigate(AsksRoute(id)) }
                    override fun post() { nav.navigate(PostRoute(id)) }
                }
            })
        }
        composable<SaveTemplateRoute> { entry -> SaveTemplate(entry.toRoute<SaveTemplateRoute>().id, { nav.popBackStack() }) { nav.popBackStack(HomeRoute, false); nav.tab(1) } }
        composable<LegalRoute> { entry -> LegalPage(Legal.valueOf(entry.toRoute<LegalRoute>().page)) { nav.popBackStack() } }
    }
}

/** The next section of a session, whichever video it belongs to; back to the list when nothing is left. */
private suspend fun NavController.filmNext(tools: Tools, ids: List<String>, order: BatchOrder, handled: List<String>, at: Int, chained: Boolean) {
    val left = batch(ids.mapNotNull { tools.store.get(it) }, order).filter { it.section.id !in handled }
    val next = left.firstOrNull() ?: return run {
        popBackStack<BatchRoute>(false)
        // A series goes back to its own page, where everything can be exported.
        if (currentBackStackEntry?.toRoute<BatchRoute>()?.series != null) popBackStack()
    }
    navigate(BatchFilmRoute(ids.joinToString(","), order.name, next.project.id, next.section.id, next.project.title, handled.joinToString(","), at, at + left.size - 1, chained)) { popUpTo<BatchRoute>() }
}

private class Paths(private val nav: NavController, private val id: String, private val onFilm: (String?, Boolean) -> Unit) : VideoPaths {
    override fun back() { nav.popBackStack(HomeRoute, false) }
    override fun play() = nav.navigate(PlayRoute(id))
    override fun export() = nav.navigate(FinishRoute(id))
    override fun film(section: String?, blank: Boolean) = onFilm(section, blank)
    override fun addMedia() = nav.navigate(AddMediaRoute(id))
    override fun fill(section: String) = nav.navigate(FillRoute(id, section))
    override fun library(section: String?) = nav.navigate(LibraryRoute(id, section))
    override fun adjust(section: Section) = nav.navigate(AdjustRoute(id, section.id))
    override fun saveAsTemplate() = nav.navigate(SaveTemplateRoute(id))
    override fun brand(id: String) = nav.navigate(BrandRoute(id))
    override fun asks() = nav.navigate(AsksRoute(id))
    override fun post() = nav.navigate(PostRoute(id))
    override fun transition(section: String?) = nav.navigate(TransitionRoute(id, section))
}

private const val TAB = "tab"

/** Back to the page of the video, wherever one comes from, on a given tab. */
private fun NavController.toVideo(id: String, tab: Int = -1) {
    if (!popBackStack(VideoRoute(id), false)) navigate(VideoRoute(id)) { popUpTo(HomeRoute) }
    if (tab >= 0) currentBackStackEntry?.savedStateHandle?.set(TAB, tab)
}

private fun NavController.tab(index: Int) = navigate(listOf(HomeRoute, TemplatesRoute, SettingsRoute)[index]) {
    popUpTo(HomeRoute) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun Tabbed(nav: NavController, on: Int, content: @Composable () -> Unit) = Page {
    Box(Modifier.weight(1f)) { content() }
    BottomTabs(
        listOf(
            Triple(Icon.Film, stringResource(R.string.tab_videos), on == 0),
            Triple(Icon.Layers, stringResource(R.string.tab_templates), on == 1),
            Triple(Icon.Gear, stringResource(R.string.tab_settings), on == 2),
        ),
    ) { if (it != on) nav.tab(it) }
}
