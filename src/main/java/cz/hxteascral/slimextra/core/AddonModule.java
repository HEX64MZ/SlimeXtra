package cz.hxteascral.slimextra.core;

import cz.hxteascral.slimextra.SlimeXtra;
import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.configuration.file.*;
import org.bukkit.generator.*;
import org.bukkit.plugin.*;
import org.bukkit.plugin.java.JavaPlugin;
import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

/** Isolated feature context within one Bukkit plugin; never loaded as a second plugin. */
public abstract class AddonModule implements Plugin, SlimefunAddon {
    private SlimeXtra host;
    private String id, folder, legacyName;
    private FileConfiguration config;
    private boolean enabled;
    private final Map<String, PluginCommand> commands = new HashMap<>();
    public final void attach(SlimeXtra host, String id, String folder, String legacyName) {
        this.host=host;this.id=id;this.folder=folder;this.legacyName=legacyName;reloadConfig();
    }
    public final String addonId(){return id;}
    public final SlimeXtra host(){return host;}
    public final void start(){enabled=true;onEnable();}
    public final void stop(){
        if(!enabled)return;
        try {onDisable();} finally {
            host.getServer().getPluginManager().callEvent(new org.bukkit.event.server.PluginDisableEvent(this));
            org.bukkit.event.HandlerList.unregisterAll(this);host.getServer().getScheduler().cancelTasks(this);enabled=false;
        }
    }
    @Override public final JavaPlugin getJavaPlugin(){return host;}
    @Override public String getBugTrackerURL(){return null;}
    @Override public final File getDataFolder(){return new File(host.getDataFolder(),"addons/"+folder);}
    public final File dataFile(String path){return host.dataFile(id+"/"+path);}
    @Override public final FileConfiguration getConfig(){if(config==null)reloadConfig();return config;}
    @Override public final void reloadConfig(){
        var loaded=cz.hxteascral.slimextra.presentation.CustomizationTokens.load(new File(getDataFolder(),"config.yml"));
        try(var input=getResource("config.yml")){
            if(input!=null)loaded.setDefaults(cz.hxteascral.slimextra.presentation.CustomizationTokens.load(new InputStreamReader(input,StandardCharsets.UTF_8)));
        }catch(IOException failure){throw new IllegalStateException(failure);}
        config=loaded;
    }
    @Override public final void saveConfig(){try{getDataFolder().mkdirs();cz.hxteascral.slimextra.presentation.CustomizationTokens.save(getConfig(),new File(getDataFolder(),"config.yml"));}catch(IOException failure){throw new IllegalStateException(failure);}}
    @Override public final void saveDefaultConfig(){if(!new File(getDataFolder(),"config.yml").isFile())saveResource("config.yml",false);}
    @Override public final InputStream getResource(String name){return host.getResource("addons/"+folder+"/"+name);}
    @Override public final void saveResource(String name,boolean replace){
        Path target=getDataFolder().toPath().resolve(name).normalize();
        if(!target.startsWith(getDataFolder().toPath().normalize()))throw new IllegalArgumentException("Invalid resource path");
        if(!replace && Files.exists(target))return;
        try(var input=getResource(name)){
            if(input==null)throw new IllegalArgumentException("Missing addon resource: "+folder+"/"+name);
            Files.createDirectories(target.getParent());Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException failure){throw new IllegalStateException(failure);}
    }
    public final PluginCommand getCommand(String name){
        if(name.equals("tt") || name.equals("tinkertools"))return host.getCommand("tt");
        return commands.computeIfAbsent(name,key->{
            try{var constructor=PluginCommand.class.getDeclaredConstructor(String.class,Plugin.class);constructor.setAccessible(true);return constructor.newInstance(key,this);}
            catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot create addon command",error);}
        });
    }
    public final boolean execute(String original,CommandSender sender,String label,String[] args){return getCommand(original).execute(sender,label,args);}
    public final List<String> complete(String original,CommandSender sender,String label,String[] args){return getCommand(original).tabComplete(sender,label,args);}
    @Override public String namespace(){return legacyName.toLowerCase(Locale.ROOT);}
    @Override public final String getName(){return legacyName;}
    @Override public final Logger getLogger(){return host.getLogger();}
    @Override public final Server getServer(){return host.getServer();}
    @Override public final boolean isEnabled(){return enabled && host.isEnabled();}
    @Override public final PluginDescriptionFile getDescription(){return host.getDescription();}
    @Override public final PluginMeta getPluginMeta(){return host.getPluginMeta();}
    @Override public final PluginLoader getPluginLoader(){return host.getPluginLoader();}
    @Override public final boolean isNaggable(){return host.isNaggable();}
    @Override public final void setNaggable(boolean value){host.setNaggable(value);}
    @Override public final LifecycleEventManager<Plugin> getLifecycleManager(){return host.getLifecycleManager();}
    @Override public void onLoad(){}
    @Override public void onEnable(){}
    @Override public void onDisable(){}
    @Override public ChunkGenerator getDefaultWorldGenerator(String world,String id){return null;}
    @Override public BiomeProvider getDefaultBiomeProvider(String world,String id){return null;}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){return false;}
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){return List.of();}
}
