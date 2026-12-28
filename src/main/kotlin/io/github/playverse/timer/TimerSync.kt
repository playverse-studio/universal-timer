package io.github.playverse.timer

import io.github.playverse.timer.api.Timer
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.Timers
import io.github.playverse.timer.network.OpenTimersPayload
import io.github.playverse.timer.network.TimersPayload
import io.github.playverse.timer.network.WatchTimersPayload
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/** Sends players the timers they can see. Clients count by themselves, so running timers are only sent again now and then. */
internal object TimerSync {

    private const val INTERVAL_TICKS = 10
    private const val RESYNC_TICKS = 100

    private val lastSent = hashMapOf<UUID, TimersPayload>()
    private val watchers = hashSetOf<UUID>()

    fun register() {
        PayloadTypeRegistry.playS2C().register(TimersPayload.TYPE, TimersPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(OpenTimersPayload.TYPE, OpenTimersPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(WatchTimersPayload.TYPE, WatchTimersPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(WatchTimersPayload.TYPE) { payload, context ->
            val player = context.player()
            if (payload.isWatching) watchers += player.uuid else watchers -= player.uuid
            send(player, true)
        }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ -> forget(handler.player.uuid) }
        ServerLifecycleEvents.SERVER_STOPPED.register {
            lastSent.clear()
            watchers.clear()
        }
    }

    fun canManage(player: ServerPlayer): Boolean = player.hasPermissions(2)

    /** @return `false` if the client cannot show the window */
    fun open(player: ServerPlayer): Boolean {
        if (!ServerPlayNetworking.canSend(player, OpenTimersPayload.TYPE)) return false
        ServerPlayNetworking.send(player, OpenTimersPayload)
        return true
    }

    fun update(server: MinecraftServer, isChanged: Boolean) {
        val isResync = server.tickCount % RESYNC_TICKS == 0 && Timers.all.any { it.state == TimerState.RUNNING }
        // Teams, nicknames and permissions can change without notice.
        if (isChanged || isResync || server.tickCount % INTERVAL_TICKS == 0) server.playerList.players.forEach { send(it, isResync) }
    }

    private fun send(player: ServerPlayer, isForced: Boolean) {
        if (!ServerPlayNetworking.canSend(player, TimersPayload.TYPE)) return
        val canManage = canManage(player)
        val isManaging = canManage && player.uuid in watchers
        val payload = TimersPayload(
            Timers.all.filter { isManaging || it.isFor(player) }.map { entry(it, player) }, canManage,
            if (isManaging) Audiences.choices(player.server).map { TimersPayload.Audience(Audiences.write(it), Audiences.nameOf(it, player.server)) } else emptyList()
        )
        val old = lastSent.put(player.uuid, payload)
        if (isForced || old == null || old.withoutTime() != payload.withoutTime()) ServerPlayNetworking.send(player, payload)
    }

    private fun TimersPayload.withoutTime() = copy(timers = timers.map { it.copy(elapsedMillis = 0) })

    private fun entry(timer: Timer, player: ServerPlayer) = TimersPayload.Entry(
        timer.id, timer.title, timer.type, timer.state, timer.durationMillis, timer.elapsedMillis, timer.color ?: Audiences.colorOf(timer.audience) ?: -1,
        Audiences.nameOf(timer.audience, player.server), timer.isFor(player), timer.revision
    )

    private fun forget(player: UUID) {
        lastSent -= player
        watchers -= player
    }
}
