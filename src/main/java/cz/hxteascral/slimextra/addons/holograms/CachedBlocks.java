package cz.hxteascral.slimextra.addons.holograms;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.ASlimefunDataContainer;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.BlockDataController;
import io.github.thebusybiscuit.slimefun4.core.services.BlockDataService;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import java.util.UUID;

/** Constant-time cache/PDC lookup; never requests data or scans universal storage. */
final class CachedBlocks {
    record Entry(String id, ASlimefunDataContainer data) {}

    static Entry read(Block block, BlockDataController controller, BlockDataService service) {
        var regular = controller.getBlockDataFromCache(block.getLocation());
        if (regular != null) {
            if (regular.isPendingRemove()) return null;
            // Chunk loading caches IDs before loading full data. Non-ticking cargo
            // connectors can remain in this state until clicked; identity is usable
            // already, but callers must not read the unfinished data container.
            return new Entry(regular.getSfId(), regular.isDataLoaded() ? regular : null);
        }
        if (!service.isTileEntity(block.getType())) return null;
        // Read the UUID directly, avoiding getUniversalDataUUID's location-repair side effect.
        var key = new NamespacedKey(service.getKey().getNamespace(), "slimefun_unidata_uuid");
        var stored = service.getBlockData(block, key);
        if (stored.isPresent()) {
            try {
                var universal = controller.getUniversalBlockDataFromCache(UUID.fromString(stored.get()));
                return universal == null || universal.isPendingRemove() || !universal.isDataLoaded()
                        ? null : new Entry(universal.getSfId(), universal);
            } catch (IllegalArgumentException ignored) { return null; }
        }
        // Some non-ticking tile blocks have their identity in PDC without cached block data.
        return service.getBlockData(block).map(id -> new Entry(id, null)).orElse(null);
    }
}
