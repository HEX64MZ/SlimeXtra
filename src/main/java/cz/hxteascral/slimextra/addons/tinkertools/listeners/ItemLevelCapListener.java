package cz.hxteascral.slimextra.addons.tinkertools.listeners;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.types.Directing;
import cz.hxteascral.slimextra.addons.tinkertools.utils.data.DataHandler;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Enforce caps after other plugins finish transferring enchantments/items. */
public final class ItemLevelCapListener implements Listener {
    private final Set<UUID> pending = new HashSet<>();

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) schedule(player);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) schedule(player);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) schedule(player);
    }
    /** Swords that still carry Directing can also arrive through commands or other plugins. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSlotChange(PlayerInventorySlotChangeEvent event) {
        ItemStack item = event.getNewItemStack();
        if (item != null && ToolType.SWORD.contains(item.getType())
            && DataHandler.hasTag(item, Directing.KEY, PersistentDataType.INTEGER)) schedule(event.getPlayer());
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) { schedule(event.getPlayer()); }

    private void schedule(Player player) {
        if (!pending.add(player.getUniqueId())) return;
        Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> {
            pending.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            var manager = ModManager.instance();
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                var item = inventory.getItem(slot);
                if (manager.enforceItemLevelCaps(item)) inventory.setItem(slot, item);
            }
            var cursor = player.getItemOnCursor();
            if (manager.enforceItemLevelCaps(cursor)) player.setItemOnCursor(cursor);
        });
    }
}
