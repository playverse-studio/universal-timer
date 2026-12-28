package io.github.playverse.timer

import io.github.playverse.nickname.api.Nicknames
import io.github.playverse.timer.api.TimerAudience
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID
import kotlin.jvm.optionals.getOrNull

internal object Audiences {

    fun includes(audience: TimerAudience, player: ServerPlayer): Boolean = when (audience) {
        TimerAudience.Everyone -> true
        is TimerAudience.Team -> UniversalTimer.hasTeams && TeamSupport.isMember(audience.name, player.uuid)
        is TimerAudience.Player -> audience.uuid == player.uuid
    }

    fun colorOf(audience: TimerAudience): Int? = if (audience is TimerAudience.Team && UniversalTimer.hasTeams) TeamSupport.colorOf(audience.name) else null

    fun nameOf(audience: TimerAudience, server: MinecraftServer): Component = when (audience) {
        TimerAudience.Everyone -> Component.translatableWithFallback("universal_timer.everyone", "모두")
        is TimerAudience.Team -> if (UniversalTimer.hasTeams) TeamSupport.nameOf(audience.name) else Component.literal(audience.name)
        is TimerAudience.Player -> Nicknames.displayNameOf(audience.uuid, accountName(audience.uuid, server))
    }

    fun choices(server: MinecraftServer): List<TimerAudience> =
        listOf(TimerAudience.Everyone) + (if (UniversalTimer.hasTeams) TeamSupport.names() else emptyList()).map(TimerAudience::Team) +
            server.playerList.players.map { TimerAudience.Player(it.uuid) }

    fun write(audience: TimerAudience): String = when (audience) {
        TimerAudience.Everyone -> "everyone"
        is TimerAudience.Team -> "team:${audience.name}"
        is TimerAudience.Player -> "player:${audience.uuid}"
    }

    /** @throws IllegalArgumentException if [text] does not come from [write] */
    fun read(text: String): TimerAudience {
        val value = text.substringAfter(':')
        return when (text.substringBefore(':')) {
            "everyone" -> TimerAudience.Everyone
            "team" -> TimerAudience.Team(value)
            "player" -> TimerAudience.Player(UUID.fromString(value))
            else -> throw IllegalArgumentException("Unknown audience: $text")
        }
    }

    private fun accountName(player: UUID, server: MinecraftServer) =
        server.playerList.getPlayer(player)?.gameProfile?.name ?: server.profileCache?.get(player)?.getOrNull()?.name ?: player.toString()
}
