package io.github.playverse.timer.client

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.mojang.blaze3d.platform.InputConstants
import io.github.playverse.timer.TimeFormat
import io.github.playverse.timer.UniversalTimer
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.Timers
import io.github.playverse.timer.network.ControlTimerPayload
import io.github.playverse.timer.network.ControlTimerPayload.Action
import io.github.playverse.timer.network.CreateTimerPayload
import io.github.playverse.timer.network.OpenTimersPayload
import io.github.playverse.timer.network.TimersPayload
import io.github.playverse.timer.network.WatchTimersPayload
import io.github.playverse.window.api.Dialogs
import io.github.playverse.window.api.Window
import io.github.playverse.window.api.Windows
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.I18n
import net.minecraft.network.chat.Component

private fun widget(type: String, vararg properties: Pair<String, Any>) = json("type" to type, *properties)

private fun json(vararg properties: Pair<String, Any>) = JsonObject().also { for ((name, value) in properties) it.add(name, element(value)) }

private fun element(value: Any): JsonElement = when (value) {
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is List<*> -> JsonArray().also { array -> value.forEach { array.add(element(it!!)) } }
    else -> error("Not JSON: $value")
}

// Only touch this class when Universal Window is installed.
internal object TimerWindow {

    private const val PROGRESS_STEPS = 1000
    private val PRESET_MINUTES = listOf(1, 3, 5, 10)
    private val WINDOW = UniversalTimer.id("timers")

    private val openKey = KeyMapping("key.universal_timer.open", InputConstants.KEY_J, "key.categories.universal_timer")
    private var window: Window? = null
    private var shownTimers: List<TimersPayload.Entry>? = null
    private var shownAudiences: List<TimersPayload.Audience>? = null
    private var canManage = false
    private val shownTimes = hashMapOf<String, String>()

