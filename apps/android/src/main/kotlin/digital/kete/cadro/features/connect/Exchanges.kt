package digital.kete.cadro.features.connect

import android.content.Context
import android.net.Uri
import android.util.Log
import digital.kete.cadro.Tools
import digital.kete.cadro.domain.Idea
import digital.kete.cadro.domain.Received
import digital.kete.cadro.domain.Sheet
import digital.kete.cadro.domain.answer
import digital.kete.cadro.domain.sheet
import digital.kete.cadro.domain.video
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

enum class Contact { IDLE, BUSY, DONE, FAILED }

/**
 * Tells the account what changed and takes what an assistant prepared, when the app is opened or left:
 * never in between, never without an account.
 */
class Exchanges(context: Context, private val tools: Tools) {
    private val link get() = tools.link
    private val kept = context.getSharedPreferences("exchange", Context.MODE_PRIVATE)
    private val one = Mutex()
    private val _state = MutableStateFlow(Contact.IDLE)
    val state: StateFlow<Contact> = _state
    private var last = 0L

    /** What the server already knows. [sent]: a mark of each sheet. [taken]: applied here, not yet confirmed there. */
    @Serializable private data class Known(val sent: Map<String, String> = emptyMap(), val taken: Set<Long> = emptySet())

    private var known: Known
        get() = kept.getString(KNOWN, null)?.let { try { Sheet.wire.decodeFromString<Known>(it) } catch (e: SerializationException) { Log.w("Cadro", "starting the exchange again", e); null } } ?: Known()
        set(value) { kept.edit().putString(KNOWN, Sheet.wire.encodeToString(value)).commit() }

    fun opened() { if (link.linked.value != null && System.currentTimeMillis() - last > PAUSE_MS) tools.scope.launch { exchange() } }
    fun left() { if (link.linked.value != null) tools.scope.launch { exchange(ask = false) } }

    /** The browser came back with an answer. True once the account is open here. */
    suspend fun linked(answer: Uri): Boolean {
        val open = try { link.finish(answer) } catch (e: IOException) { Log.w("Cadro", "the account did not open", e); false }
        // Another account knows nothing of this phone yet.
        if (open) { one.withLock { known = Known(taken = known.taken) }; exchange() }
        return open
    }

    suspend fun leave() { link.leave(); one.withLock { known = Known(taken = known.taken) }; _state.value = Contact.IDLE }

    /** [ask]: also when this phone has nothing to say. */
    suspend fun exchange(ask: Boolean = true) = one.withLock {
        val sheets = changed()
        if (link.linked.value == null || !ask && sheets.isEmpty() && gone().isEmpty() && known.taken.isEmpty()) return@withLock
        _state.value = Contact.BUSY
        _state.value = try {
            var received = say(sheets)
            // Said again at once: the assistant then reads the video as it now is, and the next changes come.
            var rounds = 0
            while (take(received) && rounds++ < 10) received = say(changed())
            last = System.currentTimeMillis()
            Contact.DONE
        } catch (e: IOException) { Log.i("Cadro", "no exchange this time", e); Contact.FAILED } catch (e: SerializationException) { Log.w("Cadro", "an answer nobody understands", e); Contact.FAILED }
    }

    private fun Sheet.mark() = write().let { "${it.length}-${it.hashCode()}" }

    private suspend fun changed(): List<Sheet> {
        val brands = tools.store.brands.first().associate { it.id to it.name }
        val sent = known.sent
        return tools.store.projects.first().map { it.sheet(brands[it.brandId]) }.filter { sent[it.id] != it.mark() }
    }

    private suspend fun gone(): List<String> = tools.store.projects.first().map { it.id }.toSet().let { here -> known.sent.keys.filter { it !in here } }

    private suspend fun say(sheets: List<Sheet>): List<Received> {
        val gone = gone().take(1_000)
        val taken = known.taken.take(1_000)
        val brands = tools.store.brands.first().map { it.name.trim().take(200) }.filter { it.isNotEmpty() }.distinct().take(200)
        var answer = emptyList<Received>()
        sheets.chunked(50).ifEmpty { listOf(emptyList()) }.forEachIndexed { i, some ->
            answer = link.exchange(some, if (i == 0) gone else emptyList(), if (i == 0) taken else emptyList(), brands)
            known = known.run { copy(sent = sent - (if (i == 0) gone.toSet() else emptySet()) + some.associate { it.id to it.mark() }, taken = if (i == 0) this.taken - taken.toSet() else this.taken) }
        }
        return answer
    }

    /** True when something new was taken. A change for a video this phone does not have is left for the one that has it. */
    private suspend fun take(received: List<Received>): Boolean {
        val before = known.taken
        val fresh = received.filter { it.id !in before }
        val done = mutableSetOf<Long>()
        fresh.filter { it.kind == Received.CREATE }.forEach { change ->
            change.video(System.currentTimeMillis() + change.id % 1_000)?.let { if (tools.store.get(it.id) == null) tools.store.add(it) }
            done += change.id
        }
        fresh.filter { it.kind == Received.IDEA }.forEach { change ->
            change.text?.trim()?.takeIf { it.isNotEmpty() }?.let { tools.store.save(Idea("a-${change.id}", it.take(2_000), System.currentTimeMillis())) }
            done += change.id
        }
        fresh.filter { it.id !in done }.groupBy { it.video }.forEach { (id, changes) ->
            val video = id?.let { tools.store.get(it) } ?: return@forEach
            tools.store.edit(video.id, *video.answer(changes, tools.store.brands.first()).toTypedArray())
            done += changes.map { it.id }
        }
        if (done.isNotEmpty()) known = known.run { copy(taken = taken + done) }
        return done.isNotEmpty()
    }

    private companion object { const val KNOWN = "known"; const val PAUSE_MS = 30_000L }
}
