package cz.hxteascral.slimextra.addons.tinkertools.modifiers;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ItemLevelLimits;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.types.Directing;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Directing no longer works on swords: remove it from old ones and give back the slots it used. */
final class SwordDirectingMigration {
    private SwordDirectingMigration() {}

    static boolean remove(ItemStack sword, int slotCost) {
        NamespacedKey modifierKey = MineTinker.key(Directing.KEY);
        Integer level = sword.getPersistentDataContainer().get(modifierKey, PersistentDataType.INTEGER);
        if (level == null) return false;
        NamespacedKey transferredKey = MineTinker.key(ModManager.TRANSFERRED_LEVELS_PREFIX + Directing.KEY);
        NamespacedKey slotsKey = MineTinker.key("FreeSlots");
        return sword.editPersistentDataContainer(data -> {
            // Transferred levels never cost a slot, so they are not refunded.
            int transferred = ItemLevelLimits.modifier(data.getOrDefault(transferredKey, PersistentDataType.INTEGER, 0));
            int refundable = Math.max(0, ItemLevelLimits.modifier(level) - transferred);
            if (refundable > 0) {
                long freeSlots = data.getOrDefault(slotsKey, PersistentDataType.INTEGER, 0) + (long) refundable * Math.max(0, slotCost);
                data.set(slotsKey, PersistentDataType.INTEGER, Math.clamp(freeSlots, 0, Integer.MAX_VALUE));
            }
            data.remove(modifierKey);
            data.remove(transferredKey);
        });
    }
}
