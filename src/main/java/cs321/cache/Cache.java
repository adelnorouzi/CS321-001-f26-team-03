package cs321.cache;

import java.util.LinkedHashMap;
import java.util.Map;

public class Cache<K, V> {

    private final int maxCapacity;
    private final LinkedHashMap<K, V> map;
    private long hits;
    private long misses;

    public Cache(int maxCapacity) {
        if (maxCapacity <= 0) {
            throw new IllegalArgumentException("Cache capacity must be positive.");
        }
        this.maxCapacity = maxCapacity;
        this.hits = 0;
        this.misses = 0;
        this.map = new LinkedHashMap<K, V>(maxCapacity, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > Cache.this.maxCapacity;
            }
        };
    }

    public V get(K key) {
        V value = map.get(key);
        if (value != null) {
            hits++;
        } else {
            misses++;
        }
        return value;
    }

    public void put(K key, V value) {
        map.put(key, value);
    }

    public void remove(K key) {
        map.remove(key);
    }

    public void clear() {
        map.clear();
        hits = 0;
        misses = 0;
    }

    public int size() {
        return map.size();
    }

    public int getCapacity() {
        return maxCapacity;
    }

    public long getHits() {
        return hits;
    }

    public long getMisses() {
        return misses;
    }

    public long getReferences() {
        return hits + misses;
    }

    public double getHitRate() {
        long refs = getReferences();
        return refs == 0 ? 0.0 : (hits * 100.0) / refs;
    }
}
