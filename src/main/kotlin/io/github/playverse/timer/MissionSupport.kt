package io.github.playverse.timer

import io.github.playverse.mission.api.MissionOwner
import io.github.playverse.mission.api.Reward
import io.github.playverse.mission.api.RewardTypes
import io.github.playverse.timer.api.Timers
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.GsonHelper
import java.time.Duration

// Only touch this class when Universal Mission is installed.
internal object MissionSupport {

    fun register() = RewardTypes.register("TIMER") { json, _ ->
        val id = ResourceLocation.tryParse(GsonHelper.getAsString(json, "timer"))
        val seconds = GsonHelper.getAsInt(json, "seconds")
        require(id != null) { "timer must be a timer ID" }
        require(seconds != 0) { "seconds must not be zero" }
        object : Reward {
            override fun onComplete(owner: MissionOwner) {
                Timers.get(id)?.addTime(Duration.ofSeconds(seconds.toLong()))
            }

            override fun describe() = Component.literal("시간 ${if (seconds > 0) "+" else ""}${seconds}초")
        }
    }
}
