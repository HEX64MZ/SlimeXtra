package cz.hxteascral.slimextra.addons.admin;

import io.github.thebusybiscuit.slimefun4.core.services.profiler.SlimefunProfiler;
import java.lang.reflect.Method;

import java.util.*;

/** Read-only bridge to the profiler's protected snapshot API. */
public final class SFAdminProfilerAccess {
    private SFAdminProfilerAccess(){}
    public record Cost(String id,long nanos,int count){}
    public record Snapshot(List<Cost> machines,List<Cost> chunks,List<Cost> plugins){}
    private static final Map<String,Method> READERS=new HashMap<>();
    static {
        try {
            for(String name:List.of("getByItem","getByChunk","getByPlugin","getBlocksOfId","getBlocksInChunk","getBlocksFromPlugin")){
                Method method=SlimefunProfiler.class.getDeclaredMethod(name,name.startsWith("getBlocks")?new Class<?>[]{String.class}:new Class<?>[]{});
                method.setAccessible(true);READERS.put(name,method);
            }
        }catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    private static Object read(SlimefunProfiler profiler,String name,Object... args){
        try {return READERS.get(name).invoke(profiler,args);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot read Slimefun timings: "+name,e);}
    }
    @SuppressWarnings("unchecked")
    private static List<Cost> costs(SlimefunProfiler profiler,String times,String count){
        var entries=(Map<String,Long>)read(profiler,times);
        return entries.entrySet().stream().map(e->new Cost(e.getKey(),e.getValue(),(int)read(profiler,count,e.getKey()))).toList();
    }
    public static Snapshot capture(SlimefunProfiler profiler){
        return new Snapshot(costs(profiler,"getByItem","getBlocksOfId"),costs(profiler,"getByChunk","getBlocksInChunk"),costs(profiler,"getByPlugin","getBlocksFromPlugin"));
    }
}
