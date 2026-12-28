package io.github.playverse.timer.client

import io.github.playverse.timer.TimeFormat
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.TimerType
import io.github.playverse.timer.network.TimersPayload
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents

/** A timer as last sent by the server, which counts on by itself. */
internal class ClientTimer(val entry: TimersPayload.Entry, private val receivedAt: Long, val appearedAt: Long, val finishedAt: Long?) {

    val isRunning get() = entry.state == TimerState.RUNNING
    val isCountdown get() = entry.type == TimerType.COUNTDOWN
    val elapsedMillis get() = entry.elapsedMillis + if (isRunning) ClientTimers.clock - receivedAt else 0
    val remainingMillis get() = (entry.durationMillis - elapsedMillis).coerceAtLeast(0)
    val seconds get() = TimeFormat.seconds(entry.type, entry.durationMillis, elapsedMillis)
    val time get() = TimeFormat.format(seconds)
    val fraction get() = if (isCountdown) remainingMillis.toFloat() / entry.durationMillis.coerceAtLeast(1) else 1F
    val color get() = (if (entry.color == -1) TimerClientConfig.color else entry.color) or OPAQUE

    /** Finished countdowns stay on the screen for a moment. */
    val isOnHud: Boolean
        get() = entry.isShown && when (entry.state) {
            TimerState.READY -> false
            TimerState.RUNNING, TimerState.PAUSED -> true
            TimerState.FINISHED -> finishedAt != null && ClientTimers.clock - finishedAt < FINISHED_MILLIS
        }

    private companion object {
        const val FINISHED_MILLIS = 5000L
        const val OPAQUE = 0xFF000000.toInt()
    }
}

internal object ClientTimers {

    var all = emptyList<ClientTimer>()
        private set
    var canManage = false
        private set
    var audiences = emptyList<TimersPayload.Audience>()
        private set

    /** Milliseconds that stand still while the game is paused. */
    var clock = 0L
        private set
    private var lastUpdate = Util.getMillis()
    private val lastSeconds = hashMapOf<ResourceLocation, Long>()

    fun receive(payload: TimersPayload) {
        updateClock()
        val old = all.associateBy { it.entry.id }
        all = payload.timers.map { entry ->
            val before = old[entry.id]
            val hasFinished = entry.state == TimerState.FINISHED && before != null && before.entry.state != TimerState.FINISHED
            if (hasFinished && entry.isShown) play(SoundEvents.BELL_BLOCK, 1F)
            ClientTimer(
                entry, clock, before?.takeIf { it.isOnHud }?.appearedAt ?: clock,
                if (hasFinished) clock else before?.finishedAt?.takeIf { entry.state == TimerState.FINISHED }
            )
        }
        canManage = payload.canManage
        audiences = payload.audiences
        lastSeconds.keys.retainAll(all.mapTo(hashSetOf()) { it.entry.id })
    }

    fun clear() {
        all = emptyList()
        canManage = false
        audiences = emptyList()
        lastSeconds.clear()
    }

    fun updateClock() {
        val now = Util.getMillis()
        if (!Minecraft.getInstance().isPaused) clock += now - lastUpdate
        lastUpdate = now
    }

    fun tick() {
        updateClock()
        for (timer in all) {
            if (!timer.isRunning || !timer.isCountdown || !timer.entry.isShown) continue
            val seconds = timer.seconds
            val last = lastSeconds.put(timer.entry.id, seconds) ?: continue
            if (seconds < last && seconds in 1..TimerClientConfig.finalSeconds) play(SoundEvents.NOTE_BLOCK_PLING.value(), if (seconds == 1L) 1.5F else 1F)
        }
    }

    private fun play(sound: SoundEvent, pitch: Float) {
        val volume = TimerClientConfig.volume / 100F
        if (volume > 0) Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume))
    }
}
