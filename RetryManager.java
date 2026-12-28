package dev.litematica.autobuilder.compatibility;

import dev.litematica.autobuilder.builder.BuildEntry;
import dev.litematica.autobuilder.config.AutoBuilderConfig;

/**
 * Placement Retry Manager: thử lại có giới hạn với backoff lũy tiến.
 * Không bao giờ thử lại vô hạn; hết số lần thì bỏ qua block (cooldown dài mới thử lại).
 */
public final class RetryManager {
    public enum Reason {
        NO_PLAN,
        SERVER_REJECTED,
        INTERACT_FAILED,
        WRONG_STATE,
        ITEM_UNAVAILABLE
    }

    public enum Verdict {
        RETRY,
        GIVE_UP
    }

    public Verdict onFailure(BuildEntry entry, Reason reason, long tick) {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        entry.lastFailure = reason;

        if (reason == Reason.ITEM_UNAVAILABLE) {
            // Thiếu item không phải lỗi của block: chỉ chờ rồi kiểm tra lại, không tính số lần thử.
            entry.nextTryTick = tick + 100;
            return Verdict.RETRY;
        }

        if (reason == Reason.WRONG_STATE) {
            // Đã có block sai hướng ở đó; đặt thêm không sửa được.
            entry.failedAtTick = tick;
            return Verdict.GIVE_UP;
        }

        if (reason == Reason.NO_PLAN) {
            // Không tìm được cách đặt từ vị trí hiện tại (thiếu điểm tựa, bị che, quá xa...).
            // Chưa tương tác với server nên chỉ cần chờ lâu dần; bỏ cuộc sau nhiều lần liên tiếp.
            entry.noPlanCount++;
            if (entry.noPlanCount > cfg.maxRetriesPerBlock * 4) {
                entry.failedAtTick = tick;
                return Verdict.GIVE_UP;
            }
            entry.nextTryTick = tick + Math.min(200L, (long) cfg.retryBackoffTicks * (1 + entry.noPlanCount));
            return Verdict.RETRY;
        }

        entry.attempts++;
        if (entry.attempts > cfg.maxRetriesPerBlock) {
            entry.failedAtTick = tick;
            return Verdict.GIVE_UP;
        }

        long backoff = (long) cfg.retryBackoffTicks << Math.min(entry.attempts - 1, 6);
        entry.nextTryTick = tick + backoff;
        return Verdict.RETRY;
    }
}
