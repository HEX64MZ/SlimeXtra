package cz.hxteascral.slimextra.addons.admin;

import cz.hxteascral.slimextra.addons.admin.SFAdminProfilerAccess.*;
import io.github.thebusybiscuit.slimefun4.core.services.profiler.SummaryOrderType;
import org.bukkit.configuration.ConfigurationSection;
import java.util.*;
import java.util.function.Function;

final class TimingsReport {
    static String template(ConfigurationSection config,String path,String fallback){
        if(config.isList(path))return String.join("\n",config.getStringList(path));
        return config.getString(path,fallback);
    }
    static String mode(SummaryOrderType order){return order.name().toLowerCase(Locale.ROOT);}
    static String millis(double nanos){return String.format(Locale.ROOT,"%.3f",nanos/1_000_000.0);}
    static List<Cost> sorted(List<Cost> costs,String mode){
        Comparator<Cost> comparator=Comparator.comparingDouble(c->mode.equals("average")?average(c):c.nanos());
        if(!mode.equals("lowest"))comparator=comparator.reversed();
        return costs.stream().sorted(comparator.thenComparing(Cost::id)).toList();
    }
    private static double average(Cost c){return c.nanos()/(double)Math.max(1,c.count());}
    static Map<String,String> values(Snapshot sample,ConfigurationSection config,Function<String,String> names){
        Map<String,String> values=new HashMap<>();
        int limit=Math.max(1,Math.min(100,config.getInt("ranks",5)));
        values.put("sfadmin_timings_ranks",String.valueOf(limit));
        String missing=template(config,"missing","&8No data");
        values.put("sfadmin_timings_sample_available",String.valueOf(sample!=null));
        values.put("sfadmin_timings_total_machines",sample==null?"0":String.valueOf(sample.machines().stream().mapToInt(Cost::count).sum()));
        values.put("sfadmin_timings_total_cost_ms",sample==null?"0.000":millis(sample.machines().stream().mapToLong(Cost::nanos).sum()));
        for(String mode:List.of("highest","average","lowest")){
            var ranked=sample==null?List.<Cost>of():sorted(sample.machines(),mode);
            for(int i=1;i<=limit;i++){
                String suffix=mode+"_"+i;
                if(i>ranked.size()){
                    for(String field:List.of("cost","name","id","count","total_ms","average_ms","value_ms"))values.put("sfadmin_timings_"+field+"_"+suffix,missing);
                    continue;
                }
                Cost cost=ranked.get(i-1);
                Map<String,String> row=Map.of("rank",String.valueOf(i),"machine",names.apply(cost.id()),"item",cost.id(),
                        "count",String.valueOf(cost.count()),"total_ms",millis(cost.nanos()),"average_ms",millis(average(cost)),
                        "cost_ms",millis(mode.equals("average")?average(cost):cost.nanos()));
                values.put("sfadmin_timings_cost_"+suffix,MenuConfig.replace(template(config,"machine-row","&e%rank%. &f%machine% &7x%count%: &e%cost_ms% ms"),row));
                for(var field:Map.of("name","machine","id","item","count","count","total_ms","total_ms","average_ms","average_ms","value_ms","cost_ms").entrySet())values.put("sfadmin_timings_"+field.getKey()+"_"+suffix,row.get(field.getValue()));
            }
        }
        return values;
    }
    static List<String> render(ConfigurationSection config,String mode,Map<String,String> values,Snapshot sample){
        Map<String,String> context=new HashMap<>(values);context.put("mode",mode);
        List<String> output=new ArrayList<>();
        output.add(template(config,"titles."+mode,"&6Slimefun timings: %mode%"));
        if(config.isList("messages."+mode))output.addAll(config.getStringList("messages."+mode));
        else output.add(template(config,"messages."+mode,""));
        List<String> rendered=new ArrayList<>();
        for(String line:output){
            if(line.equals("%chunks%")||line.equals("%plugins%")){
                if(sample==null)continue;
                var costs=line.equals("%chunks%")?sample.chunks():sample.plugins();
                String template=template(config,line.equals("%chunks%")?"chunk-row":"plugin-row","&7%item%: %total_ms% ms (%count% machines)");
                for(Cost cost:sorted(costs,mode).stream().limit(Math.max(1,Math.min(100,config.getInt("ranks",5)))).toList()){
                    var row=new HashMap<>(context);row.putAll(Map.of("item",cost.id(),"count",String.valueOf(cost.count()),"total_ms",millis(cost.nanos())));
                    rendered.addAll(MenuConfig.renderLines(template,row));
                }
            }else rendered.addAll(MenuConfig.renderLines(line,context));
        }
        return rendered;
    }
}
