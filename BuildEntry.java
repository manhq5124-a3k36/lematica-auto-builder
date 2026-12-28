package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.compatibility.RetryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Một block cần đặt. */
public final class BuildEntry {
    public final BlockPos pos;
    public final long posKey;
    public final BlockState want;
    public final ItemStack stack;
    public final Item item;
    public final int itemCount;
    public final long orderKey;

    public int passStamp;
    public int attempts;
    public int noPlanCount;
    public long nextTryTick;
    public long failedAtTick;
    public RetryManager.Reason lastFailure;
    /** Dùng tạm khi sắp xếp theo khoảng cách. */
    public double scratchDistance;

    public BuildEntry(BlockPos pos, BlockState want, ItemStack stack, int itemCount, long orderKey, int passStamp) {
        this.pos = pos;
        this.posKey = pos.asLong();
        this.want = want;
        this.stack = stack;
        this.item = stack.getItem();
        this.itemCount = itemCount;
        this.orderKey = orderKey;
        this.passStamp = passStamp;
    }

    public int y() {
        return pos.getY();
    }
}
