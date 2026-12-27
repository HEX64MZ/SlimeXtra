package cz.hxteascral.slimextra.persistence;

import org.bukkit.configuration.ConfigurationSection;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;

/** Cached records with one ordered background writer. Bukkit objects never reach the writer thread. */
public final class RecordStore implements AutoCloseable {
    public interface Backend extends AutoCloseable {
        Map<String,String> load() throws Exception;
        void apply(Map<String,Change> changes) throws Exception;
        @Override void close() throws Exception;
    }
    public record Change(String value,long updatedAt){}
    private final Backend backend;
    private final Logger logger;
    private final ConcurrentMap<String,String> records=new ConcurrentHashMap<>();
    private final ConcurrentMap<String,Change> pending=new ConcurrentHashMap<>();
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"SlimeXtra-data");t.setDaemon(true);return t;});
    private volatile boolean ready;
    private volatile Throwable failure;
    public RecordStore(Backend backend,Logger logger){this.backend=backend;this.logger=logger;}
    public CompletableFuture<Void> open(long intervalMillis){
        return CompletableFuture.runAsync(()->{try{records.putAll(backend.load());ready=true;}catch(Exception e){throw new CompletionException(e);}},worker)
            .thenRun(()->worker.scheduleWithFixedDelay(this::flush,Math.max(250,intervalMillis),Math.max(250,intervalMillis),TimeUnit.MILLISECONDS));
    }
    public boolean ready(){return ready;}
    public String get(String key){return records.get(key);}
    public Map<String,String> snapshot(){return Map.copyOf(records);}
    public Set<String> keys(){return Set.copyOf(records.keySet());}
    public int size(){return records.size();}
    public Throwable failure(){return failure;}
    public void put(String key,String yaml){
        validateKey(key);Objects.requireNonNull(yaml);if(!ready)throw new IllegalStateException("Data store is not ready");
        if(!yaml.equals(records.put(key,yaml)))pending.put(key,new Change(yaml,System.currentTimeMillis()));
    }
    public void delete(String key){validateKey(key);records.remove(key);pending.put(key,new Change(null,System.currentTimeMillis()));}
    public static void validateKey(String key){
        if(key==null || key.length()>190 || !key.matches("[A-Za-z0-9_/-]+") || Arrays.stream(key.split("/",-1)).anyMatch(String::isEmpty))throw new IllegalArgumentException("Invalid data key: "+key);
    }
    private void flush(){
        Map<String,Change> batch=new LinkedHashMap<>();pending.forEach((key,value)->{if(pending.remove(key,value))batch.put(key,value);});
        if(batch.isEmpty())return;
        try{backend.apply(batch);failure=null;}catch(Exception error){
            batch.forEach(pending::putIfAbsent);
            if(failure==null)logger.log(Level.SEVERE,"SlimeXtra persistence failed; unsaved records remain queued for retry",error);
            failure=error;
        }
    }
    public CompletableFuture<Void> flushAsync(){return CompletableFuture.runAsync(this::flush,worker);}
    @Override public void close(){
        if(backend instanceof RecoverableBackend durable)try{durable.checkpoint(Map.copyOf(pending));}catch(Exception error){logger.log(Level.SEVERE,"Cannot checkpoint queued SlimeXtra records",error);}
        worker.execute(()->{flush();try{if(pending.isEmpty() && backend instanceof RecoverableBackend durable)durable.cleanCheckpoint();backend.close();}catch(Exception error){logger.log(Level.SEVERE,"Cannot close SlimeXtra data store",error);}});
        worker.shutdown();try{if(!worker.awaitTermination(15,TimeUnit.SECONDS))logger.severe("SlimeXtra data shutdown timed out; check database connectivity");}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
    }
    public static Backend backend(Path dataFolder,ConfigurationSection settings)throws Exception{
        String type=settings.getString("storage.type","local").toLowerCase(Locale.ROOT);
        if(type.equals("local"))return new LocalBackend(dataFolder.resolve(settings.getString("storage.local.directory","data")).normalize());
        if(!Set.of("h2","mysql","mariadb").contains(type))throw new IllegalArgumentException("storage.type must be local, h2, mysql or mariadb");
        String url=settings.getString("storage.database.url","");String driver;
        if(type.equals("h2")){
            driver="org.h2.Driver";Path file=dataFolder.resolve(settings.getString("storage.database.h2-file","data/database/slimextra")).toAbsolutePath().normalize();Files.createDirectories(file.getParent());
            if(url.isBlank())url="jdbc:h2:file:"+file+";MODE=MySQL;DB_CLOSE_ON_EXIT=FALSE";
        }else{
            driver=type.equals("mysql")?"com.mysql.cj.jdbc.Driver":"org.mariadb.jdbc.Driver";
            if(url.isBlank())url="jdbc:"+type+"://"+settings.getString("storage.database.host","localhost")+":"+settings.getInt("storage.database.port",3306)+"/"+settings.getString("storage.database.name","slimextra");
            int timeout=Math.clamp(settings.getInt("storage.database.connection-timeout-seconds",10),1,120)*1000;
            url+=(url.contains("?")?"&":"?")+"connectTimeout="+timeout+"&socketTimeout="+timeout;
        }
        return new JdbcBackend(driver,url,type.equals("h2")?"sa":settings.getString("storage.database.username","slimextra"),type.equals("h2")?"":settings.getString("storage.database.password",""));
    }
    public static final class LocalBackend implements Backend{
        private final Path root;
        public LocalBackend(Path root){this.root=root.toAbsolutePath().normalize();}
        @Override public Map<String,String> load()throws Exception{
            Files.createDirectories(root);Map<String,String> result=new HashMap<>();
            try(var paths=Files.walk(root)){for(Path p:paths.filter(Files::isRegularFile).filter(p->p.toString().endsWith(".yml")).toList()){
                String key=root.relativize(p).toString().replace('\\','/').replaceFirst("\\.yml$","");
                try{validateKey(key);result.put(key,Files.readString(p,StandardCharsets.UTF_8));}catch(IllegalArgumentException ignored){}
            }}return result;
        }
        @Override public void apply(Map<String,Change> changes)throws Exception{
            for(var entry:changes.entrySet()){
                validateKey(entry.getKey());Path target=root.resolve(entry.getKey()+".yml").normalize();
                if(!target.startsWith(root))throw new IllegalArgumentException("Data path escapes storage folder");
                if(entry.getValue().value()==null){Files.deleteIfExists(target);continue;}
                atomicWrite(target,entry.getValue().value());
            }
        }
        @Override public void close(){}
    }
    public static void atomicWrite(Path target,String content)throws Exception{
        Files.createDirectories(target.getParent());Path tmp=Files.createTempFile(target.getParent(),".slimextra-",".tmp");
        try{Files.writeString(tmp,content,StandardCharsets.UTF_8);try{Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException unsupported){Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}
    }
    public static final class JdbcBackend implements Backend{
        private final String driver,url,user,password;private Connection connection;
        public JdbcBackend(String driver,String url,String user,String password){this.driver=driver;this.url=url;this.user=user;this.password=password;}
        private Connection connection()throws Exception{
            if(connection==null || connection.isClosed() || !connection.isValid(2)){
                if(connection!=null)try{connection.close();}catch(SQLException ignored){}
                Class.forName(driver);connection=DriverManager.getConnection(url,user,password);
                try(var sql=connection.createStatement()){sql.executeUpdate("CREATE TABLE IF NOT EXISTS slimextra_records (record_key VARCHAR(191) PRIMARY KEY, payload LONGTEXT NOT NULL, updated_at BIGINT NOT NULL)");}
            }return connection;
        }
        @Override public Map<String,String> load()throws Exception{
            Map<String,String> result=new HashMap<>();try(var statement=connection().createStatement();var rows=statement.executeQuery("SELECT record_key,payload FROM slimextra_records")){while(rows.next())result.put(rows.getString(1),rows.getString(2));}return result;
        }
        @Override public void apply(Map<String,Change> changes)throws Exception{
            Connection c=connection();c.setAutoCommit(false);
            try(var update=c.prepareStatement("UPDATE slimextra_records SET payload=?, updated_at=? WHERE record_key=?");var insert=c.prepareStatement("INSERT INTO slimextra_records(record_key,payload,updated_at) VALUES(?,?,?)");var delete=c.prepareStatement("DELETE FROM slimextra_records WHERE record_key=?")){
                for(var entry:changes.entrySet()){
                    if(entry.getValue().value()==null){delete.setString(1,entry.getKey());delete.executeUpdate();continue;}
                    update.setString(1,entry.getValue().value());update.setLong(2,entry.getValue().updatedAt());update.setString(3,entry.getKey());
                    if(update.executeUpdate()==0){insert.setString(1,entry.getKey());insert.setString(2,entry.getValue().value());insert.setLong(3,entry.getValue().updatedAt());try{insert.executeUpdate();}catch(SQLIntegrityConstraintViolationException race){update.executeUpdate();}}
                }c.commit();
            }catch(Exception error){c.rollback();throw error;}finally{c.setAutoCommit(true);}
        }
        @Override public void close()throws SQLException{if(connection!=null)connection.close();}
    }
}
