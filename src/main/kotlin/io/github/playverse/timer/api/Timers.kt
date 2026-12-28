package io.github.playverse.timer.api

import io.github.playverse.timer.TimerStorage
import io.github.playverse.timer.TimerSync
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.minecraft.Util
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import java.time.Duration
import java.util.Collections

/**
 * Creates, looks up and removes [timers][Timer].
 *
 * Timers run in real time, so a lagging server does not slow them down. They are saved with the world and continue where they
 * were after a restart. All members must be used on the server thread, and changes require a running server.
 */
object Timers {

    /** The longest possible countdown. */
    @JvmField
    val MAX_DURATION: Duration = Duration.ofDays(1)

    private const val MAX_INTEGRATED_STEP_MILLIS = 1000L

    private val timers = linkedMapOf<ResourceLocation, Timer>()
    private var storage: TimerStorage? = null
    private var revision = 0
    private var isChanged = false
    private var lastTick = 0L

    /** A read-only view of all timers, in the order they were created. */
    @JvmStatic
    val all: Collection<Timer> = Collections.unmodifiableCollection(timers.values)

    /** Returns the timer with the given ID, or `null` if there is none. */
    @JvmStatic
    fun get(id: ResourceLocation): Timer? = timers[id]

    /** Returns whether a countdown can have this length: more than zero and at most [MAX_DURATION]. */
    @JvmStatic
    fun isValidDuration(duration: Duration): Boolean = duration.toMillis() > 0 && duration <= MAX_DURATION

    /**
     * Creates a countdown. It does nothing until [Timer.start] is called.
     *
     * @return the new timer, or `null` if the ID is taken, for example by a timer from before a restart
     * @throws IllegalArgumentException if the duration is not [valid][isValidDuration]
     */
    @JvmStatic
    fun createCountdown(id: ResourceLocation, title: Component, duration: Duration): Timer? {
        require(isValidDuration(duration)) { "Invalid duration: $duration" }
        return add(Timer(id, TimerType.COUNTDOWN, title, duration))
    }

    /**
     * Creates a stopwatch. It does nothing until [Timer.start] is called.
     *
     * @return the new timer, or `null` if the ID is taken, for example by a timer from before a restart
     */
    @JvmStatic
    fun createStopwatch(id: ResourceLocation, title: Component): Timer? = add(Timer(id, TimerType.STOPWATCH, title, Duration.ZERO))

    /** Removes a timer without finishing it. Does nothing if it was already removed. */
    @JvmStatic
    fun remove(timer: Timer) {
        if (timers.remove(timer.id, timer)) isChanged = true
    }

    internal fun register() {
        ServerLifecycleEvents.SERVER_STARTING.register { server ->
            val storage = TimerStorage(server)
            this.storage = storage
            storage.load { saved -> timers[saved.id] = saved }
        }
        ServerLifecycleEvents.SERVER_STARTED.register { lastTick = Util.getMillis() }
        ServerTickEvents.END_SERVER_TICK.register(::tick)
        ServerLifecycleEvents.AFTER_SAVE.register { _, _, _ -> storage?.save(all) }
        ServerLifecycleEvents.SERVER_STOPPING.register { storage?.save(all) }
        ServerLifecycleEvents.SERVER_STOPPED.register {
            storage = null
            timers.clear()
            isChanged = false
        }
    }

    /** @return the new revision of the timer */
    internal fun change(timer: Timer): Int {
        check(storage != null) { "Timers can only be changed while a server is running" }
        check(timers[timer.id] === timer) { "Timer was removed: ${timer.id}" }
        isChanged = true
        return ++revision
    }

    private fun add(timer: Timer): Timer? {
        check(storage != null) { "Timers can only be created while a server is running" }
        if (timers.putIfAbsent(timer.id, timer) != null) return null
        change(timer)
        return timer
    }

    private fun tick(server: MinecraftServer) {
        val now = Util.getMillis()
        // An integrated server does not tick while the game is paused, and that time must not count.
        val passed = if (server.isDedicatedServer) now - lastTick else (now - lastTick).coerceAtMost(MAX_INTEGRATED_STEP_MILLIS)
        lastTick = now
        for (timer in timers.values.toList()) {
            if (timers[timer.id] === timer && timer.advance(passed)) TimerEvents.FINISHED.invoker().onFinished(timer)
        }
        TimerSync.update(server, isChanged)
        if (isChanged) storage?.save(all)
        isChanged = false
    }
}
