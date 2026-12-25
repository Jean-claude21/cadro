package digital.kete.cadro.storage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

data class Settings(
    val welcomed: Boolean = false,
    val voice: Boolean = true,
    val voiceTried: Boolean = false,
    val endSignal: Boolean = true,
    val countdown: Int = 3,
    val newSection: Int = 5,
    /** The section being filmed, as "project/section": still there at the next start if the app was closed meanwhile. */
    val filming: String = "",
    /** The spoken guide. Off until the person has been asked. */
    val guide: Boolean = false,
    val guideAsked: Boolean = false,
    val hints: Boolean = true,
    val check: Boolean = true,
    val gaze: Boolean = false,
    val chain: Boolean = false,
    /** Seconds between two chained sections. */
    val gap: Int = 5,
    /** Shows what to say near the lens. */
    val prompter: Boolean = true,
)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.store
    val settings: Flow<Settings> = store.data.map(::read)

    suspend fun get() = settings.first()

    suspend fun change(how: (Settings) -> Settings) {
        store.edit { stored ->
            val s = how(read(stored))
            stored[WELCOMED] = s.welcomed
            stored[VOICE] = s.voice
            stored[TRIED] = s.voiceTried
            stored[SIGNAL] = s.endSignal
            stored[COUNTDOWN] = s.countdown
            stored[SECTION] = s.newSection
            stored[FILMING] = s.filming
            stored[GUIDE] = s.guide
            stored[ASKED] = s.guideAsked
            stored[HINTS] = s.hints
            stored[CHECK] = s.check
            stored[GAZE] = s.gaze
            stored[CHAIN] = s.chain
            stored[GAP] = s.gap
            stored[PROMPTER] = s.prompter
        }
    }

    private fun read(p: Preferences) = Settings(
        p[WELCOMED] ?: false, p[VOICE] ?: true, p[TRIED] ?: false, p[SIGNAL] ?: true, p[COUNTDOWN] ?: 3, p[SECTION] ?: 5, p[FILMING].orEmpty(),
        p[GUIDE] ?: false, p[ASKED] ?: false, p[HINTS] ?: true, p[CHECK] ?: true, p[GAZE] ?: false, p[CHAIN] ?: false, p[GAP] ?: 5, p[PROMPTER] ?: true,
    )

    private companion object {
        val WELCOMED = booleanPreferencesKey("welcomed")
        val VOICE = booleanPreferencesKey("voice")
        val TRIED = booleanPreferencesKey("voice_tried")
        val SIGNAL = booleanPreferencesKey("end_signal")
        val COUNTDOWN = intPreferencesKey("countdown")
        val SECTION = intPreferencesKey("new_section")
        val FILMING = stringPreferencesKey("filming")
        val GUIDE = booleanPreferencesKey("guide")
        val ASKED = booleanPreferencesKey("guide_asked")
        val HINTS = booleanPreferencesKey("hints")
        val CHECK = booleanPreferencesKey("check")
        val GAZE = booleanPreferencesKey("gaze")
        val CHAIN = booleanPreferencesKey("chain")
        val GAP = intPreferencesKey("gap")
        val PROMPTER = booleanPreferencesKey("prompter")
    }
}
