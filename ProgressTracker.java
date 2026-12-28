package dev.litematica.autobuilder.builder;

/** Progress Tracker: số block hoàn thành/còn lại, phần trăm, tốc độ và thời gian ước tính. */
public final class ProgressTracker {
    private static final int WINDOW = 64;

    private int total;
    private int completed;
    private int blocked;
    private int dependentWaiting;
    private int placedThisRun;

    private final long[] recentTicks = new long[WINDOW];
    private int recentCount;
    private int recentHead;

    public void reset() {
        total = 0;
        completed = 0;
        blocked = 0;
        dependentWaiting = 0;
        placedThisRun = 0;
        recentCount = 0;
        recentHead = 0;
    }

    /** Ghi đè số liệu bằng kết quả của một lượt quét đầy đủ (chính xác hơn bộ đếm gia tăng). */
    public void setPassTotals(int total, int completed, int blocked, int dependentWaiting) {
        this.total = total;
        this.completed = completed;
        this.blocked = blocked;
        this.dependentWaiting = dependentWaiting;
    }

    /** Trong lúc quét lượt đầu: hiển thị số liệu tạm thời. */
    public void setPartial(int total, int completed) {
        if (total > this.total) {
            this.total = total;
        }
        this.completed = Math.max(this.completed, completed);
    }

    public void onBlockCompleted(long tick) {
        completed++;
        placedThisRun++;
        recentTicks[recentHead] = tick;
        recentHead = (recentHead + 1) % WINDOW;
        recentCount = Math.min(WINDOW, recentCount + 1);
    }

    public void onBlockUndone() {
        completed = Math.max(0, completed - 1);
    }

    public int total() {
        return total;
    }

    public int completed() {
        return Math.min(completed, total);
    }

    public int remaining() {
        return Math.max(0, total - completed);
    }

    public int blocked() {
        return blocked;
    }

    public int dependentWaiting() {
        return dependentWaiting;
    }

    public int placedThisRun() {
        return placedThisRun;
    }

    public double percent() {
        return total <= 0 ? 0.0 : Math.min(100.0, completed * 100.0 / total);
    }

    /** Block/phút dựa trên các lần đặt gần đây; 0 nếu chưa đủ dữ liệu. */
    public double blocksPerMinute(long nowTick) {
        if (recentCount < 3) {
            return 0.0;
        }
        int oldestIndex = (recentHead - recentCount + WINDOW) % WINDOW;
        long span = Math.max(1, nowTick - recentTicks[oldestIndex]);
        return recentCount * 1200.0 / span;
    }

    /** Thời gian ước tính còn lại (giây); -1 nếu chưa tính được. */
    public long etaSeconds(long nowTick) {
        double rate = blocksPerMinute(nowTick);
        if (rate <= 0.01 || remaining() <= 0) {
            return -1;
        }
        return (long) (remaining() / rate * 60.0);
    }
}
