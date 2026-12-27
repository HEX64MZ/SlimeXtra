package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockCraftEvent;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockInteractEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.multiblocks.MultiBlockMachine;
import io.github.thebusybiscuit.slimefun4.core.services.sounds.SoundEffect;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.blocks.OutputChest;
import io.github.thebusybiscuit.slimefun4.implementation.items.multiblocks.EnhancedCraftingTable;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;
import org.bukkit.Bukkit;
import org.bukkit.block.Dispenser;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dynamic recipes preserve the input tool's data instead of returning a guide template. */
final class EnhancedTinkerCrafting implements Listener {
    private final SlimefunIntegration integration;

    EnhancedTinkerCrafting(SlimefunIntegration integration) { this.integration = integration; }

    static boolean empty(ItemStack item) {
        return item == null || item.getType() == org.bukkit.Material.AIR
            || item.getType() == org.bukkit.Material.CAVE_AIR || item.getType() == org.bukkit.Material.VOID_AIR;
    }

    static boolean upgradeLayout(ItemStack[] grid) {
        if (grid.length != 9 || empty(grid[0]) || empty(grid[4]) || grid[0].getAmount() != 1) return false;
        for (int i = 0; i < 9; i++) if (i != 0 && i != 4 && !empty(grid[i])) return false;
        return true;
    }

    /** Plan output insertion on copies so a full dispenser cannot consume ingredients. */
    private static boolean storeOutput(ItemStack[] slots, ItemStack output, int inventoryLimit) {
        int remaining = output.getAmount();
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            ItemStack slot = slots[i];
            if (empty(slot) || !slot.isSimilar(output)) continue;
            int moved = Math.min(remaining, Math.max(0, Math.min(inventoryLimit, slot.getMaxStackSize()) - slot.getAmount()));
            if (moved == 0) continue;
            slots[i] = slot.clone();
            slots[i].setAmount(slot.getAmount() + moved);
            remaining -= moved;
        }
        for (int i = 0; i < slots.length && remaining > 0; i++) if (empty(slots[i])) {
            slots[i] = output.clone();
            int moved = Math.min(remaining, Math.min(inventoryLimit, output.getMaxStackSize()));
            slots[i].setAmount(moved);
            remaining -= moved;
        }
        return remaining == 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraft(MultiBlockInteractEvent event) {
        if (!(event.getMultiBlock().getSlimefunItem() instanceof EnhancedCraftingTable machine)) return;
        if (!(event.getClickedBlock().getRelative(BlockFace.DOWN).getState() instanceof Dispenser dispenser)) return;
        var inventory = dispenser.getInventory();
        // A snapshot, so changes made by craft event listeners can be detected below.
        ItemStack[] grid = Arrays.stream(inventory.getContents()).map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        var manager = ModManager.instance();
        var player = event.getPlayer();
        boolean tool = !empty(grid[0]) && (manager.isToolViable(grid[0]) || manager.isArmorViable(grid[0]));
        var modifier = manager.getModifierFromItem(grid[4]);
        boolean conversion = !empty(grid[0]) && !tool
            && integration.registered(SlimefunIntegration.toolId(grid[0].getType())) != null
            && SlimefunItem.getByItem(grid[0]) == null
            && SlimefunItem.getByItem(grid[4]) == SlimefunItem.getById("BASIC_CIRCUIT_BOARD");
        var matches = integration.recipes().stream().filter(recipe -> recipe.matches(grid)).toList();
        if (!conversion && !(tool && modifier != null) && matches.isEmpty()) return;
        // Take ownership before validation so Slimefun cannot fall back to a static output.
        event.setCancelled(true);
        if (Lists.WORLDS.contains(player.getWorld().getName()) || !machine.canUse(player, true)
            || !Slimefun.getProtectionManager().hasPermission(player, event.getClickedBlock().getLocation(), Interaction.INTERACT_BLOCK)) return;
        if (conversion || tool && modifier != null) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.enhancedtinkercrafting-78","§e{arg_0}",ModifierText.text("Messages.UseWorkstation", player));
            return;
        }
        if (matches.size() != 1) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.enhancedtinkercrafting-82","§c{arg_0}",ModifierText.text("Messages.Ambiguous", player));
            return;
        }
        modifier = matches.getFirst().modifier();
        String id = SlimefunIntegration.modifierId(modifier);
        if (!modifier.isAllowed() || !player.hasPermission(modifier.getApplyPermission())
            || !integration.registered(id).canUse(player, true)) return;
        ItemStack result = ModifierText.render(modifier.getModItem(), modifier, player);
        SlimefunIntegration.tag(result, id);
        ItemStack[] inputs = Arrays.stream(grid).map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        var craft = new MultiBlockCraftEvent(player, (MultiBlockMachine) machine, inputs, result);
        Bukkit.getPluginManager().callEvent(craft);
        ItemStack output = craft.getOutput();
        if (craft.isCancelled() || empty(output) || output.getAmount() <= 0 || !Arrays.equals(grid, inventory.getContents())) return;
        ItemStack[] planned = grid.clone();
        List<ItemStack> containers = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (!empty(grid[i])) {
            ItemStack remainder = grid[i].clone();
            remainder.setAmount(remainder.getAmount() - 1);
            var container = grid[i].getType().getCraftingRemainingItem();
            if (container != null) {
                if (remainder.getAmount() == 0) remainder = new ItemStack(container);
                else containers.add(new ItemStack(container));
            }
            planned[i] = remainder.getAmount() == 0 ? null : remainder;
        }
        // Prefer an adjacent output chest, like Slimefun's own crafting table.
        Inventory chest = OutputChest.findOutputChestFor(dispenser.getBlock(), output).orElse(null);
        ItemStack[] chestContents = chest == null ? null : chest.getStorageContents();
        boolean sendToChest = chest != null && storeOutput(chestContents, output, chest.getMaxStackSize());
        int dispenserLimit = inventory.getMaxStackSize();
        // Otherwise keep the result, and always the returned containers, in the dispenser. Commit only
        // after every output fits, including recipes using full ingredient stacks.
        if (!sendToChest && !storeOutput(planned, output, dispenserLimit)
            || containers.stream().anyMatch(item -> !storeOutput(planned, item, dispenserLimit))) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.enhancedtinkercrafting-109","§c{arg_0}",ModifierText.text("Messages.DispenserFull", player));
            return;
        }
        inventory.setContents(planned);
        if (sendToChest) chest.setStorageContents(chestContents);
        SoundEffect.ENHANCED_CRAFTING_TABLE_CRAFT_SOUND.playAt(event.getClickedBlock());
    }
}
