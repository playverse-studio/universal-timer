package io.github.playverse.timer.api

import io.github.playverse.timer.Audiences
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import java.time.Duration

/** Which way a [Timer] counts. */
enum class TimerType {

    /** Counts down from [Timer.duration] and then finishes. */
    COUNTDOWN,

    /** Counts up from zero until it is paused. */
    STOPWATCH
}

/** What a [Timer] is doing. */
enum class TimerState {

    /** Not started yet, or reset. Players do not see the timer. */
    READY,

    /** Counting. */
    RUNNING,

    /** Stopped by [Timer.pause]. Players still see the timer. */
    PAUSED,

    /** A countdown that reached zero. */
    FINISHED
}

/**
 * A countdown or stopwatch. Use [Timers] to create, look up and remove timers.
 *
 * Changes are saved with the world and shown to the [audience] right away. Methods and setters that change a timer must be
 * called on the server thread and throw an [IllegalStateException] after the timer was removed.
 *
 * @property id the unique ID used in commands and saves
 */
class Timer internal constructor(val id: ResourceLocation, val type: TimerType, title: Component, duration: Duration) {

    internal var durationMillis = duration.toMillis()
        private set
    internal var elapsedMillis = 0L
        private set

    /** Changes whenever clients can no longer predict the time by themselves. */
    internal var revision = 0
        private set

    /** What the timer is doing now. */
    var state: TimerState = TimerState.READY
        private set

    /** The name shown to players. */
    var title: Component = title
        set(value) {
            changing()
            field = value
        }

    /** Who sees the timer, [TimerAudience.Everyone] at first. */
    var audience: TimerAudience = TimerAudience.Everyone
        set(value) {
            changing()
            field = value
        }

    /** The color as `0xRRGGBB`, or `null` to use the team color or the color each player has chosen. */
    var color: Int? = null
        set(value) {
            changing()
            field = value?.and(0xFFFFFF)
        }

    /** The full length of a countdown, including [added time][addTime]. Zero for a stopwatch. */
    val duration: Duration get() = Duration.ofMillis(durationMillis)

    /** How long the timer has been running, without pauses. */
    val elapsed: Duration get() = Duration.ofMillis(elapsedMillis)

    /** The time left of a countdown. Zero for a stopwatch. */
    val remaining: Duration get() = Duration.ofMillis((durationMillis - elapsedMillis).coerceAtLeast(0))

    /**
     * Starts the timer, or continues it after a pause.
     *
     * @return `false` if it is already running or finished
     */
    fun start(): Boolean {
        if (state != TimerState.READY && state != TimerState.PAUSED) return false
        changing()
        state = TimerState.RUNNING
        TimerEvents.STARTED.invoker().onStarted(this)
        return true
    }

    /**
     * Stops the timer until [start] is called.
     *
     * @return `false` if it is not running
     */
    fun pause(): Boolean {
        if (state != TimerState.RUNNING) return false
        changing()
        state = TimerState.PAUSED
        return true
    }

    /** Goes back to the beginning without starting. [Added time][addTime] stays. */
    fun reset() {
        changing()
        elapsedMillis = 0
        state = TimerState.READY
    }

    /** Starts from the beginning, whatever the timer was doing. */
    fun restart() {
        reset()
        start()
    }

    /**
     * Makes a countdown longer, or shorter if [time] is negative. A running countdown with no time left finishes on the next tick.
     *
     * @return `false` if this is a stopwatch or already finished
     */
    fun addTime(time: Duration): Boolean {
        if (type != TimerType.COUNTDOWN || state == TimerState.FINISHED) return false
        changing()
        val limit = Timers.MAX_DURATION.toMillis()
        durationMillis = (durationMillis + time.toMillis().coerceIn(-limit, limit)).coerceIn(elapsedMillis.coerceIn(1, limit), limit)
        return true
    }

    /** Returns whether the player belongs to the [audience]. */
    fun isFor(player: ServerPlayer): Boolean = Audiences.includes(audience, player)

    /** @return whether the timer finished */
    internal fun advance(millis: Long): Boolean {
        if (state != TimerState.RUNNING) return false
        elapsedMillis += millis
        if (type != TimerType.COUNTDOWN || elapsedMillis < durationMillis) return false
        changing()
        elapsedMillis = durationMillis
        state = TimerState.FINISHED
        return true
    }

    internal fun restore(elapsedMillis: Long, state: TimerState, audience: TimerAudience, color: Int?) {
        this.elapsedMillis = elapsedMillis
        this.state = state
        this.audience = audience
        this.color = color
    }

    private fun changing() {
        revision = Timers.change(this)
    }
}
