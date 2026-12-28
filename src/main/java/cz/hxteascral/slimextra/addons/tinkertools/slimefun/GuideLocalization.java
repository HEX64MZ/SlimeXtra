package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import io.github.thebusybiscuit.slimefun4.api.events.PlayerLanguageChangeEvent;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import java.util.List;

/** Slimefun builds a separate guide inventory for each viewer. Translate only
 * those display copies, leaving shared registered items and real ingredients alone. */
final class GuideLocalization implements Listener {
    private final SlimefunIntegration integration;

    GuideLocalization(SlimefunIntegration integration) { this.integration = integration; }

    private final java.util.Set<java.util.UUID> pendingRefresh = new java.util.HashSet<>();
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        refreshOwnedLater(player);
        Inventory inventory = event.getInventory();
        if (!(inventory.getHolder(false) instanceof ChestMenu menu)) {
            // Only real containers have a location. Stored modifiers have to stack with the player's own ones.
            if (inventory.getLocation() != null) refreshModifiers(inventory, player);
            return;
        }
        String title = ChatColor.stripColor(menu.getTitle());
        String guide = ChatColor.stripColor(Slimefun.getLocalization().getMessage(player, "guide.title.main"));
        String search = ChatColor.stripColor(Slimefun.getLocalization().getMessage(player, "guide.search.inventory"));
        String searchPrefix = search.split("%item%", 2)[0];
        if (!title.equals(guide) && (searchPrefix.isBlank() || !title.startsWith(searchPrefix))) return;
        translate(inventory, player);
    }

    private void translate(Inventory inventory, Player player) {
        addApplyInstructions(inventory, player);
        var manager = ModManager.instance();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !item.hasItemMeta()) continue;
            var modifier = manager.getModifierFromItem(item);
            if (modifier != null) {
                ItemStack translated = ModifierText.render(item, modifier, player);
                // Keep Slimefun's additional guide instructions, research information, etc.
                var meta = translated.getItemMeta();
                var originalLore = item.getItemMeta().getLore();
                var canonicalLore = modifier.getModItem().getItemMeta().getLore();
                if (originalLore != null && canonicalLore != null && originalLore.size() > canonicalLore.size()
                    && originalLore.subList(0, canonicalLore.size()).equals(canonicalLore)) {
                    var lore = meta.getLore();
                    lore.addAll(originalLore.subList(canonicalLore.size(), originalLore.size()));
                    meta.setLore(lore);
                    translated.setItemMeta(meta);
                }
                inventory.setItem(slot, translated);
                continue;
            }
            var sfItem = io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem.getByItem(item);
            if (sfItem != null && sfItem.getId().equals("MT_WORKSTATION")) {
                var translated = item.clone();
                var stationMeta = translated.getItemMeta();
                // Item names stay canonical; translate only the instructions below them.
                stationMeta.setDisplayName(sfItem.getItem().getItemMeta().getDisplayName());
                stationMeta.setLore(List.of("§7" + ModifierText.text("Workstation.Select", player),
                    "§7" + ModifierText.text("Workstation.Arrange", player),
                    "§7" + ModifierText.text("Workstation.Tools", player)));
                cz.hxteascral.slimextra.core.ItemTooltips.arrange(sfItem.getId(), stationMeta);
                translated.setItemMeta(stationMeta);
                inventory.setItem(slot, translated);
                continue;
            }
            // Match Slimefun's default Back tooltip even when history has
            // multiple entries. Preserve its name and existing click handlers.
            var meta = item.getItemMeta();
            List<String> lore = meta.getLore();
            if (lore == null || lore.stream().map(ChatColor::stripColor)
                .noneMatch(line -> line.equals("Left Click: Return to previous page"))) continue;
            ItemStack translated = item.clone();
            meta.setLore(List.of("", "§7" + Slimefun.getLocalization().getMessage(player, "guide.back.guide")));
            translated.setItemMeta(meta);
            inventory.setItem(slot, translated);
        }
    }

    /** Category icons occur only in the main Modifiers menu. The help item is
     * a display button, with no registered recipe and no collectible output. */
    private void addApplyInstructions(Inventory inventory, Player player) {
        boolean mainModifiersMenu = false;
        int existing = -1;
        for (int slot = 9; slot < Math.min(45, inventory.getSize()); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !item.hasItemMeta()) continue;
            var data = item.getItemMeta().getPersistentDataContainer();
            mainModifiersMenu |= data.has(MineTinker.key("modifier_category_icon"),
                org.bukkit.persistence.PersistentDataType.STRING);
            if (data.has(MineTinker.key("modifier_apply_help"), org.bukkit.persistence.PersistentDataType.BYTE)) existing = slot;
        }
        if (!mainModifiersMenu) return;
        int target = existing;
        if (target < 0) for (int slot = 9; slot < Math.min(45, inventory.getSize()); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) { target = slot; break; }
        }
        if (target < 0) return;
        ItemStack help = new ItemStack(org.bukkit.Material.KNOWLEDGE_BOOK);
        var meta = help.getItemMeta();
        meta.setDisplayName(ModifierText.text("Guide.ApplyInfo.Name", player));
        var templates = cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getStringList("Slimefun.Guide.ApplyInfo.Lore", player);
        var helpLore = cz.hxteascral.slimextra.addons.tinkertools.data.TooltipLayout.render(
            templates == null ? List.of() : templates, java.util.Map.of(), 0);
        helpLore.add("");
        helpLore.add(ModifierText.text("Guide.ApplyInfo.OpenRecipe", player));
        meta.setLore(helpLore);
        meta.getPersistentDataContainer().set(MineTinker.key("modifier_apply_help"),
            org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        help.setItemMeta(meta);
        inventory.setItem(target, help);
        if (inventory.getHolder() instanceof ChestMenu menu)
            menu.addMenuClickHandler(target, (viewer, slot, item, action) -> {
                openApplyRecipe(viewer);
                return false;
            });
    }

    private void openApplyRecipe(Player player) {
        // Same 3x3 recipe grid, machine and output positions as Slimefun's recipe page.
        ChestMenu recipe = new ChestMenu(Slimefun.getLocalization().getMessage(player, "guide.title.main"), 27);
        recipe.setPlayerInventoryClickable(false);
        recipe.setEmptySlotsClickable(false);
        for (int slot = 0; slot < 27; slot++)
            recipe.addMenuClickHandler(slot, (viewer, index, item, action) -> false);
        recipe.addItem(0, io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils.getBackButton(player,
            "", "§7" + Slimefun.getLocalization().getMessage(player, "guide.back.guide")));
        recipe.addMenuClickHandler(0, (viewer, slot, item, action) -> {
            integration.openModifierGuide(viewer, null);
            return false;
        });
        ItemStack tool = new ItemStack(org.bukkit.Material.DIAMOND_PICKAXE);
        var meta = tool.getItemMeta();
        meta.setDisplayName("§dTinker Pickaxe");
        meta.setLore(List.of("§7" + ModifierText.text("Guide.ApplyInfo.ToolExample", player)));
        tool.setItemMeta(meta);
        recipe.addItem(3, tool);
        var haste = cz.hxteascral.slimextra.addons.tinkertools.modifiers.types.Haste.instance();
        recipe.addItem(13, ModifierText.render(haste.getModItem(), haste, player));
        recipe.addItem(10, integration.workstationType().getItem(player));
        ItemStack output = tool.clone();
        var outputMeta = output.getItemMeta();
        outputMeta.setDisplayName("§dTinker Pickaxe + Haste I");
        outputMeta.addEnchant(org.bukkit.enchantments.Enchantment.EFFICIENCY, 1, true);
        outputMeta.setLore(List.of("§7" + ModifierText.text("Guide.ApplyInfo.ResultExample", player),
            "§7" + ModifierText.text("Guide.ApplyInfo.ResultLocation", player)));
        output.setItemMeta(outputMeta);
        recipe.addItem(16, output);
        recipe.open(player);
    }

    private static void refreshModifiers(Inventory inventory, Player player) {
        var manager = ModManager.instance();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var item = inventory.getItem(slot);
            var modifier = manager.getModifierFromItem(item);
            if (modifier == null) continue;
            var translated = ModifierText.renderOwned(item, modifier, player);
            if (!item.equals(translated)) inventory.setItem(slot, translated);
        }
    }

    private void refreshOwnedLater(Player player) {
        if (!pendingRefresh.add(player.getUniqueId())) return;
        Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> {
            pendingRefresh.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            var inventory = player.getInventory();
            var manager = ModManager.instance();
            String language = LanguageManager.getLang(player);
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                var item = inventory.getItem(slot);
                var modifier = manager.getModifierFromItem(item);
                if (modifier != null) {
                    var translated = ModifierText.renderOwned(item, modifier, player);
                    if (!item.equals(translated)) inventory.setItem(slot, translated);
                } else if (manager.localizeToolModifiers(item, language)) {
                    inventory.setItem(slot, item);
                }
            }
            var cursor = player.getItemOnCursor();
            var modifier = manager.getModifierFromItem(cursor);
            if (modifier != null) {
                var translated = ModifierText.renderOwned(cursor, modifier, player);
                if (!cursor.equals(translated)) player.setItemOnCursor(translated);
            } else if (manager.localizeToolModifiers(cursor, language)) {
                player.setItemOnCursor(cursor);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) refreshOwnedLater(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) refreshOwnedLater(player);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) refreshOwnedLater(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { refreshOwnedLater(event.getPlayer()); }

    @EventHandler
    public void onLanguageChange(PlayerLanguageChangeEvent event) {
        // Slimefun emits this before persisting the new selection. Read it next tick.
        Player player = event.getPlayer();
        refreshOwnedLater(player);
        Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() instanceof ChestMenu menu) {
                if (integration.refreshWorkstation(menu, player)) return;
                String guide = ChatColor.stripColor(Slimefun.getLocalization().getMessage(player, "guide.title.main"));
                if (ChatColor.stripColor(menu.getTitle()).equals(guide)) translate(menu.toInventory(), player);
            }
        });
    }
}
