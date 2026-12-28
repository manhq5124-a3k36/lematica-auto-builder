package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.compatibility.ServerCompatibility;
import dev.litematica.autobuilder.schematic.SchematicRegion;
import dev.litematica.autobuilder.utils.MathUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Hàng đợi block cần đặt, sắp xếp theo chiến lược xây. Chỉ duyệt một "cửa sổ" nhỏ mỗi tick
 * nên chi phí không phụ thuộc kích thước schematic.
 */
public final class BuildQueue {
    /** Thống kê lý do không có ứng viên (hiển thị trạng thái). */
    public static final class SelectionStats {
        public int examined;
        public int waiting;
        public int outOfReach;
        public int protectedSkipped;

        void reset() {
            examined = 0;
            waiting = 0;
            outOfReach = 0;
            protectedSkipped = 0;
        }
    }

    private final TreeMap<Long, BuildEntry> ordered = new TreeMap<>();
    private final Map<Long, BuildEntry> byPos = new HashMap<>();
    private final Map<Long, BuildEntry> failed = new HashMap<>();
    private final Map<Item, Integer> needed = new HashMap<>();

    private BuildStrategy strategy = new LayerBuilder(true);
    private SchematicRegion region;
    private long cursorKey = Long.MIN_VALUE;
    private int cursorLayer = Integer.MIN_VALUE;

    public void configure(BuildStrategy strategy, SchematicRegion region) {
        this.strategy = strategy;
        this.region = region;
        clear();
    }

    public BuildStrategy strategy() {
        return strategy;
    }

    public long orderKeyFor(BlockPos pos) {
        return strategy.orderKey(pos, region);
    }

    public void clear() {
        ordered.clear();
        byPos.clear();
        failed.clear();
        needed.clear();
        cursorKey = Long.MIN_VALUE;
        cursorLayer = Integer.MIN_VALUE;
    }

    public int size() {
        return ordered.size();
    }

    public int failedCount() {
        return failed.size();
    }

    public BuildEntry get(long posKey) {
        return byPos.get(posKey);
    }

    public Map<Item, Integer> neededByItem() {
        return needed;
    }

    /**
     * Thêm entry. Trả false nếu bị bỏ qua (đã bị đánh dấu thất bại còn trong thời gian cooldown,
     * hoặc hàng đợi đầy).
     */
    public boolean add(BuildEntry entry, long now, int cooldownTicks, int maxEntries) {
        BuildEntry failedBefore = failed.get(entry.posKey);
        if (failedBefore != null) {
            if (now - failedBefore.failedAtTick < cooldownTicks) {
                return false;
            }
            failed.remove(entry.posKey);
        }
        if (byPos.containsKey(entry.posKey) || ordered.size() >= maxEntries) {
            return false;
        }
        ordered.put(entry.orderKey, entry);
        byPos.put(entry.posKey, entry);
        needed.merge(entry.item, entry.itemCount, Integer::sum);
        return true;
    }

    /** Đưa lại một entry (đã bị gỡ) vào hàng đợi, giữ nguyên số lần thử. */
    public void reinsert(BuildEntry entry) {
        if (byPos.containsKey(entry.posKey)) {
            return;
        }
        failed.remove(entry.posKey);
        ordered.put(entry.orderKey, entry);
        byPos.put(entry.posKey, entry);
        needed.merge(entry.item, entry.itemCount, Integer::sum);
    }

    public void remove(BuildEntry entry) {
        if (byPos.remove(entry.posKey) != null) {
            ordered.remove(entry.orderKey);
            decrementNeeded(entry);
        }
    }

    /** Bỏ qua entry (hết số lần thử); sẽ không bị đưa lại cho tới khi hết cooldown. */
    public void fail(BuildEntry entry, long now) {
        remove(entry);
        entry.failedAtTick = now;
        failed.put(entry.posKey, entry);
    }

    /** Xóa các entry không còn được nhìn thấy là "thiếu" trong lượt quét mới nhất. */
    public int pruneOlderThan(int passStamp) {
        int removed = 0;
        Iterator<BuildEntry> it = ordered.values().iterator();
        while (it.hasNext()) {
            BuildEntry entry = it.next();
            if (entry.passStamp < passStamp) {
                it.remove();
                byPos.remove(entry.posKey);
                decrementNeeded(entry);
                removed++;
            }
        }
        failed.values().removeIf(e -> e.passStamp < passStamp - 1000);
        return removed;
    }

    private void decrementNeeded(BuildEntry entry) {
        Integer current = needed.get(entry.item);
        if (current == null) {
            return;
        }
        int next = current - entry.itemCount;
        if (next <= 0) {
            needed.remove(entry.item);
        } else {
            needed.put(entry.item, next);
        }
    }

    /**
     * Chọn tối đa {@code limit} ứng viên đủ điều kiện (tới lượt thử, không thuộc vùng bị bảo vệ, trong tầm gần đúng).
     */
    public List<BuildEntry> candidates(Vec3 eye, double reach, long tick, int examineLimit, int limit,
                                       SelectionStats stats, ServerCompatibility compat) {
        stats.reset();
        List<BuildEntry> out = new ArrayList<>();
        if (ordered.isEmpty()) {
            return out;
        }

        final boolean restrict = strategy.restrictToLowestLayer();
        final boolean nearest = strategy.preferNearest();
        final int firstLayer = ordered.firstEntry().getValue().y();

        if (!strategy.rotatingWindow() || (restrict && cursorLayer != firstLayer)) {
            cursorKey = Long.MIN_VALUE;
        }
        cursorLayer = firstLayer;

        final double maxDistSq = (reach + 1.0) * (reach + 1.0);
        long lastKey = cursorKey;
        boolean stop = false;

        // Lượt A: từ con trỏ tới cuối. Lượt B: từ đầu tới con trỏ.
        for (int pass = 0; pass < 2 && !stop; pass++) {
            NavigableMap<Long, BuildEntry> view = pass == 0
                    ? ordered.tailMap(cursorKey, true)
                    : ordered.headMap(cursorKey, false);
            if (pass == 1 && cursorKey == Long.MIN_VALUE) {
                break;
            }

            for (BuildEntry entry : view.values()) {
                if (stats.examined >= examineLimit) {
                    stop = true;
                    break;
                }
                if (restrict && entry.y() != firstLayer) {
                    break; // đã qua hết lớp thấp nhất
                }
                stats.examined++;
                lastKey = entry.orderKey;

                if (entry.nextTryTick > tick) {
                    stats.waiting++;
                    continue;
                }
                if (compat.isChunkProtected(entry.pos, tick)) {
                    stats.protectedSkipped++;
                    continue;
                }
                double distSq = MathUtils.distSqToCenter(eye, entry.pos);
                if (distSq > maxDistSq) {
                    stats.outOfReach++;
                    continue;
                }
                entry.scratchDistance = distSq;
                out.add(entry);
                if (!nearest && out.size() >= limit) {
                    stop = true;
                    break;
                }
            }
        }

        if (nearest && out.size() > 1) {
            out.sort(Comparator.comparingDouble(e -> e.scratchDistance));
        }
        if (out.size() > limit) {
            out = new ArrayList<>(out.subList(0, limit));
        }

        // Không tìm được gì: dịch cửa sổ tiếp theo; có kết quả: quay lại đầu để ưu tiên block gần.
        cursorKey = out.isEmpty() && strategy.rotatingWindow() && lastKey != Long.MAX_VALUE
                ? lastKey + 1
                : Long.MIN_VALUE;
        return out;
    }
}
