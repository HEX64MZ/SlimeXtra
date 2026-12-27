package cz.hxteascral.slimextra.addons.tinkertools.utils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

public final class OwnerIndex<K,V> {
    private final Map<K,LinkedHashSet<V>> owners=new HashMap<>();
    public void add(K key,V value) { owners.computeIfAbsent(key,ignored->new LinkedHashSet<>()).add(value); }
    public void remove(K key,V value) {
        var values=owners.get(key);
        if (values!=null && values.remove(value) && values.isEmpty()) owners.remove(key);
    }
    public V get(K key) {
        var values=owners.get(key);
        return values==null?null:values.iterator().next();
    }
}
