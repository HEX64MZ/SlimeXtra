package cz.hxteascral.slimextra.addons.tinkertools.admin;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.TextFormatting;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MenuMessages {
    private static final YamlConfiguration defaults=bundled();
    private static YamlConfiguration current=defaults;
    private MenuMessages() {}
    private static YamlConfiguration bundled() {
        try (var reader=new InputStreamReader(Objects.requireNonNull(MenuMessages.class.getResourceAsStream("/addons/Tinker Tools/menus/messages.yml")),StandardCharsets.UTF_8)) {
            var config=new YamlConfiguration(); config.load(reader);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(config); return config;
        } catch (Exception error) { throw new IllegalStateException("Cannot read bundled menu messages",error); }
    }
    public static void reload() {
        var plugin=MineTinker.getPlugin();
        File file=new File(plugin.getDataFolder(),"menus/messages.yml");
        try {
            if (!file.exists()) {
                plugin.saveResource("menus/messages.yml",false);
                Map<String,Object> migrated=new HashMap<>();
                for (String language:List.of("en_US","cs_CZ")) {
                    File previous=new File(plugin.getDataFolder(),"lang/"+language+".yml");
                    if (!previous.exists()) continue;
                    var old=new YamlConfiguration(); old.load(previous);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(old);
                    collectLegacy(old,language,migrated);
                }
                if (!migrated.isEmpty()) SettingsFile.save(file,migrated);
            }
            var loaded=new YamlConfiguration(); loaded.load(file);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(loaded);
            current=loaded;
        } catch (Exception error) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,"Cannot load menus/messages.yml; keeping previous messages",error);
        }
    }
    static void collectLegacy(YamlConfiguration old,String language,Map<String,Object> target) {
        var admin=old.getConfigurationSection("Admin");
        if (admin!=null) for (String key:admin.getKeys(true))
            if (admin.isString(key)) target.put(language+"."+key,admin.getString(key));
    }
    static String resolve(YamlConfiguration config,YamlConfiguration fallback,String language,String key) {
        String result=config.getString(language+"."+key);
        if (result==null) result=fallback.getString(language+"."+key);
        if (result==null) result=config.getString("en_US."+key);
        return result!=null?result:fallback.getString("en_US."+key,key);
    }
    static String get(Player player,String key) { return resolve(current,defaults,LanguageManager.getLang(player),key); }
    static Component format(String text) { return NexoSupport.glyphs(TextFormatting.component(text)); }
    static Component itemText(String text) {
        return Component.empty().decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false).append(format(text));
    }
    static void send(Player player,String key) { send(player,key,Map.of()); }
    static void send(Player player,String key,Map<String,String> values) {
        String message=get(player,key);
        for (var value:values.entrySet()) message=message.replace("%"+value.getKey()+"%",value.getValue());
        cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.menumessages-65","{arg_0}",format(message));
    }
}
