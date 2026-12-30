package io.github.playverse.timer.client;

import net.neoforged.fml.common.Mod;

@Mod(value = "universal_timer", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class TimerClientNeoForge {
    public TimerClientNeoForge(net.neoforged.bus.api.IEventBus bus) {
        io.github.playverse.timer.neoforge.ClientHooks.INSTANCE.setBus(bus);
        TimerClient.INSTANCE.onInitializeClient();
    }
}
