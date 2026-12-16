package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceKey;

/**
 * Data pack registries a 1.20.1 mod declared with its own network codec. Forge 1.20.1 always sent such a registry's entries, written with that codec, and
 * the client only ever read what the server wrote. 1.21.1 adds "known packs": when the client has the same data pack, the server sends nothing and the
 * client reads the pack's JSON files with the network codec. A network codec made only for the wire fails on them (a required field the files never have,
 * or the full codec's reference to a registry the client does not have, such as structures). These registries are sent in full, as in 1.20.1
 * ({@code RegistrySyncFullMixin}).
 */
public final class FullySyncedRegistries1201 {
    private static final Set<ResourceKey<?>> KEYS = ConcurrentHashMap.newKeySet();

    private FullySyncedRegistries1201() {
    }

    public static void add(ResourceKey<?> registry) {
        KEYS.add(registry);
    }

    public static boolean sendInFull(ResourceKey<?> registry) {
        return registry != null && KEYS.contains(registry);
    }
}
