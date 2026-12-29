package cz.hxteascral.slimextra.presentation;

import cz.hxteascral.slimextra.SlimeXtra;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

/** One formatting and custom-item implementation shared by all five named addons. */
public final class Presentation {
    private static final MiniMessage MM=MiniMessage.miniMessage();
    private static final Pattern GLYPH=Pattern.compile("<glyph:([a-zA-Z0-9_./-]+)>|%nexo_([a-zA-Z0-9_./-]+)%");
    private final SlimeXtra plugin;
    private final Map<String,YamlConfiguration> messages=new HashMap<>();
    private final Map<String,YamlConfiguration> menus=new HashMap<>();
    private final Set<String> iconWarnings = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private int revision;
    public int revision(){return revision;}
    private static final Map<Character,String> CODES=Map.ofEntries(Map.entry('0',"black"),Map.entry('1',"dark_blue"),Map.entry('2',"dark_green"),Map.entry('3',"dark_aqua"),Map.entry('4',"dark_red"),Map.entry('5',"dark_purple"),Map.entry('6',"gold"),Map.entry('7',"gray"),Map.entry('8',"dark_gray"),Map.entry('9',"blue"),Map.entry('a',"green"),Map.entry('b',"aqua"),Map.entry('c',"red"),Map.entry('d',"light_purple"),Map.entry('e',"yellow"),Map.entry('f',"white"),Map.entry('k',"obfuscated"),Map.entry('l',"bold"),Map.entry('m',"strikethrough"),Map.entry('n',"underlined"),Map.entry('o',"italic"),Map.entry('r',"reset"));
    public Presentation(SlimeXtra plugin){this.plugin=plugin;}
    public void load(){
        iconWarnings.clear();
        revision++;messages.clear();menus.clear();var core=messages("messages.yml");if(OLD_HEADER.equals(core.getString("chat.header")))core.set("chat.header",HEADER);messages.put("core",core);for(var addon:SlimeXtra.ADDONS){File folder=new File(plugin.getDataFolder(),"addons/"+addon.folder());messages.put(addon.id(),messages("addons/"+addon.folder()+"/messages.yml"));menus.put(addon.id(),cz.hxteascral.slimextra.presentation.CustomizationTokens.load(new File(folder,"appearance.yml")));}
    }
    /** Saved messages; lines missing from the file fall back to the bundled ones. */
    private YamlConfiguration messages(String path){
        var saved=CustomizationTokens.load(new File(plugin.getDataFolder(),path));
        try(var input=plugin.getResource(path)){
            if(input!=null)saved.setDefaults(CustomizationTokens.load(new java.io.InputStreamReader(input,java.nio.charset.StandardCharsets.UTF_8)));
        }catch(java.io.IOException failure){plugin.getLogger().log(java.util.logging.Level.WARNING,"Could not read bundled "+path,failure);}
        return saved;
    }
    public ConfigurationSection menu(String addon,String path){var yaml=menus.get(addon);return yaml==null?null:yaml.getConfigurationSection(path);}
    public static String mini(String input){
        if(input==null)return "";String text=input.replace('§','&');StringBuilder result=new StringBuilder();
        for(int i=0;i<text.length();i++){
            if(text.charAt(i)=='&' && i+1<text.length()){
                char code=Character.toLowerCase(text.charAt(i+1));
                if(code=='#' && i+7<text.length() && text.substring(i+2,i+8).matches("[A-Fa-f0-9]{6}")){result.append("<reset><!italic><#").append(text,i+2,i+8).append('>');i+=7;continue;}
                if(code=='x' && i+13<text.length()){
                    String hex=text.substring(i+2,i+14);if(hex.matches("(?:&[A-Fa-f0-9]){6}")){result.append("<reset><!italic><#").append(hex.replace("&","")).append('>');i+=13;continue;}
                }
                String name=CODES.get(code);if(name!=null){if("0123456789abcdefr".indexOf(code)>=0)result.append("<reset><!italic>");if(code!='r')result.append('<').append(name).append('>');i++;continue;}
            }result.append(text.charAt(i));
        }return result.toString();
    }
    public static Component component(String text){
        Component result;try{result=MM.deserialize(mini(text));}catch(RuntimeException invalid){result=LegacyComponentSerializer.legacySection().deserialize(ChatColor.translateAlternateColorCodes('&',Objects.toString(text,"")));}
        return glyphs(result.decorationIfAbsent(net.kyori.adventure.text.format.TextDecoration.ITALIC,net.kyori.adventure.text.format.TextDecoration.State.FALSE));
    }
    public static Component glyphs(Component text){
        if(Bukkit.getServer()==null || !Bukkit.getPluginManager().isPluginEnabled("Nexo"))return text;
        return text.replaceText(net.kyori.adventure.text.TextReplacementConfig.builder().match(GLYPH).replacement((match,builder)->{
            String name=match.group(1)!=null?match.group(1):match.group(2);
            try{ClassLoader loader=Objects.requireNonNull(Bukkit.getPluginManager().getPlugin("Nexo")).getClass().getClassLoader();Object manager=Class.forName("com.nexomc.nexo.NexoPlugin",true,loader).getMethod("fontManager").invoke(null);Object glyph=manager.getClass().getMethod("glyphFromID",String.class).invoke(manager,name);if(glyph!=null)return (Component)glyph.getClass().getMethod("glyphComponent").invoke(glyph);}catch(ReflectiveOperationException|LinkageError ignored){}
            return Component.text(match.group());
        }).build());
    }
    public static void send(CommandSender receiver,String text){receiver.sendMessage(component(text));}
    public static void send(CommandSender receiver,Component text){receiver.sendMessage(glyphs(text));}
    public static void send(CommandSender receiver,String[] text){for(String line:text)send(receiver,line);}
    private static String template(String addon,String key,String fallback) {
        var instance=SlimeXtra.instance();
        if(instance!=null && instance.presentation()!=null){var yaml=instance.presentation().messages.get(addon);if(yaml!=null){String text=yaml.getString(key);if(text!=null)return text.replace("{prefix}",prefix(instance.presentation(),addon));}}
        return fallback.replace("{prefix}",PREFIX);
    }
    private static final String HEADER="\n&#4fc3f7&lHxSlimeXtra &r&#aebaca› &#ffffff&l{arg_0} &r&#c0cad8{arg_1}";
    /** The header saved by versions before the rename. */
    private static final String OLD_HEADER=HEADER.replace("HxSlimeXtra","SlimeXtra");
    private static final String PREFIX="&#4fc3f7SlimeXtra &#aebaca› &#d0d8e3";
    /** An addon may define its own prefix; otherwise the one in the main messages.yml is used. */
    private static String prefix(Presentation presentation,String addon){
        var own=presentation.messages.get(addon);
        if(own!=null && own.isString("prefix"))return own.getString("prefix");
        return presentation.messages.get("core").getString("prefix",PREFIX);
    }
    /** Title line above a longer command reply. */
    public static void header(CommandSender receiver,String title,String detail){
        chat(receiver,"core","chat.header",HEADER,Component.text(title),Component.text(detail));
    }
    /** One help line. Clicking puts the command, up to its first argument, into the chat box. */
    public static void command(CommandSender receiver,String usage,String description){
        var line=message("core","chat.help-line","&#9be7ff› &#ffffff{arg_0} &#aebaca· &#c0cad8{arg_1}",Component.text(usage),Component.text(description));
        if(line==null)return;
        var hover=message("core","chat.help-hover","&#d0d8e3Click to prepare this command");
        if(hover!=null)line=line.hoverEvent(hover);
        receiver.sendMessage(line.clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand(usage.replaceAll("[<\\[{].*",""))));
    }
    public static String resolve(String addon,String key,String fallback,Object...arguments) {
        String text=template(addon,key,fallback);
        for(int i=0;i<arguments.length;i++)text=text.replace("{arg_"+i+"}",String.valueOf(arguments[i]));return text;
    }
    public static void chat(CommandSender receiver,String addon,String key,String fallback,Object...arguments){
        Component text=message(addon,key,fallback,arguments);if(text!=null)receiver.sendMessage(text);
    }
    /** The configured chat line, or null if it was left empty to disable it. */
    public static Component message(String addon,String key,String fallback,Object...arguments){
        String text=template(addon,key,fallback);if(text.isEmpty())return null;
        var tags=net.kyori.adventure.text.minimessage.tag.resolver.TagResolver.builder();
        for(int i=0;i<arguments.length;i++){
            Object value=arguments[i];
            if(value instanceof Component part){
                text=text.replace("{arg_"+i+"}","<arg_"+i+">");
                tags.resolver(net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.component("arg_"+i,part));
            }else text=text.replace("{arg_"+i+"}",String.valueOf(value));
        }
        return glyphs(MM.deserialize(mini(text),tags.build()));
    }
    public static ItemStack customBase(ConfigurationSection config,ItemStack fallback){
        ItemStack item=fallback.clone();if(config==null)return item;
        String material = config.getString("material", "").strip();
        String nexo = nexoIconId(config);
        if (!nexo.isBlank()) {
            try {
                var plugin = Bukkit.getPluginManager().getPlugin("Nexo");
                if (plugin == null || !plugin.isEnabled()) {
                    return invalidIcon(config, fallback, nexo, "Nexo is unavailable");
                }
                Class<?> api = Class.forName("com.nexomc.nexo.api.NexoItems", true, plugin.getClass().getClassLoader());
                var builderType = Class.forName("com.nexomc.nexo.items.ItemBuilder", false, plugin.getClass().getClassLoader());
                var lookup = java.lang.invoke.MethodHandles.publicLookup();
                Object builder = lookup.findStatic(api, "itemFromId",
                        java.lang.invoke.MethodType.methodType(builderType, String.class)).invoke(nexo);
                if (builder == null) {
                    return invalidIcon(config, fallback, nexo, "Nexo has no loaded item with this ID");
                }
                Object resolved = lookup.findVirtual(builderType, "build",
                        java.lang.invoke.MethodType.methodType(ItemStack.class)).invoke(builder);
                if (!(resolved instanceof ItemStack stack) || stack.isEmpty()) {
                    return invalidIcon(config, fallback, nexo, "Nexo returned an empty item");
                }
                item = stack.clone();
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                return invalidIcon(config, fallback, nexo, failure.toString());
            }
        }else if(material.startsWith("nexo:"))return missingIcon(config,fallback);
        else if(!material.isBlank() && !material.equalsIgnoreCase("DEFAULT")){
            Material type=Material.matchMaterial(material);
            if(type==null || !type.isItem() || type.isAir())return missingIcon(config,fallback);
            item=new ItemStack(type);
        }
        item.setAmount(Math.clamp(config.getInt("amount",fallback.getAmount()),1,item.getMaxStackSize()));
        return models(config,item);
    }
    public static String nexoIconId(ConfigurationSection config) {
        String material = config.getString("material", "").strip();
        if (material.startsWith("nexo:")) return material.substring(5).strip();
        return config.getString("nexo-item", config.getString("nexo", "")).strip();
    }

    private static ItemStack invalidIcon(ConfigurationSection config, ItemStack fallback, String id, String reason) {
        String warning = "Could not render Nexo menu icon '" + id + "' at '" + config.getCurrentPath() + "'. " + reason;
        var plugin = SlimeXtra.instance();
        if (plugin != null && plugin.presentation() != null && plugin.presentation().iconWarnings.add(warning)) {
            plugin.getLogger().warning(warning);
        }
        return missingIcon(config, fallback);
    }

    /** A failed lookup must stay visible and must not inherit a broken custom model. */
    public static ItemStack missingIcon(ConfigurationSection config,ItemStack original){
        ItemStack barrier=new ItemStack(Material.BARRIER);
        barrier.setAmount(Math.clamp(config.getInt("amount",original.getAmount()),1,barrier.getMaxStackSize()));
        return barrier;
    }
    public static ItemStack models(ConfigurationSection config,ItemStack item){
        if (config == null || !nexoIconId(config).isEmpty()) return item;
        var meta = item.getItemMeta();
        if (meta == null) return item;
        Object value = config.get("custom-model-data");
        if (value != null) {
            if(!(value instanceof Number number) || number.doubleValue()!=number.intValue())return missingIcon(config,item);
            meta.setCustomModelData(number.intValue());
        }
        if(config.isString("item-model")){NamespacedKey key=NamespacedKey.fromString(config.getString("item-model"));if(key==null)return missingIcon(config,item);meta.setItemModel(key);}
        if(config.contains("model-data")){
            var model=meta.getCustomModelDataComponent();
            if(config.contains("model-data.floats"))model.setFloats(config.getDoubleList("model-data.floats").stream().map(Double::floatValue).toList());
            if(config.contains("model-data.strings"))model.setStrings(config.getStringList("model-data.strings"));
            if(config.contains("model-data.flags"))model.setFlags(config.getBooleanList("model-data.flags"));meta.setCustomModelDataComponent(model);
        }item.setItemMeta(meta);return item;
    }
    public ItemStack decorate(String addon, String path, ItemStack original) {
        return decorate(addon, path, original, Map.of());
    }

    public ItemStack decorate(String addon, String path, ItemStack original, Map<String, ?> tokens) {
        var section = menu(addon, path);
        return decorateText(section, customBase(section, original), original, tokens);
    }

    public ItemStack decorateText(String addon, String path, ItemStack original) {
        return decorateText(menu(addon, path), original.clone(), original, Map.of());
    }

    private ItemStack decorateText(ConfigurationSection section, ItemStack item, ItemStack original, Map<String, ?> tokens) {
        if (section == null) return item;
        var originalMeta = original.getItemMeta();
        var meta = item.getItemMeta();
        if (section.contains("name")) {
            String defaultName = originalMeta != null && originalMeta.hasDisplayName() ? MM.serialize(originalMeta.displayName()) : "";
            meta.displayName(component(replaceTokens(section.getString("name", ""), tokens).replace("%default_name%", defaultName)));
        }
        if (section.contains("lore")) {
            List<Component> lines = new ArrayList<>();
            for (String line : section.getStringList("lore")) {
                if (line.equals("%default_lore%")) {
                    if (originalMeta != null && originalMeta.hasLore()) lines.addAll(originalMeta.lore());
                } else {
                    lines.add(component(replaceTokens(line, tokens)));
                }
            }
            meta.lore(lines);
        }
        item.setItemMeta(meta);
        return item;
    }

    private static String replaceTokens(String value, Map<String, ?> tokens) {
        for (var token : tokens.entrySet()) value = value.replace(token.getKey(), String.valueOf(token.getValue()));
        return value;
    }
}
