package digital.kete.cadro.domain.filming

import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project

/** The camera, as filming needs it. */
interface Shooter {
    /** Starts to record and returns once pictures are being written. Throws when the camera cannot record. */
    suspend fun start(): Shooting
}

interface Shooting {
    /** How much is written, in milliseconds. */
    fun positionMs(): Long
    /** Ends the file. Null when nothing usable was written. */
    suspend fun stop(): Footage?
    /** Stops and erases the file. */
    suspend fun drop()
}

data class Footage(val file: String, val lengthMs: Long, val hasSound: Boolean)

/** Reading and changing projects, as filming needs it. */
interface Projects {
    suspend fun get(id: String): Project?
    suspend fun edit(id: String, vararg edits: Edit): Project?
}
