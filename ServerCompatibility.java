package dev.litematica.autobuilder.compatibility;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Server Compatibility: theo dõi phản hồi của server để KHÔNG lặp lại thao tác bị từ chối.
 * <ul>
 *   <li>Đếm từ chối liên tiếp -> tự tạm dừng.</li>
 *   <li>Học vùng bị bảo vệ theo chunk (plugin claim/region) -> bỏ qua vùng đó một thời gian.</li>
 *   <li>Đọc tin nhắn hệ thống (chat/action bar) báo thiếu quyền hoặc giới hạn tốc độ.</li>
 *   <li>Giãn tốc độ đặt khi server báo "quá nhanh".</li>
 * </ul>
 * Mod không giả mạo gói tin, danh tính hay cố vượt anti-cheat; chỉ lùi lại khi bị từ chối.
 */
public final class ServerCompatibility {
    public enum Status {
        OK("ok"),
        RATE_LIMITED("rate_limited"),
        PROTECTED_AREA("protected_area"),
        REJECTING("rejecting");

        private final String key;

        Status(String key) {
            this.key = key;
        }

        public String translationKey() {
            return "compat." + key;
        }
    }

    private long tick;
    private int consecutiveRejections;
    private int totalRejections;
    private int totalAccepted;

    private long lastPlaceTick = Long.MIN_VALUE / 2;
    private BlockPos lastPlacePos;
    private long lastRejectTick = Long.MIN_VALUE / 2;
    private long lastRateLimitTick = Long.MIN_VALUE / 2;
    private int throttle = 1;
    private boolean pauseRequested;
    private String lastServerMessage = "";

    private final Map<Long, Integer> chunkRejections = new HashMap<>();
    private final Map<Long, Long> protectedUntil = new HashMap<>();

    public void reset() {
        consecutiveRejections = 0;
        totalRejections = 0;
        totalAccepted = 0;
        lastPlacePos = null;
        throttle = 1;
        pauseRequested = false;
        lastServerMessage = "";
        chunkRejections.clear();
        protectedUntil.clear();
    }

    public void tick(long now) {
        this.tick = now;
        if (throttle > 1 && now - lastRateLimitTick > 1200) {
            throttle = 1;
        }
        if ((now & 255) == 0) {
            Iterator<Map.Entry<Long, Long>> it = protectedUntil.entrySet().iterator();
            while (it.hasNext()) {
                if (it.next().getValue() <= now) {
                    it.remove();
                }
            }
        }
    }

    /** Người chơi có quyền đặt block theo chế độ chơi hiện tại không. */
    public boolean canBuild(Minecraft mc) {
        LocalPlayer player = mc.player;
        return player != null && !player.isSpectator() && player.getAbilities().mayBuild;
    }

    public void onPlacementSent(BlockPos pos, long now) {
        this.lastPlacePos = pos;
        this.lastPlaceTick = now;
    }

    public void onAccepted(BlockPos pos) {
        consecutiveRejections = 0;
        totalAccepted++;
        chunkRejections.remove(chunkKey(pos));
    }

    public void onRejected(BlockPos pos, long now) {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        consecutiveRejections++;
        totalRejections++;
        lastRejectTick = now;

        long chunk = chunkKey(pos);
        int count = chunkRejections.merge(chunk, 1, Integer::sum);
        if (cfg.protectionAware && count >= cfg.chunkRejectLimit) {
            protectedUntil.put(chunk, now + cfg.protectedChunkTicks);
        }
        if (consecutiveRejections >= cfg.pauseAfterConsecutiveRejections) {
            pauseRequested = true;
        }
    }

    /** Gọi từ sự kiện nhận tin nhắn game (chat + action bar). */
    public void onChatMessage(String raw, boolean overlay) {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        if (!cfg.protectionAware || raw == null || raw.isEmpty()) {
            return;
        }
        String text = raw.toLowerCase(Locale.ROOT);

        if (containsAny(text, cfg.rateLimitKeywords)) {
            throttle = Math.min(8, throttle * 2);
            lastRateLimitTick = tick;
            lastServerMessage = shorten(raw);
            return;
        }

        if (lastPlacePos != null
                && tick - lastPlaceTick <= cfg.chatAttributionTicks
                && containsAny(text, cfg.rejectionKeywords)) {
            lastServerMessage = shorten(raw);
            onRejected(lastPlacePos, tick);
            protectedUntil.put(chunkKey(lastPlacePos), tick + cfg.protectedChunkTicks);
            if (cfg.stopOnProtectionMessage) {
                pauseRequested = true;
            }
        }
    }

    public boolean isChunkProtected(BlockPos pos, long now) {
        if (protectedUntil.isEmpty()) {
            return false;
        }
        Long until = protectedUntil.get(chunkKey(pos));
        return until != null && until > now;
    }

    public int effectiveInterval(int baseTicks) {
        return baseTicks * throttle;
    }

    public boolean consumePauseRequest() {
        boolean value = pauseRequested;
        pauseRequested = false;
        return value;
    }

    public Status status() {
        if (!protectedUntil.isEmpty() && tick - lastRejectTick < 1200) {
            return Status.PROTECTED_AREA;
        }
        if (throttle > 1) {
            return Status.RATE_LIMITED;
        }
        if (consecutiveRejections >= 2) {
            return Status.REJECTING;
        }
        return Status.OK;
    }

    public int totalRejections() {
        return totalRejections;
    }

    public int totalAccepted() {
        return totalAccepted;
    }

    public int consecutiveRejections() {
        return consecutiveRejections;
    }

    public int throttle() {
        return throttle;
    }

    public String lastServerMessage() {
        return lastServerMessage;
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String keyword : keywords) {
            if (keyword != null && !keyword.isEmpty() && text.contains(keyword.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String shorten(String s) {
        return s.length() > 80 ? s.substring(0, 80) + "..." : s;
    }

    private static long chunkKey(BlockPos pos) {
        return ((long) (pos.getX() >> 4) & 0xFFFFFFFFL) | (((long) (pos.getZ() >> 4) & 0xFFFFFFFFL) << 32);
    }
}
