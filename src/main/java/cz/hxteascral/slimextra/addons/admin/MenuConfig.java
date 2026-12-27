package cz.hxteascral.slimextra.addons.admin;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.io.File;
import java.util.*;
import java.util.regex.*;

/** Validated YAML layout snapshot. Reload builds a new instance before replacing the old one. */
final class MenuConfig {
    private static final Pattern TOKEN=Pattern.compile("%([a-zA-Z0-9_]+)%");
    private static final Pattern HEX=Pattern.compile("&#([0-9a-fA-F]{6})");
    final YamlConfiguration yaml;
    MenuConfig(File file) throws Exception {
        yaml=new YamlConfiguration();yaml.load(file);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(yaml);
        validate();
    }
    ConfigurationSection menu(String id){return yaml.getConfigurationSection("menus."+id);}
    int size(String id){return menu(id).getInt("rows",6)*9;}
    List<Integer> content(String id){return menu(id).getIntegerList("content-slots");}
    private void validate(){
        ConfigurationSection menus=yaml.getConfigurationSection("menus");
        if(menus==null)throw new IllegalArgumentException("menus section is missing");
        for(String required:List.of("main","timings","androids","android-details","players","items","confirm"))
            if(menu(required)==null)throw new IllegalArgumentException("Required menu missing: "+required);
        for(String id:menus.getKeys(false)){
            ConfigurationSection m=menu(id);if(m==null)throw new IllegalArgumentException("Invalid menu: "+id);
            int rows=m.getInt("rows",6);if(rows<1||rows>6)throw new IllegalArgumentException(id+": rows must be 1..6");
            Set<Integer> used=new HashSet<>();
            ConfigurationSection buttons=m.getConfigurationSection("buttons");
            if(buttons!=null)for(String key:buttons.getKeys(false)){
                ConfigurationSection b=buttons.getConfigurationSection(key);if(b==null)throw new IllegalArgumentException(id+"."+key+": expected button section");
                int slot=b.getInt("slot",-1);
                if(slot<0||slot>=rows*9||!used.add(slot))throw new IllegalArgumentException(id+"."+key+": invalid or duplicate slot "+slot);
                validateIcon(b,id+"."+key);
                if(b.contains("actions")&&!b.isList("actions"))throw new IllegalArgumentException(id+"."+key+": actions must be a YAML list");
                String action=b.getString("action","none");
                if(!action.startsWith("open:") && !Set.of("none","main","back","timings","androids","players","items","admin-mode","close","guide-settings","overview","info","highest","average","lowest","previous","next","page","search","refresh","teleport","confirm","cancel").contains(action))
                    throw new IllegalArgumentException(id+"."+key+": unknown action "+action);
                if(action.startsWith("open:") && menu(action.substring(5))==null)throw new IllegalArgumentException(id+"."+key+": missing target menu");
                for(String a:b.getStringList("actions")){
                    if(!(a.startsWith("[player] ")||a.startsWith("[console] ")||a.startsWith("[message] ")||a.startsWith("[open] ")||a.equals("[close]")))
                        throw new IllegalArgumentException(id+"."+key+": unsupported action "+a);
                    if(a.contains("\n")||a.contains("\r"))throw new IllegalArgumentException("Multiline actions are not allowed");
                    if(a.startsWith("[open] ")&&menu(a.substring(7).strip())==null)throw new IllegalArgumentException("Missing custom menu: "+a);
                }
            }
            Set<Integer> contentSlots=new HashSet<>();
            for(int slot:content(id))if(slot<0||slot>=rows*9||used.contains(slot)||!contentSlots.add(slot))
                throw new IllegalArgumentException(id+": invalid, repeated or reserved content slot "+slot);
            if(List.of("androids","players","items").contains(id)&&contentSlots.isEmpty())throw new IllegalArgumentException(id+": content-slots cannot be empty");
            validateIcon(m.getConfigurationSection("entry"),id+".entry");
            validateIcon(m.getConfigurationSection("background"),id+".background");
        }
        validateIcon(yaml.getConfigurationSection("guide-button"),"guide-button");
    }
    private void validateIcon(ConfigurationSection section,String path){
        if(section==null)return;
        ConfigurationSection states=section.getConfigurationSection("states");
        if(section.contains("states")&&states==null)throw new IllegalArgumentException(path+": states must be a section");
        if(states!=null)for(String state:states.getKeys(false)){
            if(!Set.of("enabled","disabled").contains(state)||!states.isConfigurationSection(state))throw new IllegalArgumentException(path+": invalid state "+state);
            validateIcon(states.getConfigurationSection(state),path+".states."+state);
        }
        if(section.contains("lore")&&!section.isList("lore"))throw new IllegalArgumentException(path+": lore must be a YAML list");
        // Invalid item IDs render as barriers; they must not disable the admin module.
    }
    private static final Pattern RANK_TOKEN=Pattern.compile("%sfadmin_timings_(?:cost|name|id|count|total_ms|average_ms|value_ms)_(?:highest|average|lowest)_([0-9]+)%");
    static List<String> activeLines(String text,Map<String,String> values){
        text=cz.hxteascral.slimextra.presentation.CustomizationTokens.legacy(text);
        String configured=values.get("sfadmin_timings_ranks");
        if(configured==null)return List.of(text);
        int limit=Integer.parseInt(configured);
        List<String> lines=new ArrayList<>();
        for(String line:text.replace("\\n","\n").split("\n",-1)){
            var ranks=RANK_TOKEN.matcher(line);boolean disabled=false;
            while(ranks.find())if(new java.math.BigInteger(ranks.group(1)).compareTo(java.math.BigInteger.valueOf(limit))>0){disabled=true;break;}
            if(!disabled)lines.add(line);
        }
        return lines;
    }
    static List<String> renderLines(String text,Map<String,String> values){
        List<String> lines=activeLines(text,values);
        return lines.isEmpty()?List.of():textLines(replace(String.join("\n",lines),values));
    }
    static String replace(String text,Map<String,String> values){
        text=cz.hxteascral.slimextra.presentation.CustomizationTokens.legacy(text);
        text=String.join("\n",activeLines(text,values));
        Matcher matcher=TOKEN.matcher(text);StringBuffer result=new StringBuffer();
        while(matcher.find())matcher.appendReplacement(result,Matcher.quoteReplacement(values.getOrDefault(matcher.group(1),matcher.group())));
        matcher.appendTail(result);return result.toString();
    }
    static String color(String text){
        Matcher matcher=HEX.matcher(text);StringBuffer result=new StringBuffer();
        while(matcher.find()){
            StringBuilder rgb=new StringBuilder("§x");for(char c:matcher.group(1).toCharArray())rgb.append('§').append(c);
            matcher.appendReplacement(result,Matcher.quoteReplacement(rgb.toString()));
        }
        matcher.appendTail(result);return ChatColor.translateAlternateColorCodes('&',result.toString());
    }
    static List<String> textLines(String text){
        String colored=color(text.replace("\\n","\n").replace("\r\n","\n").replace('\r','\n'));
        List<String> lines=new ArrayList<>();String carry="";
        for(String line:colored.split("\n",-1)){
            String rendered=carry+line;lines.add(rendered);
            carry=ChatColor.getLastColors(rendered);
        }
        return lines;
    }
    static ItemStack decorate(ItemStack original,ConfigurationSection config,Map<String,String> context){
        if(config!=null){
            ConfigurationSection state=config.getConfigurationSection("states."+context.getOrDefault("state","").toLowerCase(Locale.ROOT));
            if(state!=null){
                YamlConfiguration merged=new YamlConfiguration();
                for(String key:config.getKeys(false))if(!key.equals("states"))merged.set(key,config.get(key));
                for(String key:List.of("material","name","lore","amount","custom-model-data","glow","nexo-item","nexo","item-model","model-data"))if(state.contains(key))merged.set(key,state.get(key));
                config=merged;
            }
        }
        ItemStack item=original.clone();if(config==null)return item;
        ItemMeta originalMeta=original.getItemMeta();
        item=cz.hxteascral.slimextra.presentation.Presentation.customBase(config,item);
        ItemMeta meta=item.getItemMeta();if(meta==null)return item;
        Map<String,String> values=new HashMap<>(context);
        values.put("default_name",originalMeta!=null&&originalMeta.hasDisplayName()?originalMeta.getDisplayName():original.getType().name());
        List<String> defaultLore=originalMeta!=null&&originalMeta.hasLore()?Objects.requireNonNull(originalMeta.getLore()):List.of();
        if(config.contains("name"))meta.displayName(cz.hxteascral.slimextra.presentation.Presentation.component(replace(config.getString("name",""),values)));
        if(config.contains("lore")){
            List<String> lore=new ArrayList<>();
            for(String line:config.getStringList("lore")){
                if(line.equals("%default_lore%"))for(String originalLine:defaultLore)lore.addAll(textLines(originalLine));
                else lore.addAll(renderLines(line,values));
            }
            meta.lore(lore.stream().map(cz.hxteascral.slimextra.presentation.Presentation::component).toList());
        }
        if(config.contains("glow"))meta.setEnchantmentGlintOverride(config.getBoolean("glow"));
        item.setItemMeta(meta);item.setAmount(Math.max(1,Math.min(64,config.getInt("amount",original.getAmount()))));return item;
    }
}
