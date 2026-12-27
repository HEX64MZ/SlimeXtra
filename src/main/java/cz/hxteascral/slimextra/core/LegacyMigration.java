package cz.hxteascral.slimextra.core;

import cz.hxteascral.slimextra.SlimeXtra;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;

/** Copy-only migration. A populated SlimeXtra destination always wins. */
public final class LegacyMigration {
    private LegacyMigration(){}
    public static String rewrite(String text){
        for(var entry:Map.of("sfadmin.","slimextra.admin-tools.","sfholo.","slimextra.holograms.","headlimiter.","slimextra.headlimiter.","tinkertools.","slimextra.tinkertools.","minetinker.","slimextra.tinkertools.").entrySet())
            text=text.replaceAll("(?<![A-Za-z0-9_.])"+java.util.regex.Pattern.quote(entry.getKey()),java.util.regex.Matcher.quoteReplacement(entry.getValue()));
        return text.replace("/sfadmin","/sfe admin").replace("/sfholo","/sfe holograms").replace("/headlimiter","/sfe headlimiter").replace("/hl ","/sfe headlimiter ")
            .replace("[console] sfadmin ","[console] sfe admin ").replace("[player] sfadmin ","[player] sfe admin ");
    }
    public static void run(SlimeXtra host)throws Exception{
        if(!host.getConfig().getBoolean("migration.import-legacy",true))return;
        Path root=host.getDataFolder().toPath(),plugins=root.getParent();List<String> imported=new ArrayList<>();
        for(var definition:SlimeXtra.ADDONS){
            List<String> names=host.getConfig().getStringList("migration.legacy-folders."+definition.id());
            if(names.isEmpty())names=List.of(definition.legacyName());
            for(String name:names){
                Path old=plugins.resolve(name).normalize();if(!old.getParent().equals(plugins.normalize()) || old.equals(root) || !Files.isDirectory(old))continue;
                // Never run an old standalone plugin beside its merged version.
                if(host.getServer().getPluginManager().getPlugin(name)!=null)throw new IllegalStateException("Remove the standalone "+name+" JAR before starting SlimeXtra; its folder will be copied automatically");
                try(var walk=Files.walk(old)){
                    for(Path source:walk.filter(Files::isRegularFile).filter(p->!Files.isSymbolicLink(p)).toList()){
                        Path relative=old.relativize(source);String first=relative.getName(0).toString();
                        if(source.toString().endsWith(".jar") || source.toString().endsWith(".class"))continue;
                        Path destination;
                        if(definition.id().equals("tinkertools") && first.equalsIgnoreCase("PlayerConfigs"))
                            destination=host.dataFile("tinkertools/players/"+relative.subpath(1,relative.getNameCount())).toPath();
                        else if(definition.id().equals("tinkertools") && first.equals("contributor-profile-cache.json"))destination=host.dataFile("tinkertools/cache/contributor-profile-cache.json").toPath();
                        else if(first.equals("player-names.yml"))destination=host.dataFile(definition.id()+"/player-names.yml").toPath();
                        else if(Set.of("data","logs","cache","userdata","players").contains(first.toLowerCase(Locale.ROOT)) || first.endsWith(".db"))destination=host.dataFile(definition.id()+"/legacy/"+relative).toPath();
                        else destination=root.resolve("addons").resolve(definition.folder()).resolve(relative);
                        if(Files.exists(destination))continue;
                        Files.createDirectories(destination.getParent());
                        if(source.toString().endsWith(".yml") || source.toString().endsWith(".yaml")){
                            String text=Files.readString(source,StandardCharsets.UTF_8);
                            String yaml=definition.id().equals("utools") ? text.replace("/sft reload","/sfe utools reload") : rewrite(text);
                            new YamlConfiguration().loadFromString(yaml);
                            Files.writeString(destination,yaml,StandardCharsets.UTF_8);
                        }
                        else Files.copy(source,destination);
                        imported.add(source+" -> "+destination);
                    }
                }
            }
        }
        if(!imported.isEmpty()){
            YamlConfiguration report=new YamlConfiguration();report.set("copied-at",java.time.Instant.now().toString());report.set("files",imported);
            Path path=host.dataFile("migration/report.yml").toPath();Files.createDirectories(path.getParent());report.save(path.toFile());
            host.getLogger().info("Imported "+imported.size()+" legacy files without changing originals. See data/migration/report.yml.");
        }
    }
}
