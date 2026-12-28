package io.github.playverse.timer

import io.github.playverse.timer.api.Timers
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.resources.ResourceLocation
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal object UniversalTimer : ModInitializer {

    const val MOD_ID = "universal_timer"
    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)
    val hasTeams = FabricLoader.getInstance().isModLoaded("universal_team")

    override fun onInitialize() {
        Timers.register()
        TimerSync.register()
        TimerControl.register()
        if (hasTeams) TeamSupport.register()
        if (FabricLoader.getInstance().isModLoaded("universal_mission")) MissionSupport.register()
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> TimerCommand.register(dispatcher) }
    }

    fun id(path: String): ResourceLocation = ResourceLocation.fromNamespaceAndPath(MOD_ID, path)
}
