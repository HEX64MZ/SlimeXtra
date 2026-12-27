package cz.hxteascral.slimextra.addons.tinkertools.admin;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

final class MenuLayout {
    private final YamlConfiguration config;
    final int size;
    final List<Integer> entries;
    final Map<String,Integer> buttons = new LinkedHashMap<>();
    private static final Pattern LANGUAGE = Pattern.compile("\\{(lang|msg):([^}]+)}");

    MenuLayout(YamlConfiguration config, boolean main, boolean modifiers) {
        this(config,main,modifiers,Material::isItem);
    }
    MenuLayout(YamlConfiguration config,boolean main,boolean modifiers,java.util.function.Predicate<Material> isItem) {
        this.config=config;
        size=config.getInt("size",main?36:54);
        if (size<9 || size>54 || size%9!=0) throw new IllegalArgumentException("size must be a multiple of 9 between 9 and 54");
        var occupied=new HashSet<Integer>();
        entries=List.copyOf(config.getIntegerList("entry-slots"));
        if (!main && entries.isEmpty()) throw new IllegalArgumentException("entry-slots must not be empty");
        for (int slot:entries) reserve(occupied,slot);
        Set<String> allowed=main ? Set.of("kill","mine","modifiers","reload") : modifiers
            ? Set.of("reset","previous","back","next","save")
            : Set.of("remove","add","reset","previous","back","next","save");
        var controls=config.getConfigurationSection("buttons");
        if (controls!=null) for (String key:controls.getKeys(false)) {
            if (!allowed.contains(key)) throw new IllegalArgumentException("Unknown button: "+key);
            if (!controls.getBoolean(key+".enabled",true)) continue;
            int slot=controls.getInt(key+".slot",-1);
            reserve(occupied,slot); buttons.put(key,slot);
            validateItem(controls.getConfigurationSection(key),isItem);
        }
        validateItem(config.getConfigurationSection("background"),isItem);
        if (!main) validateItem(config.getConfigurationSection("entry"),isItem);
        var decorations=config.getConfigurationSection("decorations");
        if (decorations!=null) for (String key:decorations.getKeys(false)) {
            validateItem(decorations.getConfigurationSection(key),isItem);
            for (int slot:decorations.getIntegerList(key+".slots")) reserve(occupied,slot);
        }
    }
    private void reserve(Set<Integer> used,int slot) {
        if (slot<0 || slot>=size || !used.add(slot)) throw new IllegalArgumentException("Overlapping or invalid slot: "+slot);
    }
    private static void validateItem(ConfigurationSection item,java.util.function.Predicate<Material> isItem) {
        if (item==null) throw new IllegalArgumentException("Missing item definition");
        String material=item.getString("material","PAPER");
        if (material.equals("%icon%") || material.startsWith("nexo:") || item.contains("nexo-item") || item.contains("nexo")) return;
        Material type=Material.matchMaterial(material);
        if (type==null || !isItem.test(type) || type==Material.AIR || type==Material.CAVE_AIR || type==Material.VOID_AIR) throw new IllegalArgumentException("Invalid material: "+material);
    }
    static MenuLayout load(String file,boolean main,boolean modifiers) throws Exception {
        var plugin=MineTinker.getPlugin();
        File target=new File(plugin.getDataFolder(),"menus/"+file);
        if (!target.exists()) plugin.saveResource("menus/"+file,false);
        var yaml=new YamlConfiguration(); yaml.load(target);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(yaml);
        if (modifiers && migrateModifierLore(yaml)) SettingsFile.save(target,Map.of("entry.lore",yaml.getStringList("entry.lore")));
        return new MenuLayout(yaml,main,modifiers);
    }
    static boolean migrateModifierLore(YamlConfiguration config) {
        var lore=config.getStringList("entry.lore");
        if (!lore.equals(List.of("{msg:Usage.ModifierLeft}","{msg:Usage.ModifierRight}"))
            && !lore.equals(List.of("{lang:Admin.Usage.ModifierLeft}","{lang:Admin.Usage.ModifierRight}"))) return false;
        var updated=new ArrayList<String>();
        updated.add("&7%description%"); updated.addAll(lore);
        config.set("entry.lore",updated);
        return true;
    }
    String title(Player player,Map<String,String> values) { return text(config.getString("title","TinkerTools"),player,values); }
    double initialXp() { return config.getDouble("entry.default-value",0); }
    String action(int slot) {
        return buttons.entrySet().stream().filter(e->e.getValue()==slot).map(Map.Entry::getKey).findFirst().orElse("");
    }
    void background(org.bukkit.inventory.Inventory inventory,Player player,Map<String,String> values) {
        for (int slot=0;slot<size;slot++) inventory.setItem(slot,item("background",player,values));
        var decorations=config.getConfigurationSection("decorations");
        if (decorations!=null) for (String key:decorations.getKeys(false))
            for (int slot:decorations.getIntegerList(key+".slots")) inventory.setItem(slot,item("decorations."+key,player,values));
    }
    ItemStack item(String path,Player player,Map<String,String> values) {
        var section=Objects.requireNonNull(config.getConfigurationSection(path));
        String icon=section.getString("material","PAPER").replace("%icon%",values.getOrDefault("icon","PAPER"));
        Material material=Material.matchMaterial(icon);
        ItemStack stack=cz.hxteascral.slimextra.presentation.Presentation.customBase(section,new ItemStack(material!=null && material.isItem() && !material.isAir()?material:Material.PAPER));
        String nexo=section.getString("nexo-item","");
        if (!nexo.isBlank()) {
            try { stack=NexoSupport.item(nexo); }
            catch (IllegalArgumentException unavailable) { /* Keep the configured vanilla fallback. */ }
        }
        var meta=stack.getItemMeta();
        meta.displayName(MenuMessages.itemText(text(section.getString("name",""),player,values)));
        meta.lore(section.getStringList("lore").stream().map(line->MenuMessages.itemText(text(line,player,values))).toList());
        stack.setItemMeta(meta);
        return stack;
    }
    static String text(String template,Player player,Map<String,String> values) {
        return expand(template,key->MenuMessages.get(player,key),key->LanguageManager.getString(key,player),values);
    }
    static String expand(String template,java.util.function.Function<String,String> messages,
                         java.util.function.Function<String,String> languages,Map<String,String> values) {
        String translated=LANGUAGE.matcher(template).replaceAll(match->{
            String key=match.group(2);
            String value=match.group(1).equals("msg") ? messages.apply(key)
                : key.startsWith("Admin.") ? messages.apply(key.substring(6)) : languages.apply(key);
            return java.util.regex.Matcher.quoteReplacement(value);
        });
        for (var value:values.entrySet()) translated=translated.replace("%"+value.getKey()+"%",value.getValue());
        return translated;
    }
}
