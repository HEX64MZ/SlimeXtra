package cz.hxteascral.slimextra.addons.tinkertools.utils;

import java.util.ArrayList;
import java.util.IdentityHashMap;

/** Coalesces derived display updates; underlying gameplay state is still written immediately. */
public final class DeferredUpdates<T> {
    private final IdentityHashMap<T,Runnable> pending=new IdentityHashMap<>();
    private int depth;
    public Scope begin() {
        depth++;
        return new Scope(this::finish);
    }
    public void submit(T key,Runnable update) {
        if (depth==0) update.run(); else pending.put(key,update);
    }
    private void finish() {
        if (--depth!=0) return;
        var updates=new ArrayList<>(pending.values());
        pending.clear();
        RuntimeException failure=null;
        for (Runnable update:updates) {
            try { update.run(); }
            catch (RuntimeException error) {
                if (failure==null) failure=error; else if (failure!=error) failure.addSuppressed(error);
            }
        }
        if (failure!=null) throw failure;
    }
    public static final class Scope implements AutoCloseable {
        private final Runnable finish;
        private boolean closed;
        private Scope(Runnable finish) { this.finish=finish; }
        @Override public void close() {
            if (!closed) { closed=true; finish.run(); }
        }
    }
}
