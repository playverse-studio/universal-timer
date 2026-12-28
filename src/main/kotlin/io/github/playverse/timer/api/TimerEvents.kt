package io.github.playverse.timer.api

import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.EventFactory

/** Events fired on the server thread. Listeners may change, create and remove timers. */
object TimerEvents {

    /** Fired after a timer starts or continues after a pause. */
    @JvmField
    val STARTED: Event<Started> = EventFactory.createArrayBacked(Started::class.java) { listeners ->
        Started { timer -> listeners.forEach { it.onStarted(timer) } }
    }

    /** Fired after a countdown reaches zero. The timer stays until it is removed. */
    @JvmField
    val FINISHED: Event<Finished> = EventFactory.createArrayBacked(Finished::class.java) { listeners ->
        Finished { timer -> listeners.forEach { it.onFinished(timer) } }
    }

    /** Listener for [STARTED]. */
    fun interface Started {
        /** Called with the timer that started. */
        fun onStarted(timer: Timer)
    }

    /** Listener for [FINISHED]. */
    fun interface Finished {
        /** Called with the countdown that finished. */
        fun onFinished(timer: Timer)
    }
}
