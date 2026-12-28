package io.github.playverse.timer

import io.github.playverse.timer.api.Timers
import io.github.playverse.timer.network.ControlTimerPayload
import io.github.playverse.timer.network.ControlTimerPayload.Action
import io.github.playverse.timer.network.CreateTimerPayload
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.chat.Component
import java.time.Duration

/** Handles what operators do in the timer window. */
internal object TimerControl {

    fun register() {
        PayloadTypeRegistry.playC2S().register(ControlTimerPayload.TYPE, ControlTimerPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(CreateTimerPayload.TYPE, CreateTimerPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(ControlTimerPayload.TYPE) { payload, context -> if (TimerSync.canManage(context.player())) control(payload) }
        ServerPlayNetworking.registerGlobalReceiver(CreateTimerPayload.TYPE) { payload, context -> if (TimerSync.canManage(context.player())) create(payload) }
    }

    private fun control(payload: ControlTimerPayload) {
        val timer = Timers.get(payload.id) ?: return
        when (payload.action) {
            Action.START -> timer.start()
            Action.PAUSE -> timer.pause()
            Action.RESET -> timer.reset()
            Action.RESTART -> timer.restart()
            Action.ADD_MINUTE -> timer.addTime(Duration.ofMinutes(1))
            Action.REMOVE -> Timers.remove(timer)
        }
    }

    private fun create(payload: CreateTimerPayload) {
        val audience = try {
            Audiences.read(payload.audience)
        } catch (_: IllegalArgumentException) {
            return
        }
        val duration = Duration.ofSeconds(payload.seconds.toLong())
        if (payload.title.isBlank() || payload.seconds != 0 && !Timers.isValidDuration(duration)) return
        val id = generateSequence(1) { it + 1 }.map { UniversalTimer.id("timer_$it") }.first { Timers.get(it) == null }
        val title = Component.literal(payload.title.trim())
        val timer = (if (payload.seconds == 0) Timers.createStopwatch(id, title) else Timers.createCountdown(id, title, duration)) ?: return
        timer.audience = audience
    }
}
