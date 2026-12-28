package dev.litematica.autobuilder.schematic;

import dev.litematica.autobuilder.core.ModInfo;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.materials.MaterialCache;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * Lớp bọc duy nhất chạm vào API của Litematica. Nếu Litematica đổi API ở phiên bản sau,
 * chỉ cần sửa file này.
 */
public final class SchematicAccess {
    private SchematicAccess() {
    }

    /** Lấy placement đang chọn (hoặc placement bật đầu tiên) và tính vùng bao. */
    public static Optional<SchematicRegion> findActiveRegion() {
        try {
            SchematicPlacementManager manager = DataManager.getSchematicPlacementManager();
            if (manager == null) {
                return Optional.empty();
            }

            SchematicPlacement placement = manager.getSelectedSchematicPlacement();
            if (placement == null || !placement.isEnabled()) {
                placement = null;
                for (SchematicPlacement candidate : manager.getAllSchematicsPlacements()) {
                    if (candidate != null && candidate.isEnabled()) {
                        placement = candidate;
                        break;
                    }
                }
            }
            if (placement == null) {
                return Optional.empty();
            }

            boolean any = false;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

            for (Box box : placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.PLACEMENT_ENABLED).values()) {
                BlockPos p1 = box.getPos1();
                BlockPos p2 = box.getPos2();
                if (p1 == null || p2 == null) {
                    continue;
                }
                any = true;
                minX = Math.min(minX, Math.min(p1.getX(), p2.getX()));
                minY = Math.min(minY, Math.min(p1.getY(), p2.getY()));
                minZ = Math.min(minZ, Math.min(p1.getZ(), p2.getZ()));
                maxX = Math.max(maxX, Math.max(p1.getX(), p2.getX()));
                maxY = Math.max(maxY, Math.max(p1.getY(), p2.getY()));
                maxZ = Math.max(maxZ, Math.max(p1.getZ(), p2.getZ()));
            }

            if (!any) {
                return Optional.empty();
            }

            return Optional.of(new SchematicRegion(
                    placement.getName(),
                    new BlockPos(minX, minY, minZ),
                    new BlockPos(maxX, maxY, maxZ),
                    placement.getOrigin()));
        } catch (RuntimeException | LinkageError e) {
            ModInfo.LOGGER.warn("Không đọc được placement Litematica: {}", e.toString());
            return Optional.empty();
        }
    }

    /** Thế giới schematic của Litematica (có thể null khi chưa vào world). */
    public static WorldSchematic world() {
        try {
            return SchematicWorldHandler.getSchematicWorld();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Item cần để xây block này; ItemStack.EMPTY nếu không xây được bằng item. */
    public static ItemStack requiredItem(BlockState state, BlockPos pos) {
        try {
            WorldSchematic world = world();
            ItemStack stack = world != null
                    ? MaterialCache.getInstance().getRequiredBuildItemForState(state, world, pos)
                    : MaterialCache.getInstance().getRequiredBuildItemForState(state);
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }
}
