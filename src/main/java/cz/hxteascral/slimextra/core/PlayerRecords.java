package cz.hxteascral.slimextra.core;

import cz.hxteascral.slimextra.SlimeXtra;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockPlaceEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import java.util.*;

/** Persistent identity and owned-addon block snapshots; live Slimefun records remain authoritative for cargo. */
public final class PlayerRecords implements Listener,AutoCloseable {
    private record Pos(UUID world,int x,int y,int z){String key(){return "blocks/"+world+"/"+x+"_"+y+"_"+z;}}
    private record ChunkPos(UUID world,int x,int z){}
    private final ArrayDeque<ChunkPos> chunks=new ArrayDeque<>();
    private final Set<ChunkPos> chunkIndex=new HashSet<>();
    private void queue(Chunk chunk){var key=new ChunkPos(chunk.getWorld().getUID(),chunk.getX(),chunk.getZ());if(chunkIndex.add(key))chunks.add(key);}
    private record State(String id,Map<String,String> data,List<ItemStack> items){}
    private final SlimeXtra plugin;
    private final LinkedHashSet<Pos> known=new LinkedHashSet<>();
    private final Map<Pos,State> last=new HashMap<>();
    private final Map<Pos,UUID> placedOwners=new HashMap<>();
    private Iterator<Pos> cursor=Collections.emptyIterator();
    public PlayerRecords(SlimeXtra plugin){this.plugin=plugin;}
    public void start(){
        for(Player player:Bukkit.getOnlinePlayers())remember(player);
        for(String key:plugin.store().keys())if(key.startsWith("blocks/"))try{
            String[] parts=key.split("/");String[] xyz=parts[2].split("_");known.add(new Pos(UUID.fromString(parts[1]),Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2])));
        }catch(RuntimeException ignored){}
        // Existing legacy blocks are indexed only from already cached Slimefun chunks.
        Bukkit.getWorlds().forEach(w->{for(Chunk chunk:w.getLoadedChunks())queue(chunk);});
        long interval=Math.clamp(plugin.getConfig().getLong("storage.block-snapshot-interval-ticks",40),10,1200);
        Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20,interval);
    }
    public void remember(Player player){
        YamlConfiguration yaml=new YamlConfiguration();yaml.set("uuid",player.getUniqueId().toString());yaml.set("name",player.getName());yaml.set("last-seen",System.currentTimeMillis());
        var l=player.getLocation();yaml.set("world-uuid",l.getWorld().getUID().toString());yaml.set("world",l.getWorld().getName());yaml.set("x",l.getX());yaml.set("y",l.getY());yaml.set("z",l.getZ());plugin.store().put("players/"+player.getUniqueId(),yaml.saveToString());
    }
    private void discover(Chunk chunk){
        var cached=Slimefun.getDatabaseManager().getBlockDataController().getChunkDataFromCache(chunk);if(cached==null || !cached.isDataLoaded())return;
        boolean added=false;for(var data:cached.getAllBlockData()){
            SlimefunItem item=SlimefunItem.getById(data.getSfId());if(item!=null && item.getAddon() instanceof AddonModule){var l=data.getLocation();added|=known.add(new Pos(l.getWorld().getUID(),l.getBlockX(),l.getBlockY(),l.getBlockZ()));}
        }if(added)cursor=Collections.emptyIterator();
    }
    private void tick(){
        int discovery=Math.min(chunks.size(),4);while(discovery-->0){
            ChunkPos key=chunks.removeFirst();World world=Bukkit.getWorld(key.world());
            if(world==null || !world.isChunkLoaded(key.x(),key.z())){chunkIndex.remove(key);continue;}
            discover(world.getChunkAt(key.x(),key.z()));chunks.addLast(key);
        }
        int budget=Math.clamp(plugin.getConfig().getInt("storage.block-snapshots-per-tick",32),1,512);
        if(!cursor.hasNext())cursor=new ArrayList<>(known).iterator();
        while(budget-->0 && cursor.hasNext()){
            Pos pos=cursor.next();World world=Bukkit.getWorld(pos.world());if(world!=null && world.isChunkLoaded(pos.x()>>4,pos.z()>>4))capture(world.getBlockAt(pos.x(),pos.y(),pos.z()));
        }
    }
    public void capture(Block block){
        var data=Slimefun.getDatabaseManager().getBlockDataController().getBlockDataFromCache(block.getLocation());
        Pos pos=new Pos(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ());
        var chunk=Slimefun.getDatabaseManager().getBlockDataController().getChunkDataFromCache(block.getChunk());
        if(chunk==null || !chunk.isDataLoaded())return;
        if(data==null || data.isPendingRemove()){forget(pos);return;}
        if(!data.isDataLoaded())return;
        SlimefunItem item=SlimefunItem.getById(data.getSfId());if(item==null)return; // A disabled addon must retain its last snapshot.
        if(!(item.getAddon() instanceof AddonModule addon)){forget(pos);return;}
        known.add(pos);UUID owner=placedOwners.remove(pos);if(owner!=null && data.getData("slimextra-owner")==null)data.setData("slimextra-owner",owner.toString());
        ItemStack[] contents=data.getMenuContents();Map<String,String> metadata=Map.copyOf(data.getAllData());State previous=last.get(pos);
        List<ItemStack> live=contents==null?List.of():Arrays.asList(contents);
        if(previous!=null && previous.id().equals(data.getSfId()) && previous.data().equals(metadata) && previous.items().equals(live))return;
        List<ItemStack> copies=new ArrayList<>();for(ItemStack stack:live)copies.add(stack==null?null:stack.clone());
        State state=new State(data.getSfId(),metadata,Collections.unmodifiableList(copies));
        YamlConfiguration yaml=new YamlConfiguration();yaml.set("addon",addon.addonId());yaml.set("slimefun-id",data.getSfId());yaml.set("world-uuid",pos.world().toString());yaml.set("world",block.getWorld().getName());yaml.set("x",pos.x());yaml.set("y",pos.y());yaml.set("z",pos.z());String ownerUuid=data.getData("owner");if(ownerUuid==null)ownerUuid=data.getData("slimextra-owner");yaml.set("owner-uuid",ownerUuid);if(ownerUuid!=null){String identity=plugin.store().get("players/"+ownerUuid);if(identity!=null)try{var profile=new YamlConfiguration();profile.loadFromString(identity);yaml.set("owner-name",profile.getString("name"));}catch(Exception ignored){}}yaml.set("snapshot-only",true);yaml.set("updated-at",System.currentTimeMillis());
        for(var entry:state.data().entrySet())yaml.set("metadata."+entry.getKey(),entry.getValue());
        for(int slot=0;slot<copies.size();slot++)if(copies.get(slot)!=null&&!copies.get(slot).isEmpty()){
            ItemStack stack=copies.get(slot);yaml.set("inventory."+slot+".material",stack.getType().name());yaml.set("inventory."+slot+".amount",stack.getAmount());yaml.set("inventory."+slot+".minecraft-item-bytes",Base64.getEncoder().encodeToString(stack.serializeAsBytes()));
        }plugin.store().put(pos.key(),yaml.saveToString());last.put(pos,state);
    }
    @EventHandler public void join(PlayerJoinEvent event){remember(event.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent event){remember(event.getPlayer());}
    private void forget(Pos pos){if(known.remove(pos)){last.remove(pos);placedOwners.remove(pos);plugin.store().delete(pos.key());cursor=Collections.emptyIterator();}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void placed(SlimefunBlockPlaceEvent event){
        if(!(event.getSlimefunItem().getAddon() instanceof AddonModule))return;
        Block b=event.getBlockPlaced();Pos pos=new Pos(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());known.add(pos);placedOwners.put(pos,event.getPlayer().getUniqueId());remember(event.getPlayer());cursor=Collections.emptyIterator();Bukkit.getScheduler().runTask(plugin,()->capture(b));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void broken(BlockBreakEvent event){
        Block block=event.getBlock();Pos pos=new Pos(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ());if(!known.remove(pos))return;last.remove(pos);plugin.store().delete(pos.key());cursor=Collections.emptyIterator();
    }
    @EventHandler public void closeInventory(InventoryCloseEvent event){if(event.getInventory().getHolder(false) instanceof BlockMenu menu)capture(menu.getBlock());}
    @EventHandler public void chunk(ChunkLoadEvent event){queue(event.getChunk());}
    @Override public void close(){for(Player player:Bukkit.getOnlinePlayers())remember(player);for(Pos p:new ArrayList<>(known)){World w=Bukkit.getWorld(p.world());if(w!=null && w.isChunkLoaded(p.x()>>4,p.z()>>4))capture(w.getBlockAt(p.x(),p.y(),p.z()));}last.clear();known.clear();chunks.clear();chunkIndex.clear();placedOwners.clear();}
}
