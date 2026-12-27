package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import cz.hxteascral.slimextra.addons.tinkertools.data.ItemLevelLimits;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import io.github.thebusybiscuit.slimefun4.api.events.AsyncAutoEnchanterProcessEvent;
import io.github.thebusybiscuit.slimefun4.api.events.AutoDisenchantEvent;
import io.github.thebusybiscuit.slimefun4.implementation.items.electric.machines.enchanting.AutoDisenchanter;
import io.github.thebusybiscuit.slimefun4.implementation.items.electric.machines.enchanting.AutoEnchanter;
import io.github.thebusybiscuit.slimefun4.implementation.operations.CraftingOperation;
import io.github.thebusybiscuit.slimefun4.libraries.dough.inventory.InvUtils;
import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.AContainer;
import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.MachineRecipe;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

public final class MachineEnchanting implements Listener {
    private final ModManager modifiers = ModManager.instance();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void disenchant(AutoDisenchantEvent event) {
        ItemStack input = event.getItem();
        if (event.getBlock() == null || !isTinkerItem(input)) return;
        var location = event.getBlock().getLocation();
        if (!(StorageCacheUtils.getSfItem(location) instanceof AutoDisenchanter machine)) return;
        BlockMenu menu = StorageCacheUtils.getMenu(location);
        if (menu == null) return;
        int[] slots = machine.getInputSlots();
        for (int slot : slots) {
            ItemStack tool = menu.getItemInSlot(slot);
            if (!input.equals(tool)) continue;
            int bookSlot = slots[0] == slot ? slots[1] : slots[0];
            ItemStack blank = menu.getItemInSlot(bookSlot);
            if (blank == null || blank.getType() != Material.BOOK) return;

            var enchantments = input.getEnchantments();
            ItemStack stripped = input.clone();
            modifiers.stripForDisenchanter(stripped);
            if (stripped.equals(input)) return;

            ItemStack book = new ItemStack(enchantments.isEmpty() ? Material.BOOK : Material.ENCHANTED_BOOK);
            if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
                enchantments.forEach((enchantment, level) ->
                        meta.addStoredEnchant(enchantment, ItemLevelLimits.enchantment(level), true));
                book.setItemMeta(meta);
            }
            if (!start(machine, menu, slot, bookSlot, input, blank,
                    new ItemStack[]{stripped, book}, 90 * Math.max(1, enchantments.size()))) {
                event.setCancelled(true);
                return;
            }
            // Slimefun still inspects the removed input after this event. An empty enchantment
            // map prevents a second recipe. Cancelling here would eject that same input.
            input.removeEnchantments();
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void enchant(AsyncAutoEnchanterProcessEvent event) {
        ItemStack input = event.getItem();
        if (!isTinkerItem(input)) return;
        BlockMenu menu = event.getMenu();
        if (!(StorageCacheUtils.getSfItem(menu.getLocation()) instanceof AutoEnchanter machine)) return;
        if (!(event.getEnchantedBook().getItemMeta() instanceof EnchantmentStorageMeta bookMeta)) return;
        event.setCancelled(true);
        ItemStack result = input.clone();
        var stored = bookMeta.getStoredEnchants();
        if (!modifiers.applyMachineEnchantments(result, stored)) return;
        int[] slots = machine.getInputSlots();
        for (int slot : slots) {
            if (!input.equals(menu.getItemInSlot(slot))) continue;
            int bookSlot = slots[0] == slot ? slots[1] : slots[0];
            start(machine, menu, slot, bookSlot, input, event.getEnchantedBook(),
                    new ItemStack[]{result, new ItemStack(Material.BOOK)}, 75 * stored.size());
            return;
        }
    }

    private boolean isTinkerItem(ItemStack item) {
        return modifiers.isToolViable(item) || modifiers.isArmorViable(item);
    }

    private boolean start(AContainer machine, BlockMenu menu, int toolSlot, int bookSlot,
                          ItemStack tool, ItemStack book, ItemStack[] outputs, int ticks) {
        if (tool.getAmount() != 1 || !tool.equals(menu.getItemInSlot(toolSlot))
                || !book.equals(menu.getItemInSlot(bookSlot))
                || !InvUtils.fitAll(menu.toInventory(), outputs, machine.getOutputSlots())) return false;

        var recipe = new MachineRecipe(Math.max(1, ticks / Math.max(1, machine.getSpeed())),
                new ItemStack[]{tool.clone(), book.asOne()}, outputs);
        var operation = new CraftingOperation(recipe);
        var processor = machine.getMachineProcessor();
        if (!processor.startOperation(menu.getBlock(), operation)) return false;

        menu.replaceExistingItem(toolSlot, null);
        menu.consumeItem(bookSlot);
        processor.updateProgressBar(menu, 22, operation);
        return true;
    }
}
