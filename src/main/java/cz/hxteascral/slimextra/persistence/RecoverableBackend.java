package cz.hxteascral.slimextra.persistence;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.*;
import java.util.*;

/** Write-ahead recovery for an unavailable database; legacy local records import only when missing. */
public final class RecoverableBackend implements RecordStore.Backend {
    private static final Gson JSON=new Gson();
    private final RecordStore.Backend delegate;
    private final Path localRoot,journal,shutdown;
    private final boolean importLocal;
    public RecoverableBackend(RecordStore.Backend delegate,Path localRoot,boolean importLocal){
        this.delegate=delegate;this.localRoot=localRoot;this.importLocal=importLocal;
        journal=localRoot.resolve(".journal/pending.json");shutdown=localRoot.resolve(".journal/shutdown.json");
    }
    private Map<String,RecordStore.Change> read(Path path)throws Exception{
        if(!Files.isRegularFile(path))return new LinkedHashMap<>();
        Map<String,RecordStore.Change> data=JSON.fromJson(Files.readString(path),new TypeToken<Map<String,RecordStore.Change>>(){}.getType());
        if(data==null)throw new IllegalStateException("Empty recovery journal: "+path);
        for(var e:data.entrySet()){RecordStore.validateKey(e.getKey());Objects.requireNonNull(e.getValue());}
        return data;
    }
    private static void merge(Map<String,RecordStore.Change> target,Map<String,RecordStore.Change> changes){
        changes.forEach((key,value)->target.merge(key,value,(a,b)->a.updatedAt()>b.updatedAt()?a:b));
    }
    @Override public Map<String,String> load()throws Exception{
        Map<String,String> result=delegate.load();Map<String,RecordStore.Change> recovery=read(journal);merge(recovery,read(shutdown));
        if(importLocal)for(var entry:new RecordStore.LocalBackend(localRoot).load().entrySet()){
            String key=entry.getKey();boolean record=key.startsWith("players/") || key.startsWith("tinkertools/players/") || key.startsWith("holograms/preferences/") || key.startsWith("blocks/") || key.equals("admin/player-names");
            if(record && !result.containsKey(key) && !recovery.containsKey(key))recovery.put(key,new RecordStore.Change(entry.getValue(),System.currentTimeMillis()));
        }
        if(!recovery.isEmpty()){
            apply(recovery);for(var entry:recovery.entrySet())if(entry.getValue().value()==null)result.remove(entry.getKey());else result.put(entry.getKey(),entry.getValue().value());
        }
        Files.deleteIfExists(shutdown);return result;
    }
    @Override public void apply(Map<String,RecordStore.Change> changes)throws Exception{
        Map<String,RecordStore.Change> batch=read(journal);merge(batch,changes);
        RecordStore.atomicWrite(journal,JSON.toJson(batch));delegate.apply(batch);Files.deleteIfExists(journal);
    }
    public void checkpoint(Map<String,RecordStore.Change> changes)throws Exception{
        if(!changes.isEmpty())RecordStore.atomicWrite(shutdown,JSON.toJson(changes));
    }
    public void cleanCheckpoint()throws Exception{Files.deleteIfExists(shutdown);}
    @Override public void close()throws Exception{delegate.close();}
}
