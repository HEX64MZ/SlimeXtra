package cz.hxteascral.slimextra;

import cz.hxteascral.slimextra.addons.cargo.CargoCloner;
import cz.hxteascral.slimextra.addons.knowledge.CompressedKnowledgeFlask;
import cz.hxteascral.slimextra.core.*;
import cz.hxteascral.slimextra.persistence.RecordStore;
import cz.hxteascral.slimextra.presentation.Presentation;
import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;

public final class SlimeXtra extends JavaPlugin implements TabExecutor, SlimefunAddon {
    public record Definition(String id,String folder,String legacyName,String command,String permission,Supplier<AddonModule> constructor){}
    public static final List<Definition> ADDONS=List.of(
        new Definition("admin","Admin Tools","SFAdmin","sfadmin","slimextra.admin-tools.use",cz.hxteascral.slimextra.addons.admin.SFAdmin::new),
        new Definition("holograms","Hologram displays","SFHolo","sfholo","slimextra.holograms.use",cz.hxteascral.slimextra.addons.holograms.SFHolo::new),
        new Definition("tinkertools","Tinker Tools","TinkerTools","tt","slimextra.tinkertools.use",cz.hxteascral.slimextra.addons.tinkertools.MineTinker::new),
        new Definition("headlimiter","Head Limiter","HeadLimiter","headlimiter","slimextra.headlimiter.use",cz.hxteascral.slimextra.addons.headlimiter.HeadLimiter::new),
        new Definition("utools","utools","SlimefunTools","utools","slimextra.utools.admin",me.elie.slimefuntools.SlimefunToolsPlugin::new),
        new Definition("storage","Storage","Barrels","","slimextra.storage.use",cz.hxteascral.slimextra.addons.storage.Barrels::new),
        new Definition("audit","Slimefun Audit","SlimefunAudit","sfaudit","slimextra.audit.lookup",cz.hxteascral.slimextra.addons.audit.SlimefunAudit::new));
    private static SlimeXtra instance;
    private final Map<String,AddonModule> modules=new LinkedHashMap<>();
    private RecordStore store;
    private PlayerRecords records;
    private Presentation presentation;
    private boolean ready;
    public static SlimeXtra instance(){return instance;}
    @Override public JavaPlugin getJavaPlugin(){return this;}
    @Override public String getBugTrackerURL(){return null;}
    /** Shown by /sf versions of HxSlimefun. The plugin itself stays "SlimeXtra", which its folder and item keys depend on. */
    public String getPluginDisplayName(){return "HxSlimeXtra";}
    public RecordStore store(){return store;}
    public PlayerRecords records(){return records;}
    public Presentation presentation(){return presentation;}
    public AddonModule addon(String id){return modules.get(id);}
    public File dataFile(String path){
        Path root=getDataFolder().toPath().resolve(getConfig().getString("storage.local.directory","data")).toAbsolutePath().normalize();
        Path target=root.resolve(path).normalize();if(!target.startsWith(root))throw new IllegalArgumentException("Data path escapes directory");return target.toFile();
    }
    @Override public void onEnable(){
        long started=System.nanoTime();
        instance=this;saveDefaultConfig();
        Objects.requireNonNull(getCommand("sfe")).setExecutor(this);getCommand("sfe").setTabCompleter(this);
        Objects.requireNonNull(getCommand("tt")).setExecutor(this);getCommand("tt").setTabCompleter(this);
        try{
            LegacyMigration.run(this);deployDefaults();cz.hxteascral.slimextra.presentation.MessageStyle.upgrade(getDataFolder().toPath(),dataFile("message-style.yml"),this::getResource);validateConfigurations();presentation=new Presentation(this);presentation.load();
            store=new RecordStore(new cz.hxteascral.slimextra.persistence.RecoverableBackend(RecordStore.backend(getDataFolder().toPath(),getConfig()),dataFile("").toPath(),!getConfig().getString("storage.type","local").equalsIgnoreCase("local")),getLogger());
            // Finish during plugin enable so Slimefun registers recipes before its post-load pass.
            store.open(Math.clamp(getConfig().getLong("storage.flush-interval-ticks",20),5,1200)*50)
                .get(Math.clamp(getConfig().getInt("storage.database.connection-timeout-seconds",10),1,120)*3L+10,java.util.concurrent.TimeUnit.SECONDS);
            CargoCloner.install(this);
            CompressedKnowledgeFlask.install(this);
            startAddons();
            StartupBanner.print(this,modules.keySet(),started);
        }catch(Exception failure){getLogger().log(java.util.logging.Level.SEVERE,"SlimeXtra startup failed",failure);getServer().getPluginManager().disablePlugin(this);}
    }
    private void validateConfigurations()throws Exception{
        try(var files=Files.walk(getDataFolder().toPath().resolve("addons"))){for(Path path:files.filter(Files::isRegularFile).filter(p->p.toString().endsWith(".yml")).toList()){
            var yaml=new org.bukkit.configuration.file.YamlConfiguration();yaml.load(path.toFile());
        }}
    }
    private void deployDefaults()throws IOException{
        try(var input=Objects.requireNonNull(getResource("defaults-index.list"));var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
            for(String path:reader.lines().filter(s->!s.isBlank()).toList())if(!new File(getDataFolder(),path).isFile())saveResource(path,false);
        }
        // Merge only presentation additions and the addon switch; preserve every imported setting.
        for(var definition:ADDONS){
            File config=new File(getDataFolder(),"addons/"+definition.folder()+"/config.yml");
            var settings=new org.bukkit.configuration.file.YamlConfiguration();
            try{settings.load(config);}catch(org.bukkit.configuration.InvalidConfigurationException invalid){throw new IOException("Invalid addon config: "+config,invalid);}
            boolean updateSettings = false;
            if (!settings.contains("enabled")) {
                settings.set("enabled", true);
                updateSettings = true;
            }
            if (definition.id().equals("holograms") && !settings.contains("text.category")) {
                settings.set("text.category", "&8[ &b%sfe_category_name% &8]");
                updateSettings = true;
            }
            if (updateSettings) settings.save(config);
            String path="addons/"+definition.folder()+"/messages.yml";
            try(var input=getResource(path)){
                if(input==null)continue;
                var defaults=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new InputStreamReader(input,StandardCharsets.UTF_8));
                File target=new File(getDataFolder(),path);var messages=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(target);boolean changed=false;
                for(String key:defaults.getKeys(true))if((key.startsWith("chat.") || key.equals("chat-prefix")) && !defaults.isConfigurationSection(key) && !messages.contains(key)){messages.set(key,defaults.get(key));changed=true;}
                if(changed)messages.save(target);
            }
        }
        String storageAppearance = "addons/Storage/appearance.yml";
        try (var input = Objects.requireNonNull(getResource(storageAppearance))) {
            var defaults = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8));
            var target = new File(getDataFolder(), storageAppearance);
            var appearance = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(target);
            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (defaults.isConfigurationSection(key) || appearance.contains(key)) continue;
                appearance.set(key, defaults.get(key));
                changed = true;
            }
            if (changed) appearance.save(target);
        }
    }
    private void startAddons()throws Exception{
        for(Definition definition:ADDONS){
            var settings=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new File(getDataFolder(),"addons/"+definition.folder()+"/config.yml"));
            if(!settings.getBoolean("enabled",true))continue;
            AddonModule module=definition.constructor().get();module.attach(this,definition.id(),definition.folder(),definition.legacyName());modules.put(definition.id(),module);module.start();
        }
        records=new PlayerRecords(this);getServer().getPluginManager().registerEvents(records,this);records.start();
        ready=true;
    }
    @Override public void onDisable(){
        ready=false;
        if(records!=null)records.close();
        var reverse=new ArrayList<>(modules.values());Collections.reverse(reverse);
        for(AddonModule module:reverse)try{module.stop();}catch(Exception error){getLogger().log(java.util.logging.Level.SEVERE,"Addon shutdown failed: "+module.addonId(),error);}
        modules.clear();if(store!=null)store.close();instance=null;
    }
    public static boolean allowed(CommandSender sender,String permission){return !(sender instanceof org.bukkit.entity.Player) || sender.hasPermission(permission);}
    public boolean commandVisible(CommandSender sender,Definition addon){return allowed(sender,"slimextra.admin") || allowed(sender,addon.permission());}
    private void help(CommandSender sender){
        Presentation.header(sender,"Commands",getPluginMeta().getVersion());
        for(var addon:ADDONS)if(!addon.id().equals("tinkertools") && commandVisible(sender,addon))Presentation.command(sender,"/sfe "+addon.id(),Presentation.resolve("core","help."+addon.id(),addon.folder()));
        if(allowed(sender,"slimextra.tinkertools.use"))Presentation.command(sender,"/tt",Presentation.resolve("core","help.tinkertools","Tinker Tools"));
        if(!allowed(sender,"slimextra.admin"))return;
        Presentation.command(sender,"/sfe status",Presentation.resolve("core","help.status","Addons and storage"));
        Presentation.command(sender,"/sfe reload",Presentation.resolve("core","help.reload","Reload settings and messages"));
    }
    private void status(CommandSender sender){
        Presentation.header(sender,"Status",getPluginMeta().getVersion());
        for(var addon:ADDONS)Presentation.chat(sender,"core",modules.containsKey(addon.id())?"chat.status-on":"chat.status-off","{arg_0}",addon.folder());
        Presentation.chat(sender,"core","chat.status-storage","{arg_0} {arg_1}",getConfig().getString("storage.type","local"),store.size());
        Presentation.chat(sender,"core",store.failure()==null?"chat.status-saving":"chat.status-retrying","");
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!ready){Presentation.chat(sender,"core","chat.root-1","SlimeXtra is still initializing.");return true;}
        if(command.getName().equalsIgnoreCase("tt")){
            AddonModule module=modules.get("tinkertools");if(module==null){Presentation.chat(sender,"core","chat.root-2","TinkerTools is disabled.");return true;}
            CommandExecutor executor=getCommand("tt").getExecutor();if(executor==this){Presentation.chat(sender,"core","chat.root-3","TinkerTools command is not ready.");return true;}return executor.onCommand(sender,command,label,args);
        }
        if(args.length==0){help(sender);return true;}
        String route=args[0].toLowerCase(Locale.ROOT);
        if(Set.of("reload","status").contains(route)){
            if(!allowed(sender,"slimextra.admin")){Presentation.chat(sender,"core","chat.root-7","<red>You do not have permission.</red>");return true;}
            if(route.equals("reload")){reloadConfig();for(var module:modules.values())module.reloadConfig();presentation.load();Presentation.chat(sender,"core","chat.root-8","SlimeXtra configuration reloaded. Apply addon enable switches or database changes with a server restart. Use each addon's reload action for its live menus/settings.");}
            else status(sender);return true;
        }
        var definition=ADDONS.stream().filter(d->d.id().equals(route)).findFirst().orElse(null);
        if(definition==null || !commandVisible(sender,definition)){Presentation.chat(sender,"core","chat.root-10","<red>Unknown command or missing permission.</red>");return true;}
        AddonModule module=modules.get(route);if(module==null){Presentation.chat(sender,"core","chat.root-11","This addon is disabled. Enable it in its config and restart.");return true;}
        if(module instanceof cz.hxteascral.slimextra.addons.storage.Barrels barrels && args.length>1 && args[1].equalsIgnoreCase("viewdistance")){
            if(allowed(sender,"slimextra.storage.admin"))barrels.viewDistanceCommand(sender,args);
            else Presentation.chat(sender,"core","chat.root-7","<red>You do not have permission.</red>");
            return true;
        }
        if(definition.command().isEmpty()){
            if(args.length>1 && args[1].equals("reload") && allowed(sender,"slimextra.storage.admin")){module.reloadConfig();presentation.load();Presentation.chat(sender,"core","chat.root-12","Storage settings reloaded.");}
            else Presentation.chat(sender,"core","chat.root-13","Storage provides Small, Medium and Big barrels in the Slimefun guide.");return true;
        }
        if(!route.equals("utools") && args.length>1 && args[1].equalsIgnoreCase("reload"))presentation.load();
        return module.execute(definition.command(),sender,"sfe "+route,Arrays.copyOfRange(args,1,args.length));
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){
        if(!ready || command.getName().equalsIgnoreCase("tt"))return List.of();
        if(args.length==1){var values=new ArrayList<String>();for(var addon:ADDONS)if(!addon.id().equals("tinkertools")&&commandVisible(sender,addon))values.add(addon.id());if(allowed(sender,"slimextra.admin"))values.addAll(List.of("reload","status"));return values.stream().filter(s->s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();}
        if(args.length==2 && args[0].equalsIgnoreCase("storage") && modules.containsKey("storage") && (allowed(sender,"slimextra.storage.use") || allowed(sender,"slimextra.admin")) && allowed(sender,"slimextra.storage.admin"))
            return List.of("reload","viewdistance").stream().filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        if(args.length>1)for(var addon:ADDONS)if(addon.id().equalsIgnoreCase(args[0]) && !addon.command().isEmpty() && commandVisible(sender,addon) && modules.containsKey(addon.id()))return modules.get(addon.id()).complete(addon.command(),sender,"sfe "+addon.id(),Arrays.copyOfRange(args,1,args.length));return List.of();
    }
}
