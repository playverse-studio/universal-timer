package io.github.playverse.timer.client;

import net.neoforged.fml.ModList;

final class Platform {
    static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

}
