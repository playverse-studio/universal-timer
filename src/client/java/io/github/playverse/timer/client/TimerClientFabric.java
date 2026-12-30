package io.github.playverse.timer.client;

import net.fabricmc.api.ClientModInitializer;

public final class TimerClientFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TimerClient.INSTANCE.onInitializeClient();
    }
}
