package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.utils.MaxLevelBroadcast;
import io.github.mooy1.infinitylib.machines.MenuBlock;
import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import me.mrCookieSlime.Slimefun.api.inventory.*;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import javax.annotation.Nonnull;
import java.util.*;

final class TinkerWorkstation extends MenuBlock {
    private final SlimefunIntegration integration;
    private final WorkstationLayout layout;
    private final Map<BlockMenu, Removal[]> selections = new WeakHashMap<>();
    private final int[] INPUT;
    private final int OUTPUT, RECLAIM, APPLY, REMOVE_SELECTION, CRAFT;

    TinkerWorkstation(ItemGroup group, SlimefunItemStack item, SlimefunIntegration integration, WorkstationLayout layout) {
        super(group, item, RecipeType.ENHANCED_CRAFTING_TABLE, new ItemStack[] {
            SlimefunItems.STEEL_INGOT, new ItemStack(Material.ANVIL), SlimefunItems.STEEL_INGOT,
            new ItemStack(Material.REDSTONE), new ItemStack(Material.CRAFTING_TABLE), new ItemStack(Material.REDSTONE),
            SlimefunItems.STEEL_INGOT, SlimefunItems.BASIC_CIRCUIT_BOARD, SlimefunItems.STEEL_INGOT
        });
        this.integration = integration;
        this.layout = layout;
        INPUT = layout.inputs.clone();
        OUTPUT = layout.output;
        RECLAIM = layout.slot("reclaim"); APPLY = layout.slot("apply");
        REMOVE_SELECTION = layout.slot("remove-selection"); CRAFT = layout.slot("craft");
    }

    @Override protected int[] getInputSlots() { return INPUT.clone(); }
    @Override protected int[] getOutputSlots() { return new int[] {OUTPUT}; }

