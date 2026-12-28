package dev.litematica.autobuilder.utils;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class MathUtils {
    private MathUtils() {
    }

    /** Chuẩn hóa góc về (-180, 180]. */
    public static float wrapDegrees(float degrees) {
        double d = degrees % 360.0;
        if (d >= 180.0) {
            d -= 360.0;
        }
        if (d < -180.0) {
            d += 360.0;
        }
        return (float) d;
    }

    public static float angleDelta(float a, float b) {
        return Math.abs(wrapDegrees(a - b));
    }

    /** Bình phương khoảng cách từ mắt tới tâm block. */
    public static double distSqToCenter(Vec3 eye, BlockPos pos) {
        double dx = pos.getX() + 0.5 - eye.x;
        double dy = pos.getY() + 0.5 - eye.y;
        double dz = pos.getZ() + 0.5 - eye.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public static String fmt(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    public static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
