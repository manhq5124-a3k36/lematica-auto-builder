package dev.litematica.autobuilder.networking;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/**
 * Đọc phản hồi mạng hợp lệ từ client: độ trễ tới server dùng để quyết định phải chờ bao lâu
 * trước khi kết luận server đã chấp nhận hay từ chối một lần đặt block.
 * (Client dự đoán block ngay lập tức, nên cần chờ server xác nhận/hoàn tác.)
 */
public final class ServerFeedback {
    private ServerFeedback() {
    }

    public static int latencyMs(Minecraft mc) {
        if (mc.player == null || mc.player.connection == null) {
            return 0;
        }
        PlayerInfo info = mc.player.connection.getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : Math.max(0, info.getLatency());
    }

    /** Số tick chờ xác nhận = ping khứ hồi (làm tròn lên theo tick 50ms) + biên an toàn. */
    public static int confirmDelayTicks(Minecraft mc) {
        int latencyTicks = (int) Math.ceil(latencyMs(mc) / 50.0);
        int delay = latencyTicks + AutoBuilderConfig.get().confirmExtraTicks;
        return Math.max(3, Math.min(60, delay));
    }

    public static int recheckDelayTicks(Minecraft mc) {
        return AutoBuilderConfig.get().recheckDelayTicks + 2 * (int) Math.ceil(latencyMs(mc) / 50.0);
    }

    public static boolean isMultiplayer(Minecraft mc) {
        return mc.getCurrentServer() != null;
    }
}
