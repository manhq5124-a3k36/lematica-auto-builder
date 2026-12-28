package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.schematic.SchematicRegion;
import net.minecraft.core.BlockPos;

/** Quy định thứ tự xây. */
public interface BuildStrategy {
    /** Khóa sắp xếp duy nhất cho mỗi vị trí. */
    long orderKey(BlockPos pos, SchematicRegion region);

    /** Chỉ cho phép lớp thấp nhất còn dở. */
    boolean restrictToLowestLayer();

    /** Ưu tiên block gần người chơi nhất trong các ứng viên. */
    boolean preferNearest();

    /** Có dùng con trỏ xoay vòng (cửa sổ) để duyệt hàng đợi lớn không. */
    boolean rotatingWindow();
}
