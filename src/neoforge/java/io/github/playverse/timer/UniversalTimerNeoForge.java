package io.github.playverse.timer;

import net.neoforged.fml.common.Mod;

@Mod("universal_timer")
public final class UniversalTimerNeoForge {
    public UniversalTimerNeoForge(net.neoforged.bus.api.IEventBus bus) {
        io.github.playverse.timer.neoforge.Network.bind(bus);
        UniversalTimer.INSTANCE.onInitialize();
    }
}
