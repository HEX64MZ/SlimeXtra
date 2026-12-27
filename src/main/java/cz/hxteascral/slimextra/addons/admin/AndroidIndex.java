package cz.hxteascral.slimextra.addons.admin;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.*;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.androids.ProgrammableAndroid;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.LocationUtils;
import org.bukkit.*;
import org.bukkit.scheduler.BukkitRunnable;
import java.lang.reflect.Field;
import java.util.*;

/** Version-specific, read-only access to United's globally loaded universal records. */
final class AndroidIndex {
    record Entry(UUID uuid, String item, String owner, Location location, String status) {}
    private final SFAdmin plugin;
    private Field records;
    private List<Entry> snapshot=List.of();
    private boolean running;
    private long refreshed;
    private String error;
    AndroidIndex(SFAdmin plugin) {
        this.plugin=plugin;
        try {
            records=BlockDataController.class.getDeclaredField("loadedUniversalData");
            records.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            error="Android registry unavailable on this Slimefun version";
            plugin.getLogger().warning(error+": "+e);
        }
    }
    List<Entry> entries() { return snapshot; }
    String status() { return error!=null?error:running?"Refreshing records...":refreshed==0?"Not refreshed yet":"Snapshot age: "+((System.currentTimeMillis()-refreshed)/1000)+"s"; }
    void refresh() {
        if (records==null || running || System.currentTimeMillis()-refreshed < Math.max(1,plugin.getConfig().getInt("android-cache-seconds",10))*1000L) return;
        final Iterator<?> iterator;
        try {
            // ConcurrentHashMap iterator: no database queries, chunk loads or private-data writes.
            iterator=((Map<?,?>)records.get(Slimefun.getDatabaseManager().getBlockDataController())).values().iterator();
        } catch (ReflectiveOperationException | RuntimeException e) { error="Cannot read android registry";plugin.getLogger().warning(error+": "+e);return; }
        running=true;
        List<Entry> next=new ArrayList<>();
        int budget=Math.max(1,Math.min(1000,plugin.getConfig().getInt("android-records-per-tick",100)));
        new BukkitRunnable() {
            @Override public void run() {
                try {
                    int count=0;
                    while(iterator.hasNext() && count++<budget) {
                        Object raw=iterator.next();
                        if (!(raw instanceof SlimefunUniversalBlockData data) || !data.isDataLoaded() || data.isPendingRemove()) continue;
                        if (!(SlimefunItem.getById(data.getSfId()) instanceof ProgrammableAndroid)) continue;
                        Location loc=null;
                        String encoded=data.getData("location");
                        if(encoded!=null) try { loc=LocationUtils.toLocation(encoded); } catch(RuntimeException ignored) {}
                        next.add(new Entry(data.getUUID(),data.getSfId(),Objects.toString(data.getData("owner"),"Unknown"),loc,
                                Objects.toString(data.getData("paused"),"Unknown")));
                    }
                    if(!iterator.hasNext()) {
                        next.sort(Comparator.comparing(Entry::owner).thenComparing(e->e.uuid().toString()));
                        snapshot=List.copyOf(next);refreshed=System.currentTimeMillis();running=false;cancel();
                    }
                } catch (RuntimeException e) {
                    error="Android refresh failed";running=false;plugin.getLogger().warning(error+": "+e);cancel();
                }
            }
        }.runTaskTimer(plugin,1,1);
    }
    SlimefunUniversalBlockData current(Entry e) {
        var data=Slimefun.getDatabaseManager().getBlockDataController().getUniversalBlockDataFromCache(e.uuid());
        return data!=null && !data.isPendingRemove()?data:null;
    }
}
