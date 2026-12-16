package legacyconnector.v1_20_1.net.minecraftforge.registries;

import java.util.Iterator;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.IReverseTag;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITag;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITagManager;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * An {@link IForgeRegistry} answering from a vanilla registry. Static registries are bound directly; data-driven ones (biomes, enchantments in 1.21.1) are
 * looked up in the running server's registry access on every call.
 */
public final class ForgeRegistryWrapper<V> extends ForgeRegistry<V> {
    private final ResourceKey<? extends Registry<V>> key;
    private final Registry<V> fixed;
    /** How the legacy registry sees the 1.21.1 registry's entries, or null: its entries are the 1.21.1 registry's ({@link ForgeRegistry.View}). */
    private final View view;

    public ForgeRegistryWrapper(Registry<V> registry) {
        this(registry, (View) null);
    }

    /**
     * A legacy registry over a 1.21.1 registry whose entries are of another kind: Forge 1.18.2's {@code STRUCTURE_FEATURES} held structure features,
     * while 1.21.1's structure type registry holds them next to vanilla's own types, which are none. Listing and lookup answer every entry through the
     * view (legacy code casts each element to the legacy type).
     */
    public ForgeRegistryWrapper(Registry<V> registry, java.util.function.Predicate<Object> visible) {
        this(registry, View.filter(visible));
    }

    /** A legacy registry over a 1.21.1 registry seen through {@code view} ({@link ForgeRegistry.View}). */
    public ForgeRegistryWrapper(Registry<V> registry, View view) {
        this.fixed = registry;
        this.key = registry.key();
        this.view = view;
    }

    public ForgeRegistryWrapper(ResourceKey<? extends Registry<V>> key) {
        this.fixed = null;
        this.key = key;
        this.view = null;
    }

    @Override
    protected View mcc$view() {
        return view;
    }

    /** The one handle per game registry (seeded with the {@link ForgeRegistries} constants, so those are the handles handed out). */
    private static final java.util.Map<ResourceKey<?>, ForgeRegistryWrapper<?>> HANDLES = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean seeded;

    /**
     * The handle of a registry, as Forge 1.20.1 answered it: one object per game registry ({@code RegisterEvent.getForgeRegistry()},
     * {@code RegistryManager.ACTIVE.getRegistry(key)} and {@code ForgeRegistries.BLOCKS} are the same object there). Libraries compare these handles by
     * identity: one that re-posts its own per-registry event from the {@code RegisterEvent} ({@code if (event.getForgeRegistry() == ForgeRegistries.BLOCKS)
     * post(new Register<Block>(...))}) never posted anything while each call made a new handle, and every mod built on it registered nothing (its
     * {@code RegistryObject}s stayed unbound). A registry that is not the game's registry of its key (a world's data-driven registry, one not created yet)
     * gets a handle of its own, as before.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V> ForgeRegistryWrapper<V> of(Registry<V> registry) {
        ResourceKey<?> key = registry.key();
        Registry<?> game;
        try {
            game = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        } catch (RuntimeException | LinkageError e) {
            game = null;
        }
        if (game != registry) {
            // the stand-in of a 1.19.2 world generation registry (its RegisterEvent): Forge's ForgeRegistries.BIOMES handle, which registers into the
            // stand-in while no world exists
            if (game == null && org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.isStandIn(registry)) {
                seed();
                ForgeRegistryWrapper<?> constant = HANDLES.get(key);
                if (constant != null && constant.fixed == null) return (ForgeRegistryWrapper<V>) constant;
            }
            return new ForgeRegistryWrapper<>(registry);
        }
        seed();
        ForgeRegistryWrapper<?> handle = HANDLES.computeIfAbsent(key, k -> new ForgeRegistryWrapper<>(registry));
        // a constant built on the key answers from the game registry of that key, which is this one; a stale fixed handle (never expected) is replaced
        if (handle.fixed != null && handle.fixed != registry) {
            handle = new ForgeRegistryWrapper<>(registry);
            HANDLES.put(key, handle);
        }
        return (ForgeRegistryWrapper<V>) handle;
    }

    /** Puts the {@link ForgeRegistries} constants in first, so {@link #of} hands those out (by key). */
    private static void seed() {
        if (seeded) return;
        synchronized (HANDLES) {
            if (seeded) return;
            seeded = true;
            try {
                for (java.lang.reflect.Field f : ForgeRegistries.class.getFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !IForgeRegistry.class.isAssignableFrom(f.getType())) continue;
                    if (f.get(null) instanceof ForgeRegistryWrapper<?> w) HANDLES.putIfAbsent(w.key, w);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // ForgeRegistries cannot be built here (no game): handles are made on demand
            }
        }
    }

