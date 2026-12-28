package io.github.playverse.timer.network

import io.github.playverse.timer.UniversalTimer
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.TimerType
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation

private fun <T : CustomPacketPayload> type(name: String) = CustomPacketPayload.Type<T>(UniversalTimer.id(name))

/** @property canManage whether the player may control timers. If so, [timers] and [audiences] are complete while the window is open */
internal data class TimersPayload(val timers: List<Entry>, val canManage: Boolean, val audiences: List<Audience>) : CustomPacketPayload {

    /**
     * @property color `0xRRGGBB`, or -1 for the color chosen by the player
     * @property isShown whether the player belongs to the audience
     * @property revision changes with every change that is not just time passing
     */
    data class Entry(
        val id: ResourceLocation,
        val title: Component,
        val type: TimerType,
        val state: TimerState,
        val durationMillis: Long,
        val elapsedMillis: Long,
        val color: Int,
        val audience: Component,
        val isShown: Boolean,
        val revision: Int
    )

    data class Audience(val value: String, val name: Component)

    override fun type() = TYPE

    companion object {
        val TYPE = type<TimersPayload>("timers")
        private val TEXT = ComponentSerialization.TRUSTED_STREAM_CODEC
        private val ENTRY: StreamCodec<RegistryFriendlyByteBuf, Entry> = StreamCodec.of({ buf, value ->
            buf.writeResourceLocation(value.id)
            TEXT.encode(buf, value.title)
            buf.writeEnum(value.type)
            buf.writeEnum(value.state)
            buf.writeVarLong(value.durationMillis)
            buf.writeVarLong(value.elapsedMillis)
            buf.writeInt(value.color)
            TEXT.encode(buf, value.audience)
            buf.writeBoolean(value.isShown)
            buf.writeVarInt(value.revision)
        }, { buf ->
            Entry(
                buf.readResourceLocation(), TEXT.decode(buf), buf.readEnum(TimerType::class.java), buf.readEnum(TimerState::class.java),
                buf.readVarLong(), buf.readVarLong(), buf.readInt(), TEXT.decode(buf), buf.readBoolean(), buf.readVarInt()
            )
        })
        private val AUDIENCE: StreamCodec<RegistryFriendlyByteBuf, Audience> =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Audience::value, TEXT, Audience::name, ::Audience)
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TimersPayload> = StreamCodec.composite(
            ENTRY.apply(ByteBufCodecs.list()), TimersPayload::timers, ByteBufCodecs.BOOL, TimersPayload::canManage,
            AUDIENCE.apply(ByteBufCodecs.list()), TimersPayload::audiences, ::TimersPayload
        )
    }
}

internal data object OpenTimersPayload : CustomPacketPayload {

    val TYPE = type<OpenTimersPayload>("open")
    val CODEC: StreamCodec<RegistryFriendlyByteBuf, OpenTimersPayload> = StreamCodec.unit(this)

    override fun type() = TYPE
}

/** Tells the server whether the timer window is open. */
internal data class WatchTimersPayload(val isWatching: Boolean) : CustomPacketPayload {

    override fun type() = TYPE

    companion object {
        val TYPE = type<WatchTimersPayload>("watch")
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, WatchTimersPayload> =
            StreamCodec.composite(ByteBufCodecs.BOOL, WatchTimersPayload::isWatching, ::WatchTimersPayload)
    }
}

internal data class ControlTimerPayload(val id: ResourceLocation, val action: Action) : CustomPacketPayload {

    enum class Action { START, PAUSE, RESET, RESTART, ADD_MINUTE, REMOVE }

    override fun type() = TYPE

    companion object {
        val TYPE = type<ControlTimerPayload>("control")
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, ControlTimerPayload> = StreamCodec.of(
            { buf, value -> buf.writeResourceLocation(value.id).writeEnum(value.action) },
            { buf -> ControlTimerPayload(buf.readResourceLocation(), buf.readEnum(Action::class.java)) }
        )
    }
}

/** @property seconds the length of a countdown, or 0 for a stopwatch */
internal data class CreateTimerPayload(val title: String, val seconds: Int, val audience: String) : CustomPacketPayload {

    override fun type() = TYPE

    companion object {
        const val MAX_TITLE_LENGTH = 32
        private const val MAX_AUDIENCE_LENGTH = 64
        val TYPE = type<CreateTimerPayload>("create")
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, CreateTimerPayload> = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_TITLE_LENGTH), CreateTimerPayload::title, ByteBufCodecs.VAR_INT, CreateTimerPayload::seconds,
            ByteBufCodecs.stringUtf8(MAX_AUDIENCE_LENGTH), CreateTimerPayload::audience, ::CreateTimerPayload
        )
    }
}
