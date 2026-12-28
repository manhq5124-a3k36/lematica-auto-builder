package dev.litematica.autobuilder.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.litematica.autobuilder.core.ModInfo;
import dev.litematica.autobuilder.utils.MathUtils;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Cấu hình lưu ở config/litematica_auto_builder.json.
 * Mọi giá trị đều được "sanitize" sau khi đọc để file sửa tay không làm mod hỏng.
 */
public final class AutoBuilderConfig {
    public enum BuildOrder {
        /** Xây từng lớp từ dưới lên, trong lớp ưu tiên block gần người chơi. */
        LAYER_BY_LAYER,
        /** Xây theo thứ tự cố định từng cột (x, z) rồi tới y. */
        SEQUENTIAL,
        /** Luôn chọn block gần nhất có thể đặt, không bắt buộc hoàn thành lớp dưới. */
        NEAREST_FIRST
    }

    public enum AimMode {
        /** Chỉ đặt khi nhìn thẳng vào mặt block (giống người chơi thật). An toàn nhất với anti-cheat. */
        STRICT,
        /** Cho phép xoay đến các hướng rời rạc để ép hướng block (stairs, piston...). Có thể bị anti-cheat nghi ngờ. */
        FLEXIBLE
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static AutoBuilderConfig instance = new AutoBuilderConfig();

    // ----- Chung -----
    public boolean enabled = true;
    public BuildOrder buildOrder = BuildOrder.LAYER_BY_LAYER;
    public AimMode aimMode = AimMode.STRICT;

    // ----- Tốc độ / hiệu năng -----
    /** Khoảng cách tối thiểu (tick) giữa hai lần đặt block. 5 tick = 4 block/giây (không vượt tốc độ người chơi). */
    public int placeIntervalTicks = 5;
    public int maxPendingConfirmations = 4;
    /** Ngân sách thời gian quét schematic mỗi tick (micro giây). */
    public int scanBudgetMicros = 1200;
    public int rescanIntervalTicks = 400;
    public int planBudgetPerTick = 3;
    public int examineLimit = 1024;
    public int maxQueueEntries = 250_000;

    // ----- Tương tác -----
    public double reachMargin = 0.5;
    public boolean autoRestockHotbar = true;
    public boolean restoreViewAfterPlace = false;
    public boolean swingHand = true;
    public boolean showActionBar = true;
    /** Thanh tiến độ trên HUD (giữa phía trên màn hình). */
    public boolean showHud = true;

    // ----- Tương thích server / retry -----
    public boolean protectionAware = true;
    public boolean stopOnProtectionMessage = true;
    public int maxRetriesPerBlock = 3;
    public int retryBackoffTicks = 20;
    public int pauseAfterConsecutiveRejections = 5;
    public int chunkRejectLimit = 3;
    public int protectedChunkTicks = 6000;
    public int failedRetryCooldownTicks = 6000;
    public int confirmExtraTicks = 3;
    public int recheckDelayTicks = 40;
    public int chatAttributionTicks = 40;

    public List<String> rejectionKeywords = new ArrayList<>(Arrays.asList(
            "can't build", "cannot build", "can't place", "cannot place",
            "no permission", "don't have permission", "do not have permission",
            "not allowed to", "protected", "claimed by", "you do not own",
            "không có quyền", "không thể xây", "không được phép", "được bảo vệ"));

    public List<String> rateLimitKeywords = new ArrayList<>(Arrays.asList(
            "too fast", "slow down", "cooldown", "rate limit", "too quickly",
            "chậm lại", "quá nhanh"));

    private AutoBuilderConfig() {
    }

    public static AutoBuilderConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(ModInfo.MOD_ID + ".json");
    }

    public static void load() {
        Path file = path();
        if (!Files.isRegularFile(file)) {
            instance = new AutoBuilderConfig();
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            AutoBuilderConfig loaded = GSON.fromJson(reader, AutoBuilderConfig.class);
            instance = loaded != null ? loaded : new AutoBuilderConfig();
        } catch (IOException | RuntimeException e) {
            ModInfo.LOGGER.warn("Không đọc được cấu hình, dùng giá trị mặc định: {}", e.toString());
            instance = new AutoBuilderConfig();
        }
        instance.sanitize();
        save();
    }

    public static void save() {
        instance.sanitize();
        Path file = path();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, writer);
            }
        } catch (IOException | RuntimeException e) {
            ModInfo.LOGGER.warn("Không lưu được cấu hình: {}", e.toString());
        }
    }

    public void sanitize() {
        if (buildOrder == null) {
            buildOrder = BuildOrder.LAYER_BY_LAYER;
        }
        if (aimMode == null) {
            aimMode = AimMode.STRICT;
        }
        // Không cho phép đặt nhanh hơn 1 block / 2 tick để không vượt xa tốc độ của người chơi thật.
        placeIntervalTicks = MathUtils.clamp(placeIntervalTicks, 2, 100);
        maxPendingConfirmations = MathUtils.clamp(maxPendingConfirmations, 1, 16);
        scanBudgetMicros = MathUtils.clamp(scanBudgetMicros, 100, 5000);
        rescanIntervalTicks = MathUtils.clamp(rescanIntervalTicks, 100, 24_000);
        planBudgetPerTick = MathUtils.clamp(planBudgetPerTick, 1, 16);
        examineLimit = MathUtils.clamp(examineLimit, 64, 8192);
        maxQueueEntries = MathUtils.clamp(maxQueueEntries, 1000, 2_000_000);
        reachMargin = MathUtils.clamp(reachMargin, 0.0, 2.0);
        maxRetriesPerBlock = MathUtils.clamp(maxRetriesPerBlock, 1, 10);
        retryBackoffTicks = MathUtils.clamp(retryBackoffTicks, 5, 1200);
        pauseAfterConsecutiveRejections = MathUtils.clamp(pauseAfterConsecutiveRejections, 2, 100);
        chunkRejectLimit = MathUtils.clamp(chunkRejectLimit, 2, 50);
        protectedChunkTicks = MathUtils.clamp(protectedChunkTicks, 200, 72_000);
        failedRetryCooldownTicks = MathUtils.clamp(failedRetryCooldownTicks, 200, 72_000);
        confirmExtraTicks = MathUtils.clamp(confirmExtraTicks, 1, 40);
        recheckDelayTicks = MathUtils.clamp(recheckDelayTicks, 10, 600);
        chatAttributionTicks = MathUtils.clamp(chatAttributionTicks, 10, 200);
        if (rejectionKeywords == null) {
            rejectionKeywords = new ArrayList<>();
        }
        if (rateLimitKeywords == null) {
            rateLimitKeywords = new ArrayList<>();
        }
    }
}
