package io.github.playverse.timer.client

import io.github.playverse.timer.api.TimerState
import io.github.playverse.timer.mixin.client.BossHealthOverlayAccessor
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.locale.Language
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.util.FastColor.ARGB32
import net.minecraft.util.FormattedCharSequence
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Shows timers at the top as translucent cards, the first one large, and the last seconds in the middle. Does not need Modern UI. */
internal object TimerHud {

    private const val MAX_TIMERS = 3
    private const val MARGIN = 6
    private const val PADDING = 7
    private const val GAP = 4
    private const val MIN_WIDTH = 104
    private const val MAX_TITLE_WIDTH = 140
    private const val TIME_SCALE = 2F
    private const val LARGE_HEIGHT = 44
    private const val SMALL_HEIGHT = 21
    private const val BAR_HEIGHT = 3
    private const val URGENT_MILLIS = 10_000
    private const val APPEAR_MILLIS = 300F
    private const val EFFECT_ROW_HEIGHT = 26
    private const val BOSS_BAR_HEIGHT = 19
    private const val BOSS_BARS_TOP = 12
    private const val FINAL_SCALE = 6F
    private const val FINAL_MARGIN = 32

    private const val BACKGROUND = 0x90101318.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val MUTED = 0xFFB4BAC4.toInt()
    private const val URGENT = 0xFFFF6B6B.toInt()
    private const val TRACK = 0x30FFFFFF

    private class Card(val timer: ClientTimer, val title: FormattedCharSequence, val time: Component)

    fun register() = HudRenderCallback.EVENT.register { graphics, _ -> render(graphics) }

    private fun render(graphics: GuiGraphics) {
        ClientTimers.updateClock()
        val client = Minecraft.getInstance()
        if (client.player == null || client.options.hideGui || client.debugOverlay.showDebugScreen()) return
        val timers = ClientTimers.all.filter { it.isOnHud }
        if (timers.isEmpty()) return
        val bottom = if (!TimerClientConfig.isHudEnabled) 0 else renderCards(client, graphics, timers.sortedBy { it.finishedAt == null && !it.isRunning }.take(MAX_TIMERS))
        timers.filter { it.isRunning && it.isCountdown }.minByOrNull { it.remainingMillis }?.let { renderFinal(client.font, graphics, it, if (TimerClientConfig.position == HudPosition.CENTER) bottom else 0) }
    }

    /** @return where the cards end */
    private fun renderCards(client: Minecraft, graphics: GuiGraphics, timers: List<ClientTimer>): Int {
        val font = client.font
        val scale = TimerClientConfig.size / 100F
        val cards = timers.map { Card(it, shorten(font, titleOf(it), MAX_TITLE_WIDTH), timeOf(it)) }
        val width = cards.withIndex().maxOf { (index, card) -> contentWidth(font, card, index == 0) }.coerceAtLeast(MIN_WIDTH - PADDING * 2) + PADDING * 2
        val screenWidth = (graphics.guiWidth() / scale).toInt()
        val left = when (TimerClientConfig.position) {
            HudPosition.LEFT -> MARGIN
            HudPosition.CENTER -> (screenWidth - width) / 2
            HudPosition.RIGHT -> screenWidth - width - MARGIN
        }
        var top = (topOf(client, graphics.guiHeight()) / scale).toInt() + MARGIN
        graphics.pose().pushPose()
        graphics.pose().scale(scale, scale, 1F)
        cards.forEachIndexed { index, card ->
            val missing = (1 - (ClientTimers.clock - card.timer.appearedAt) / APPEAR_MILLIS).coerceIn(0F, 1F).pow(3)
            val height = if (index == 0) LARGE_HEIGHT else SMALL_HEIGHT
            graphics.pose().pushPose()
            graphics.pose().translate(0F, -missing * (top + height), 0F)
            if (index == 0) renderLarge(graphics, font, card, scale, left, top, width) else renderSmall(graphics, font, card, scale, left, top, width)
            graphics.pose().popPose()
            top += height + GAP
        }
        graphics.pose().popPose()
        return (top * scale).toInt()
    }

    private fun contentWidth(font: Font, card: Card, isLarge: Boolean) =
        if (isLarge) maxOf(font.width(card.title), (font.width(card.time) * TIME_SCALE).toInt()) else font.width(card.title) + PADDING * 2 + font.width(card.time)

    private fun renderLarge(graphics: GuiGraphics, font: Font, card: Card, scale: Float, left: Int, top: Int, width: Int) {
        roundRect(graphics, scale, left, top, width, LARGE_HEIGHT, 6, BACKGROUND)
        graphics.drawString(font, card.title, left + (width - font.width(card.title)) / 2, top + PADDING - 1, MUTED)
        graphics.pose().pushPose()
        graphics.pose().translate(left + (width - font.width(card.time) * TIME_SCALE) / 2, top + PADDING + 10F, 0F)
        graphics.pose().scale(TIME_SCALE, TIME_SCALE, 1F)
        graphics.drawString(font, card.time, 0, 0, textColor(card.timer))
        graphics.pose().popPose()
        renderBar(graphics, card.timer, scale, left + PADDING, top + LARGE_HEIGHT - PADDING - 1, width - PADDING * 2)
    }

    private fun renderSmall(graphics: GuiGraphics, font: Font, card: Card, scale: Float, left: Int, top: Int, width: Int) {
        roundRect(graphics, scale, left, top, width, SMALL_HEIGHT, 5, BACKGROUND)
        graphics.drawString(font, card.title, left + PADDING, top + 4, MUTED)
        graphics.drawString(font, card.time, left + width - PADDING - font.width(card.time), top + 4, textColor(card.timer))
        renderBar(graphics, card.timer, scale, left + PADDING, top + SMALL_HEIGHT - BAR_HEIGHT - 3, width - PADDING * 2)
    }

