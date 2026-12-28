package dev.litematica.autobuilder.utils;

import dev.litematica.autobuilder.core.ModInfo;
import net.minecraft.network.chat.Component;

/** Tiện ích dịch chuỗi (assets/litematica_auto_builder/lang/*.json). */
public final class Lang {
    private Lang() {
    }

    public static Component t(String key, Object... args) {
        return Component.translatable(ModInfo.MOD_ID + "." + key, args);
    }

    public static String s(String key, Object... args) {
        return t(key, args).getString();
    }
}
