package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.Holder;

/**
 * A map Forge 1.20.1 keyed by registry delegates ({@code Holder.Reference<Block>}) that 1.21.1 keys by the object itself ({@code BlockColors.blockColors},
 * {@code ItemColors.itemColors}), seen the way a 1.20.1 mod used it: a delegate key (or the plain object) reads and writes the entry of its value, and the
 * keys come out as delegates. Reads and writes go through to the real map.
 */
public final class HolderKeyedMap<T, V> extends AbstractMap<Object, V> {
    private final Map<T, V> real;
    private final Function<T, ? extends Holder<T>> holderOf;

    public HolderKeyedMap(Map<T, V> real, Function<T, ? extends Holder<T>> holderOf) {
        this.real = real;
        this.holderOf = holderOf;
    }

    private static Object unwrap(Object key) {
        return key instanceof Holder<?> h ? h.value() : key;
    }

    @Override
    public V get(Object key) {
        return real.get(unwrap(key));
    }

    @Override
    public boolean containsKey(Object key) {
        return real.containsKey(unwrap(key));
    }

    @Override
    @SuppressWarnings("unchecked")
    public V put(Object key, V value) {
        return real.put((T) unwrap(key), value);
    }

    @Override
    public V remove(Object key) {
        return real.remove(unwrap(key));
    }

    @Override
    public int size() {
        return real.size();
    }

    @Override
    public void clear() {
        real.clear();
    }

    @Override
    public Set<Entry<Object, V>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<Object, V>> iterator() {
                Iterator<Entry<T, V>> it = real.entrySet().iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public Entry<Object, V> next() {
                        Entry<T, V> e = it.next();
                        return new Entry<>() {
                            @Override
                            public Object getKey() {
                                return holderOf.apply(e.getKey());
                            }

                            @Override
                            public V getValue() {
                                return e.getValue();
                            }

                            @Override
                            public V setValue(V value) {
                                return e.setValue(value);
                            }
                        };
                    }

                    @Override
                    public void remove() {
                        it.remove();
                    }
                };
            }

            @Override
            public int size() {
                return real.size();
            }
        };
    }
}