    private fun renderBar(graphics: GuiGraphics, timer: ClientTimer, scale: Float, left: Int, top: Int, width: Int) {
        roundRect(graphics, scale, left, top, width, BAR_HEIGHT, 2, TRACK)
        val color = when {
            !timer.isRunning && timer.finishedAt == null -> MUTED
            isUrgent(timer) -> pulse(timer)
            else -> timer.color
        }
        if (timer.fraction > 0) roundRect(graphics, scale, left, top, width * timer.fraction, BAR_HEIGHT, 2, color)
    }

    private fun renderFinal(font: Font, graphics: GuiGraphics, timer: ClientTimer, cardsBottom: Int) {
        val seconds = timer.seconds
        if (seconds !in 1..TimerClientConfig.finalSeconds) return
        val passed = 1 - (timer.remainingMillis - (seconds - 1) * 1000) / 1000F
        val scale = FINAL_SCALE * (1 + 0.6F * (1 - passed * 4).coerceIn(0F, 1F).pow(3))
        val alpha = ((1 - (passed - 0.7F) / 0.3F).coerceIn(0F, 1F) * 255).roundToInt()
        // The font draws colors that are almost transparent as opaque.
        if (alpha < 8) return
        val text = seconds.toString()
        graphics.pose().pushPose()
        graphics.pose().translate(graphics.guiWidth() / 2F, maxOf(graphics.guiHeight() * 0.32F, cardsBottom + FINAL_MARGIN.toFloat()), 0F)
        graphics.pose().scale(scale, scale, 1F)
        graphics.pose().translate(-font.width(text) / 2F, -font.lineHeight / 2F, 0F)
        graphics.drawString(font, text, 0, 0, ARGB32.color(alpha, if (seconds <= 3) URGENT else WHITE))
        graphics.pose().popPose()
    }

    private fun titleOf(timer: ClientTimer): Component =
        if (timer.entry.state == TimerState.PAUSED) Component.translatable("universal_timer.hud.paused", timer.entry.title) else timer.entry.title

    private fun timeOf(timer: ClientTimer): Component =
        if (timer.entry.state == TimerState.FINISHED) Component.translatable("universal_timer.hud.finished") else Component.literal(timer.time)

    private fun textColor(timer: ClientTimer) = when {
        timer.entry.state == TimerState.PAUSED -> MUTED
        timer.finishedAt != null || isUrgent(timer) -> pulse(timer)
        else -> WHITE
    }

    private fun isUrgent(timer: ClientTimer) = timer.isRunning && timer.isCountdown && timer.remainingMillis <= URGENT_MILLIS

    /** Flashes white at the start of every second. */
    private fun pulse(timer: ClientTimer): Int {
        val millis = if (timer.finishedAt != null) ClientTimers.clock - timer.finishedAt else timer.elapsedMillis - timer.entry.durationMillis % 1000 + 1000
        return ARGB32.lerp(((cos(millis % 1000 / 1000F * 2 * PI) + 1) / 2 * 0.5).toFloat(), URGENT, WHITE)
    }

    private fun topOf(client: Minecraft, screenHeight: Int): Int = when (TimerClientConfig.position) {
        HudPosition.LEFT -> 0
        HudPosition.CENTER -> {
            val bars = (client.gui.bossOverlay as BossHealthOverlayAccessor).`universalTimer$getEvents`().size
            if (bars == 0) 0 else (BOSS_BARS_TOP - BOSS_BAR_HEIGHT / 2 + bars * BOSS_BAR_HEIGHT).coerceAtMost(screenHeight / 3 + BOSS_BAR_HEIGHT)
        }
        HudPosition.RIGHT -> {
            val effects = client.player!!.activeEffects.filter { it.showIcon() }
            EFFECT_ROW_HEIGHT * if (effects.any { !it.effect.value().isBeneficial }) 2 else if (effects.isNotEmpty()) 1 else 0
        }
    }

    private fun shorten(font: Font, text: Component, width: Int): FormattedCharSequence {
        if (font.width(text) <= width) return text.visualOrderText
        val start = font.substrByWidth(text, width - font.width(CommonComponents.ELLIPSIS))
        return Language.getInstance().getVisualOrder(FormattedText.composite(start, CommonComponents.ELLIPSIS))
    }

    private fun roundRect(graphics: GuiGraphics, hudScale: Float, x: Int, y: Int, width: Int, height: Int, radius: Int, color: Int) =
        roundRect(graphics, hudScale, x, y, width.toFloat(), height, radius, color)

    // Draws in screen pixels instead of GUI pixels to keep the corners smooth.
    private fun roundRect(graphics: GuiGraphics, hudScale: Float, x: Int, y: Int, width: Float, height: Int, radius: Int, color: Int) {
        val scale = Minecraft.getInstance().window.guiScale.toFloat() * hudScale
        val left = (x * scale).roundToInt()
        val top = (y * scale).roundToInt()
        val right = ((x + width) * scale).roundToInt()
        val bottom = ((y + height) * scale).roundToInt()
        val r = minOf((radius * scale).roundToInt(), (right - left) / 2, (bottom - top) / 2)
        graphics.pose().pushPose()
        graphics.pose().scale(1F / scale, 1F / scale, 1F)
        for (row in 0 until r) {
            val distance = r - row - 0.5F
            val inset = (r - sqrt(r * r - distance * distance)).roundToInt()
            graphics.fill(left + inset, top + row, right - inset, top + row + 1, color)
            graphics.fill(left + inset, bottom - row - 1, right - inset, bottom - row, color)
        }
        graphics.fill(left, top + r, right, bottom - r, color)
        graphics.pose().popPose()
    }
}
