package io.github.playverse.timer

import io.github.playverse.team.api.TeamEvents
import io.github.playverse.team.api.Teams
import io.github.playverse.timer.api.TimerAudience
import io.github.playverse.timer.api.Timers
import net.minecraft.network.chat.Component
import java.util.UUID

// Only touch this class when UniversalTimer.hasTeams is true.
internal object TeamSupport {

    fun register() {
        TeamEvents.DELETED.register { team -> Timers.all.filter { it.audience == TimerAudience.Team(team.name) }.forEach(Timers::remove) }
    }

    fun names(): List<String> = Teams.all.map { it.name }

    fun isMember(team: String, player: UUID): Boolean = Teams.of(player)?.name == team

    fun colorOf(team: String): Int? = Teams.get(team)?.color?.color

    fun nameOf(team: String): Component = Teams.get(team)?.coloredName() ?: Component.literal(team)
}
