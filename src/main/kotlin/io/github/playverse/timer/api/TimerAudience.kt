package io.github.playverse.timer.api

import java.util.UUID

/** Who sees a [Timer]. */
sealed interface TimerAudience {

    /** Every player on the server. */
    data object Everyone : TimerAudience

    /**
     * The members of a team, which needs Universal Team. The timer is removed together with the team.
     *
     * @property name the unique ID of the team
     */
    data class Team(val name: String) : TimerAudience

    /**
     * A single player, who may be offline.
     *
     * @property uuid the player's UUID
     */
    data class Player(val uuid: UUID) : TimerAudience
}
