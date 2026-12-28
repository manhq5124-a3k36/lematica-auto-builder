package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.schematic.SchematicRegion;
import net.minecraft.core.BlockPos;

/** Sequential Builder: xây theo thứ tự cố định, từng cột (x, z), mỗi cột từ dưới lên. */
public final class SequentialBuilder implements BuildStrategy {
    @Override
    public long orderKey(BlockPos pos, SchematicRegion region) {
        long lx = pos.getX() - region.min().getX();
        long lz = pos.getZ() - region.min().getZ();
        long ly = pos.getY() - region.min().getY();
        return (lx * region.sizeZ() + lz) * region.sizeY() + ly;
    }

    @Override
    public boolean restrictToLowestLayer() {
        return false;
    }

    @Override
    public boolean preferNearest() {
        return false;
    }

    @Override
    public boolean rotatingWindow() {
        return false;
    }
}
