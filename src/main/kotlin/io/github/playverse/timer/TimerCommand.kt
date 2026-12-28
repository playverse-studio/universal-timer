package io.github.playverse.timer

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import io.github.playverse.timer.api.Timer
import io.github.playverse.timer.api.TimerAudience
import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.api.Timers
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands.argument
import net.minecraft.commands.Commands.literal
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.time.Duration

private typealias Context = CommandContext<CommandSourceStack>

/** `/timers` opens the window. Its subcommands work without one, such as from the console and command blocks. */
internal object TimerCommand {

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        val root = dispatcher.register(
            literal("timers").executes(::open)
                .then(literal("list").executes(::list))
                .then(admin("create").then(id().then(time().then(title().executes(::create)))))
                .then(admin("stopwatch").then(id().then(title().executes(::stopwatch))))
                .then(admin("start").then(timer().executes { change(it, "시작했습니다", Timer::start) }))
                .then(admin("pause").then(timer().executes { change(it, "일시정지했습니다", Timer::pause) }))
                .then(admin("reset").then(timer().executes { context -> change(context, "초기화했습니다") { it.reset(); true } }))
                .then(admin("restart").then(timer().executes { context -> change(context, "처음부터 시작했습니다") { it.restart(); true } }))
                .then(admin("remove").then(timer().executes { context -> change(context, "삭제했습니다") { Timers.remove(it); true } }))
                .then(admin("add").then(timer().then(time().executes(::add))))
                .then(
                    admin("audience").then(
                        timer()
                            .then(literal("everyone").executes { audience(it, TimerAudience.Everyone) })
                            .then(literal("team").then(team().executes(::teamAudience)))
                            .then(
                                literal("player").then(
                                    argument("player", EntityArgument.player()).executes { audience(it, TimerAudience.Player(EntityArgument.getPlayer(it, "player").uuid)) }
                                )
                            )
                    )
                )
        )
        dispatcher.register(literal("타이머").executes(::open).redirect(root))
    }

    private fun admin(name: String): LiteralArgumentBuilder<CommandSourceStack> = literal(name).requires { it.hasPermission(2) }

    private fun id() = argument("id", ResourceLocationArgument.id())

    private fun timer() = id().suggests { _, builder -> SharedSuggestionProvider.suggestResource(Timers.all.map { it.id }, builder) }

    private fun time() = argument("time", StringArgumentType.word()).suggests { _, builder -> SharedSuggestionProvider.suggest(listOf("30s", "1m", "5m", "1m30s", "1h"), builder) }

    private fun title() = argument("title", StringArgumentType.greedyString())

    private fun team() = argument("team", StringArgumentType.word()).suggests { _, builder ->
        SharedSuggestionProvider.suggest(if (UniversalTimer.hasTeams) TeamSupport.names() else emptyList(), builder)
    }

    private fun open(context: Context): Int {
        val player = context.source.player
        return if (player != null && TimerSync.open(player)) 1 else list(context)
    }

    private fun list(context: Context): Int {
        val player = context.source.player
        val timers = Timers.all.filter { player == null || TimerSync.canManage(player) || it.isFor(player) }
        if (timers.isEmpty()) context.reply(Component.literal("타이머가 없습니다."))
        for (timer in timers) {
            val time = TimeFormat.format(TimeFormat.seconds(timer.type, timer.durationMillis, timer.elapsedMillis))
            context.reply(name(timer).append(" (${timer.id}) - $time, ${stateName(timer.state)}, ").append(Audiences.nameOf(timer.audience, context.source.server)))
        }
        return timers.size
    }

    private fun create(context: Context): Int {
        val time = context.time()
        if (!Timers.isValidDuration(time)) fail("시간은 1초부터 ${Timers.MAX_DURATION.toHours()}시간까지 쓸 수 있습니다.")
        return created(context, Timers.createCountdown(context.id(), context.title(), time))
    }

    private fun stopwatch(context: Context): Int = created(context, Timers.createStopwatch(context.id(), context.title()))

    private fun created(context: Context, timer: Timer?): Int {
        if (timer == null) fail("이미 있는 타이머 ID입니다: ${context.id()}")
        context.reply(name(timer).append(" 타이머를 만들었습니다. /timers start ${timer.id} 로 시작합니다."), true)
        return 1
    }

    private fun change(context: Context, done: String, action: (Timer) -> Boolean): Int {
        val timer = context.timer()
        if (!action(timer)) fail("지금은 할 수 없습니다. 타이머 상태: ${stateName(timer.state)}")
        context.reply(name(timer).append(" 타이머를 $done."), true)
        return 1
    }

    private fun add(context: Context): Int {
        val timer = context.timer()
        if (!timer.addTime(context.time())) fail("끝났거나 스톱워치인 타이머의 시간은 바꿀 수 없습니다.")
        context.reply(name(timer).append(" 타이머의 남은 시간: ${TimeFormat.format(TimeFormat.seconds(timer.type, timer.durationMillis, timer.elapsedMillis))}"), true)
        return 1
    }

    private fun teamAudience(context: Context): Int {
        val team = StringArgumentType.getString(context, "team").lowercase()
        if (!UniversalTimer.hasTeams || team !in TeamSupport.names()) fail("존재하지 않는 팀입니다: $team")
        return audience(context, TimerAudience.Team(team))
    }

    private fun audience(context: Context, audience: TimerAudience): Int {
        val timer = context.timer()
        timer.audience = audience
        context.reply(name(timer).append(" 타이머를 볼 대상: ").append(Audiences.nameOf(audience, context.source.server)), true)
        return 1
    }

    private fun stateName(state: TimerState) = when (state) {
        TimerState.READY -> "대기"
        TimerState.RUNNING -> "진행 중"
        TimerState.PAUSED -> "일시정지"
        TimerState.FINISHED -> "종료"
    }

    private fun name(timer: Timer): MutableComponent = Component.empty().append(timer.title)

    private fun Context.id() = ResourceLocationArgument.getId(this, "id")

    private fun Context.timer(): Timer = Timers.get(id()) ?: fail("존재하지 않는 타이머입니다: ${id()}")

    private fun Context.time(): Duration = TimeFormat.parse(StringArgumentType.getString(this, "time")) ?: fail("시간은 90, 5m, 1m30s, 1h처럼 써주세요.")

    private fun Context.title(): Component = Component.literal(StringArgumentType.getString(this, "title").trim())

    private fun Context.reply(message: Component, notifyAdmins: Boolean = false) = source.sendSuccess({ message }, notifyAdmins)

    private fun fail(message: String): Nothing = throw SimpleCommandExceptionType(Component.literal(message)).create()
}
