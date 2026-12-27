package cz.hxteascral.slimextra.presentation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.bukkit.configuration.file.YamlConfiguration;

/** Moves saved messages to the current look once, leaving every line that was edited as it is. */
public final class MessageStyle {
    private static final int VERSION=2;
    private static final String OLD="message-defaults/v1/";
    static final List<String> MESSAGES=List.of("messages.yml","addons/Admin Tools/messages.yml","addons/Head Limiter/messages.yml",
        "addons/Hologram displays/messages.yml","addons/Storage/messages.yml","addons/Tinker Tools/messages.yml","addons/Slimefun Audit/messages.yml");
    /** Configs that also hold messages; only their messages section is touched. */
    static final List<String> CONFIGS=List.of("addons/Head Limiter/config.yml","addons/utools/config.yml");
    private MessageStyle(){}

    public static void upgrade(Path folder,File marker,Function<String,InputStream> resources)throws Exception{
        if(YamlConfiguration.loadConfiguration(marker).getInt("version",1)>=VERSION)return;
        for(String path:MESSAGES)upgrade(folder,path,resources,true);
        for(String path:CONFIGS)upgrade(folder,path,resources,false);
        var done=new YamlConfiguration();done.set("version",VERSION);done.save(marker);
    }
    private static void upgrade(Path folder,String path,Function<String,InputStream> resources,boolean whole)throws Exception{
        Path file=folder.resolve(path);if(!Files.isRegularFile(file))return;
        var saved=new YamlConfiguration();saved.load(file.toFile());
        if(!merge(saved,read(resources,OLD+path),read(resources,path),whole))return;
        Path backup=folder.resolve("backups/messages-before-style-"+VERSION).resolve(path);
        if(!Files.exists(backup)){Files.createDirectories(backup.getParent());Files.copy(file,backup);}
        CustomizationTokens.save(saved,file.toFile());
    }
    private static YamlConfiguration read(Function<String,InputStream> resources,String path)throws Exception{
        var yaml=new YamlConfiguration();
        try(var reader=new InputStreamReader(Objects.requireNonNull(resources.apply(path),path),StandardCharsets.UTF_8)){yaml.load(reader);}
        return yaml;
    }
    static boolean merge(YamlConfiguration saved,YamlConfiguration previous,YamlConfiguration next,boolean whole){
        boolean changed=false;
        for(String key:previous.getKeys(true)){
            if(previous.isConfigurationSection(key) || !whole && !key.startsWith("messages."))continue;
            Object old=previous.get(key),current=next.get(key);
            if(!Objects.equals(saved.get(key),old) || Objects.equals(old,current))continue;
            saved.set(key,current);changed=true;
        }
        if(whole)for(String key:next.getKeys(true))if(!next.isConfigurationSection(key) && !saved.contains(key)){saved.set(key,next.get(key));changed=true;}
        return changed;
    }
}
