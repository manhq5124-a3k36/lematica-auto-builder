package dev.litematica.autobuilder.gui;

import dev.litematica.autobuilder.builder.AutoBuilder;
import dev.litematica.autobuilder.builder.BuildState;
import dev.litematica.autobuilder.builder.ProgressTracker;
import dev.litematica.autobuilder.config.AutoBuilderConfig;
import dev.litematica.autobuilder.networking.ServerFeedback;
import dev.litematica.autobuilder.utils.Lang;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Locale;

/**
 * Thanh tiến độ trên HUD (giữa phía trên màn hình): "Auto Builder  63%  7 block/s",
 * thanh tiến độ, và dòng trạng thái + ping. Chỉ hiện khi Auto Builder đang chạy/tạm dừng/vừa xong.
 */
public final class BuilderHud implements HudElement {
    private static final int WIDTH = 210;
    private static final int HEIGHT = 30;
    private static final int TOP = 14;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        if (!cfg.showHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.options.hideGui) {
            return;
        }

        AutoBuilder builder = AutoBuilder.get();
        BuildState state = builder.state();
        if (state == BuildState.IDLE) {
            return;
        }

        ProgressTracker progress = builder.progress();
        double percent = progress.percent();
        double perSecond = progress.blocksPerMinute(builder.currentTick()) / 60.0;

        int x = (graphics.guiWidth() - WIDTH) / 2;
        int y = TOP;

        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xB0101010);

        String title = Lang.s("hud.title")
                + "  " + String.format(Locale.ROOT, "%.0f", percent) + "%"
                + "  " + Lang.s("hud.rate", String.format(Locale.ROOT, "%.0f", perSecond));
        if (state != BuildState.RUNNING) {
            title += "  (" + Lang.s(state.translationKey()) + ")";
        }
        graphics.drawString(mc.font, title, x + 6, y + 4, 0xFFFFFFFF, true);

        int barX = x + 6;
        int barY = y + 15;
        int barW = WIDTH - 12;
        int barH = 4;
        graphics.fill(barX, barY, barX + barW, barY + barH, 0xFF303030);
        int filled = (int) (barW * Math.max(0.0, Math.min(1.0, percent / 100.0)));
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + barH, barColor(state));
        }

        String status = Lang.s(builder.placementStatus().translationKey())
                + "  |  " + Lang.s("hud.ping", ServerFeedback.latencyMs(mc));
        graphics.drawString(mc.font, status, x + 6, y + 21, 0xFFAAAAAA, false);
    }

    private static int barColor(BuildState state) {
        return switch (state) {
            case PAUSED -> 0xFFFFFF55;
            case ERROR -> 0xFFFF5555;
            case COMPLETED -> 0xFF55FFFF;
            default -> 0xFF55FF55;
        };
    }
}
