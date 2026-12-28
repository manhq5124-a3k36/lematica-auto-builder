package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.schematic.SchematicRegion;
import net.minecraft.core.BlockPos;

/**
 * Layer Builder: chia công trình thành từng lớp theo trục Y.
 * strict = true  -> hoàn thành lớp thấp trước khi sang lớp cao (LAYER_BY_LAYER).
 * strict = false -> chọn block gần nhất bất kể lớp (NEAREST_FIRST).
 */
public final class LayerBuilder implements BuildStrategy {
    private final boolean strict;

    public LayerBuilder(boolean strict) {
        this.strict = strict;
    }

    @Override
    public long orderKey(BlockPos pos, SchematicRegion region) {
        long ly = pos.getY() - region.min().getY();
        long lx = pos.getX() - region.min().getX();
        long lz = pos.getZ() - region.min().getZ();
        return (ly << 42) | (lx << 21) | lz;
    }

    @Override
    public boolean restrictToLowestLayer() {
        return strict;
    }

    @Override
    public boolean preferNearest() {
        return true;
    }

    @Override
    public boolean rotatingWindow() {
        return true;
    }
}
