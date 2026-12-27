package cz.hxteascral.slimextra.addons.tinkertools.admin;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.configuration.file.FileConfiguration;
import java.util.*;

public final class XpDraft {
    public static final String MINE="ExtraExpPerBlock", KILL="ExtraExpPerEntityDeath";
    private final Map<String,Double> changes=new HashMap<>();
    private final Set<String> removed=new HashSet<>();
    public static String exclusions(String section) { return "AdminMenu.RemovedEntries."+section; }
    public static double xp(FileConfiguration config,String section,String key) {
        return config.getStringList(exclusions(section)).contains(key)?0:config.getDouble(section+"."+key,0);
    }
    public static double miningXp(FileConfiguration config, String key) {
        return java.math.BigDecimal.valueOf(config.getDouble("ExpPerBlockBreak"))
                .add(java.math.BigDecimal.valueOf(xp(config, MINE, key))).doubleValue();
    }
    static String parse(String input,boolean mine) { return parse(input,mine,Material::isBlock); }
    static String parse(String input,boolean mine,java.util.function.Predicate<Material> isBlock) {
        String id=input.trim().toUpperCase(Locale.ROOT);
        if (id.startsWith("MINECRAFT:")) id=id.substring(10);
        if (!id.matches("[A-Z0-9_]+")) return null;
        if (mine) {
            Material material=Material.matchMaterial(id);
            return material!=null && isBlock.test(material) && material!=Material.AIR && material!=Material.CAVE_AIR && material!=Material.VOID_AIR?material.name():null;
        }
        try {
            EntityType type=EntityType.valueOf(id);
            return type.isAlive() && type!=EntityType.PLAYER ? type.name():null;
        } catch (IllegalArgumentException invalid) { return null; }
    }
    List<String> entries(FileConfiguration config,String section) {
        Set<String> keys=new TreeSet<>();
        var saved=config.getConfigurationSection(section);
        if (saved!=null) for (String key:saved.getKeys(false)) if (saved.get(key) instanceof Number) keys.add(key);
        keys.removeAll(config.getStringList(exclusions(section)));
        keys.addAll(changes.keySet()); keys.removeAll(removed);
        return List.copyOf(keys);
    }
    double value(FileConfiguration config,String section,String key) { return changes.getOrDefault(key, MINE.equals(section) ? miningXp(config,key) : xp(config,section,key)); }
    void adjust(FileConfiguration config,String section,String key,int delta) {
        adjust(config,section,key,delta,false);
    }
    void adjust(FileConfiguration config,String section,String key,int delta,boolean fractional) {
        java.math.BigDecimal current=java.math.BigDecimal.valueOf(value(config,section,key));
        java.math.BigDecimal next;
        if (fractional) {
            var whole=current.setScale(0,java.math.RoundingMode.DOWN);
            var fraction=current.subtract(whole).abs().add(java.math.BigDecimal.valueOf(delta,2));
            fraction=fraction.max(java.math.BigDecimal.ZERO).min(new java.math.BigDecimal("0.99"));
            next=current.signum()<0?whole.subtract(fraction):whole.add(fraction);
        } else next=current.add(java.math.BigDecimal.valueOf(delta));
        changes.put(key,next.max(java.math.BigDecimal.valueOf(Integer.MIN_VALUE)).min(java.math.BigDecimal.valueOf(Integer.MAX_VALUE)).doubleValue());
    }
    static String format(double value) { return String.format(Locale.ROOT,"%.2f",value); }
    void add(String key,double value) { removed.remove(key); changes.put(key,value); }
    void remove(String key) { changes.remove(key); removed.add(key); }
    void clear() { changes.clear(); removed.clear(); }
    Map<String,Object> patch(FileConfiguration config,String section) {
        Map<String,Object> patch=new HashMap<>();
        changes.forEach((key,value) -> {
            double stored = MINE.equals(section)
                    ? java.math.BigDecimal.valueOf(value)
                        .subtract(java.math.BigDecimal.valueOf(config.getDouble("ExpPerBlockBreak"))).doubleValue()
                    : value;
            patch.put(section+"."+key,stored);
        });
        Set<String> excluded=new TreeSet<>(config.getStringList(exclusions(section)));
        excluded.addAll(removed); excluded.removeAll(changes.keySet());
        for (String key:removed) patch.put(section+"."+key,null);
        patch.put(exclusions(section),List.copyOf(excluded));
        return patch;
    }
    boolean dirty() { return !changes.isEmpty() || !removed.isEmpty(); }
}
