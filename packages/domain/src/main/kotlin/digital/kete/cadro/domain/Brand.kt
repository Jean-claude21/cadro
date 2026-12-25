package digital.kete.cadro.domain

import kotlinx.serialization.Serializable

@Serializable
enum class Format(val width: Int, val height: Int) { VERTICAL(1080, 1920), HORIZONTAL(1920, 1080) }

/** What happens between two sections. Nothing overlaps: the video keeps its length. */
@Serializable
enum class Transition { CUT, FADE, FLASH, ZOOM }

@Serializable
enum class Corner { LEFT, RIGHT }

/** What a brand puts on a video. [tint] colours the ground behind the words, as 0xRRGGBB. */
@Serializable
data class Dress(val logo: String? = null, val corner: Corner = Corner.RIGHT, val tint: Int? = null)

/** A folder: the videos made for somebody, and how they must look. */
@Serializable
data class Brand(val id: String = newId(), val name: String, val dress: Dress = Dress(), val textStyle: TextStyle? = null, val format: Format = Format.VERTICAL, val createdAt: Long = 0)

/** Something the client wants changed. */
@Serializable
data class Ask(val id: String = newId(), val text: String, val done: Boolean = false)

/** What replaces the place behind the person. The original take is kept. */
@Serializable
enum class Backdrop { BLUR, WHITE, BLACK, TINT, PICTURE }

/** A take with another place behind the person, made once on the phone. */
@Serializable
data class Scene(val file: String, val backdrop: Backdrop)

/** Black or white, whichever is read best on this colour. */
fun inkOn(tint: Int): Int {
    fun part(shift: Int): Double { val c = (tint shr shift and 0xFF) / 255.0; return if (c <= .03928) c / 12.92 else Math.pow((c + .055) / 1.055, 2.4) }
    val light = .2126 * part(16) + .7152 * part(8) + .0722 * part(0)
    return if ((light + .05) / .05 > 1.05 / (light + .05)) 0x161617 else 0xFFFFFF
}
