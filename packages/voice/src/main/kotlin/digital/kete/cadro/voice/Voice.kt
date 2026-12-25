package digital.kete.cadro.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.domain.voice.Order
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class Listening { OFF, STARTING, ON, FAILED }

/** The app's side of the voice. Orders arrive on the main thread. */
class Voice(private val context: Context) {
    private val _state = MutableStateFlow(Listening.OFF)
    val state: StateFlow<Listening> = _state
    private val _orders = MutableSharedFlow<Command>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val orders: SharedFlow<Command> = _orders
    /** Something close to an order was heard, but not clearly enough. */
    private val _unclear = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val unclear: SharedFlow<Unit> = _unclear
    /** Loudness around the phone, 0 to 1, twice a second. */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    private var language: String? = null
    private var service: Messenger? = null
    private var crashes = 0

    private val inbox = Messenger(Handler(Looper.getMainLooper()) { hear(it.what, it.data); true })
    private val link = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) { service = Messenger(binder); language?.let(::ask) }
        // Android starts the process again by itself; after several crashes, touch takes over.
        override fun onServiceDisconnected(name: ComponentName) {
            service = null
            if (language != null) _state.value = if (++crashes > 3) Listening.FAILED else Listening.STARTING
        }
    }

    fun start(language: String) {
        if (this.language == language) return
        val bound = this.language != null
        this.language = language
        _state.value = Listening.STARTING
        if (!bound) context.bindService(Intent(context, VoiceService::class.java), link, Context.BIND_AUTO_CREATE) else ask(language)
    }

    fun stop() {
        if (language == null) return
        language = null
        send(VoiceService.STOP)
        context.unbindService(link)
        service = null
        _state.value = Listening.OFF
        _level.value = 0f
    }

    private fun ask(language: String) = send(VoiceService.START) { putString(VoiceService.LANGUAGE, language) }

    private fun send(what: Int, fill: Bundle.() -> Unit = {}) {
        try { service?.send(Message.obtain(null, what).apply { data = Bundle().apply(fill); replyTo = inbox }) } catch (_: RemoteException) { }
    }

    private fun hear(what: Int, data: Bundle) {
        if (language == null) return
        when (what) {
            VoiceService.READY -> _state.value = Listening.ON
            VoiceService.FAILED -> _state.value = Listening.FAILED
            VoiceService.LEVEL -> _level.value = data.getFloat(VoiceService.VALUE)
            VoiceService.HEARD -> {
                val order = data.getString(VoiceService.ORDER)
                if (order != null) _orders.tryEmit(Command(Order.valueOf(order), data.getInt(VoiceService.SECONDS).takeIf { it > 0 }))
                else if (data.getString(VoiceService.TEXT).orEmpty().split(" ").count { it != "[unk]" } > 1) _unclear.tryEmit(Unit)
            }
        }
    }
}
