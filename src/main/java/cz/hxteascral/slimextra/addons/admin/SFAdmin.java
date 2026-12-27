package cz.hxteascral.slimextra.addons.admin;

import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.guide.*;
import io.github.thebusybiscuit.slimefun4.core.guide.options.*;
import io.github.thebusybiscuit.slimefun4.core.services.profiler.SummaryOrderType;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class SFAdmin extends cz.hxteascral.slimextra.core.AddonModule implements SlimefunAddon, Listener, TabExecutor {
    private AndroidIndex androids;
    private PlayerNames playerNames;
    private MenuConfig layouts;
    private org.bukkit.configuration.file.YamlConfiguration messages;
    private GuideOption option;
    private final Map<UUID,Long> timingRequests=new HashMap<>();
    private final Map<UUID,Consumer<String>> searches=new ConcurrentHashMap<>();
    private final Set<String> disabledAtStartup=new HashSet<>();
    private boolean active;
    private SFAdminProfilerAccess.Snapshot timingSample;
    private static final String PREFIX=ChatColor.GOLD+"[SFAdmin] "+ChatColor.RESET;
    @Override public String getBugTrackerURL(){return null;}
    @Override public void onEnable(){
        active=true;saveDefaultConfig();
        if(!new java.io.File(getDataFolder(),"menus.yml").isFile())saveResource("menus.yml",false);
        if(!new java.io.File(getDataFolder(),"messages.yml").isFile())saveResource("messages.yml",false);
        try { layouts=new MenuConfig(new java.io.File(getDataFolder(),"menus.yml"));messages=loadMessages(); }
        catch(Exception e){getLogger().severe("Cannot load menus.yml: "+e.getMessage());throw new IllegalStateException("Addon initialization failed");}
        androids=new AndroidIndex(this);
        playerNames=new PlayerNames(dataFile("player-names.yml").toPath(),getLogger());
        playerNames.load(java.nio.file.Path.of(getConfig().getString("player-cache-file","usercache.json")));
        for(Player player:Bukkit.getOnlinePlayers())playerNames.remember(player.getUniqueId(),player.getName());
        Bukkit.getScheduler().runTaskTimer(this,playerNames::save,1200,1200);
        for(SlimefunItem item:Slimefun.getRegistry().getAllSlimefunItems()) if(item.isDisabled()) disabledAtStartup.add(item.getId());
        getServer().getPluginManager().registerEvents(this,this);
        Objects.requireNonNull(getCommand("sfadmin")).setExecutor(this);
        getCommand("sfadmin").setTabCompleter(this);
        option=new GuideOption();SlimefunGuideSettings.addOption(option);
    }
    @Override public void onDisable(){
        active=false;searches.clear();
        if(playerNames!=null)playerNames.save();
        for(Player p:Bukkit.getOnlinePlayers()) if(p.getOpenInventory().getTopInventory().getHolder() instanceof Panel) p.closeInventory();
    }
    boolean allowed(Player p,String permission){return active && p.hasPermission("slimextra.admin-tools.use") && (permission==null || permission.isBlank() || p.hasPermission(cz.hxteascral.slimextra.core.Permissions.canonical(permission)));}
    private boolean require(Player p,String permission){if(allowed(p,permission))return true;message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-60","You do not have permission."));return false;}
    private void message(Player p,String text){cz.hxteascral.slimextra.presentation.Presentation.send(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat-prefix","&6[SlimeXtra] &r")+text);}
    record GuideRef(int slot,ItemStack expected) {}
    private GuideRef locateGuide(Player p,ItemStack provided){
        for(int slot:new int[]{p.getInventory().getHeldItemSlot(),40}){
            ItemStack item=p.getInventory().getItem(slot);
            if(item!=null && (provided==null?isGuide(item):item.isSimilar(provided)))return new GuideRef(slot,item.clone());
        }
        return null;
    }
    private boolean isGuide(ItemStack item){
        return item!=null && (item.isSimilar(SlimefunGuide.getItem(SlimefunGuideMode.CHEAT_MODE)) || item.isSimilar(SlimefunGuide.getItem(SlimefunGuideMode.SURVIVAL_MODE)));
    }
    private ItemStack guide(Player p,GuideRef ref){
        if(ref==null)return null;
        ItemStack item=p.getInventory().getItem(ref.slot());
        return item!=null && item.isSimilar(ref.expected()) && isGuide(item)?item:null;
    }
    private final class GuideOption implements SlimefunGuideOption<Boolean>{
        @Override public SlimefunAddon getAddon(){return SFAdmin.this;}
        @Override public NamespacedKey getKey(){return new NamespacedKey(SFAdmin.this,"admin_panel");}
        @Override public Optional<ItemStack> getDisplayItem(Player p,ItemStack book){return layouts.yaml.getBoolean("guide-button.enabled",true) && allowed(p,"slimextra.admin-tools.use") && extraPermission(p,layouts.yaml.getConfigurationSection("guide-button"))
                ?Optional.of(MenuConfig.decorate(icon(Material.COMMAND_BLOCK,"Admin Panel","Monitor Slimefun and help players"),layouts.yaml.getConfigurationSection("guide-button"),context(p))):Optional.empty();}
        @Override public void onClick(Player p,ItemStack book){if(layouts.yaml.getBoolean("guide-button.enabled",true) && require(p,"slimextra.admin-tools.use") && extraPermission(p,layouts.yaml.getConfigurationSection("guide-button")))openMain(p,locateGuide(p,book));}
        @Override public Optional<Boolean> getSelectedOption(Player p,ItemStack book){return Optional.empty();}
        @Override public void setSelectedOption(Player p,ItemStack book,Boolean value){}
    }
    record Binding(ItemStack icon,String permission,Consumer<Player> action) {}
    static final class Panel implements InventoryHolder {
        Inventory inventory;
        String id;
        Player viewer;
        GuideRef guide;
        MenuConfig layouts;
        final Map<String,String> values=new HashMap<>();
        final Map<String,Binding> bindings=new HashMap<>();
        final Map<Integer,Consumer<Player>> actions=new HashMap<>();
        @Override public Inventory getInventory(){return inventory;}
    }
    private Map<String,String> context(Player p){
        return new HashMap<>(Map.of("player",p.getName(),"uuid",p.getUniqueId().toString(),"world",p.getWorld().getName()));
    }
    static Map<String,String> timingContext(io.github.thebusybiscuit.slimefun4.core.services.profiler.SlimefunProfiler profiler){
        String status=profiler.getThreadPoolStatus();
        Map<String,String> values=new HashMap<>(Map.of("sfadmin_tick_time",profiler.getTime(),
                "sfadmin_tick_interval",String.valueOf(profiler.getTickRate()),
                "sfadmin_thread_pool_status",status));
        values.putAll(poolContext(status));
        return values;
    }
    // The public profiler API exposes pool counters only through its status report.
    // Match complete numeric rows so pool names and configured pool sizes are ignored.
    private static final java.util.regex.Pattern POOL_COUNTERS=java.util.regex.Pattern.compile(
            "(?m)^\\h*([0-9]+)\\h*\\|\\h*([0-9]+)\\h*\\|\\h*([0-9]+)\\h*\\|\\h*([0-9]+)\\h*$");
    static Map<String,String> poolContext(String status){
        long[] totals=new long[4];
        var matcher=POOL_COUNTERS.matcher(status);
        while(matcher.find())for(int i=0;i<totals.length;i++)totals[i]+=Long.parseLong(matcher.group(i+1));
        return Map.of("sfadmin_pool_running",String.valueOf(totals[0]),
                "sfadmin_pool_completed",String.valueOf(totals[1]),
                "sfadmin_pool_total_tasks",String.valueOf(totals[2]),
                "sfadmin_pool_queue",String.valueOf(totals[3]));
    }
    private boolean extraPermission(Player p,org.bukkit.configuration.ConfigurationSection section){
        return section==null || allowed(p,section.getString("permission",""));
    }
    private Panel menu(Player p,String id,GuideRef ref){
        Panel panel=new Panel();panel.id=id;panel.viewer=p;panel.guide=ref;panel.layouts=layouts;panel.values.putAll(context(p));panel.values.putAll(timingContext(Slimefun.getProfiler()));panel.values.putAll(reportValues());
        var config=layouts.menu(id);
        panel.inventory=Bukkit.createInventory(panel,layouts.size(id),cz.hxteascral.slimextra.presentation.Presentation.component(MenuConfig.replace(config.getString("title",id),panel.values)));
        var background=config.getConfigurationSection("background");
        if(background!=null){
            ItemStack item=MenuConfig.decorate(icon(Material.GRAY_STAINED_GLASS_PANE," "),background,panel.values);
            for(int slot:background.getIntegerList("slots"))if(slot>=0 && slot<panel.inventory.getSize())panel.inventory.setItem(slot,item);
        }
        return panel;
    }
    void bind(Panel m,String key,ItemStack item,String permission,Consumer<Player> action){m.bindings.put(key,new Binding(item,permission,action));}
    private void entry(Panel m,int index,ItemStack item,String permission,Map<String,String> values,Consumer<Player> action){
        Map<String,String> context=new HashMap<>(m.values);context.putAll(values);
        var entryConfig=m.layouts.menu(m.id).getConfigurationSection("entry");
        if(!extraPermission(m.viewer,entryConfig))return;
        int slot=m.layouts.content(m.id).get(index);
        m.inventory.setItem(slot,MenuConfig.decorate(item,entryConfig,context));
        m.actions.put(slot,p->{if(require(p,permission) && extraPermission(p,m.layouts.menu(m.id)) && extraPermission(p,entryConfig))action.accept(p);});
    }
    void show(Panel m){
        var section=m.layouts.menu(m.id);
        if(!extraPermission(m.viewer,section))return;
        var buttons=section.getConfigurationSection("buttons");
        if(buttons!=null)for(String key:buttons.getKeys(false)){
            var config=buttons.getConfigurationSection(key);
            if(config==null || !config.getBoolean("enabled",true) || !extraPermission(m.viewer,config))continue;
            String action=config.getString("action","none");
            Binding binding=m.bindings.get(action);
            if(binding==null)binding=globalBinding(m,action);
            if(binding==null && !action.equals("none"))continue;
            if(binding!=null && !allowed(m.viewer,binding.permission()))continue;
            ItemStack base=binding==null?icon(Material.PAPER,key):binding.icon();
            int slot=config.getInt("slot");
            Map<String,String> appearance=new HashMap<>(m.values);
            if(action.equals("admin-mode")){
                ItemStack book=guide(m.viewer,m.guide);
                appearance.put("state",book!=null&&book.isSimilar(SlimefunGuide.getItem(SlimefunGuideMode.CHEAT_MODE))?"ENABLED":"DISABLED");
            }
            m.inventory.setItem(slot,MenuConfig.decorate(base,config,appearance));
            Binding selected=binding;
            m.actions.put(slot,p->{
                if(!require(p,"slimextra.admin-tools.use") || !extraPermission(p,section) || !extraPermission(p,config))return;
                List<String> actions=config.getStringList("actions");
                if(actions.stream().anyMatch(a->a.startsWith("[console] ")) && !require(p,"slimextra.admin-tools.admin"))return;
                if(selected!=null){if(!require(p,selected.permission()))return;selected.action().accept(p);}
                for(String command:actions){if(!allowed(p,"slimextra.admin-tools.use"))break;runCustom(p,m,command);}
            });
        }
        m.viewer.openInventory(m.inventory);
    }
    private Binding globalBinding(Panel m,String action){
        Consumer<Player> run;String permission="slimextra.admin-tools.use";
        switch(action){
            case "main","back" -> run=p->openMain(p,m.guide);
            case "timings" -> {permission="slimextra.admin-tools.admin";if(!m.viewer.hasPermission("slimefun.command.timings"))return null;run=p->openTimings(p,m.guide);}
            case "androids" -> {permission="slimextra.admin-tools.admin";run=p->{androids.refresh();openAndroids(p,m.guide,"",0);};}
            case "players" -> {permission="slimextra.admin-tools.admin";run=p->openPlayers(p,m.guide,0);}
            case "items" -> {permission="slimextra.admin-tools.admin";run=p->openItems(p,m.guide,"",0);}
            case "admin-mode" -> {permission="slimextra.admin-tools.admin";if(!m.viewer.hasPermission("slimefun.cheat.items"))return null;run=p->toggleGuide(p,m.guide);}
            case "guide-settings" -> run=p->{ItemStack book=guide(p,m.guide);if(book==null)SlimefunGuide.openGuide(p,SlimefunGuideMode.SURVIVAL_MODE);else SlimefunGuideSettings.openSettings(p,book);};
            case "close" -> run=Player::closeInventory;
            default -> {
                if(!action.startsWith("open:"))return null;
                String target=action.substring(5);var targetConfig=layouts.menu(target);
                if(targetConfig==null || !extraPermission(m.viewer,targetConfig))return null;
                run=p->openMenu(p,target,m.guide);
            }
        }
        return new Binding(icon(Material.PAPER,action),permission,run);
    }
    private void runCustom(Player p,Panel menu,String action){
        Map<String,String> values=new HashMap<>(menu.values);values.putAll(context(p));
        if(action.equals("[close]")){p.closeInventory();return;}
        int end=action.indexOf("] ");if(end<0)return;
        String type=action.substring(1,end),value=MenuConfig.replace(action.substring(end+2),values);
        if(type.equals("message")){for(String line:MenuConfig.renderLines(value,values))cz.hxteascral.slimextra.presentation.Presentation.chat(p,"admin","chat.sfadmin-202","{arg_0}",line);return;}
        if(value.contains("\n")||value.contains("\r"))return;
        switch(type){
            case "open" -> openMenu(p,value.strip(),menu.guide);
            case "message" -> cz.hxteascral.slimextra.presentation.Presentation.chat(p,"admin","chat.sfadmin-206","{arg_0}",value);
            case "player" -> {p.closeInventory();p.performCommand(value.startsWith("/")?value.substring(1):value);audit(p,"custom player command: "+value);}
            case "console" -> {if(require(p,"slimextra.admin-tools.admin")){Bukkit.dispatchCommand(Bukkit.getConsoleSender(),value.startsWith("/")?value.substring(1):value);audit(p,"custom console command: "+value);}}
            default -> {}
        }
    }
    private void openMenu(Player p,String id,GuideRef guide){
        if(!require(p,"slimextra.admin-tools.use") || layouts.menu(id)==null || !extraPermission(p,layouts.menu(id)))return;
        switch(id){
            case "main" -> openMain(p,guide);
            case "timings" -> openTimings(p,guide);
            case "androids" -> {androids.refresh();openAndroids(p,guide,"",0);}
            case "players" -> openPlayers(p,guide,0);
            case "items" -> openItems(p,guide,"",0);
            case "confirm","android-details" -> message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-220","Select an item or android first."));
            default -> show(menu(p,id,guide));
        }
    }
    private static ItemStack icon(Material material,String title,String... lore){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(ChatColor.GOLD+title);
        meta.setLore(Arrays.stream(lore).map(s->ChatColor.GRAY+s).toList());item.setItemMeta(meta);return item;
    }
    private void back(Panel m,GuideRef ref){bind(m,"back",icon(Material.ARROW,"Back to Admin Panel"),"slimextra.admin-tools.use",p->openMain(p,ref));}
    void openMain(Player p,GuideRef ref){
        if(!require(p,"slimextra.admin-tools.use"))return;
        Panel m=menu(p,"main",ref);
        ItemStack book=guide(p,ref);
        if(allowed(p,"slimextra.admin-tools.admin") && p.hasPermission("slimefun.cheat.items")) {
            boolean cheat=book!=null && book.isSimilar(SlimefunGuide.getItem(SlimefunGuideMode.CHEAT_MODE));
            bind(m,"admin-mode",icon(Material.COMMAND_BLOCK,"Admin mode: "+(cheat?"ON":"OFF"),book==null?"Hold a Slimefun guide to toggle":"Click to change this guide's mode"),"slimextra.admin-tools.admin",pl->toggleGuide(pl,ref));
        }
        if(allowed(p,"slimextra.admin-tools.admin") && p.hasPermission("slimefun.command.timings"))bind(m,"timings",icon(Material.CLOCK,"Slimefun timings","Native performance summary","Highest-cost machines first"),"slimextra.admin-tools.admin",pl->openTimings(pl,ref));
        if(allowed(p,"slimextra.admin-tools.admin"))bind(m,"androids",icon(Material.DISPENSER,"Android browser","All available United android records","Owner filter, location and teleport"),"slimextra.admin-tools.admin",pl->{androids.refresh();openAndroids(pl,ref,"",0);});
        if(allowed(p,"slimextra.admin-tools.admin"))bind(m,"players",icon(Material.COMPASS,"Player support","Online players and locations"),"slimextra.admin-tools.admin",pl->openPlayers(pl,ref,0));
        if(allowed(p,"slimextra.admin-tools.admin"))bind(m,"items",icon(Material.BARRIER,"Item management","Search and enable/disable Slimefun items","Changes are saved by Slimefun"),"slimextra.admin-tools.admin",pl->openItems(pl,ref,"",0));
        bind(m,"overview",icon(Material.PAPER,"Server overview",String.format(Locale.ROOT,"TPS: %.2f / %.2f / %.2f",Bukkit.getTPS()[0],Bukkit.getTPS()[1],Bukkit.getTPS()[2]),String.format(Locale.ROOT,"MSPT: %.2f",Bukkit.getAverageTickTime()),"Players: "+Bukkit.getOnlinePlayers().size(),"Slimefun tick time: "+Slimefun.getProfiler().getTime(),"Slimefun tick interval: "+Slimefun.getProfiler().getTickRate(),"Click to refresh"),"slimextra.admin-tools.use",pl->openMain(pl,ref));
        bind(m,"guide-settings",icon(Material.BOOK,"Back to guide settings"),"slimextra.admin-tools.use",pl->{ItemStack current=guide(pl,ref);if(current==null)SlimefunGuide.openGuide(pl,SlimefunGuideMode.SURVIVAL_MODE);else SlimefunGuideSettings.openSettings(pl,current);});
        show(m);
    }
    void toggleGuide(Player p,GuideRef ref){
        if(!require(p,"slimextra.admin-tools.admin") || !p.hasPermission("slimefun.cheat.items"))return;
        ItemStack current=guide(p,ref);
        if(current==null){message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-248","Hold the same Slimefun guide and reopen the panel."));return;}
        SlimefunGuideMode mode=current.isSimilar(SlimefunGuide.getItem(SlimefunGuideMode.CHEAT_MODE))?SlimefunGuideMode.SURVIVAL_MODE:SlimefunGuideMode.CHEAT_MODE;
        ItemStack changed=current.clone();changed.setItemMeta(SlimefunGuide.getItem(mode).getItemMeta());p.getInventory().setItem(ref.slot(),changed);
        audit(p,"guide mode "+mode);openMain(p,new GuideRef(ref.slot(),changed.clone()));
    }
    private void openTimings(Player p,GuideRef ref){
        if(!require(p,"slimextra.admin-tools.admin") || !p.hasPermission("slimefun.command.timings"))return;
        Panel m=menu(p,"timings",ref);back(m,ref);
        bind(m,"info",icon(Material.CLOCK,"Live overview","Slimefun tick time: "+m.values.get("sfadmin_tick_time"),"Tick interval: "+m.values.get("sfadmin_tick_interval"),"Pool: "+m.values.get("sfadmin_thread_pool_status")),"slimextra.admin-tools.use",pl->{});
        bind(m,"highest",icon(Material.REDSTONE,"Highest-cost machines","Request native report in chat"),"slimextra.admin-tools.admin",pl->timings(pl,SummaryOrderType.HIGHEST));
        bind(m,"average",icon(Material.COMPARATOR,"Average cost","Request native report in chat"),"slimextra.admin-tools.admin",pl->timings(pl,SummaryOrderType.AVERAGE));
        bind(m,"lowest",icon(Material.FEATHER,"Lowest-cost machines","Request native report in chat"),"slimextra.admin-tools.admin",pl->timings(pl,SummaryOrderType.LOWEST));
        bind(m,"refresh",icon(Material.SUNFLOWER,"Refresh"),"slimextra.admin-tools.admin",pl->openTimings(pl,ref));show(m);
    }
    private void timings(Player p,SummaryOrderType order){
        if(!require(p,"slimextra.admin-tools.admin") || !p.hasPermission("slimefun.command.timings"))return;
        long now=System.currentTimeMillis(),wait=Math.max(1,getConfig().getInt("timings-cooldown-seconds",10))*1000L;
        if(now-timingRequests.getOrDefault(p.getUniqueId(),0L)<wait){timingMessage(p,"cooldown",Map.of("seconds",String.valueOf((wait-(now-timingRequests.getOrDefault(p.getUniqueId(),0L))+999)/1000)));return;}
        timingRequests.put(p.getUniqueId(),now);p.closeInventory();
        timingMessage(p,"collecting",Map.of("mode",TimingsReport.mode(order)));
        Slimefun.getProfiler().requestSummary(new MenuPerformanceInspector(p,order,()->{
            var sample=SFAdminProfilerAccess.capture(Slimefun.getProfiler());
            Bukkit.getScheduler().runTask(this,()->{
                if(!active)return;
                timingSample=sample;
                if(!p.isOnline() || !allowed(p,"slimextra.admin-tools.admin") || !p.hasPermission("slimefun.command.timings"))return;
                Map<String,String> values=context(p);values.putAll(timingContext(Slimefun.getProfiler()));values.putAll(reportValues());
                for(String line:TimingsReport.render(messages.getConfigurationSection("timings-report"),TimingsReport.mode(order),values,sample))cz.hxteascral.slimextra.presentation.Presentation.chat(p,"admin","chat.sfadmin-275","{arg_0}",line);
            });
        },error->Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && allowed(p,"slimextra.admin-tools.admin") && p.hasPermission("slimefun.command.timings"))timingMessage(p,"error",Map.of("error",ChatColor.stripColor(error)));
        })));
    }
    private org.bukkit.configuration.file.YamlConfiguration loadMessages() throws Exception {
        var loaded=new org.bukkit.configuration.file.YamlConfiguration();
        loaded.load(new java.io.File(getDataFolder(),"messages.yml"));cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(loaded);
        try(var reader=new java.io.InputStreamReader(Objects.requireNonNull(getResource("messages.yml")),java.nio.charset.StandardCharsets.UTF_8)){
            loaded.setDefaults(cz.hxteascral.slimextra.presentation.CustomizationTokens.load(reader));
        }
        var report=loaded.getConfigurationSection("timings-report");
        for(String mode:List.of("highest","average","lowest")){
            if((!report.isString("titles."+mode) && !report.isList("titles."+mode)) || (!report.isList("messages."+mode) && !report.isString("messages."+mode)))throw new IllegalArgumentException("Invalid timings-report title/messages for "+mode);
        }
        if(report.getInt("ranks",5)<1 || report.getInt("ranks",5)>100)throw new IllegalArgumentException("timings-report.ranks must be 1..100");
        return loaded;
    }
    private Map<String,String> reportValues(){
        return TimingsReport.values(timingSample,messages.getConfigurationSection("timings-report"),id->{
            SlimefunItem item=SlimefunItem.getById(id);
            return item==null?id:ChatColor.stripColor(item.getItemName());
        });
    }
    private void timingMessage(Player player,String key,Map<String,String> extra){
        Map<String,String> values=context(player);values.putAll(extra);
        String text=TimingsReport.template(messages,"timings-report."+key,"");
        if(!text.isEmpty())for(String line:MenuConfig.textLines(MenuConfig.replace(text,values)))cz.hxteascral.slimextra.presentation.Presentation.chat(player,"admin","chat.sfadmin-303","{arg_0}",line);
    }
    private void prompt(Player p,String instructions,Consumer<String> handler){
        p.closeInventory();searches.put(p.getUniqueId(),handler);message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-306","{arg_0} Type cancel to stop. Your next chat message is private.",instructions));
        Bukkit.getScheduler().runTaskLater(this,()->searches.remove(p.getUniqueId(),handler),1200);
    }
    @EventHandler(priority=EventPriority.LOWEST) public void chat(AsyncChatEvent e){
        Consumer<String> pending=searches.remove(e.getPlayer().getUniqueId());if(pending==null)return;e.setCancelled(true);
        String input=PlainTextComponentSerializer.plainText().serialize(e.message()).strip();UUID id=e.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTask(this,()->{Player p=Bukkit.getPlayer(id);if(p!=null && require(p,"slimextra.admin-tools.use") && !input.equalsIgnoreCase("cancel"))pending.accept(input);});
    }
    @EventHandler public void join(PlayerJoinEvent e){playerNames.remember(e.getPlayer().getUniqueId(),e.getPlayer().getName());}
    @EventHandler public void quit(PlayerQuitEvent e){searches.remove(e.getPlayer().getUniqueId());timingRequests.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Panel m))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(!allowed(p,"slimextra.admin-tools.use")){p.closeInventory();return;}
        if(e.getRawSlot()<0 || e.getRawSlot()>=m.inventory.getSize() || !e.getClick().isLeftClick())return;
        Consumer<Player> action=m.actions.get(e.getRawSlot());
        if(action!=null)Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && p.getOpenInventory().getTopInventory()==m.inventory)action.accept(p);
        });
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Panel)e.setCancelled(true);}
    private String ownerName(String raw){
        try {
            Player online=Bukkit.getPlayer(UUID.fromString(raw));
            if(online!=null) {
                playerNames.remember(online.getUniqueId(),online.getName());
                return online.getName();
            }
            return playerNames.display(raw);
        }catch(IllegalArgumentException e){return raw;}
    }
    private String position(Location loc){return loc==null || loc.getWorld()==null?"Location unavailable":loc.getWorld().getName()+" "+loc.getBlockX()+", "+loc.getBlockY()+", "+loc.getBlockZ();}
    private void pages(Panel m,int page,int size,Consumer<Integer> open){
        if(page>0)bind(m,"previous",icon(Material.ARROW,"Previous page"),"slimextra.admin-tools.use",p->open.accept(page-1));
        m.values.put("page",String.valueOf(page+1));m.values.put("entries",String.valueOf(size));
        bind(m,"page",icon(Material.PAPER,"Page "+(page+1),"Entries: "+size),"slimextra.admin-tools.use",pl->{});
        if((page+1)*m.layouts.content(m.id).size()<size)bind(m,"next",icon(Material.ARROW,"Next page"),"slimextra.admin-tools.use",p->open.accept(page+1));
    }
    static Map<String,String> androidLocationValues(Location location){
        boolean available=location!=null && location.getWorld()!=null;
        String x=location==null?"Unknown":String.valueOf(location.getBlockX());
        String y=location==null?"Unknown":String.valueOf(location.getBlockY());
        String z=location==null?"Unknown":String.valueOf(location.getBlockZ());
        boolean loaded=available && location.getWorld().isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4);
        return Map.of("x",x,"y",y,"z",z,"coords",location==null?"Unknown":x+", "+y+", "+z,
                "android_world",available?location.getWorld().getName():"Unknown",
                "chunk_loaded",String.valueOf(loaded),"chunk_status",available?(loaded?"Loaded":"Unloaded"):"Unavailable");
    }
    private void openAndroids(Player p,GuideRef ref,String query,int requested){
        if(!require(p,"slimextra.admin-tools.admin"))return;
        String q=query.toLowerCase(Locale.ROOT);
        List<AndroidIndex.Entry> list=androids.entries().stream().filter(e->(e.item()+" "+e.owner()+" "+ownerName(e.owner())+" "+position(e.location())).toLowerCase(Locale.ROOT).contains(q)).toList();
        int capacity=layouts.content("androids").size();int page=Math.max(0,Math.min(requested,Math.max(0,(list.size()-1)/capacity)));Panel m=menu(p,"androids",ref);back(m,ref);m.values.put("query",query);
        for(int i=page*capacity;i<Math.min(list.size(),(page+1)*capacity);i++){
            var e=list.get(i);Location loc=e.location();boolean loaded=loc!=null&&loc.getWorld()!=null&&loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4);
            Map<String,String> values=new HashMap<>(androidLocationValues(loc));
            values.putAll(Map.of("owner",ownerName(e.owner()),"owner_uuid",e.owner(),"item",e.item(),"location",position(loc),"paused",e.status()));
            entry(m,i%capacity,icon(Material.DISPENSER,e.item(),"Owner: "+ownerName(e.owner()),position(loc),loaded?"Chunk loaded":"Chunk unloaded / unavailable","Paused: "+e.status(),"Click for details"),"slimextra.admin-tools.admin",values,pl->androidDetails(pl,ref,e,query,page));
        }
        pages(m,page,list.size(),pg->openAndroids(p,ref,query,pg));
        bind(m,"search",icon(Material.OAK_SIGN,"Search owner, item or world","Filter: "+query),"slimextra.admin-tools.admin",pl->prompt(pl,"Enter owner UUID, known player name, item or world (all clears filter).",text->openAndroids(pl,ref,text.equalsIgnoreCase("all")?"":text,0)));
        bind(m,"refresh",icon(Material.SUNFLOWER,"Refresh",androids.status(),"Records may still load during startup"),"slimextra.admin-tools.admin",pl->{androids.refresh();openAndroids(pl,ref,query,page);});show(m);
    }
    private void androidDetails(Player p,GuideRef ref,AndroidIndex.Entry entry,String query,int page){
        if(!require(p,"slimextra.admin-tools.admin"))return;var data=androids.current(entry);if(data==null){message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-371","This android was removed; refresh the browser."));return;}
        Location loc=null;try{String raw=data.getData("location");if(raw!=null)loc=com.xzavier0722.mc.plugin.slimefun4.storage.util.LocationUtils.toLocation(raw);}catch(RuntimeException ignored){}
        final Location location=loc;Panel m=menu(p,"android-details",ref);
        m.values.putAll(androidLocationValues(location));
        m.values.putAll(Map.of("owner",ownerName(Objects.toString(data.getData("owner"),"Unknown")),"owner_uuid",Objects.toString(data.getData("owner"),"Unknown"),"item",entry.item(),"location",position(location),"fuel",Objects.toString(data.getData("fuel"),"Unknown"),"paused",Objects.toString(data.getData("paused"),"Unknown")));
        bind(m,"info",icon(Material.DISPENSER,entry.item(),"Owner: "+ownerName(Objects.toString(data.getData("owner"),"Unknown")),position(location),"Record: "+entry.uuid(),"Paused: "+Objects.toString(data.getData("paused"),"Unknown"),"Fuel: "+Objects.toString(data.getData("fuel"),"Unknown"),"Use the android normally for inventory/script access."),"slimextra.admin-tools.admin",pl->{});
        if(allowed(p,"slimextra.admin-tools.admin") && location!=null && location.getWorld()!=null)bind(m,"teleport",icon(Material.ENDER_PEARL,"Teleport to android","Loads destination chunk only when clicked"),"slimextra.admin-tools.admin",pl->{if(!require(pl,"slimextra.admin-tools.admin"))return;if(androids.current(entry)==null){message(pl,"Android no longer exists.");return;}teleport(pl,location);});
        bind(m,"back",icon(Material.ARROW,"Back to androids"),"slimextra.admin-tools.admin",pl->openAndroids(pl,ref,query,page));show(m);
    }
    private void teleport(Player p,Location loc){
        if(!require(p,"slimextra.admin-tools.admin") || loc==null || loc.getWorld()==null)return;
        p.closeInventory();Location destination=loc.clone().add(.5,1,.5);
        p.teleportAsync(destination).whenComplete((ok,error)->Bukkit.getScheduler().runTask(this,()->{if(p.isOnline())message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-383","{arg_0}",(error==null&&Boolean.TRUE.equals(ok)?"Teleported to "+position(loc):"Teleport failed or was cancelled.")));}));audit(p,"teleport requested "+position(loc));
    }
    private void openPlayers(Player p,GuideRef ref,int requested){
        if(!require(p,"slimextra.admin-tools.admin"))return;List<? extends Player> list=Bukkit.getOnlinePlayers().stream().filter(p::canSee).sorted(Comparator.comparing(Player::getName)).toList();
        int capacity=layouts.content("players").size();int page=Math.max(0,Math.min(requested,Math.max(0,(list.size()-1)/capacity)));Panel m=menu(p,"players",ref);back(m,ref);
        for(int i=page*capacity;i<Math.min(list.size(),(page+1)*capacity);i++){Player target=list.get(i);UUID id=target.getUniqueId();entry(m,i%capacity,icon(Material.COMPASS,target.getName(),position(target.getLocation()),"Ping: "+target.getPing()+"ms","Click to teleport (requires permission)"),"slimextra.admin-tools.admin",Map.of("target",target.getName(),"target_uuid",id.toString(),"location",position(target.getLocation()),"ping",String.valueOf(target.getPing())),pl->{Player online=Bukkit.getPlayer(id);if(online==null||!pl.canSee(online)){message(pl,"Player is unavailable.");return;}if(require(pl,"slimextra.admin-tools.admin")){pl.closeInventory();pl.teleportAsync(online.getLocation());audit(pl,"teleport to player "+online.getName());}});}
        pages(m,page,list.size(),pg->openPlayers(p,ref,pg));bind(m,"refresh",icon(Material.SUNFLOWER,"Refresh players"),"slimextra.admin-tools.admin",pl->openPlayers(pl,ref,page));show(m);
    }
    private void openItems(Player p,GuideRef ref,String query,int requested){
        if(!require(p,"slimextra.admin-tools.admin"))return;String q=query.toLowerCase(Locale.ROOT);
        List<SlimefunItem> list=Slimefun.getRegistry().getAllSlimefunItems().stream().filter(i->(i.getId()+" "+ChatColor.stripColor(i.getItemName())).toLowerCase(Locale.ROOT).contains(q)).sorted(Comparator.comparing(SlimefunItem::getId)).toList();
        int capacity=layouts.content("items").size();int page=Math.max(0,Math.min(requested,Math.max(0,(list.size()-1)/capacity)));Panel m=menu(p,"items",ref);back(m,ref);m.values.put("query",query);
        for(int i=page*capacity;i<Math.min(list.size(),(page+1)*capacity);i++){
            SlimefunItem item=list.get(i);entry(m,i%capacity,icon(item.getItem().getType(),item.getId(),"State: "+(item.isDisabled()?"DISABLED":"ENABLED"),"Click to review change"),"slimextra.admin-tools.admin",Map.of("item",item.getId(),"item_name",item.getItemName(),"state",item.isDisabled()?"DISABLED":"ENABLED"),pl->confirmItem(pl,ref,item.getId(),query,page));
        }
        pages(m,page,list.size(),pg->openItems(p,ref,query,pg));bind(m,"search",icon(Material.OAK_SIGN,"Search item name or ID","Filter: "+query),"slimextra.admin-tools.admin",pl->prompt(pl,"Enter item name or ID (all clears filter).",text->openItems(pl,ref,text.equalsIgnoreCase("all")?"":text,0)));
        bind(m,"refresh",icon(Material.SUNFLOWER,"Refresh"),"slimextra.admin-tools.admin",pl->openItems(pl,ref,query,page));show(m);
    }
    private void confirmItem(Player p,GuideRef ref,String id,String query,int page){
        if(!require(p,"slimextra.admin-tools.admin"))return;SlimefunItem item=SlimefunItem.getById(id);if(item==null)return;
        if(item instanceof io.github.thebusybiscuit.slimefun4.core.attributes.NotConfigurable){message(p,cz.hxteascral.slimextra.presentation.Presentation.resolve("admin","chat.panel-403","This item does not support configuration."));return;}
        boolean enabling=item.isDisabled();String permission=enabling?"slimextra.admin-tools.admin":"slimextra.admin-tools.admin";
        Panel m=menu(p,"confirm",ref);m.values.put("item",id);m.values.put("change",enabling?"ENABLE":"DISABLE");bind(m,"info",icon(item.getItem().getType(),id,"Action: "+(enabling?"ENABLE":"DISABLE"),"Saves Slimefun's enabled setting.","Uses native Slimefun enable/disable behavior.","Existing blocks/items are not removed.",enabling&&disabledAtStartup.contains(id)?"Restart required to restore startup-disabled handlers.":"Addon-specific behavior may require a restart."),"slimextra.admin-tools.admin",pl->{});
        if(allowed(p,permission))bind(m,"confirm",icon(enabling?Material.LIME_CONCRETE:Material.RED_CONCRETE,"Confirm "+(enabling?"ENABLE":"DISABLE")),permission,pl->{
            if(!require(pl,"slimextra.admin-tools.admin"))return;SlimefunItem current=SlimefunItem.getById(id);if(current==null || current.isDisabled()!=enabling){message(pl,"Item state changed; review it again.");openItems(pl,ref,query,page);return;}
            if(!ItemControl.change(current,enabling,disabledAtStartup)){message(pl,"Item cannot be changed; review it again.");return;}
            audit(pl,(enabling?"enabled ":"disabled ")+id);message(pl,id+" "+(enabling?"enabled":"disabled")+"; setting saved."+(enabling&&disabledAtStartup.contains(id)?" Restart to restore its startup handlers.":""));openItems(pl,ref,query,page);
        });
        bind(m,"cancel",icon(Material.ARROW,"Cancel"),"slimextra.admin-tools.admin",pl->openItems(pl,ref,query,page));show(m);
    }
    private void audit(Player p,String text){getLogger().info(p.getName()+" ("+p.getUniqueId()+"): "+text);}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(args.length==1 && args[0].equalsIgnoreCase("reload")){
            if(!cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.admin-tools.admin")){cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"admin","chat.sfadmin-416","You do not have permission.");return true;}
            try {
                MenuConfig next=new MenuConfig(new java.io.File(getDataFolder(),"menus.yml"));
                var nextMessages=loadMessages();
                layouts=next;messages=nextMessages;reloadConfig();searches.clear();
                for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof Panel)p.closeInventory();
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"admin","chat.sfadmin-422","SFAdmin menus, messages and configuration reloaded.");
            }catch(Exception e){cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"admin","chat.sfadmin-423","Reload rejected; previous menus retained: {arg_0}",net.kyori.adventure.text.Component.text(String.valueOf(e.getMessage())));getLogger().warning("Menu reload rejected: "+e.getMessage());}
            return true;
        }
        if(sender instanceof Player p){if(require(p,"slimextra.admin-tools.use"))openMain(p,locateGuide(p,null));}else cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"admin","chat.sfadmin-426","Open this panel in game.");return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){return cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.admin-tools.admin")&&args.length==1&&"reload".startsWith(args[0].toLowerCase(Locale.ROOT))?List.of("reload"):List.of();}
}
