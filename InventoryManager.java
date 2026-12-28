package dev.litematica.autobuilder.inventory;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Inventory Manager: đưa đúng item lên tay bằng thao tác hợp lệ
 * (chọn ô hotbar, hoặc click hoán đổi ô inventory với hotbar như người chơi thật).
 */
public final class InventoryManager {
    public enum Result {
        /** Item đã nằm trên tay chính. */
        READY,
        /** Vừa hoán đổi từ inventory vào hotbar, cần chờ vài tick. */
        SWAPPING,
        /** Không có item trong inventory (hoặc tắt tự bổ sung hotbar). */
        MISSING,
        /** Đang mở một container khác, tạm thời chưa thao tác được. */
        BUSY
    }

    public record MissingBlock(Item item, int needed, int have) {
        public int deficit() {
            return Math.max(0, needed - have);
        }
    }

    public boolean isHeld(LocalPlayer player, ItemStack wanted) {
        ItemStack held = player.getMainHandItem();
        return !held.isEmpty() && ItemStack.isSameItem(held, wanted);
    }

    public Result ensureHeld(Minecraft mc, ItemStack wanted) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || wanted.isEmpty()) {
            return Result.MISSING;
        }
        if (isHeld(player, wanted)) {
            return Result.READY;
        }

        Inventory inventory = player.getInventory();

        // 1) Hotbar: chỉ cần đổi ô đang chọn (client tự gửi gói đổi ô trước lần click kế tiếp).
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && ItemStack.isSameItem(stack, wanted)) {
                inventory.setSelectedSlot(slot);
                return Result.READY;
            }
        }

        if (!AutoBuilderConfig.get().autoRestockHotbar) {
            return Result.MISSING;
        }
        if (player.containerMenu != player.inventoryMenu) {
            return Result.BUSY;
        }

        // 2) Inventory chính (9..35): hoán đổi vào hotbar bằng click SWAP như phím số.
        for (int slot = 9; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && ItemStack.isSameItem(stack, wanted)) {
                int hotbarSlot = inventory.getSuitableHotbarSlot();
                mc.gameMode.handleInventoryMouseClick(
                        player.inventoryMenu.containerId, slot, hotbarSlot, ClickType.SWAP, player);
                inventory.setSelectedSlot(hotbarSlot);
                return Result.SWAPPING;
            }
        }
        return Result.MISSING;
    }

    public int count(LocalPlayer player, Item item) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Danh sách item còn thiếu (cần nhiều hơn đang có), thiếu nhiều nhất trước. */
    public List<MissingBlock> computeMissing(LocalPlayer player, Map<Item, Integer> needed, int limit) {
        List<MissingBlock> list = new ArrayList<>();
        for (Map.Entry<Item, Integer> entry : needed.entrySet()) {
            int have = count(player, entry.getKey());
            MissingBlock missing = new MissingBlock(entry.getKey(), entry.getValue(), have);
            if (missing.deficit() > 0) {
                list.add(missing);
            }
        }
        list.sort(Comparator.comparingInt(MissingBlock::deficit).reversed());
        return list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }
}
