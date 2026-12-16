package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.List;
import java.util.stream.Stream;

/**
 * Runtime side of the loader's {@code BiomeSourceSuper1192Pass}: the biomes a 1.18.2 / 1.19.2 biome source handed to {@code BiomeSource}'s old
 * constructor (a stream or a list), kept by the source and answered from its {@code collectPossibleBiomes()}.
 */
public final class BiomeSources1192 {
    private BiomeSources1192() {}

    /** The old constructor's argument as a list (a stream is read once, as the old constructor did). */
    public static List<?> biomes(Object streamOrList) {
        if (streamOrList instanceof java.util.function.Supplier<?> lazy) return new LazyBiomes(lazy);
        if (streamOrList instanceof Stream<?> s) return s.distinct().toList();
        if (streamOrList instanceof List<?> l) return List.copyOf(l);
        return List.of();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Stream stream(List biomes) {
        return biomes == null ? Stream.empty() : biomes.stream();
    }

    /** Forge 1.19.2's {@code BiomeSource(Supplier)}: the list is asked for on first use and kept, as Forge's memoized supplier did. */
    private static final class LazyBiomes extends java.util.AbstractList<Object> {
        private final java.util.function.Supplier<?> supplier;
        private volatile List<?> list;

        LazyBiomes(java.util.function.Supplier<?> supplier) {
            this.supplier = supplier;
        }

        private List<?> list() {
            List<?> l = list;
            if (l == null) list = l = biomes(supplier.get());
            return l;
        }

        @Override
        public Object get(int index) {
            return list().get(index);
        }

        @Override
        public int size() {
            return list().size();
        }
    }
}
