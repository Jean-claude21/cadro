package digital.kete.cadro.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A template that travels from one phone to another. It holds words and times, never pictures. */
@Serializable
data class TemplateFile(val cadro: Int, val template: Template) {
    companion object {
        const val VERSION = 1
        const val MOST_BYTES = 256 * 1024
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = false; prettyPrint = true }

        fun write(template: Template): String = json.encodeToString(TemplateFile(VERSION, template.copy(look = template.look?.shared())))

        /** Null when this is not a template Cadro can trust. It always becomes a new one, belonging to the person. */
        fun read(text: String): Template? {
            if (text.length > MOST_BYTES) return null
            val file = try { json.decodeFromString<TemplateFile>(text.trimStart('\uFEFF')) } catch (_: SerializationException) { return null } catch (_: IllegalArgumentException) { return null }
            if (file.cadro !in 1..VERSION) return null
            val template = file.template
            if (template.steps.size !in 1..60 || template.name.fr.isBlank() && template.name.en.isBlank()) return null
            if (template.steps.any { it.seconds !in 1..60 || (it.shortSeconds ?: 1) !in 1..60 }) return null
            fun Words.safe(most: Int) = Words(fr.ifBlank { en }.take(most), en.ifBlank { fr }.take(most))
            return template.copy(
                id = newId(), mine = true, look = template.look?.shared(), name = template.name.safe(80),
                steps = template.steps.map { it.copy(name = it.name.safe(60), tip = it.tip.safe(600), text = it.text.safe(160), script = it.script.safe(600), place = it.place.safe(40)) },
            )
        }
    }
}
