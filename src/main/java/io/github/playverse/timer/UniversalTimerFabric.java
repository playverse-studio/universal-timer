package io.github.playverse.timer;

import net.fabricmc.api.ModInitializer;

public final class UniversalTimerFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        UniversalTimer.INSTANCE.onInitialize();
    }
}
