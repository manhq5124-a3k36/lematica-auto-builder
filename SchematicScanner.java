package dev.litematica.autobuilder.schematic;

import dev.litematica.autobuilder.placement.BlockStateValidator;
import fi.dy.masa.litematica.world.WorldSchematic;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/**
 * Quét vùng schematic theo từng lớp (y thấp -> cao) với ngân sách thời gian mỗi tick,
 * nên không bao giờ xử lý toàn bộ schematic trong một tick.
 */
public final class SchematicScanner {
    /** Block còn thiếu (cần đặt). */
    public record MissingHit(BlockPos pos, BlockState want) {
    }

    private final SchematicRegion region;
    private int x;
    private int y;
    private int z;
    private boolean finished;
    private long visited;

    // Số liệu của lượt quét hiện tại
    private int total;
    private int satisfied;
    private int blocked;
    private int dependentWaiting;

    public SchematicScanner(SchematicRegion region) {
        this.region = region;
        restart();
    }

    public void restart() {
        this.x = region.min().getX();
        this.y = region.min().getY();
        this.z = region.min().getZ();
        this.finished = false;
        this.visited = 0;
        this.total = 0;
        this.satisfied = 0;
        this.blocked = 0;
        this.dependentWaiting = 0;
    }

    public boolean isFinished() {
        return finished;
    }

    public double fraction() {
        long volume = region.volume();
        return volume <= 0 ? 1.0 : Math.min(1.0, visited / (double) volume);
    }

    public int total() {
        return total;
    }

    public int satisfied() {
        return satisfied;
    }

    public int blocked() {
        return blocked;
    }

    public int dependentWaiting() {
        return dependentWaiting;
    }

    /**
     * Quét tối đa {@code budgetNanos} nano giây. Chỉ block còn thiếu được báo qua {@code sink}.
     */
    public void scan(long budgetNanos, ClientLevel client, WorldSchematic schematic, Consumer<MissingHit> sink) {
        final long start = System.nanoTime();
        final int minX = region.min().getX();
        final int maxX = region.max().getX();
        final int minZ = region.min().getZ();
        final int maxZ = region.max().getZ();
        final int maxY = region.max().getY();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        boolean chunkLoaded = false;
        int iterations = 0;

        while (!finished) {
            if ((++iterations & 63) == 0 && System.nanoTime() - start > budgetNanos) {
                break;
            }

            visited++;
            int chunkX = x >> 4;
            int chunkZ = z >> 4;
            if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
                lastChunkX = chunkX;
                lastChunkZ = chunkZ;
                chunkLoaded = client.getChunkSource().hasChunk(chunkX, chunkZ);
            }

            if (chunkLoaded) {
                cursor.set(x, y, z);
                BlockState want = schematic.getBlockState(cursor);
                if (!BlockStateValidator.isIgnoredInSchematic(want)) {
                    total++;
                    BlockState have = client.getBlockState(cursor);
                    if (BlockStateValidator.isSecondaryPart(want)) {
                        if (have.is(want.getBlock())) {
                            satisfied++;
                        } else {
                            dependentWaiting++;
                        }
                    } else if (BlockStateValidator.isSatisfied(have, want)) {
                        satisfied++;
                    } else if (BlockStateValidator.canBuildOver(have, want)) {
                        sink.accept(new MissingHit(cursor.immutable(), want));
                    } else {
                        blocked++;
                    }
                }
            }

            // Tiến con trỏ: z trong cùng, rồi x, rồi y (lớp).
            z++;
            if (z > maxZ) {
                z = minZ;
                x++;
                if (x > maxX) {
                    x = minX;
                    y++;
                    if (y > maxY) {
                        finished = true;
                    }
                }
            }
        }
    }
}
