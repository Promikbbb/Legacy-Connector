package legacyconnector.v1_20_1.net.minecraftforge.registries;

import com.mojang.serialization.Codec;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITagManager;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Forge 1.20.1's concrete registry class (mods cast {@code ForgeRegistries.X} to it for the numeric ids). The facade is {@link ForgeRegistryWrapper}. */
public abstract class ForgeRegistry<V> implements IForgeRegistryInternal<V> {
    public int getID(V value) {
        return mcc$registry().getId(mcc$raw(value));
    }

    public int getID(ResourceLocation key) {
        return mcc$registry().getId(mcc$registry().get(key));
    }

    public V getValue(int id) {
        return mcc$legacy(mcc$registry().byId(id));
    }

    public ResourceLocation getKey(int id) {
        V v = mcc$registry().byId(id);
        return v == null ? null : mcc$registry().getKey(v);
    }

    /** {@code ForgeRegistry.addAlias(old, new)}: NeoForge keeps the aliases in the registry itself. */
    public void addAlias(ResourceLocation from, ResourceLocation to) {
        mcc$registry().addAlias(from, to);
    }

    /** The vanilla registry, or null while a data-driven one has no world to answer from. */
    protected Registry<V> mcc$registryOrNull() {
        try {
            return mcc$registry();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    // Forge's ForgeRegistry declares the queries itself: mixins that shadow or inject into them (getValues, getKey, isEmpty) look for them in this class
    public boolean containsKey(ResourceLocation k) {
        if (mcc$view() != null) return getValue(k) != null;
        Registry<V> r = mcc$registryOrNull();
        // an alias (a Forge id NeoForge renamed, registered by ForgeIds1201) answers like the id it stands for, as Forge's registry did. Followed with
        // resolve, never get(k) != null: a defaulted registry (items, blocks, fluids, entity types) answers an unknown id with its default, and every
        // id then looked taken (mods that register a block item for each of their blocks the item registry lacks registered none)
        return r != null && k != null && (r.containsKey(k) || r.containsKey(r.resolve(k)));
    }

    public boolean containsValue(V value) {
        Registry<V> r = mcc$registryOrNull();
        if (r == null || value == null) return false;
        V raw = mcc$raw(value);
        ResourceLocation id = r.getKey(raw);
        return id != null && r.containsKey(id) && (mcc$view() == null || mcc$legacy(raw) != null);
    }

    public boolean isEmpty() {
        if (mcc$view() != null) return getValues().isEmpty();
        Registry<V> r = mcc$registryOrNull();
        return r == null || r.keySet().isEmpty();
    }

    public V getValue(ResourceLocation k) {
        Registry<V> r = mcc$registryOrNull();
        V v = r == null ? null : r.get(k);
        if (v != null && mcc$view() != null) return mcc$legacy(v);
        if (v == null && ((Object) getRegistryKey()) == org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) {
            // a vanilla or native enchantment: data-driven in 1.21.1, read from the registries of the running reload (recipes parse before any server exists)
            @SuppressWarnings("unchecked")
            V found = (V) org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.lookupLegacy(k);
            return found;
        }
        return v;
    }

    public ResourceLocation getKey(V value) {
        Registry<V> r = mcc$registryOrNull();
        ResourceLocation id = r == null || value == null ? null : r.getKey(mcc$raw(value));
        // a wrapper of a data-driven (vanilla or native) enchantment is not an entry of the legacy registry: its own id answers
        if (id == null && value instanceof org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantment e) return e.wrappedId();
        return id;
    }

    public ResourceLocation getDefaultKey() {
        Registry<V> r = mcc$registryOrNull();
        return r instanceof net.minecraft.core.DefaultedRegistry<V> d ? d.getDefaultKey() : null;
    }

    public Optional<ResourceKey<V>> getResourceKey(V value) {
        Registry<V> r = mcc$registryOrNull();
        return r == null || value == null ? Optional.empty() : r.getResourceKey(mcc$raw(value));
    }

    public Set<ResourceLocation> getKeys() {
        Registry<V> r = mcc$registryOrNull();
        if (r == null) return Set.of();
        if (mcc$view() == null) return Collections.unmodifiableSet(r.keySet());
        Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (var e : r.entrySet()) if (mcc$legacy(e.getValue()) != null) out.add(e.getKey().location());
        return Collections.unmodifiableSet(out);
    }

    public Collection<V> getValues() {
        Registry<V> r = mcc$registryOrNull();
        if (r == null) return java.util.List.of();
        if (mcc$view() == null) return r.stream().collect(Collectors.toList());
        return r.stream().map(this::mcc$legacy).filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }

    public Set<Map.Entry<ResourceKey<V>, V>> getEntries() {
        Registry<V> r = mcc$registryOrNull();
        Map<ResourceKey<V>, V> out = new LinkedHashMap<>();
        if (r != null) {
            for (var e : r.entrySet()) {
                V v = mcc$legacy(e.getValue());
                if (v != null) out.put(e.getKey(), v);
            }
        }
        return Collections.unmodifiableSet(out.entrySet());
    }

    public Codec<V> getCodec() {
        if (((Object) getRegistryKey()) == org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) {
            // the legacy registry holds only the mods' own enchantments; a vanilla or native one (data-driven in 1.21.1, "minecraft:efficiency" in a
            // mod's data file) is found the way getValue finds it, and written back under its own id
            return ResourceLocation.CODEC.comapFlatMap(id -> {
                V v = getValue(id);
                return v != null ? com.mojang.serialization.DataResult.success(v)
                        : com.mojang.serialization.DataResult.error(() -> "Unknown enchantment: " + id);
            }, this::getKey);
        }
        Codec<V> codec = mcc$registry().byNameCodec();
        if (mcc$view() == null) return codec;
        return codec.flatXmap(raw -> {
            V v = mcc$legacy(raw);
            return v != null ? com.mojang.serialization.DataResult.success(v)
                    : com.mojang.serialization.DataResult.error(() -> "Not an entry of " + getRegistryName() + ": " + raw);
        }, legacy -> com.mojang.serialization.DataResult.success(mcc$raw(legacy)));
    }

    public Optional<Holder.Reference<V>> getHolder(ResourceKey<V> k) {
        Registry<V> r = mcc$registryOrNull();
        return r == null ? Optional.empty() : r.getHolder(k);
    }

    public Optional<Holder.Reference<V>> getHolder(ResourceLocation location) {
        return getHolder(ResourceKey.create(getRegistryKey(), location));
    }

    public Optional<Holder.Reference<V>> getHolder(V value) {
        return getResourceKey(value).flatMap(this::getHolder);
    }

    public Iterator<V> iterator() {
        return getValues().iterator();
    }

    /**
     * A legacy registry whose entries are not the 1.21.1 registry's own objects, or narrower than it: Forge 1.18.2's {@code STRUCTURE_FEATURES} lives in
     * 1.21.1's structure type registry, whose vanilla types are no 1.18.2 structure features. {@link #legacy} answers the legacy registry's entry for an
     * entry of the 1.21.1 registry (itself, a view of it, or null when the legacy registry has none); {@link #raw} the 1.21.1 entry behind a legacy one.
     * Both must be O(1): mods look names up by the thousand.
     */
    public interface View {
        Object legacy(Object raw);

        Object raw(Object legacy);

        /** A legacy registry narrower than the 1.21.1 registry: the entries {@code visible} accepts, as themselves. */
        static View filter(java.util.function.Predicate<Object> visible) {
            return new View() {
                @Override
                public Object legacy(Object raw) {
                    return visible.test(raw) ? raw : null;
                }

                @Override
                public Object raw(Object legacy) {
                    return legacy;
                }
            };
        }
    }

    /** The view of this legacy registry, or null: its entries are the 1.21.1 registry's. The queries apply it here, in the methods mods' mixins target. */
    protected View mcc$view() {
        return null;
    }

    /** The legacy registry's entry for an entry of the 1.21.1 registry (null when it holds none). */
    @SuppressWarnings("unchecked")
    protected final V mcc$legacy(Object raw) {
        View view = mcc$view();
        return raw == null || view == null ? (V) raw : (V) view.legacy(raw);
    }

    /** The 1.21.1 registry's entry behind a legacy entry. */
    @SuppressWarnings("unchecked")
    protected final V mcc$raw(Object legacy) {
        View view = mcc$view();
        return legacy == null || view == null ? (V) legacy : (V) view.raw(legacy);
    }

    /** The registry's key, also while a data-driven registry has no world to answer from. */
    protected abstract ResourceKey<? extends Registry<V>> mcc$key();

    protected abstract ITagManager<V> mcc$tags();

    public ResourceKey<? extends Registry<V>> getRegistryKey() {
        return mcc$key();
    }

    public ResourceLocation getRegistryName() {
        return mcc$key().location();
    }

    public ITagManager<V> tags() {
        return mcc$tags();
    }

    @SuppressWarnings("unchecked")
    public void register(ResourceLocation k, V value) {
        // a side-by-side copy registering in its installed native build's namespace: the native build registers its own entry (it may come later)
        if (org.kylepitcock.legacyconnector.v1_20_1.SideBySideRegistry1201.leaveOut(k)) return;
        // a view of a 1.21.1 entry registers that entry
        value = mcc$raw(value);
        // a plain Codec for a registry whose entries are MapCodecs now (global loot modifier serializers registered through the forge registry handle)
        value = (V) legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(mcc$key(), value);
        Registry<V> registry;
        try {
            registry = mcc$registry();
        } catch (IllegalStateException noWorld) {
            // a registry Forge 1.19.2 and older let mods fill in code (ForgeRegistries.BIOMES) and 1.21.1 reads from data: the entry becomes a data file
            if (org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerData(mcc$key(), k, value)) return;
            throw noWorld;
        }
        if (registry instanceof WritableRegistry<V> w) {
            // Forge's registry ignores the same object registered twice under one name (a mod registers the menu types its add-ons build, the add-on does too)
            if (w.containsKey(k) && w.get(k) == value) return;
            // a Forge override of a vanilla entry: NeoForge has none, the vanilla entry stays
            if (legacyconnector.v1_20_1.ForgeApi1201.vanillaOverride(w, k, value)) return;
            // a side-by-side copy registering an id its native build holds: the native entry stays
            if (legacyconnector.v1_20_1.ForgeApi1201.copyDuplicate(w, k)) return;
            try {
                Registry.register(w, k, value);
            } catch (IllegalStateException frozen) {
                // Forge's registries are open while mods construct; NeoForge's are frozen until RegisterEvent: queue the entry for that event
                if (!String.valueOf(frozen.getMessage()).contains("frozen")) throw frozen;
                synchronized (DEFERRED) {
                    DEFERRED.computeIfAbsent(mcc$key(), x -> new java.util.ArrayList<>()).add(new Object[] {k, value});
                }
            }
        } else throw new UnsupportedOperationException("The registry " + mcc$key().location() + " cannot be written directly");
    }

    /** Entries registered directly while their registry was frozen, per registry; {@link ForgeRegistryWrapper#flushDeferred} writes them. */
    static final Map<ResourceKey<?>, java.util.List<Object[]>> DEFERRED = new java.util.HashMap<>();

    /** Forge's {@code GameData.checkPrefix}: a name without a namespace is the ACTIVE mod's entry ({@code register("arcane_core", block)} in Ars Nouveau's RegisterEvent handler is {@code ars_nouveau:arcane_core}). */
    public void register(String k, V value) {
        register(checkPrefix(k), value);
    }

    static ResourceLocation checkPrefix(String name) {
        if (name.indexOf(':') >= 0) return ResourceLocation.parse(name);
        // a side-by-side copy registers under the original mod's namespace
        String ns = legacyconnector.v1_20_1.ForgeApi1201.originalNamespace(net.neoforged.fml.ModLoadingContext.get().getActiveNamespace());
        return ResourceLocation.fromNamespaceAndPath(ns == null || ns.isEmpty() ? "minecraft" : ns, name);
    }

    public boolean isLocked() {
        return true;
    }

    public void unfreeze() {
    }

    public void freeze() {
    }

    @Override
    public abstract Registry<V> mcc$registry();
}
