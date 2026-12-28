package dev.litematica.autobuilder.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Kế hoạch đặt một block: click vào mặt {@code face} của {@code clickPos} tại {@code hit},
 * với góc nhìn (yaw, pitch) tính từ vị trí mắt {@code eye}.
 */
public record PlacementPlan(
        BlockPos target,
        BlockPos clickPos,
        Direction face,
        Vec3 hit,
        Vec3 eye,
        float yaw,
        float pitch) {
}
