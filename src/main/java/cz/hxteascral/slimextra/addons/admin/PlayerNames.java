package cz.hxteascral.slimextra.addons.admin;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

/** Names are display-only. UUIDs are taken from local server records, never guessed or queried. */
final class PlayerNames {
    private final Map<UUID,String> names = new HashMap<>();
    private final Path file;
    private final Logger logger;
    private boolean dirty;

    PlayerNames(Path file, Logger logger) { this.file=file;this.logger=logger; }

    void load(Path serverCache) {
        String saved=cz.hxteascral.slimextra.SlimeXtra.instance().store().get("admin/player-names");
        if(saved!=null || Files.isRegularFile(file)) {
            YamlConfiguration yaml=new YamlConfiguration();
            try{if(saved!=null)yaml.loadFromString(saved);else yaml.load(file.toFile());}catch(Exception failure){throw new IllegalStateException("Cannot read player names",failure);}
            ConfigurationSection section=yaml.getConfigurationSection("players");
            if(section!=null) for(String key:section.getKeys(false)) {
                try { remember(UUID.fromString(key),section.getString(key)); }
                catch(IllegalArgumentException ignored) {}
            }
        }
        // Do not rewrite an already-loaded cache unless something changes.
        dirty=false;
        if(Files.isRegularFile(serverCache)) {
            try(Reader reader=Files.newBufferedReader(serverCache,StandardCharsets.UTF_8)) {
                for(JsonElement element:JsonParser.parseReader(reader).getAsJsonArray()) {
                    try {
                        var entry=element.getAsJsonObject();
                        remember(UUID.fromString(entry.get("uuid").getAsString()),entry.get("name").getAsString());
                    } catch(RuntimeException ignored) { /* Keep other valid entries. */ }
                }
            } catch(IOException|RuntimeException e) {
                logger.warning("Cannot read local player cache: "+e.getMessage());
            }
        }
    }

    void remember(UUID uuid,String name) {
        if(uuid==null || name==null || name.isBlank()) return;
        if(!name.equals(names.put(uuid,name))) dirty=true;
    }

    String display(String uuid) {
        try { return names.getOrDefault(UUID.fromString(uuid),uuid); }
        catch(IllegalArgumentException e) { return uuid; }
    }

    void save() {
        if(!dirty)return;
        YamlConfiguration yaml=new YamlConfiguration();
        names.forEach((uuid,name)->yaml.set("players."+uuid,name));
        cz.hxteascral.slimextra.SlimeXtra.instance().store().put("admin/player-names",yaml.saveToString());
        dirty=false;
    }
}
