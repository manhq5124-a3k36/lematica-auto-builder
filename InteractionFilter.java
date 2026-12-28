package dev.litematica.autobuilder.placement;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * Mod không giả lập sneak. Vì vậy tuyệt đối không click vào block có hành động sử dụng
 * (rương, cửa, nút...) vì sẽ mở/kích hoạt chúng thay vì đặt block.
 */
public final class InteractionFilter {
    private static final Set<Block> INTERACTIVE = Set.of(
            Blocks.CRAFTING_TABLE, Blocks.LEVER, Blocks.NOTE_BLOCK, Blocks.REPEATER, Blocks.COMPARATOR,
            Blocks.CAKE, Blocks.LOOM, Blocks.CARTOGRAPHY_TABLE, Blocks.SMITHING_TABLE, Blocks.STONECUTTER,
            Blocks.GRINDSTONE, Blocks.BELL, Blocks.COMPOSTER, Blocks.DRAGON_EGG, Blocks.RESPAWN_ANCHOR,
            Blocks.SWEET_BERRY_BUSH, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Blocks.FLOWER_POT,
            Blocks.CAULDRON, Blocks.WATER_CAULDRON, Blocks.LAVA_CAULDRON, Blocks.POWDER_SNOW_CAULDRON);

    private InteractionFilter() {
    }

    public static boolean isInteractive(BlockState state) {
        if (state.hasBlockEntity()) {
            return true;
        }
        if (state.is(BlockTags.DOORS)
                || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.BUTTONS)
                || state.is(BlockTags.FENCE_GATES)
                || state.is(BlockTags.BEDS)
                || state.is(BlockTags.ANVIL)
                || state.is(BlockTags.ALL_SIGNS)) {
            return true;
        }
        return INTERACTIVE.contains(state.getBlock());
    }
}
