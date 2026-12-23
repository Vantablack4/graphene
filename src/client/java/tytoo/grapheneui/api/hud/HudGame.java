package tytoo.grapheneui.api.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;
import tytoo.grapheneui.internal.mixin.BossHealthOverlayAccessor;
import tytoo.grapheneui.internal.mixin.ChatComponentAccessor;
import tytoo.grapheneui.internal.mixin.GuiHudAccessor;
import tytoo.grapheneui.internal.mixin.SubtitleOverlayAccessor;
import tytoo.grapheneui.internal.mixin.ToastInstanceAccessor;
import tytoo.grapheneui.internal.mixin.ToastManagerAccessor;

import java.util.List;
import java.util.Optional;

/** Where the game's own displays stand right now, in GUI pixels. */
final class HudGame {
    private static final int HOTBAR_HALF = 91;
    private static final int HOTBAR_HEIGHT = 22;
    /** The hotbar, the hearts and the other rows above it, and the name of the item in hand. */
    private static final int STATUS_HEIGHT = 60;
    /** The weight the player carries, right of the hotbar. */
    private static final int WEIGHT_ROOM = 74;
    /** The other hand and the energy left for work, left of the hotbar. */
    private static final int LEFT_ROOM = 72;
    private static final int LEFT_HEIGHT = 34;
    private static final int CROSSHAIR_HALF = 9;
    private static final int ACTION_BAR_TOP = 72;
    private static final int LINE = 9;
    private static final int CHAT_FOOT = 40;
    private static final int CHAT_SIDE = 12;
    private static final int CHAT_TICKS = 200;
    private static final int CHAT_PAGE = 20;
    private static final int EFFECT = 25;
    private static final int EFFECT_ROW = 26;
    private static final int BOSS_TOP = 3;
    private static final int BOSS_STEP = 19;
    private static final int BOSS_HALF = 91;
    private static final int SUBTITLE_WIDTH = 120;
    private static final int SUBTITLE_FOOT = 30;
    private static final int SCORES = 15;

    /** Takes rectangles in GUI pixels. */
    interface Sink {
        void add(double left, double top, double width, double height);
    }

    private HudGame() {
    }

    static void hotbar(int width, int height, Sink areas) {
        areas.add(width / 2 - HOTBAR_HALF, height - STATUS_HEIGHT, 2 * HOTBAR_HALF, STATUS_HEIGHT);
        areas.add(width / 2 + HOTBAR_HALF, height - HOTBAR_HEIGHT, WEIGHT_ROOM, HOTBAR_HEIGHT);
        areas.add(width / 2 - HOTBAR_HALF - LEFT_ROOM, height - LEFT_HEIGHT, LEFT_ROOM, LEFT_HEIGHT);
    }

    static void crosshair(int width, int height, Sink areas) {
        areas.add(width / 2.0D - CROSSHAIR_HALF, height / 2.0D - CROSSHAIR_HALF, 2 * CROSSHAIR_HALF, 2 * CROSSHAIR_HALF);
    }

    /** Everything that comes and goes. */
    static void others(Minecraft client, int width, int height, Sink areas) {
        toasts(client, width, areas);
        if (client.player == null || client.level == null) return;
        Font font = client.font;
        Hud gui = client.gui.hud;
        GuiHudAccessor hud = (GuiHudAccessor) gui;
        Component bar = hud.graphene$overlayMessage();
        if (bar != null && hud.graphene$overlayMessageTime() > 0) {
            int wide = font.width(bar) + 8;
            areas.add((width - wide) / 2.0D, height - ACTION_BAR_TOP - 2, wide, LINE + 4);
        }
        chat(client, gui, height, areas);
        effects(client, width, areas);
        int bosses = ((BossHealthOverlayAccessor) hud.graphene$bossOverlay()).graphene$events().size();
        if (bosses > 0) {
            areas.add(width / 2 - BOSS_HALF, BOSS_TOP, 2 * BOSS_HALF, Math.min(bosses * BOSS_STEP, height / 3 + BOSS_STEP));
        }
        scoreboard(client, font, width, height, areas);
        int subtitles = client.options.showSubtitles().get()
                ? ((SubtitleOverlayAccessor) hud.graphene$subtitleOverlay()).graphene$audibleSubtitles().size() : 0;
        if (subtitles > 0) {
            int tall = subtitles * (LINE + 1);
            areas.add(width - SUBTITLE_WIDTH, height - SUBTITLE_FOOT - tall, SUBTITLE_WIDTH, tall);
        }
    }

    private static void toasts(Minecraft client, int width, Sink areas) {
        for (Object shown : ((ToastManagerAccessor) client.gui.toastManager()).graphene$visibleToasts()) {
            ToastInstanceAccessor notice = (ToastInstanceAccessor) shown;
            int wide = notice.graphene$toast().width();
            areas.add(width - wide, notice.graphene$firstSlot() * Toast.SLOT_HEIGHT, wide,
                    notice.graphene$slotCount() * Toast.SLOT_HEIGHT);
        }
    }

    private static void chat(Minecraft client, Hud gui, int height, Sink areas) {
        if (client.options.chatVisibility().get() == ChatVisiblity.HIDDEN) return;
        ChatComponent chat = gui.getChat();
        List<GuiMessage.Line> lines = ((ChatComponentAccessor) chat).graphene$trimmedMessages();
        int shown = 0;
        int most = Math.min(lines.size(), Math.min(CHAT_PAGE, chat.getLinesPerPage()));
        for (int i = 0; i < most; i++) {
            GuiMessage.Line line = lines.get(i);
            if (gui.getGuiTicks() - line.addedTime() >= CHAT_TICKS) break;
            shown = i + 1;
        }
        if (shown == 0) return;
        double scale = client.options.chatScale().get();
        double tall = shown * LINE * (client.options.chatLineSpacing().get() + 1.0D) * scale;
        areas.add(0, height - CHAT_FOOT - tall, ChatComponent.getWidth(client.options.chatWidth().get()) + CHAT_SIDE * scale, tall);
    }

    private static void effects(Minecraft client, int width, Sink areas) {
        int good = 0;
        int bad = 0;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (!effect.showIcon()) continue;
            if (effect.getEffect().value().isBeneficial()) good++;
            else bad++;
        }
        if (good > 0) areas.add(width - EFFECT * good, 1, EFFECT * good, EFFECT);
        if (bad > 0) areas.add(width - EFFECT * bad, 1 + EFFECT_ROW, EFFECT * bad, EFFECT);
    }

    private static void scoreboard(Minecraft client, Font font, int width, int height, Sink areas) {
        Scoreboard scoreboard = client.level.getScoreboard();
        Objective objective = null;
        PlayerTeam team = scoreboard.getPlayersTeam(client.player.getScoreboardName());
        if (team != null) {
            Optional<TeamColor> color = team.getColor();
            if (color.isPresent()) objective = scoreboard.getDisplayObjective(color.get().displaySlot());
        }
        if (objective == null) objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return;
        NumberFormat numbers = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        int widest = font.width(objective.getDisplayName());
        int rows = 0;
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
            if (entry.isHidden()) continue;
            rows++;
            Component name = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName());
            widest = Math.max(widest, font.width(name) + font.width(": ") + font.width(entry.formatValue(numbers)));
        }
        rows = Math.min(rows, SCORES);
        if (rows == 0) return;
        int foot = height / 2 + rows * LINE / 3;
        int top = foot - rows * LINE - LINE - 1;
        areas.add(width - widest - 5, top, widest + 5, foot - top);
    }
}
