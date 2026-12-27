package cz.hxteascral.slimextra.addons.headlimiter.blocklimiter;

import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import me.mrCookieSlime.Slimefun.api.BlockStorage;
import org.bukkit.Chunk;
import org.bukkit.Location;
import java.lang.reflect.*;
import java.util.*;

/** Reads authoritative Slimefun records, including non-head addon blocks, on the server thread. */
public final class StorageReader {
    private final Object controller;
    private final Method getChunkData, getAllBlocks, getLocation, getId, getRawStorage;
    private final Method getConfigId;

    public StorageReader() throws ReflectiveOperationException {
        Method database;
        try { database = Slimefun.class.getMethod("getDatabaseManager"); }
        catch (NoSuchMethodException legacy) { database = null; }
        if (database != null) {
            Object manager = database.invoke(null);
            controller = manager.getClass().getMethod("getBlockDataController").invoke(manager);
            getChunkData = controller.getClass().getMethod("getChunkData", Chunk.class);
            getAllBlocks = getChunkData.getReturnType().getMethod("getAllBlockData");
            Class<?> blockData = Class.forName("com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData");
            getLocation = blockData.getMethod("getLocation");
            getId = blockData.getMethod("getSfId");
            getRawStorage = null;
            getConfigId = null;
        } else {
            controller = null;
            getChunkData = getAllBlocks = getLocation = getId = null;
            getRawStorage = BlockStorage.class.getMethod("getRawStorage");
            getConfigId = Class.forName("me.mrCookieSlime.CSCoreLibPlugin.Configuration.Config").getMethod("getString", String.class);
        }
    }

    public Map<String, Integer> count(Chunk chunk, Location excluded) {
        Map<String, Integer> counts = new HashMap<>();
        try {
            if (controller != null) {
                Object data = getChunkData.invoke(controller, chunk);
                if (data != null) for (Object record : (Collection<?>) getAllBlocks.invoke(data)) {
                    Location location = (Location) getLocation.invoke(record);
                    add(counts, chunk, excluded, location, (String) getId.invoke(record));
                }
            } else {
                BlockStorage storage = BlockStorage.getStorage(chunk.getWorld());
                if (storage == null) throw new IllegalStateException("Slimefun storage is not ready for " + chunk.getWorld().getName());
                Map<?, ?> records = (Map<?, ?>) getRawStorage.invoke(storage);
                for (var entry : records.entrySet()) {
                    Location location = (Location) entry.getKey();
                    if (inChunk(location, chunk))
                        add(counts, chunk, excluded, location, (String) getConfigId.invoke(entry.getValue(), "id"));
                }
            }
            return counts;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read Slimefun chunk storage", e);
        }
    }

    private static boolean inChunk(Location location, Chunk chunk) {
        return location.getWorld().equals(chunk.getWorld())
            && (location.getBlockX() >> 4) == chunk.getX() && (location.getBlockZ() >> 4) == chunk.getZ();
    }

    private static void add(Map<String, Integer> counts, Chunk chunk, Location excluded, Location location, String id) {
        if (id != null && inChunk(location, chunk) && !location.equals(excluded)) counts.merge(id, 1, Integer::sum);
    }
}
