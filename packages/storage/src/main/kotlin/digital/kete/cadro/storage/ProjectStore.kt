package digital.kete.cadro.storage

import android.content.Context
import android.util.Log
import androidx.room.Room
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Idea
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.files
import digital.kete.cadro.domain.filming.Projects
import digital.kete.cadro.domain.newId
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Keeps projects and templates. [edit] is the only way to change a project. */
class ProjectStore private constructor(private val database: CadroDatabase, private val media: MediaFiles, private val now: () -> Long) : Projects {
    private val rows = database.documents()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    /** One write at a time: two quick edits never overwrite each other. */
    private val writing = Mutex()

    val projects: Flow<List<Project>> = rows.projects().map { list -> list.mapNotNull { read(it.document) } }
    val templates: Flow<List<Template>> = rows.templates().map { list -> list.mapNotNull { row -> runCatching { json.decodeFromString<Template>(row.document) }.getOrNull() } }

    val ideas: Flow<List<Idea>> = rows.ideas().map { list -> list.map { Idea(it.id, it.text, it.createdAt) } }
    suspend fun save(idea: Idea) = rows.put(IdeaRow(idea.id, idea.createdAt, idea.text))
    suspend fun deleteIdea(id: String) = rows.dropIdea(id)

    val brands: Flow<List<Brand>> = rows.brands().map { list -> list.mapNotNull { readBrand(it.document) } }
    suspend fun brand(id: String?): Brand? = id?.let { rows.brand(it) }?.let { readBrand(it.document) }

    /** Keeps a brand. When its look changes, its videos follow. */
    suspend fun save(brand: Brand) {
        val before = brand(brand.id)
        rows.put(BrandRow(brand.id, brand.createdAt, json.encodeToString(brand)))
        if (before != null && (before.dress != brand.dress || before.textStyle != brand.textStyle)) of(brand.id).forEach { edit(it, Edit.SetBrand(brand)) }
    }

    /** Its videos stay, with the look they have. */
    suspend fun deleteBrand(id: String) {
        of(id).forEach { edit(it, Edit.SetBrand(null)) }
        rows.dropBrand(id)
    }

    private suspend fun of(brand: String) = rows.allProjects().mapNotNull { read(it.document) }.filter { it.brandId == brand }.map { it.id }

    fun project(id: String): Flow<Project?> = rows.project(id).map { row -> row?.let { read(it.document) } }.distinctUntilChanged()
    override suspend fun get(id: String): Project? = rows.read(id)?.let { read(it.document) }

    suspend fun add(project: Project): Project = writing.withLock { write(project, null) }

    /** Applies edits together: they are undone together. Returns the project after them, or null if it is gone. */
    override suspend fun edit(id: String, vararg edits: Edit): Project? = writing.withLock {
        val row = rows.read(id) ?: return@withLock null
        val before = read(row.document) ?: return@withLock null
        // Once the person changes something else, taking back would no longer take back what was announced.
        val seen = if (before.news != null && edits.none { it is Edit.Announce } && edits.fold(before) { project, edit -> project.apply(edit) } != before) before.copy(news = null) else before
        val after = edits.fold(seen) { project, edit -> project.apply(edit) }
        if (after == before) before else write(after, row.document)
    }

    /** Puts back what was there before the last edit. */
    suspend fun undo(id: String): Project? = writing.withLock {
        val previous = rows.read(id)?.previous?.let(::read) ?: return@withLock null
        write(previous, null)
    }

    /** A copy with its own identity. Media files are shared: they are never changed, and kept while one project needs them. */
    suspend fun duplicate(id: String, title: String): Project? = get(id)?.let { source ->
        add(source.copy(id = newId(), title = title, createdAt = now(), export = null, exports = emptyList(), history = emptyList(), news = null))
    }

    suspend fun delete(id: String) {
        writing.withLock { rows.drop(id) }
        clean()
    }

    /** An empty video from a template, dressed as it asks. A brand or a music erased since is simply left out. */
    suspend fun start(template: Template, short: Boolean, language: String): Project {
        val plain = template.start(short, language, now()).let { it.copy(sounds = it.sounds.filter { sound -> File(sound.file).exists() }) }
        // The look of the brand as it is today; the shape asked by the template stays.
        return brand(template.look?.brandId)?.let { plain.apply(Edit.SetBrand(it)).copy(format = plain.format) } ?: plain
    }

    suspend fun save(template: Template) = rows.put(TemplateRow(template.id, now(), json.encodeToString(template)))
    suspend fun deleteTemplate(id: String) = rows.dropTemplate(id)

    /** Forgets the takes nobody chose, in every project, and erases their files. Returns the space freed. */
    suspend fun dropOldTakes(): Long {
        rows.allProjects().forEach { row ->
            edit(row.id, Edit.DropOldTakes)
            writing.withLock { rows.read(row.id)?.let { rows.put(it.copy(previous = null)) } }
        }
        return clean(minAgeMs = 0)
    }

    /** Erases media that no project uses, undo included. Recent files may still be on their way into a project. */
    suspend fun clean(minAgeMs: Long = 60 * 60_000L): Long = withContext(Dispatchers.IO) {
        val all = rows.allProjects()
        val documents = all.flatMap { listOfNotNull(it.document, it.previous) }.map(::read)
        // A document that cannot be read may need any file: erase nothing.
        if (documents.any { it == null }) return@withContext 0L
        val logos = rows.allBrands().map { readBrand(it.document) ?: return@withContext 0L }.mapNotNull { it.dress.logo }
        val musics = rows.allTemplates().map { row -> runCatching { json.decodeFromString<Template>(row.document) }.getOrNull() ?: return@withContext 0L }.mapNotNull { it.look?.music?.file }
        media.eraseExcept(documents.flatMap { it!!.files() }.toSet() + logos + musics, now() - minAgeMs)
    }

    private suspend fun write(project: Project, previous: String?): Project {
        val kept = project.copy(updatedAt = now())
        rows.put(ProjectRow(kept.id, kept.updatedAt, json.encodeToString(kept), previous))
        return kept
    }

    private fun read(document: String): Project? = runCatching { json.decodeFromString<Project>(document) }.onFailure { Log.e("Cadro", "unreadable project", it) }.getOrNull()

    private fun readBrand(document: String): Brand? = runCatching { json.decodeFromString<Brand>(document) }.onFailure { Log.e("Cadro", "unreadable brand", it) }.getOrNull()

    fun close() = database.close()

    companion object {
        fun open(context: Context, media: MediaFiles, name: String = "cadro.db") = ProjectStore(Room.databaseBuilder(context, CadroDatabase::class.java, name).addMigrations(IDEAS, BRANDS).build(), media, System::currentTimeMillis)
        fun inMemory(context: Context, media: MediaFiles, now: () -> Long = System::currentTimeMillis) =
            ProjectStore(Room.inMemoryDatabaseBuilder(context, CadroDatabase::class.java).build(), media, now)
    }
}

/** Where filmed, imported and recorded files live: private to the app. */
class MediaFiles(val folder: File) {
    init { folder.mkdirs() }

    fun create(extension: String): File = File(folder, "${newId()}.$extension")

    /** Space left for the app, in bytes. */
    fun free(): Long = folder.usableSpace

    internal fun eraseExcept(used: Set<String>, olderThan: Long): Long = folder.listFiles().orEmpty()
        .filter { file -> used.none { file.path == it || file.path.startsWith("$it.") } && file.lastModified() <= olderThan }
        .sumOf { file -> file.length().also { file.delete() } }
}
