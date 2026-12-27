package cz.hxteascral.slimextra.addons.storage;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.events.PlayerRightClickEvent;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.List;

final class BarrelModules {
    private BarrelModules() {}

    static void use(String id, PlayerRightClickEvent event) {
        event.cancel();
        if (id.equals("STRUCT_UPGRADE_3")) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(event.getPlayer(),"storage","chat.barrelmodules-20","&cThe Large barrel upgrade is no longer available.");
            return;
        }
        Block b = event.getClickedBlock().orElse(null);
        if (b == null || !(StorageCacheUtils.getSlimefunItem(b.getLocation()) instanceof Barrel barrel)) return;
        Player player = event.getPlayer();
        if (!player.getUniqueId().toString().equals(Barrel.data(b, "owner"))) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"storage","chat.barrelmodules-28","&cOnly the barrel owner can apply modules.");
            return;
        }
        String key = id.equals("BIO_PROTECTION") ? "protected" : "STRUCT_" + id.charAt(id.length() - 1);
        if (Barrel.data(b, key) != null) return;
        if (id.startsWith("STRUCT_UPGRADE_")) {
            int tier = id.charAt(id.length() - 1) - '0';
            int capacity = barrel.getCapacity(b);
            Barrel.data(b, "capacity", Integer.toString(Math.addExact(capacity, 4096 << tier)));
        }
        Barrel.data(b, key, "true");
        consume(event);
        if (id.equals("BIO_PROTECTION")) {
            var menu = StorageCacheUtils.getMenu(b.getLocation());
            if (menu != null && menu.toInventory() != null) {
                for (var viewer : List.copyOf(menu.toInventory().getViewers())) {
                    if (viewer instanceof Player other && !Barrel.canAccess(b, other)) other.closeInventory();
                }
            }
        }
        cz.hxteascral.slimextra.presentation.Presentation.chat(player,"storage","chat.barrelmodules-51","&aModule successfully applied!");
    }

    private static void consume(PlayerRightClickEvent event) {
        ItemStack item = event.getItem().clone();
        item.setAmount(item.getAmount() - 1);
        event.getPlayer().getInventory().setItem(event.getHand(), item);
    }
}