    fun register() {
        Windows.register(WINDOW, ::setUp)
        KeyBindingHelper.registerKeyBinding(openKey)
        ClientPlayNetworking.registerGlobalReceiver(OpenTimersPayload.TYPE) { _, _ -> Windows.open(WINDOW) }
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (openKey.consumeClick()) if (client.screen == null) open(client)
            window?.let(::update)
        }
    }

    private fun open(client: Minecraft) {
        if (ClientPlayNetworking.canSend(WatchTimersPayload.TYPE)) Windows.open(WINDOW)
        else client.player?.displayClientMessage(Component.translatable("universal_timer.unavailable"), true)
    }

    private fun setUp(window: Window) {
        this.window = window
        shownTimers = null
        shownAudiences = null
        for (minutes in PRESET_MINUTES) window.onClick("preset_$minutes") {
            window["minutes"] = minutes.toString()
            window["seconds"] = "0"
        }
        window.onChange("type") { window.setVisible("length", it == "countdown") }
        window.onClick("create") { create(window) }
        window.onClose {
            this.window = null
            watch(false)
        }
        watch(true)
    }

    private fun watch(isWatching: Boolean) {
        if (ClientPlayNetworking.canSend(WatchTimersPayload.TYPE)) ClientPlayNetworking.send(WatchTimersPayload(isWatching))
    }

    private fun update(window: Window) {
        val entries = ClientTimers.all.map { it.entry.copy(elapsedMillis = 0) }
        if (entries != shownTimers || canManage != ClientTimers.canManage) {
            shownTimers = entries
            canManage = ClientTimers.canManage
            showTimers(window)
        }
        if (ClientTimers.audiences != shownAudiences) {
            shownAudiences = ClientTimers.audiences
            showAudiences(window)
        }
        for (timer in ClientTimers.all) {
            val id = timer.entry.id.toString()
            if (shownTimes.put(id, timer.time) == timer.time) continue
            window.setText("$id/time", timer.time)
            if (timer.isCountdown) window["$id/progress"] = progressOf(timer)
        }
    }

    private fun showTimers(window: Window) {
        shownTimes.clear()
        window.setVisible("form", canManage)
        val cards = ClientTimers.all.map(::card).ifEmpty { listOf(widget("label", "text" to I18n.get("universal_timer.empty"), "color" to "on_surface_variant")) }
        window.setContent("timers", widget("scroll", "padding" to 4, "gap" to 10, "children" to cards))
        if (canManage) ClientTimers.all.forEach { listen(window, it) }
    }

    private fun card(timer: ClientTimer): JsonObject {
        val entry = timer.entry
        val color = "#%06X".format(timer.color and 0xFFFFFF)
        val state = I18n.get("universal_timer.state.${entry.state.name.lowercase()}")
        val rows = arrayListOf(
            widget(
                "row", "gap" to 8, "children" to listOf(
                    widget("label", "text" to entry.title.string, "size" to 16, "max_lines" to 1, "weight" to 1, "tooltip" to entry.id.toString()),
                    widget("label", "text" to entry.audience.string, "size" to 12, "color" to "on_secondary_container", "background" to "secondary_container"),
                )
            ),
            widget(
                "row", "gap" to 8, "children" to listOf(
                    widget("label", "id" to "${entry.id}/time", "text" to timer.time, "size" to 30, "color" to color),
                    widget("label", "text" to state, "size" to 12, "color" to "on_surface_variant"), widget("spacer")
                )
            )
        )
        if (timer.isCountdown) rows += widget("progress_bar", "id" to "${entry.id}/progress", "max" to PROGRESS_STEPS, "value" to progressOf(timer))
        if (canManage) rows += widget("row", "gap" to 4, "children" to actionsOf(timer).map { button(timer, it) } + widget("spacer") + button(timer, Action.REMOVE))
        return widget("group", "padding" to 12, "gap" to 6, "children" to rows)
    }

    private fun button(timer: ClientTimer, action: Action) = widget(
        "button", "id" to idOf(timer, action), "size" to 12, "text" to I18n.get("universal_timer.action.${action.name.lowercase()}"),
        "variant" to when (action) {
            Action.START, Action.PAUSE, Action.RESTART -> "tonal"
            else -> "text"
        }
    )

    private fun idOf(timer: ClientTimer, action: Action) = "${timer.entry.id}/${action.name.lowercase()}"

    private fun progressOf(timer: ClientTimer) = (timer.fraction * PROGRESS_STEPS).toInt()

    private fun actionsOf(timer: ClientTimer): List<Action> {
        val main = when (timer.entry.state) {
            TimerState.READY -> listOf(Action.START)
            TimerState.RUNNING -> listOf(Action.PAUSE, Action.RESET)
            TimerState.PAUSED -> listOf(Action.START, Action.RESET)
            TimerState.FINISHED -> listOf(Action.RESTART, Action.RESET)
        }
        return if (timer.isCountdown && timer.entry.state != TimerState.FINISHED) main + Action.ADD_MINUTE else main
    }

    private fun listen(window: Window, timer: ClientTimer) {
        fun send(action: Action) = ClientPlayNetworking.send(ControlTimerPayload(timer.entry.id, action))
        for (action in actionsOf(timer)) window.onClick(idOf(timer, action)) { send(action) }
        window.onClick(idOf(timer, Action.REMOVE)) {
            Dialogs.confirm(I18n.get("universal_timer.action.remove"), I18n.get("universal_timer.confirm_remove", timer.entry.title.string)) { if (it) send(Action.REMOVE) }
        }
    }

    private fun showAudiences(window: Window) {
        val items = ClientTimers.audiences.map { json("value" to it.value, "text" to it.name.string) }
        val value = (window["audience"] as? String)?.takeIf { old -> ClientTimers.audiences.any { it.value == old } } ?: "everyone"
        window.setContent("audiences", widget("combo_box", "id" to "audience", "value" to value, "items" to items))
    }

    private fun create(window: Window) {
        val title = (window["title"] as String).trim()
        if (title.isEmpty()) return showError(window, "universal_timer.error.title")
        val isCountdown = window["type"] == "countdown"
        val seconds = if (isCountdown) secondsOf(window) else 0
        if (seconds == null) return showError(window, "universal_timer.error.time", TimeFormat.format(Timers.MAX_DURATION.seconds))
        window.setVisible("error", false)
        ClientPlayNetworking.send(CreateTimerPayload(title, seconds, window["audience"] as? String ?: "everyone"))
        window["title"] = ""
    }

    private fun secondsOf(window: Window): Int? {
        val minutes = (window["minutes"] as String).trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        val seconds = (window["seconds"] as String).trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        if (minutes < 0 || seconds < 0) return null
        return (minutes * 60L + seconds).takeIf { it in 1..Timers.MAX_DURATION.seconds }?.toInt()
    }

    private fun showError(window: Window, key: String, vararg arguments: Any) {
        window.setText("error", I18n.get(key, *arguments))
        window.setVisible("error", true)
    }
}
