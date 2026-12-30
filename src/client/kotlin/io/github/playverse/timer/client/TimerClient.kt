package io.github.playverse.timer.client

import io.github.playverse.timer.network.TimersPayload
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking

internal object TimerClient {

    fun onInitializeClient() {
        TimerClientConfig
        ClientPlayNetworking.registerGlobalReceiver(TimersPayload.TYPE) { payload, _ -> ClientTimers.receive(payload) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, client -> client.execute(ClientTimers::clear) }
        ClientTickEvents.END_CLIENT_TICK.register { ClientTimers.tick() }
        TimerHud.register()
        if (Platform.isLoaded("universal_window")) TimerWindow.register()
    }
}
