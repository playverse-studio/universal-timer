package io.github.playverse.timer.client

import io.github.playverse.config.api.Config
import io.github.playverse.config.api.ConfigSide
import io.github.playverse.timer.UniversalTimer

internal enum class HudPosition { LEFT, CENTER, RIGHT }

internal object TimerClientConfig : Config(UniversalTimer.MOD_ID, ConfigSide.CLIENT) {

    val isHudEnabled by toggle("hud.enabled", true)
    val position by choice("hud.position", HudPosition.CENTER)

    /** Percent of the normal size. */
    val size by number("hud.size", 100, 50, 200, 10)
    val color by color("hud.color", 0xA8C7FA)

    /** The last seconds of a countdown that are shown in the middle of the screen. */
    val finalSeconds by number("alert.seconds", 5, 0, 10)
    val volume by number("alert.volume", 70, 0, 100, 10)
}
