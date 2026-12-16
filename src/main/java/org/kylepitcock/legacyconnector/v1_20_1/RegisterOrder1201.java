package org.kylepitcock.legacyconnector.v1_20_1;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Forge 1.20.1's place of the mob effect {@code RegisterEvent} for translated mods' handlers. Forge fired the block registry before mob effects; NeoForge
 * 1.21.1 fires mob effects first. A 1.20.1 library that queues all its content when the block event comes and refuses registries whose event has passed
 * (Cyclops Core's effect configs: "Tried registering ... after its registration event") then fails. The mob effect event of every translated handler is
 * held back and delivered once all handlers have had the block event (when the next register event comes), as Forge did: one handler may queue content
 * at the block event that another one registers at the mob effect event. Only mob effects move: other registries NeoForge fires earlier (fluids, sound
 * events, attributes) keep NeoForge's place, since translated code already relies on some of them being there at block construction (fluid blocks take
 * their fluid, not a supplier). The registries stay open until every event has been posted, so the replayed event registers normally. Native mods and
 * {@code DeferredRegister}s keep NeoForge's order. For those earlier registries, a {@code RegisterEvent.register(key, helper -> ...)} consumer that
 * registered nothing at NeoForge's place is called once more after the block event ({@link #registeredNothing}): content a library queues at the block
 * event for a registry Forge posted later (Phosphophyllite's fluids) is still registered.
 * <p>
 * Forge 1.19.2 also posted a {@code RegisterEvent} for each built-in world generation registry ({@code ForgeRegistries.BIOMES}...), which NeoForge 1.21.1
 * never does (they are data). Forge posted them after the core registries (blocks, items: its order is the order the registries were made, and
 * the built-in world generation ones came after those), to every handler. Each translated handler that had the block event gets those events
 * ({@link #dataEvents}) once every handler has had the block and item events (when the next register event comes), with the registry's stand-in,
 * which turns what it registers into files of the layer's data pack: a library that registers its biomes from its own handler (Cyclops Core's
 * biome configs) made none at all before, and a registrar that builds a mod's noise settings from that mod's blocks finds them registered by the
 * mod's own block handler (Structure Gel and Blue Skies' Everbright). A handler that does not ask for those registries ignores them, as on Forge.
 */
public final class RegisterOrder1201 {
    private RegisterOrder1201() {}

    /** Registries NeoForge fires before blocks that translated handlers get after the block event, as on Forge 1.20.1. */
    static final List<ResourceKey<? extends Registry<?>>> AFTER_BLOCKS_IN_FORGE = List.of(Registries.MOB_EFFECT);

    private record Held(Consumer<Event> listener, ResourceKey<? extends Registry<?>> key) {}

    /** A {@code RegisterEvent.register(key, helper -> ...)} consumer that registered nothing before the block event, with the mod that gave it. */
    private record Late(ResourceKey<? extends Registry<?>> key, Consumer<?> consumer, net.neoforged.fml.ModContainer container) {}

    private static final Object LOCK = new Object();
    private static final List<Held> HELD = new ArrayList<>();
    private static final List<Late> LATE = new ArrayList<>();
    private static boolean blocksSeen, released;
    /** Handlers that had the block event and wait for the world generation events; delivered once the item event is through. */
    private static final List<Pending> DATA_PENDING = new ArrayList<>();

    /** A handler waiting for the world generation events, with the mod that was active when it had the block event (the one it runs as). */
    private record Pending(Consumer<Event> handler, net.neoforged.fml.ModContainer container) {}
    private static boolean itemsSeen, dataReleased;

    /**
     * Forge 1.19.2/1.20.1 posted the block event before fluids, sound events and attributes (its order is the order the registries got their first
     * entry, and the block registry is filled first); NeoForge 1.21.1 posts those first. A library that builds its fluids at the block event and keeps their
     * registration in a queue its fluid-event consumer drains (Phosphophyllite's {@code fluidRegistrationQueue}) registered them on Forge, and never on
     * NeoForge: the fluids stay unregistered and the fluid registry refuses to freeze. Unlike mob effects the fluid event can not simply move (translated
     * fluid blocks take their fluid at construction), so only the helper consumers that registered nothing at an event before blocks are kept, and called
     * once more, with a fresh event of their registry, after every translated handler had the block event. A consumer that registered something the
     * first time is never called again (it would build its objects twice); one that registers nothing again changes nothing.
     */
    public static void registeredNothing(ResourceKey<? extends Registry<?>> key, Consumer<?> consumer) {
        if (consumer == null) return;
        net.neoforged.fml.ModContainer container = activeContainer();
        synchronized (LOCK) {
            if (blocksSeen || released) return;
            for (Late l : LATE) if (l.consumer() == consumer && l.key().equals(key)) return;
            LATE.add(new Late(key, consumer, container));
        }
    }

    private static net.neoforged.fml.ModContainer activeContainer() {
        try {
            return net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
        } catch (RuntimeException e) {
            return null; // no mod list (unit tests)
        }
    }

    /** Wraps a translated mod's listener (already wrapped by the load guard, so a failure is put on its own mod); other events pass straight through. */
    @SuppressWarnings("unchecked")
    public static <T extends Event> Consumer<T> ordered(Consumer<T> listener) {
        Consumer<Event> self = (Consumer<Event>) listener;
        return event -> {
            if (!(event instanceof RegisterEvent re)) {
                listener.accept(event);
                return;
            }
            ResourceKey<? extends Registry<?>> key = re.getRegistryKey();
            List<Held> release = null;
            List<Late> late = null;
            List<Pending> data = null;
            boolean dataNow = false;
            synchronized (LOCK) {
                if (!blocksSeen && AFTER_BLOCKS_IN_FORGE.contains(key)) {
                    HELD.add(new Held(self, key));
                    return;
                }
                if (key.equals(Registries.BLOCK)) {
                    blocksSeen = true;
                } else if (blocksSeen && !released) {
                    released = true;
                    release = new ArrayList<>(HELD);
                    HELD.clear();
                    late = new ArrayList<>(LATE);
                    LATE.clear();
                }
                if (key.equals(Registries.BLOCK)) {
                    if (dataReleased) dataNow = true;   // a handler that has the block event after the others had theirs: right after it
                    else if (DATA_PENDING.stream().noneMatch(p -> p.handler() == self)) DATA_PENDING.add(new Pending(self, activeContainer()));
                } else if (key.equals(Registries.ITEM)) {
                    itemsSeen = true;
                } else if (itemsSeen && !dataReleased) {
                    dataReleased = true;
                    data = new ArrayList<>(DATA_PENDING);
                    DATA_PENDING.clear();
                }
            }
            if (late != null) rerun(late);
            if (release != null) release(release);
            if (data != null) deliverData(data);
            // the enchantment registration repeated under the vanilla key reaches only the listeners that registered nothing the first time
            if (org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.skipRepeat(self, re)) return;
            int enchantmentsBefore = org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.sizeIfFirst(re);
            listener.accept(event);
            org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.afterFirst(self, re, enchantmentsBefore);
            if (dataNow) for (RegisterEvent e : dataEvents()) self.accept(e);
        };
    }

    /**
     * The world generation events for the handlers that waited for them, each with its own mod active (they come while another mod's handler has the
     * current event; a handler registers under the active mod, as at its own block event). Event by event, as Forge posted them: every handler has
     * one registry's event before any handler has the next, so a registrar that builds structures at the structure event finds the biomes another
     * handler (the mod's own) registered at the biome event, which comes first ({@code BuiltinRegistries1192}'s order).
     */
    private static void deliverData(List<Pending> data) {
        List<RegisterEvent> events = dataEvents();
        if (!events.isEmpty()) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").info("1.19.2 world generation register events ({}) go to {} translated handler(s), after the block and item events",
                    events.size(), data.size());
        }
        net.neoforged.fml.ModLoadingContext context = net.neoforged.fml.ModLoadingContext.get();
        net.neoforged.fml.ModContainer before = activeContainer();
        for (RegisterEvent e : events) {
            for (Pending p : data) {
                try {
                    if (p.container() != null) context.setActiveContainer(p.container());
                    p.handler().accept(e);
                } finally {
                    if (p.container() != null) context.setActiveContainer(before);
                }
            }
        }
        if (!events.isEmpty()) {
            try {
                var biomes = org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registeredIds(Registries.BIOME);
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").info("1.19.2 biomes registered in code after the world generation events: {}", biomes.size());
            } catch (RuntimeException | LinkageError e) {
                // diagnostics only
            }
        }
    }

    private static volatile List<RegisterEvent> dataEvents;

    /** One event per 1.19.2 world generation registry, on its stand-in (see the class comment); shared by the handlers, built once. */
    static List<RegisterEvent> dataEvents() {
        List<RegisterEvent> events = dataEvents;
        if (events != null) return events;
        events = new ArrayList<>();
        try {
            for (var e : org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.standIns().entrySet()) {
                RegisterEvent event = newEvent(e.getKey(), e.getValue());
                if (event != null) events.add(event);
            }
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("No 1.19.2 world generation register events: {}", e.toString());
        }
        return dataEvents = List.copyOf(events);
    }

    /** Delivers the held events: registry by registry in Forge's order, each to the listeners in the order they had it. */
    private static void release(List<Held> held) {
        held.sort(Comparator.comparingInt(h -> AFTER_BLOCKS_IN_FORGE.indexOf(h.key())));
        Map<ResourceKey<? extends Registry<?>>, RegisterEvent> events = new HashMap<>();
        for (Held h : held) {
            RegisterEvent e = events.computeIfAbsent(h.key(), RegisterOrder1201::newEvent);
            if (e != null) h.listener().accept(e);
        }
    }

    /**
     * Calls the kept consumers again (see {@link #registeredNothing}), in the order they were kept, each with its mod active and through the same
     * converting helper. A failure is logged and stays with that consumer: the register phase goes on.
     */
    @SuppressWarnings({"rawtypes"})
    private static void rerun(List<Late> late) {
        if (late.isEmpty()) return;
        Map<ResourceKey<? extends Registry<?>>, RegisterEvent> events = new HashMap<>();
        net.neoforged.fml.ModLoadingContext context = net.neoforged.fml.ModLoadingContext.get();
        net.neoforged.fml.ModContainer before = activeContainer();
        for (Late l : late) {
            RegisterEvent e = events.computeIfAbsent(l.key(), RegisterOrder1201::newEvent);
            if (e == null) continue;
            int size = e.getRegistry().size();
            try {
                if (l.container() != null) context.setActiveContainer(l.container());
                legacyconnector.v1_20_1.ForgeApi1201.registerEventHelper(e, (ResourceKey) l.key(), (Consumer) l.consumer());
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").error("The {} register consumer of {} failed when called again after the block event: {}",
                        l.key().location(), l.container() == null ? l.consumer().getClass().getName() : l.container().getModId(), ex.toString());
            } finally {
                if (l.container() != null) context.setActiveContainer(before);
            }
            int added = e.getRegistry().size() - size;
            if (added > 0) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").info("{} {} entr(ies) registered after the block event, as on Forge ({})",
                        added, l.key().location(), l.container() == null ? l.consumer().getClass().getName() : l.container().getModId());
            }
        }
    }

    /** Test hook: the consumers kept to be called again after the block event. */
    static int lateCount() {
        synchronized (LOCK) {
            return LATE.size();
        }
    }

    /** Test hook: forgets the state of the register phase. */
    static void reset() {
        synchronized (LOCK) {
            LATE.clear();
            HELD.clear();
            blocksSeen = false;
            released = false;
            DATA_PENDING.clear();
            itemsSeen = false;
            dataReleased = false;
        }
    }

    private static volatile Constructor<RegisterEvent> ctor;

    static RegisterEvent newEvent(ResourceKey<? extends Registry<?>> key) {
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(key.location());
        return registry == null ? null : newEvent(key, registry);
    }

    static RegisterEvent newEvent(ResourceKey<? extends Registry<?>> key, Registry<?> registry) {
        try {
            Constructor<RegisterEvent> c = ctor;
            if (c == null) {
                c = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
                c.setAccessible(true);
                ctor = c;
            }
            return c.newInstance(key, registry);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("Cannot replay the register event of {}: {}", key.location(), e.toString());
            return null;
        }
    }
}
