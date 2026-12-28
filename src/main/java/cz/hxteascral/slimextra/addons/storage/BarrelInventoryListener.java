package cz.hxteascral.slimextra.addons.storage;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.Plugin;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.events.ExplosiveToolBreakBlocksEvent;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockPlaceEvent;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;

/** Keeps vanilla bulk-transfer actions away from the persisted, virtual item sample. */
public final class BarrelInventoryListener implements Listener {
    private final Plugin plugin;

    BarrelInventoryListener(Plugin plugin) {
        this.plugin = plugin;
    }

    private static BlockMenu barrelMenu(Inventory inventory) {
        return inventory.getHolder(false) instanceof BlockMenu menu
            && menu.getPreset().getSlimefunItem() instanceof Barrel ? menu : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(InventoryOpenEvent event) {
        BlockMenu menu = barrelMenu(event.getInventory());
        if (menu != null && event.getPlayer() instanceof Player player
                && (menu.locked() || !Barrel.canAccess(menu.getBlock(), player))) {
            event.setCancelled(true);
        }
    }

    private void closeAfterTransaction(InventoryView view) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (view.getPlayer().getOpenInventory().getTopInventory().equals(view.getTopInventory())) {
                view.getPlayer().closeInventory();
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        BlockMenu menu = barrelMenu(event.getView().getTopInventory());
        if (menu == null) return;
        if (menu.locked() || event.getWhoClicked() instanceof Player player && !Barrel.canAccess(menu.getBlock(), player)) {
            event.setCancelled(true);
            closeAfterTransaction(event.getView());
            return;
        }
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            // Vanilla collection searches even GUI slots whose click handlers reject direct clicks.
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == event.getView().getBottomInventory()
                && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
            ItemStack source = event.getCurrentItem();
            if (Barrel.empty(source)) return;
            ItemStack input = menu.getItemInSlot(Barrel.INPUT);
            if (!Barrel.empty(input) && !Barrel.upToDate(input).isSimilar(Barrel.upToDate(source))) return;
            int existing = Barrel.empty(input) ? 0 : input.getAmount();
            int moved = Math.min(source.getAmount(), Math.max(0, source.getMaxStackSize() - existing));
            if (moved <= 0) return;
            ItemStack target = source.clone();
            target.setAmount(existing + moved);
            ItemStack remaining = source.clone();
            remaining.setAmount(source.getAmount() - moved);
            // The vanilla action is cancelled; apply both sides of the transfer ourselves.
            menu.replaceExistingItem(Barrel.INPUT, target, false);
            event.setCurrentItem(Barrel.empty(remaining) ? null : remaining);
            return;
        }
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < event.getView().getTopInventory().getSize()
                && raw != Barrel.INPUT && raw != Barrel.OUTPUT) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        BlockMenu menu = barrelMenu(top);
        if (menu == null) return;
        if (menu.locked() || event.getWhoClicked() instanceof Player player && !Barrel.canAccess(menu.getBlock(), player)) {
            event.setCancelled(true);
            closeAfterTransaction(event.getView());
            return;
        }
        for (int slot : event.getRawSlots()) {
            if (slot < top.getSize() && slot != Barrel.INPUT) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /** Explosive tools break everything around the mined block; leave neighbouring barrels alone. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void explosiveTool(ExplosiveToolBreakBlocksEvent event) {
        event.getAdditionalBlocks().removeIf(block -> StorageCacheUtils.getSlimefunItem(block.getLocation()) instanceof Barrel);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void place(SlimefunBlockPlaceEvent event) {
        if (event.getSlimefunItem() instanceof Barrel && Barrel.retired(event.getSlimefunItem().getId())) {
            // This event runs BEFORE Slimefun creates database records. Cancelling only
            // BlockPlaceHandler runs too late and leaves a ghost record for the rejected placement.
            event.setCancelled(true);
            cz.hxteascral.slimextra.presentation.Presentation.chat(event.getPlayer(),"storage","chat.barrelinventorylistener-84","&cOnly Small, Medium and Big barrels are available.");
        }
    }
}
