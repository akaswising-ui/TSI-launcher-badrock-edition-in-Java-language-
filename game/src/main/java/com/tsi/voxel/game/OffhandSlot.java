package com.tsi.voxel.game;

import com.tsi.bedrock.sdk.ItemCatalog;
import com.tsi.bedrock.sdk.SurvivalSystems;

/**
 * Dedicated, persistent second-hand stack. This is intentionally separate from
 * the 36-slot player inventory so offhand contents do not consume a backpack slot.
 */
public final class OffhandSlot {
    private String itemId;
    private int count;

    public String getItemId() { return itemId; }
    public int getCount() { return count; }
    public boolean isEmpty() { return itemId == null || count <= 0; }

    /** Exchanges any inventory slot with the offhand stack, preserving both stacks. */
    public void swapWithSlot(SurvivalSystems.Inventory inventory, int inventorySlot) {
        if (inventory == null) {
            throw new IllegalArgumentException("Player inventory is required.");
        }
        String inventoryId = inventory.getItemId(inventorySlot);
        int inventoryCount = inventory.getCount(inventorySlot);
        inventory.setSlot(inventorySlot, itemId, count);
        itemId = inventoryCount == 0 ? null : inventoryId;
        count = inventoryCount;
    }

    /** Moves the selected hotbar item to offhand by swapping the complete stacks. */
    public void autoEquipSelected(SurvivalSystems.Inventory inventory) {
        swapWith(inventory);
    }

    /** Exchanges the selected hotbar stack and offhand stack. */
    public void swapWith(SurvivalSystems.Inventory inventory) {
        if (inventory == null) {
            throw new IllegalArgumentException("Player inventory is required.");
        }
        int slot = inventory.getSelectedSlot();
        String selectedId = inventory.getItemId(slot);
        int selectedCount = inventory.getCount(slot);
        inventory.setSlot(slot, itemId, count);
        itemId = selectedCount == 0 ? null : selectedId;
        count = selectedCount;
    }

    public boolean removeOne() {
        if (isEmpty()) return false;
        count--;
        if (count == 0) itemId = null;
        return true;
    }

    public boolean consumeOne(String expectedItemId) {
        return expectedItemId != null && expectedItemId.equals(itemId) && removeOne();
    }

    public void clear() {
        itemId = null;
        count = 0;
    }

    /** Restores a saved stack after enforcing item ID and catalogue stack limits. */
    public void restore(String restoredItemId, int restoredCount) {
        if (restoredCount < 0 || restoredCount > SurvivalSystems.Inventory.MAX_STACK) {
            throw new IllegalArgumentException("Offhand stack count is outside supported limits.");
        }
        if (restoredCount == 0) {
            if (restoredItemId != null) {
                throw new IllegalArgumentException("An empty offhand slot cannot have an item ID.");
            }
            clear();
            return;
        }
        if (restoredItemId == null
                || !restoredItemId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Offhand item ID must be namespaced.");
        }
        int limit = ItemCatalog.standard().getMaxStack(restoredItemId);
        if (restoredCount > limit) {
            throw new IllegalArgumentException("Offhand stack exceeds the item catalogue limit.");
        }
        itemId = restoredItemId;
        count = restoredCount;
    }
}
