package io.github.playverse.timer.client

import net.fabricmc.loader.api.FabricLoader

internal object Platform {
    fun isLoaded(id: String) = FabricLoader.getInstance().isModLoaded(id)
}
