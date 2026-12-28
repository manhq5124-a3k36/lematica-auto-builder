package dev.litematica.autobuilder.utils;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Gửi thông báo cục bộ (chỉ hiển thị trên client, không gửi gì lên server). */
public final class ChatUtils {
    private ChatUtils() {
    }

    public static void actionBar(Component message) {
        if (!AutoBuilderConfig.get().showActionBar) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) {
            mc.gui.setOverlayMessage(message, false);
        }
    }

    public static void chat(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.displayClientMessage(message, false);
        }
    }
}
