package dev.litematica.autobuilder.gui;

import dev.litematica.autobuilder.builder.AutoBuilder;
import dev.litematica.autobuilder.builder.BuildState;
import dev.litematica.autobuilder.builder.ProgressTracker;
import dev.litematica.autobuilder.compatibility.ServerCompatibility;
import dev.litematica.autobuilder.config.AutoBuilderConfig;
import dev.litematica.autobuilder.inventory.InventoryManager;
import dev.litematica.autobuilder.schematic.SchematicRegion;
import dev.litematica.autobuilder.utils.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Giao diện điều khiển: bật/tắt, Start/Pause/Resume/Stop, thông tin schematic, tiến độ,
 * block còn thiếu, trạng thái đặt block và trạng thái tương thích server.
 * Dùng Screen vanilla nên không phụ thuộc vào API giao diện nội bộ của MaLiLib.
 */
public final class AutoBuilderScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFFF55;
    private static final int RED = 0xFFFF5555;
    private static final int AQUA = 0xFF55FFFF;

    private static final int BUTTON_W = 118;
    private static final int BUTTON_H = 20;
    private static final int GAP = 4;
    private static final int MARGIN = 10;
    private static final int LINE_H = 11;
    private final Screen parent;

    private Button enabledButton;
    private Button startButton;
    private Button pauseButton;
    private Button resumeButton;
    private Button stopButton;
    private Button rescanButton;
    private Button orderButton;
    private Button aimButton;
    private Button protectionButton;
    private Button hudButton;
    private Button closeButton;

    private int infoX;
    private int infoY;
    private int infoWidth;

    public AutoBuilderScreen(Screen parent) {
        super(Lang.t("gui.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        AutoBuilder builder = AutoBuilder.get();

        enabledButton = cell(0, 0, () -> {
            AutoBuilderConfig cfg = AutoBuilderConfig.get();
            cfg.enabled = !cfg.enabled;
            if (!cfg.enabled) {
                builder.pause();
            }
            AutoBuilderConfig.save();
        });
        startButton = cell(1, 0, () -> builder.start(Minecraft.getInstance()));
        pauseButton = cell(2, 0, builder::pause);
        resumeButton = cell(0, 1, builder::resume);
        stopButton = cell(1, 1, builder::stop);
        rescanButton = cell(2, 1, builder::forceRescan);
        orderButton = cell(0, 2, () -> {
            AutoBuilderConfig cfg = AutoBuilderConfig.get();
            AutoBuilderConfig.BuildOrder[] values = AutoBuilderConfig.BuildOrder.values();
            cfg.buildOrder = values[(cfg.buildOrder.ordinal() + 1) % values.length];
            AutoBuilderConfig.save();
        });
        aimButton = cell(1, 2, () -> {
            AutoBuilderConfig cfg = AutoBuilderConfig.get();
            AutoBuilderConfig.AimMode[] values = AutoBuilderConfig.AimMode.values();
            cfg.aimMode = values[(cfg.aimMode.ordinal() + 1) % values.length];
            AutoBuilderConfig.save();
        });
        protectionButton = cell(2, 2, () -> {
            AutoBuilderConfig cfg = AutoBuilderConfig.get();
            cfg.protectionAware = !cfg.protectionAware;
            AutoBuilderConfig.save();
        });
        closeButton = cell(0, 3, this::onClose);
        hudButton = cell(1, 3, () -> {
            AutoBuilderConfig cfg = AutoBuilderConfig.get();
            cfg.showHud = !cfg.showHud;
            AutoBuilderConfig.save();
        });

        int gridWidth = 3 * (BUTTON_W + GAP);
        boolean wide = this.width >= MARGIN + gridWidth + 10 + 230 + MARGIN;
        if (wide) {
            infoX = MARGIN + gridWidth + 10;
            infoY = 26;
            infoWidth = this.width - infoX - MARGIN;
        } else {
            infoX = MARGIN;
            infoY = 26 + 4 * (BUTTON_H + GAP) + 6;
            infoWidth = this.width - 2 * MARGIN;
        }
        refreshButtons();
    }

    private Button cell(int column, int row, Runnable action) {
        int x = MARGIN + column * (BUTTON_W + GAP);
        int y = 26 + row * (BUTTON_H + GAP);
        return this.addRenderableWidget(Button.builder(Component.empty(), button -> action.run())
                .bounds(x, y, BUTTON_W, BUTTON_H)
                .build());
    }

    private void refreshButtons() {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        AutoBuilder builder = AutoBuilder.get();
        BuildState state = builder.state();

        enabledButton.setMessage(Lang.t("gui.btn.enabled", Lang.t(cfg.enabled ? "gui.on" : "gui.off")));
        startButton.setMessage(Lang.t("gui.btn.start"));
        pauseButton.setMessage(Lang.t("gui.btn.pause"));
        resumeButton.setMessage(Lang.t("gui.btn.resume"));
        stopButton.setMessage(Lang.t("gui.btn.stop"));
        rescanButton.setMessage(Lang.t("gui.btn.rescan"));
        orderButton.setMessage(Lang.t("gui.btn.order",
                Lang.t("gui.order." + cfg.buildOrder.name().toLowerCase(Locale.ROOT))));
        aimButton.setMessage(Lang.t("gui.btn.aim",
                Lang.t("gui.aim." + cfg.aimMode.name().toLowerCase(Locale.ROOT))));
        protectionButton.setMessage(Lang.t("gui.btn.protection",
                Lang.t(cfg.protectionAware ? "gui.on" : "gui.off")));
        closeButton.setMessage(Lang.t("gui.btn.close"));
        hudButton.setMessage(Lang.t("gui.btn.hud", Lang.t(cfg.showHud ? "gui.on" : "gui.off")));

        startButton.active = cfg.enabled && state != BuildState.RUNNING;
        pauseButton.active = state == BuildState.RUNNING;
        resumeButton.active = state == BuildState.PAUSED;
        stopButton.active = state != BuildState.IDLE;
        rescanButton.active = builder.isActive();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshButtons();
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(this.font, this.title.getString(), MARGIN, 10, WHITE, true);
        drawInfo(graphics);
    }

    private void drawInfo(GuiGraphics g) {
        AutoBuilder builder = AutoBuilder.get();
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        ProgressTracker progress = builder.progress();
        ServerCompatibility compat = builder.compat();
        SchematicRegion region = builder.region();
        long now = builder.currentTick();
        int x = infoX;
        int y = infoY;

        // --- Trạng thái chung
        line(g, Lang.s("gui.line.state", Lang.s(builder.state().translationKey())), x, y, stateColor(builder.state()));
        y += LINE_H;
        if (builder.state() == BuildState.ERROR && !builder.errorMessage().isEmpty()) {
            line(g, builder.errorMessage(), x, y, RED);
            y += LINE_H;
        }

        // --- Thông tin schematic
        if (region == null) {
            line(g, Lang.s("gui.line.no_schematic"), x, y, GRAY);
            y += LINE_H;
        } else {
            line(g, Lang.s("gui.line.schematic", region.name()), x, y, WHITE);
            y += LINE_H;
            line(g, Lang.s("gui.line.size", region.sizeX(), region.sizeY(), region.sizeZ()), x, y, GRAY);
            y += LINE_H;
            line(g, Lang.s("gui.line.origin", region.origin().getX() + ", " + region.origin().getY()
                    + ", " + region.origin().getZ()), x, y, GRAY);
            y += LINE_H;
        }

        // --- Tiến độ
        String percent = String.format(Locale.ROOT, "%.1f", progress.percent());
        line(g, Lang.s("gui.line.progress", percent), x, y, WHITE);
        y += LINE_H;
        drawBar(g, x, y, Math.min(infoWidth, 260), 8, progress.percent() / 100.0);
        y += 12;
        if (builder.isScanning()) {
            line(g, Lang.s("gui.line.scanning",
                    String.format(Locale.ROOT, "%.0f", builder.scanFraction() * 100.0)), x, y, YELLOW);
            y += LINE_H;
        }
        line(g, Lang.s("gui.line.counts", progress.completed(), progress.remaining(), progress.total()), x, y, WHITE);
        y += LINE_H;
        line(g, Lang.s("gui.line.skipped", progress.blocked() + builder.failedCount(), builder.pendingCount()),
                x, y, GRAY);
        y += LINE_H;
        double rate = progress.blocksPerMinute(now);
        long eta = progress.etaSeconds(now);
        line(g, Lang.s("gui.line.rate", String.format(Locale.ROOT, "%.0f", rate), formatEta(eta)), x, y, GRAY);
        y += LINE_H + 3;

        // --- Trạng thái đặt block & tương thích server
        line(g, Lang.s("gui.line.placement", Lang.s(builder.placementStatus().translationKey())), x, y, AQUA);
        y += LINE_H;
        ServerCompatibility.Status status = compat.status();
        line(g, Lang.s("gui.line.compat", Lang.s(status.translationKey())), x, y, compatColor(status));
        y += LINE_H;
        line(g, Lang.s("gui.line.compat_stats", compat.totalAccepted(), compat.totalRejections(),
                "x" + compat.throttle()), x, y, GRAY);
        y += LINE_H;
        if (!compat.lastServerMessage().isEmpty()) {
            line(g, Lang.s("gui.line.last_message", compat.lastServerMessage()), x, y, YELLOW);
            y += LINE_H;
        }
        if (cfg.aimMode == AutoBuilderConfig.AimMode.FLEXIBLE) {
            line(g, Lang.s("gui.line.warning_flexible"), x, y, YELLOW);
            y += LINE_H;
        }
        y += 3;

        // --- Block còn thiếu
        List<InventoryManager.MissingBlock> missing = builder.missingBlocks();
        if (missing.isEmpty()) {
            line(g, Lang.s("gui.line.missing_none"), x, y, GREEN);
        } else {
            line(g, Lang.s("gui.line.missing_header"), x, y, RED);
            y += LINE_H;
            int shown = 0;
            for (InventoryManager.MissingBlock block : missing) {
                if (y + LINE_H > this.height - 4 || shown >= 6) {
                    break;
                }
                String name = new ItemStack(block.item()).getHoverName().getString();
                line(g, Lang.s("gui.line.missing_item", name, block.needed(), block.have(), block.deficit()),
                        x + 6, y, GRAY);
                y += LINE_H;
                shown++;
            }
        }
    }

    private void line(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(this.font, text, x, y, color, false);
    }

    private static void drawBar(GuiGraphics g, int x, int y, int width, int height, double fraction) {
        double f = Math.max(0.0, Math.min(1.0, fraction));
        g.fill(x, y, x + width, y + height, 0xFF202020);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF404040);
        int filled = (int) ((width - 2) * f);
        if (filled > 0) {
            g.fill(x + 1, y + 1, x + 1 + filled, y + height - 1, 0xFF55FF55);
        }
    }

    private static int stateColor(BuildState state) {
        return switch (state) {
            case RUNNING -> GREEN;
            case PAUSED -> YELLOW;
            case ERROR -> RED;
            case COMPLETED -> AQUA;
            default -> GRAY;
        };
    }

    private static int compatColor(ServerCompatibility.Status status) {
        return switch (status) {
            case OK -> GREEN;
            case RATE_LIMITED -> YELLOW;
            default -> RED;
        };
    }

    private static String formatEta(long seconds) {
        if (seconds < 0) {
            return "--";
        }
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        return h > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
