package com.genshincraft.model3d;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Thread-safe bounded Least-Recently-Used (LRU) cache with an eviction callback
 * so 3D character meshes, weapons, skill objects, and their 4-16 MB GPU diffuse textures
 * stay strictly memory-bounded across long sessions instead of accumulating forever.
 */
public final class BoundedLruCache<K, V> {
    private final int maxEntries;
    private final LinkedHashMap<K, V> map;
    private final BiConsumer<K, V> onEvict;

    public BoundedLruCache(int maxEntries, BiConsumer<K, V> onEvict) {
        if (maxEntries < 1) throw new IllegalArgumentException("maxEntries must be >= 1");
        this.maxEntries = maxEntries;
        this.onEvict = onEvict;
        this.map = new LinkedHashMap<>(Math.min(64, maxEntries + 2), 0.75f, true);
    }

    public int maxEntries() {
        return maxEntries;
    }

    public synchronized int size() {
        return map.size();
    }

    public synchronized V getIfPresent(K key) {
        return map.get(key);
    }

    public synchronized boolean containsKey(K key) {
        return map.containsKey(key);
    }

    /**
     * Returns the cached value (marking it most-recently-used), or computes, inserts,
     * and evicts the least-recently-used entry if capacity is exceeded.
     */
    public V getOrLoad(K key, Function<K, V> loader) {
        synchronized (this) {
            if (map.containsKey(key)) {
                return map.get(key);
            }
        }
        V loaded = loader.apply(key);
        K evictedKey = null;
        V evictedVal = null;
        synchronized (this) {
            if (map.containsKey(key)) {
                return map.get(key);
            }
            map.put(key, loaded);
            if (map.size() > maxEntries) {
                var it = map.entrySet().iterator();
                if (it.hasNext()) {
                    Map.Entry<K, V> oldest = it.next();
                    evictedKey = oldest.getKey();
                    evictedVal = oldest.getValue();
                    it.remove();
                }
            }
        }
        if (evictedKey != null && onEvict != null) {
            onEvict.accept(evictedKey, evictedVal);
        }
        return loaded;
    }

    /** Clears all cached entries and fires {@code onEvict} for every cleared entry. */
    public void clear() {
        List<Map.Entry<K, V>> removed;
        synchronized (this) {
            if (map.isEmpty()) return;
            removed = new ArrayList<>(map.entrySet());
            map.clear();
        }
        if (onEvict != null) {
            for (Map.Entry<K, V> e : removed) {
                onEvict.accept(e.getKey(), e.getValue());
            }
        }
    }
}