    @Override
    public Registry<V> mcc$registry() {
        if (fixed != null) return fixed;
        @SuppressWarnings("unchecked")
        Registry<V> builtin = (Registry<V>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        if (builtin != null) return builtin; // a registry of the layer or of a mod (static, not data driven)
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess().registryOrThrow(key);
        throw new IllegalStateException("The registry " + key.location() + " is data driven and no world is loaded yet");
    }

    /** Handles of one registry are equal (mods key maps by registry handle: SuperMartijn642 corelib's {@code Registries.fromUnderlying}; RegisterEvent.getForgeRegistry creates a new handle per call). */
    @Override
    public boolean equals(Object o) {
        return o instanceof ForgeRegistryWrapper<?> w && w.key.equals(key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    protected ResourceKey<? extends Registry<V>> mcc$key() {
        return key;
    }

    private Registry<V> registryOrNull() {
        return mcc$registryOrNull();
    }

    /** Queues an entry for the RegisterEvent of its registry (the registry is frozen now; Forge's was open): 1.19.2's BuiltinRegistries.register. */
    public static void defer(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Object value) {
        synchronized (ForgeRegistry.DEFERRED) {
            ForgeRegistry.DEFERRED.computeIfAbsent(registry, x -> new java.util.ArrayList<>()).add(new Object[] {id, value});
        }
    }

    /** The registries whose RegisterEvent went out: an entry registered into one of them later cannot wait for it ({@link #deferIfPending}). */
    private static final java.util.Set<ResourceKey<? extends Registry<?>>> PASSED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@link #defer}, unless the RegisterEvent of {@code registry} already went out: false then, and the caller registers the entry late itself (it
     * would wait for that event for good). Checked and queued under one lock, so an event that goes out meanwhile still writes the entry.
     */
    public static boolean deferIfPending(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Object value) {
        synchronized (ForgeRegistry.DEFERRED) {
            if (PASSED.contains(registry)) return false;
            defer(registry, id, value);
            return true;
        }
    }

    /** Writes the entries a mod registered directly while its registry was frozen (called from the RegisterEvent of that registry). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void flushDeferred(net.neoforged.neoforge.registries.RegisterEvent event) {
        java.util.List<Object[]> list;
        synchronized (DEFERRED) {
            PASSED.add(event.getRegistryKey());
            list = DEFERRED.remove(event.getRegistryKey());
        }
        if (list == null) return;
        event.register((ResourceKey) event.getRegistryKey(), helper -> {
            for (Object[] e : list) {
                if (event.getRegistry().containsKey((ResourceLocation) e[0]) && event.getRegistry().get((ResourceLocation) e[0]) == e[1]) continue;
                if (legacyconnector.v1_20_1.ForgeApi1201.vanillaOverride(event.getRegistry(), (ResourceLocation) e[0], e[1])) continue;
                helper.register((ResourceLocation) e[0], e[1]);
            }
        });
    }

    // ---- tags --------------------------------------------------------------------------------------------------------------

    private final ITagManager<V> tags = new Tags();

    @Override
    protected ITagManager<V> mcc$tags() {
        return tags;
    }

    private final class Tags implements ITagManager<V> {
        @Override
        public ITag<V> getTag(TagKey<V> name) {
            return new TagView(name);
        }

        @Override
        public Optional<IReverseTag<V>> getReverseTag(V value) {
            return getHolder(value).map(h -> new IReverseTag<V>() {
                @Override
                public Stream<TagKey<V>> getTagKeys() {
                    return h.tags();
                }

                @Override
                public boolean containsTag(TagKey<V> k) {
                    return h.is(k);
                }
            });
        }

        @Override
        public boolean isKnownTagName(TagKey<V> name) {
            Registry<V> r = registryOrNull();
            return r != null && r.getTag(name).isPresent();
        }

        @Override
        public Stream<ITag<V>> stream() {
            return getTagNames().map(this::getTag);
        }

        @Override
        public Stream<TagKey<V>> getTagNames() {
            Registry<V> r = registryOrNull();
            return r == null ? Stream.empty() : r.getTagNames();
        }

        @Override
        public TagKey<V> createTagKey(ResourceLocation location) {
            // forge:x names the c:x tag the loader moved the data to
            return TagKey.create(key, org.kylepitcock.legacyconnector.v1_20_1.migrate.ConventionTags1201.map(location));
        }

        @Override
        public TagKey<V> createOptionalTagKey(ResourceLocation location, Set<? extends Supplier<V>> defaults) {
            return createTagKey(location);
        }

        @Override
        public void addOptionalTagDefaults(TagKey<V> name, Set<? extends Supplier<V>> defaults) {
        }

        @Override
        public Iterator<ITag<V>> iterator() {
            return stream().iterator();
        }
    }

    private final class TagView implements ITag<V> {
        private final TagKey<V> tag;

        TagView(TagKey<V> tag) {
            this.tag = tag;
        }

        private Stream<V> values() {
            Registry<V> r = registryOrNull();
            if (r == null) return Stream.empty();
            Stream<V> raw = r.getTag(tag).map(HolderSet.Named::stream).orElseGet(Stream::empty).map(Holder::value);
            return view == null ? raw : raw.map(ForgeRegistryWrapper.this::mcc$legacy).filter(java.util.Objects::nonNull);
        }

        @Override
        public TagKey<V> getKey() {
            return tag;
        }

        @Override
        public Stream<V> stream() {
            return values();
        }

        @Override
        public boolean isEmpty() {
            return values().findAny().isEmpty();
        }

        /** Forge's tag was bound once the loaded tags named it: the registry knows the tag (empty or not). */
        @Override
        public boolean isBound() {
            Registry<V> r = registryOrNull();
            return r != null && r.getTag(tag).isPresent();
        }

        @Override
        public int size() {
            return (int) values().count();
        }

        @Override
        public boolean contains(V value) {
            return getHolder(value).map(h -> h.is(tag)).orElse(false);
        }

        @Override
        public Optional<V> getRandomElement(RandomSource random) {
            var list = values().toList();
            return list.isEmpty() ? Optional.empty() : Optional.of(list.get(random.nextInt(list.size())));
        }

        @Override
        public Iterator<V> iterator() {
            return values().iterator();
        }
    }
}