    @Override protected void setup(BlockMenuPreset menu) {
        menu.setSize(layout.size);
        // Preset handlers are copied before Slimefun schedules newInstance.
        // Install opening localization here so the very first open is localized too.
        menu.addMenuOpeningHandler(player -> {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof BlockMenu opened)
                refreshLabels(opened, player);
        });
        Set<Integer> open = new HashSet<>();
        for (int slot : INPUT) open.add(slot);
        open.add(OUTPUT);
        for (int slot = 0; slot < layout.size; slot++) if (!open.contains(slot)) {
            menu.addItem(slot, layout.item("background", null, Map.of()));
            menu.addMenuClickHandler(slot, (player, index, item, action) -> false);
        }
        for (var decoration : layout.decorations().entrySet()) menu.addItem(decoration.getKey(), decoration.getValue());
        for (String button : WorkstationLayout.BUTTONS)
            menu.addItem(layout.slot(button), layout.button(button, null, Map.of("modifier", "—", "level", "0")));
    }

    private record Removal(ItemStack tool, cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier modifier) {}

    @Override protected void onNewInstance(@Nonnull BlockMenu menu, @Nonnull Block block) {
        Removal[] removals = {null};
        selections.put(menu, removals);
        boolean[] pending = {false};
        menu.addMenuClickHandler(REMOVE_SELECTION, (player, slot, item, action) -> {
            if (canUse(player, true)) selectRemoval(player, menu, removals);
            return false;
        });
        menu.addMenuClickHandler(RECLAIM, (player, slot, item, action) -> {
            Removal selected = removals[0];
            later(player, menu, pending, () -> {
                reclaim(player, menu, selected);
                removals[0] = null;
                menu.replaceExistingItem(REMOVE_SELECTION, layout.button("remove-selection", player,
                    Map.of("modifier", "—", "level", "0")));
            });
            return false;
        });
        menu.addMenuClickHandler(APPLY, (player, slot, item, action) -> {
            later(player, menu, pending, () -> apply(player, menu)); return false;
        });
        menu.addMenuClickHandler(CRAFT, (player, slot, item, action) -> {
            later(player, menu, pending, () -> craft(player, menu)); return false;
        });
    }

    /** Refresh controls only: real ingredients/output and their names are never rewritten. */
    void refreshLabels(BlockMenu menu, Player player) {
        Set<Integer> storage = new HashSet<>();
        for (int slot : INPUT) storage.add(slot);
        storage.add(OUTPUT);
        for (int slot = 0; slot < layout.size; slot++) if (!storage.contains(slot))
            menu.replaceExistingItem(slot, layout.item("background", player, Map.of()));
        layout.decorations(player).forEach(menu::replaceExistingItem);
        var current = selections.get(menu);
        Removal selected = current == null ? null : current[0];
        ItemStack tool = menu.getItemInSlot(INPUT[0]);
        if (selected != null && !selected.tool().equals(tool)) {
            current[0] = null;
            selected = null;
        }
        Map<String, String> values = selected == null ? Map.of("modifier", "—", "level", "0")
            : Map.of("modifier", selected.modifier().getName(player),
                "level", String.valueOf(ModManager.instance().getModLevel(tool, selected.modifier())));
        for (String button : WorkstationLayout.BUTTONS)
            menu.replaceExistingItem(layout.slot(button), layout.button(button, player, values));
        if (player.getOpenInventory().getTopInventory().equals(menu.toInventory()))
            player.getOpenInventory().setTitle(layout.title(player));
    }

    /** Cancel the click first; process on the server thread after vanilla inventory handling. */
    private void later(Player player, BlockMenu menu, boolean[] pending, Runnable operation) {
        if (pending[0]) return;
        pending[0] = true;
        org.bukkit.Bukkit.getScheduler().runTask(cz.hxteascral.slimextra.addons.tinkertools.MineTinker.getPlugin(), () -> {
            try {
                if (player.isOnline() && player.getOpenInventory().getTopInventory() == menu.toInventory()
                    && com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils.getMenu(menu.getLocation()) == menu)
                    operation.run();
            } finally { pending[0] = false; }
        });
    }

    private void apply(Player player, BlockMenu menu) {
        if (!canUse(player, true) || Lists.WORLDS.contains(player.getWorld().getName())) return;
        if (!EnhancedTinkerCrafting.empty(menu.getItemInSlot(OUTPUT))) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-129","§c{arg_0}",ModifierText.text("Messages.ClearOutput", player));
            return;
        }
        var transaction = new WorkstationTransaction(menu.toInventory(), INPUT, OUTPUT);
        ItemStack[] grid = transaction.grid;
        var manager = ModManager.instance();
        if (!EnhancedTinkerCrafting.upgradeLayout(grid)
            || (!manager.isToolViable(grid[0]) && !manager.isArmorViable(grid[0]))) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-137","§c{arg_0}",ModifierText.text("Messages.Layout", player));
            return;
        }
        var modifier = manager.getModifierFromItem(grid[4]);
        if (modifier == null) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-142","§c{arg_0}",ModifierText.text("Messages.CannotApply", player));
            return;
        }
        var toolItem = integration.registered(SlimefunIntegration.toolId(grid[0].getType()));
        var modItem = integration.registered(SlimefunIntegration.modifierId(modifier));
        if (toolItem == null || !toolItem.canUse(player, true) || !modifier.isAllowed()
            || modItem == null || modItem.isHidden() || !modItem.canUse(player, true)) return;
        ItemStack result = grid[0].clone();
        int previousLevel = manager.getLevel(result);
        if (!MaxLevelBroadcast.defer(result, () -> manager.addModFromWorkstation(player, result, modifier))) return;
        SlimefunIntegration.updateToolIdentity(result);
        ItemStack remainder = grid[4].clone();
        remainder.setAmount(remainder.getAmount() - 1);
        grid[0] = null;
        grid[4] = remainder.getAmount() == 0 ? null : remainder;
        if (!transaction.commit(menu.toInventory(), result)) return;
        menu.markDirty();
        MaxLevelBroadcast.announceIfReached(player, result, previousLevel);
        org.bukkit.Bukkit.getPluginManager().callEvent(
            new cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierApplyEvent(player, result, modifier,
                manager.getFreeSlots(result), false));
    }

    private void selectRemoval(Player player, BlockMenu menu, Removal[] selections) {
        var manager = ModManager.instance();
        ItemStack tool = menu.getItemInSlot(INPUT[0]);
        var installed = manager.getAllowedMods().stream()
            .filter(mod -> tool != null && manager.getModLevel(tool, mod) > 0).toList();
        if (installed.isEmpty()) {
            selections[0] = null;
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-173","§e{arg_0}",ModifierText.text("Workstation.RemoveNone", player));
            return;
        }
        Removal previous = selections[0];
        int index = previous != null && previous.tool().equals(tool) ? installed.indexOf(previous.modifier()) : -1;
        var modifier = installed.get((index + 1) % installed.size());
        selections[0] = new Removal(tool.clone(), modifier);
        menu.replaceExistingItem(REMOVE_SELECTION, layout.button("remove-selection", player,
            Map.of("modifier", modifier.getName(player), "level", String.valueOf(manager.getModLevel(tool, modifier)))));
    }

    private void reclaim(Player player, BlockMenu menu, Removal selection) {
        if (!canUse(player, true) || Lists.WORLDS.contains(player.getWorld().getName())) return;
        var config = cz.hxteascral.slimextra.addons.tinkertools.MineTinker.getPlugin().getConfig();
        if (!config.getBoolean("Grindstone.Enabled", true)) return;
        var manager = ModManager.instance();
        var transaction = new WorkstationTransaction(menu.toInventory(), INPUT, OUTPUT);
        ItemStack original = transaction.grid[0];
        if (original == null || original.getAmount() != 1
            || (!manager.isToolViable(original) && !manager.isArmorViable(original))) return;
        for (int i = 1; i < INPUT.length; i++) {
            ItemStack other = menu.getItemInSlot(INPUT[i]);
            if (other != null && !other.getType().isAir()) return;
        }
        ItemStack output = menu.getItemInSlot(OUTPUT);
        if (output != null && !output.getType().isAir()) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-199","§c{arg_0}",ModifierText.text("Messages.ClearOutput", player));
            return;
        }
        if (selection == null || !selection.tool().equals(original) || manager.getModLevel(original, selection.modifier()) == 0) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-203","§e{arg_0}",ModifierText.text("Workstation.RemoveSelect", player));
            return;
        }
        ItemStack result = WorkstationTransaction.editCopy(original, copy -> manager.removeMod(copy, selection.modifier()));
        // Fail closed if a modifier hook unexpectedly changes another modifier.
        if (manager.getModLevel(result, selection.modifier()) != 0
            || manager.getAllowedMods().stream().filter(mod -> mod != selection.modifier())
                .anyMatch(mod -> manager.getModLevel(original, mod) != manager.getModLevel(result, mod))) return;
        var meta = result.getItemMeta();
        if (meta == null) return;
        // Preserve enchantments unrelated to the selected modifier.
        original.getEnchantments().forEach((enchantment, level) -> {
            if (!selection.modifier().getAppliedEnchantments().contains(enchantment)) meta.addEnchant(enchantment, level, true);
        });
        result.setItemMeta(meta);
        List<ItemStack> refunds = new ArrayList<>();
        int slots = 0;
        var random = new Random();
        var modifier = selection.modifier();
        int refundableLevels = manager.refundableModifierLevels(original, modifier);
        for (int i = 0; i < refundableLevels; i++) {
            if (random.nextInt(100) < config.getInt("Grindstone.ChanceToGetSlotsBack", 100)) slots += modifier.getSlotCost();
            if (random.nextInt(100) < config.getInt("Grindstone.ChanceToGetModifierItemBack", 100)) {
                String id = SlimefunIntegration.modifierId(modifier);
                var target = integration.registered(id);
                if (target == null || target.canUse(player, false)) {
                    ItemStack refund = ModifierText.render(modifier.getModItem(), modifier, player);
                    if (target != null) SlimefunIntegration.tag(refund, id);
                    refunds.add(refund);
                }
            }
        }
        manager.setFreeSlots(result, manager.getFreeSlots(result) + slots);
        SlimefunIntegration.updateToolIdentity(result);
        transaction.grid[0] = null;
        if (!transaction.commit(menu.toInventory(), result)) return;
        menu.markDirty();
        for (ItemStack refund : refunds) player.getInventory().addItem(refund).values().forEach(leftover ->
            player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    private void craft(Player player, BlockMenu menu) {
        if (!canUse(player, true) || Lists.WORLDS.contains(player.getWorld().getName())) return;
        if (!EnhancedTinkerCrafting.empty(menu.getItemInSlot(OUTPUT))) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-247","§c{arg_0}",ModifierText.text("Messages.ClearOutput", player));
            return;
        }
        var transaction = new WorkstationTransaction(menu.toInventory(), INPUT, OUTPUT);
        ItemStack[] grid = transaction.grid;
        ModManager manager = ModManager.instance();
        if (!EnhancedTinkerCrafting.upgradeLayout(grid) || SlimefunItem.getByItem(grid[0]) != null
            || manager.isToolViable(grid[0]) || manager.isArmorViable(grid[0])
            || SlimefunItem.getByItem(grid[4]) != SlimefunItem.getById("BASIC_CIRCUIT_BOARD")) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerworkstation-256","§e{arg_0}",ModifierText.text("Workstation.Conversion", player));
            return;
        }
        String id = SlimefunIntegration.toolId(grid[0].getType());
        var target = integration.registered(id);
        if (!player.hasPermission("slimextra.tinkertools.use") || target == null || !target.canUse(player, true)) return;
        ItemStack result = grid[0].clone();
        // Kit and anvil names belong to the old item. Only its enchantments and attributes carry over.
        result.editMeta(meta -> meta.displayName(null));
        if (!manager.convertItemStack(result, player)) return;
        SlimefunIntegration.tag(result, id);
        grid[0] = null;
        grid[4].setAmount(grid[4].getAmount() - 1);
        if (grid[4].getAmount() == 0) grid[4] = null;
        if (transaction.commit(menu.toInventory(), result)) menu.markDirty();
    }
}
