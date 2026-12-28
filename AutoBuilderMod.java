package dev.litematica.autobuilder.core;

import com.mojang.blaze3d.platform.InputConstants;
import dev.litematica.autobuilder.builder.AutoBuilder;
import dev.litematica.autobuilder.builder.BuildState;
import dev.litematica.autobuilder.config.AutoBuilderConfig;
import dev.litematica.autobuilder.gui.AutoBuilderScreen;
import dev.litematica.autobuilder.gui.BuilderHud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Điểm vào của mod (client). */
public final class AutoBuilderMod implements ClientModInitializer {
    private static KeyMapping openGuiKey;
    private static KeyMapping toggleKey;
    private static KeyMapping stopKey;

    @Override
    public void onInitializeClient() {
        AutoBuilderConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(ModInfo.MOD_ID, "main"));

        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.litematica_auto_builder.open_gui", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_BRACKET, category));
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.litematica_auto_builder.toggle", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_BRACKET, category));
        stopKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.litematica_auto_builder.stop", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_BACKSLASH, category));

        ClientTickEvents.END_CLIENT_TICK.register(AutoBuilderMod::onEndTick);

        // Thanh tiến độ trên HUD.
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ModInfo.MOD_ID, "progress"), new BuilderHud());

        // Đọc phản hồi hệ thống của server (thiếu quyền / giới hạn tốc độ) để tự lùi lại.
        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                AutoBuilder.get().compat().onChatMessage(message.getString(), overlay));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                AutoBuilder.get().stopForDisconnect());

        ModInfo.LOGGER.info("{} đã khởi tạo", ModInfo.MOD_NAME);
    }

    private static void onEndTick(Minecraft mc) {
        try {
            while (openGuiKey.consumeClick()) {
                if (mc.player != null && mc.screen == null) {
                    mc.setScreen(new AutoBuilderScreen(null));
                }
            }
            while (toggleKey.consumeClick()) {
                if (mc.player != null) {
                    AutoBuilder builder = AutoBuilder.get();
                    BuildState state = builder.state();
                    if (state == BuildState.RUNNING) {
                        builder.pause();
                    } else if (state == BuildState.PAUSED) {
                        builder.resume();
                    } else {
                        builder.start(mc);
                    }
                }
            }
            while (stopKey.consumeClick()) {
                AutoBuilder.get().stop();
            }
        } catch (RuntimeException e) {
            ModInfo.LOGGER.error("Lỗi xử lý phím tắt", e);
        }

        AutoBuilder.get().onClientTick(mc);
    }
}
