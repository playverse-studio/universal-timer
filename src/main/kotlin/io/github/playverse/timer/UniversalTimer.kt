package io.github.playverse.timer

import io.github.playverse.timer.api.Timers
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.minecraft.resources.ResourceLocation
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal object UniversalTimer {

    const val MOD_ID = "universal_timer"
    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)
    val hasTeams = Platform.isLoaded("universal_team")

    fun onInitialize() {
        Timers.register()
        TimerSync.register()
        TimerControl.register()
        if (hasTeams) TeamSupport.register()
        if (Platform.isLoaded("universal_mission")) MissionSupport.register()
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> TimerCommand.register(dispatcher) }
    }

    fun id(path: String): ResourceLocation = ResourceLocation.fromNamespaceAndPath(MOD_ID, path)
}
