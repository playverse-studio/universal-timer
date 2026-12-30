package io.github.playverse.timer;

import net.neoforged.fml.ModList;

final class Platform {
    static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

}
