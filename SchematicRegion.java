package dev.litematica.autobuilder.schematic;

import net.minecraft.core.BlockPos;

/** Vùng bao (trong thế giới) của placement Litematica đang được xây. */
public record SchematicRegion(String name, BlockPos min, BlockPos max, BlockPos origin) {

    public int sizeX() {
        return max.getX() - min.getX() + 1;
    }

    public int sizeY() {
        return max.getY() - min.getY() + 1;
    }

    public int sizeZ() {
        return max.getZ() - min.getZ() + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }
}
