package cz.hxteascral.slimextra.addons.tinkertools.admin;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.commands.subs.ReloadCommand;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class AdminMenu implements Listener {
    private static final Map<UUID,Prompt> prompts=new ConcurrentHashMap<>();
    public AdminMenu() {
        MenuMessages.reload();
        for (String name:List.of("main_menu.yml","xp_kill_menu.yml","xp_mine_menu.yml","modifiers_menu.yml")) {
            String resource="menus/"+name;
            if (!new File(MineTinker.getPlugin().getDataFolder(),resource).exists()) MineTinker.getPlugin().saveResource(resource,false);
        }
    }
    private record Prompt(Session session,boolean add) {}
    private static final class Session implements InventoryHolder {
        final UUID owner;
        final XpDraft xp=new XpDraft();
        final Map<Modifier,Boolean> modifiers=new HashMap<>();
        List<String> entries=List.of();
        List<Modifier> mods=List.of();
        String section="";
        int page;
        MenuLayout layout;
        Inventory inventory;
        Session(Player player) { owner=player.getUniqueId(); }
        public Inventory getInventory() { return inventory; }
    }
    public static void open(Player player) {
        prompts.remove(player.getUniqueId());
        if (player.hasPermission("slimextra.tinkertools.admin")) show(player,new Session(player),"",0);
    }
    private static String text(Player player,String key) { return MenuMessages.get(player,key); }
    private static String file(String section) {
        return section.isEmpty()?"main_menu.yml":section.equals("Modifiers")?"modifiers_menu.yml":section.equals(XpDraft.MINE)?"xp_mine_menu.yml":"xp_kill_menu.yml";
    }
    private static void show(Player player,Session session,String section,int page) {
        try {
            MenuMessages.reload();
            MenuLayout layout=MenuLayout.load(file(section),section.isEmpty(),section.equals("Modifiers"));
            session.section=section; session.page=page; session.layout=layout;
            refreshEntries(session);
            session.inventory=Bukkit.createInventory(session,layout.size,
                MenuMessages.format(layout.title(player,values(session))));
            render(player,session);
            player.openInventory(session.inventory);
        } catch (Exception error) {
            MineTinker.getPlugin().getLogger().log(java.util.logging.Level.SEVERE,"Cannot load menus/"+file(section),error);
            MenuMessages.send(player,"MenuFailed");
        }
    }
    private static void refreshEntries(Session s) {
        if (s.section.equals("Modifiers")) s.mods=ModManager.instance().getAllMods().stream().sorted(Comparator.comparing(Modifier::getKey)).toList();
        else if (!s.section.isEmpty()) s.entries=s.xp.entries(MineTinker.getPlugin().getConfig(),s.section);
        int count=s.section.equals("Modifiers")?s.mods.size():s.entries.size();
        if (!s.section.isEmpty()) s.page=Math.max(0,Math.min(s.page,Math.max(0,(count-1)/s.layout.entries.size())));
    }
    private static Map<String,String> values(Session s) {
        int count=s.section.equals("Modifiers")?s.mods.size():s.entries.size();
        return Map.of("page",Integer.toString(s.page+1),"pages",Integer.toString(s.section.isEmpty()?1:Math.max(1,(count+s.layout.entries.size()-1)/s.layout.entries.size())));
    }
    private static void render(Player player,Session s) {
        refreshEntries(s);
        Map<String,String> values=values(s);
        s.layout.background(s.inventory,player,values);
        if (!s.section.isEmpty()) for (int i=0;i<s.layout.entries.size();i++) {
            int index=s.page*s.layout.entries.size()+i;
            Map<String,String> entry=new HashMap<>(values);
            if (s.section.equals("Modifiers")) {
                if (index>=s.mods.size()) break;
                Modifier mod=s.mods.get(index);
                entry.put("id",mod.getKey()); entry.put("name",mod.getName(player));
                entry.put("description",cz.hxteascral.slimextra.addons.tinkertools.slimefun.ModifierText.summary(mod,player));
                entry.put("state",text(player,s.modifiers.getOrDefault(mod,mod.isAllowed())?"Enabled":"Disabled"));
                entry.put("icon",mod.getModItem().getType().name());
            } else {
                if (index>=s.entries.size()) break;
                String key=s.entries.get(index);
                entry.put("id",key);
                entry.put("value",XpDraft.format(s.xp.value(MineTinker.getPlugin().getConfig(),s.section,key)));
                Material icon=Material.matchMaterial(s.section.equals(XpDraft.KILL)?key+"_SPAWN_EGG":key);
                entry.put("icon",icon!=null && icon.isItem() && !icon.isAir()?icon.name():"PAPER");
            }
            s.inventory.setItem(s.layout.entries.get(i),s.layout.item("entry",player,entry));
        }
        int count=s.section.equals("Modifiers")?s.mods.size():s.entries.size();
        s.layout.buttons.forEach((button,slot)->{
            if (button.equals("previous") && s.page==0) return;
            if (button.equals("next") && (s.page+1)*s.layout.entries.size()>=count) return;
            s.inventory.setItem(slot,s.layout.item("buttons."+button,player,values));
        });
    }
    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session s)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!s.owner.equals(player.getUniqueId()) || !player.hasPermission("slimextra.tinkertools.admin")) { player.closeInventory(); return; }
        int slot=event.getRawSlot();
        if (slot<0 || slot>=s.layout.size || (!event.isLeftClick() && !event.isRightClick())) return;
        Inventory original=s.inventory;
        boolean left=event.isLeftClick();
        boolean shift=event.isShiftClick();
        Bukkit.getScheduler().runTask(MineTinker.getPlugin(),()->{
            if (player.isOnline() && player.hasPermission("slimextra.tinkertools.admin") && player.getOpenInventory().getTopInventory()==original)
                click(player,s,slot,left,shift);
        });
    }
    private static void click(Player player,Session s,int slot,boolean left,boolean shift) {
        if (shift && (s.section.isEmpty() || s.section.equals("Modifiers") || !s.layout.entries.contains(slot))) return;
        String action=s.layout.action(slot);
        if (s.section.isEmpty()) {
            switch (action) {
                case "kill" -> show(player,s,XpDraft.KILL,0);
                case "mine" -> show(player,s,XpDraft.MINE,0);
                case "modifiers" -> show(player,s,"Modifiers",0);
                case "reload" -> { new ReloadCommand().reload(player,true); MenuMessages.send(player,"Reloaded"); open(player); }
            }
            return;
        }
        switch (action) {
            case "reset" -> { s.xp.clear(); s.modifiers.clear(); }
            case "back" -> { s.xp.clear(); s.modifiers.clear(); show(player,s,"",0); return; }
            case "previous" -> { if (s.page>0) show(player,s,s.section,s.page-1); return; }
            case "next" -> {
                int count=s.section.equals("Modifiers")?s.mods.size():s.entries.size();
                if ((s.page+1)*s.layout.entries.size()<count) show(player,s,s.section,s.page+1);
                return;
            }
            case "add","remove" -> {
                if (action.equals("add")?left:!left) beginPrompt(player,s,action.equals("add"));
                return;
            }
            case "save" -> {
                try { save(s); MenuMessages.send(player,"Saved"); }
                catch (Exception error) {
                    MineTinker.getPlugin().getLogger().log(java.util.logging.Level.SEVERE,"Cannot save admin settings",error);
                    MenuMessages.send(player,"SaveFailed");
                }
            }
            default -> {
                int position=s.layout.entries.indexOf(slot);
                if (position<0) return;
                int index=s.page*s.layout.entries.size()+position;
                if (s.section.equals("Modifiers")) {
                    if (index<s.mods.size()) s.modifiers.put(s.mods.get(index),left);
                } else if (index<s.entries.size()) s.xp.adjust(MineTinker.getPlugin().getConfig(),s.section,s.entries.get(index),left?-1:1,shift);
            }
        }
        render(player,s);
    }
    private static void beginPrompt(Player player,Session s,boolean add) {
        prompts.put(player.getUniqueId(),new Prompt(s,add));
        player.closeInventory();
        MenuMessages.send(player,(s.section.equals(XpDraft.MINE)?"Block":"Mob")+(add?"AddPrompt":"RemovePrompt"));
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void chat(AsyncPlayerChatEvent event) {
        UUID id=event.getPlayer().getUniqueId();
        Prompt prompt=prompts.get(id);
        if (prompt==null) return;
        event.setCancelled(true);
        String input=event.getMessage();
        Bukkit.getScheduler().runTask(MineTinker.getPlugin(),()->{
            if (prompts.get(id)!=prompt) return;
            Player player=event.getPlayer();
            if (!player.isOnline() || !player.hasPermission("slimextra.tinkertools.admin")) { prompts.remove(id,prompt); return; }
            Session s=prompt.session();
            if (input.trim().equalsIgnoreCase("cancel")) {
                prompts.remove(id,prompt);
                MenuMessages.send(player,"Cancelled");
                show(player,s,s.section,s.page);
                return;
            }
            String key=XpDraft.parse(input,s.section.equals(XpDraft.MINE));
            if (key==null) { MenuMessages.send(player,"InvalidId"); return; }
            boolean exists=s.xp.entries(MineTinker.getPlugin().getConfig(),s.section).contains(key);
            if (prompt.add()?exists:!exists) { MenuMessages.send(player,exists?"AlreadyExists":"NotFound"); return; }
            if (prompt.add()) s.xp.add(key,s.layout.initialXp()); else s.xp.remove(key);
            prompts.remove(id,prompt);
            MenuMessages.send(player,prompt.add()?"Added":"Removed",Map.of("id",key));
            show(player,s,s.section,s.page);
        });
    }
    private static void save(Session s) throws Exception {
        if (s.xp.dirty()) {
            var cfg=MineTinker.getPlugin().getConfig();
            var patch=s.xp.patch(cfg,s.section);
            SettingsFile.save(new File(MineTinker.getPlugin().getDataFolder(),"config.yml"),patch);
            MineTinker.getPlugin().reloadConfig();
            s.xp.clear();
        }
        for (var entry:new HashMap<>(s.modifiers).entrySet()) {
            Modifier mod=entry.getKey();
            SettingsFile.save(new File(MineTinker.getPlugin().getDataFolder(),"Modifiers/"+mod.getFileName()),Map.of("Allowed",entry.getValue()));
            ConfigurationManager.getConfig(mod).set("Allowed",entry.getValue());
            s.modifiers.remove(mod);
        }
        ModManager.instance().reload();
    }
    @EventHandler public void quit(PlayerQuitEvent event) { prompts.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void disable(org.bukkit.event.server.PluginDisableEvent event) {
        if (event.getPlugin()==MineTinker.getPlugin()) prompts.clear();
    }
    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Session) event.setCancelled(true);
    }
}
