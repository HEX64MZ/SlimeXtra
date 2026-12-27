package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import java.util.function.Consumer;

/** Work on deep copies. Commit one result only if every input and the output still match. */
final class WorkstationTransaction {
    private final int[] slots;
    private final int output;
    private final ItemStack[] before;
    final ItemStack[] grid;

    WorkstationTransaction(Inventory inventory, int[] slots, int output) {
        this.slots = slots.clone();
        this.output = output;
        before = new ItemStack[slots.length];
        grid = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            var item = inventory.getItem(slots[i]);
            before[i] = copy(item);
            grid[i] = copy(item);
        }
    }

    static ItemStack editCopy(ItemStack original, Consumer<ItemStack> edit) {
        ItemStack result = original.clone();
        edit.accept(result);
        return result;
    }

    boolean commit(Inventory inventory, ItemStack result) {
        if (EnhancedTinkerCrafting.empty(result) || !EnhancedTinkerCrafting.empty(inventory.getItem(output))) return false;
        for (int i = 0; i < slots.length; i++) {
            ItemStack current = inventory.getItem(slots[i]);
            if (EnhancedTinkerCrafting.empty(before[i]) ? !EnhancedTinkerCrafting.empty(current)
                : current == null || !before[i].equals(current)) return false;
        }
        // Server-thread only, after InventoryClickEvent: no vanilla click can restore an input.
        for (int i = 0; i < slots.length; i++) inventory.setItem(slots[i], copy(grid[i]));
        inventory.setItem(output, result.clone());
        return true;
    }

    private static ItemStack copy(ItemStack item) { return item == null ? null : item.clone(); }
}
