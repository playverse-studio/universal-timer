package io.github.playverse.timer

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import io.github.playverse.timer.api.Timer
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.TimerType
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import java.io.IOException
import java.time.Duration
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.readText
import kotlin.io.path.writeText

internal class TimerStorage(server: MinecraftServer) {

    private class SavedTimer(
        val id: String = "",
        val type: TimerType? = null,
        val title: JsonElement? = null,
        val state: TimerState? = null,
        val durationMillis: Long = 0,
        val elapsedMillis: Long = 0,
        val audience: String = "",
        val color: Int? = null
    )

    private val file = server.getWorldPath(LevelResource.ROOT).resolve(UniversalTimer.MOD_ID).resolve("timers.json")
    private val ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE)
    private var writable = true
    private var lastSaved = ""

    /** @param add makes the timer known, which it has to be before it can change */
    fun load(add: (Timer) -> Unit) {
        if (!file.exists()) return
        try {
            for (json in JsonParser.parseString(file.readText()).asJsonArray) restore(GSON.fromJson(json, SavedTimer::class.java), add)
        } catch (e: IOException) {
            failed(e)
        } catch (e: JsonParseException) {
            failed(e)
        } catch (e: IllegalStateException) {
            failed(e)
        } catch (e: IllegalArgumentException) {
            failed(e)
        }
    }

    private fun restore(saved: SavedTimer, add: (Timer) -> Unit) {
        val id = requireNotNull(ResourceLocation.tryParse(saved.id)) { "Invalid timer ID: ${saved.id}" }
        val timer = Timer(id, requireNotNull(saved.type), readTitle(saved.title), Duration.ofMillis(saved.durationMillis))
        val audience = Audiences.read(saved.audience)
        val state = requireNotNull(saved.state)
        add(timer)
        timer.restore(saved.elapsedMillis, state, audience, saved.color)
    }

    private fun readTitle(json: JsonElement?): Component = ComponentSerialization.CODEC.parse(ops, requireNotNull(json)).getOrThrow(::IllegalArgumentException)

    private fun failed(e: Exception) {
        writable = false
        UniversalTimer.LOGGER.error("Failed to load {}. Timer changes will not be saved until it is fixed.", file, e)
    }

    fun save(timers: Collection<Timer>) {
        if (!writable) return
        val json = GSON.toJson(timers.map {
            SavedTimer(
                it.id.toString(), it.type, ComponentSerialization.CODEC.encodeStart(ops, it.title).getOrThrow(), it.state,
                it.durationMillis, it.elapsedMillis, Audiences.write(it.audience), it.color
            )
        })
        if (json == lastSaved) return
        try {
            file.createParentDirectories()
            val temporary = file.resolveSibling("timers.json.tmp")
            temporary.writeText(json)
            temporary.moveTo(file, true)
            lastSaved = json
        } catch (e: IOException) {
            UniversalTimer.LOGGER.error("Failed to save {}", file, e)
        }
    }

    private companion object {
        val GSON = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    }
}
