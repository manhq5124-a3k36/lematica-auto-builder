package dev.litematica.autobuilder.placement;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Set;

/**
 * Block State Validator: so sánh trạng thái client với schematic.
 * Chỉ so các thuộc tính "định hướng" (facing, half, axis, type...). Các thuộc tính do
 * game tự cập nhật (waterlogged, powered, shape, kết nối hàng rào...) được bỏ qua.
 */
public final class BlockStateValidator {
    private static final Set<String> ORIENTATION = Set.of(
            "facing", "half", "axis", "type", "hinge", "rotation", "face",
            "hanging", "attachment", "vertical_direction", "orientation", "part");

    private static final Set<Block> UNBUILDABLE = Set.of(
            Blocks.PISTON_HEAD, Blocks.MOVING_PISTON, Blocks.NETHER_PORTAL, Blocks.END_PORTAL,
            Blocks.END_GATEWAY, Blocks.BUBBLE_COLUMN, Blocks.FIRE, Blocks.SOUL_FIRE,
            Blocks.STRUCTURE_VOID, Blocks.WATER, Blocks.LAVA);

    private BlockStateValidator() {
    }

    /** Block trong schematic mà mod không cố xây (không khí, chất lỏng, block kỹ thuật). */
    public static boolean isIgnoredInSchematic(BlockState want) {
        return want.isAir()
                || want.getBlock() instanceof LiquidBlock
                || UNBUILDABLE.contains(want.getBlock());
    }

    /** Nửa trên của cửa/cây hai ô, đầu giường: tự xuất hiện khi đặt nửa còn lại. */
    public static boolean isSecondaryPart(BlockState want) {
        if (want.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && want.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return true;
        }
        return want.hasProperty(BlockStateProperties.BED_PART)
                && want.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
    }

    /** Trạng thái client đã đạt yêu cầu của schematic. */
    public static boolean isSatisfied(BlockState have, BlockState want) {
        if (!have.is(want.getBlock())) {
            return false;
        }
        return orientationEquals(have, want);
    }

    /** Trạng thái vừa được tính cho việc đặt có khớp schematic không (cho phép bước đầu của double slab). */
    public static boolean placementMatches(BlockState placed, BlockState want) {
        if (!placed.is(want.getBlock())) {
            return false;
        }
        if (isDoubleSlab(want)) {
            return placed.hasProperty(BlockStateProperties.SLAB_TYPE);
        }
        return orientationEquals(placed, want);
    }

    /** Vị trí có thể đặt block lên (trống, thay thế được, hoặc là nửa slab đang chờ ghép). */
    public static boolean canBuildOver(BlockState have, BlockState want) {
        if (have.isAir()) {
            return true;
        }
        if (have.is(want.getBlock())) {
            return isPartialDoubleSlab(have, want);
        }
        return have.canBeReplaced();
    }

    public static boolean isDoubleSlab(BlockState state) {
        return state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE;
    }

    /** have là một nửa slab còn want là slab đôi cùng loại. */
    public static boolean isPartialDoubleSlab(BlockState have, BlockState want) {
        return isDoubleSlab(want)
                && have.is(want.getBlock())
                && have.hasProperty(BlockStateProperties.SLAB_TYPE)
                && have.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    /** Số item cần cho một vị trí (slab đôi cần 2). */
    public static int itemCount(BlockState want) {
        return isDoubleSlab(want) ? 2 : 1;
    }

    private static boolean orientationEquals(BlockState a, BlockState b) {
        for (Property<?> property : b.getProperties()) {
            if (!ORIENTATION.contains(property.getName())) {
                continue;
            }
            if (!a.hasProperty(property) || !sameValue(a, b, property)) {
                return false;
            }
        }
        return true;
    }

    private static <T extends Comparable<T>> boolean sameValue(BlockState a, BlockState b, Property<T> property) {
        return a.getValue(property).equals(b.getValue(property));
    }
}
