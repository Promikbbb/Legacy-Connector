package org.kylepitcock.legacyconnector.v1_20_1;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylepitcock.legacyconnector.core.Quarantine;
import org.kylepitcock.legacyconnector.core.flags.Flags;
import org.kylepitcock.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Containment of load-phase failures of one translated 1.20.1 mod. A listener a mod put on its mod bus (setup, registration, config, IMC and load complete
 * events) that throws while the game is still loading would make FML stop the whole start with a loading error. The guard catches it, attributes it to the
 * mod that registered the listener, records the event and exception ({@link LegacyProblems} {@code load_failure}, the log, the quarantine list so the
 * next launch leaves the mod out) and lets the other mods continue.
 *
 * <p>Limits: only listeners that go through {@code ForgeApi1201.addListenerSafe}, {@code busRegister}'s per-method path and {@code subscribeStatics} are guarded.
 * The mod constructor is guarded twice ({@link #containConstruction}): FML constructs a loader-generated entry class that builds the main class inside a
 * handler (a main class that cannot be linked, a failure in the arguments of its {@code super(...)} call), and the body of the constructor has a handler of
 * its own. The mod's {@code @EventBusSubscriber} classes are registered by {@link AutoSubscribers1201} and contained per class ({@link #containSubscriber});
 * exceptions outside a mod-bus event stay with FML.
 */
public final class LoadGuard1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/LoadGuard");
    private static final Map<String, String> FAILED = new ConcurrentHashMap<>();
    private static volatile boolean loadingDone;

    private LoadGuard1201() {}

    /** The mod being constructed, or null when no (or a native) mod is active. */
    public static String activeMod() {
        try {
            ModContainer c = ModLoadingContext.get().getActiveContainer();
            return c == null ? null : c.getModId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void loadingDone() {
        loadingDone = true;
    }

    public static int failedCount() {
        return FAILED.size();
    }

    public static Map<String, String> failed() {
        return Map.copyOf(FAILED);
    }

    /** Wraps a listener registered by {@code modId}; the original when the mod is not a translated one. */
    public static <T extends Event> Consumer<T> guard(String modId, Consumer<T> listener) {
        if (modId == null || !Forge1201Runtime.modIds().contains(modId)) return listener;
        // translated handlers see blocks registered before mob effects, as on Forge 1.20.1; outside the containment, so a held event that throws
        // later is still put on this mod
        return RegisterOrder1201.ordered(legacyListener(modId, listener, enabled()));
    }

    /**
     * Game-bus events a world load posts to set up its data: a handler that throws there fails the world load for every mod (ATM7: LootTableLoadEvent
     * handlers of several mods, a RegisterCommandsEvent handler). A translated mod's failure in one of these is contained and put on the mod.
     */
    static final java.util.Set<String> CONTAINED_GAME_EVENTS = java.util.Set.of(
            "net.neoforged.neoforge.event.level.LevelEvent$Load",
            "net.neoforged.neoforge.event.level.LevelEvent$Unload",
            "net.neoforged.neoforge.event.LootTableLoadEvent",
            "net.neoforged.neoforge.event.RegisterCommandsEvent",
            "net.neoforged.neoforge.event.AddReloadListenerEvent",
            "net.neoforged.neoforge.event.TagsUpdatedEvent",
            "net.neoforged.neoforge.event.server.ServerAboutToStartEvent",
            "net.neoforged.neoforge.event.server.ServerStartingEvent",
            // notification events posted from a packet handler that many listeners wait for (JEI starts on RecipesUpdatedEvent): NeoForge stops a
            // dispatch at the first listener that throws, so one legacy listener failing on something the translation could not supply kept every
            // later listener, JEI's included, from seeing the event (JEI never started; mods keeping the client recipe manager from it had none)
            "net.neoforged.neoforge.client.event.RecipesUpdatedEvent",
            "net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent$LoggingIn",
            "net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent$LoggingOut",
            "net.neoforged.neoforge.event.OnDatapackSyncEvent",
            // Forge 1.20.1's ForgeGui ran each overlay (its Pre event, render, Post event) in a try/catch ("Error rendering overlay"): a handler that
            // threw skipped that overlay for the frame and the game went on. NeoForge's GuiLayerManager lets it crash the client (a HUD handler
            // reading a capability before the server's join sync arrived crashed every join).
            "net.neoforged.neoforge.client.event.RenderGuiLayerEvent",
            // ScreenEvent (Opening, Init, Render, Closing...) fires on every screen transition — including Minecraft.onGameLoadFinished opening
            // TitleScreen at the end of resource reload. A legacy mod throwing there (e.g. a broken main-menu mixin accessor) aborted the initial
            // reload and triggered a fallback reload without resource packs, or crashed every time a screen opened.
            "net.neoforged.neoforge.client.event.ScreenEvent",
            // ViewportEvent (ComputeCameraAngles, ComputeFov, ComputeFogColor, RenderFog) fires on every rendered frame; a failing legacy handler
            // should be logged once and skipped rather than crashing the client on every frame.
            "net.neoforged.neoforge.client.event.ViewportEvent");

    /**
     * Wraps a game-bus listener of a translated mod's {@code @EventBusSubscriber} ({@link AutoSubscribers1201}); the original for any other mod. A failure
     * while the game loads, or in one of {@link #CONTAINED_GAME_EVENTS}, is contained: logged once per mod and event and counted on the mod in the problems
     * report (no quarantine: the game had started). Any other failure is put on the mod the same way and thrown again, as the bus would have.
     */
    public static <T extends Event> Consumer<T> guardGame(String modId, Consumer<T> listener) {
        if (modId == null || !Forge1201Runtime.modIds().contains(modId)) return listener;
        return gameListener(modId, listener, enabled(), () -> loadingDone);
    }

    /**
     * NeoForge 1.21.1 fires {@code ViewportEvent.ComputeCameraAngles} from inside {@code Camera.setup}, whereas Forge 1.16.5–1.20.1 fired it from
     * {@code GameRenderer.renderLevel} after {@code Camera.setup}. A translated listener that constructs a helper {@code Camera} and calls
     * {@code setup()} would otherwise recurse infinitely into itself and overflow the stack.
     */
    private static final ThreadLocal<Boolean> IN_COMPUTE_CAMERA_ANGLES = ThreadLocal.withInitial(() -> Boolean.FALSE);

    static <T extends Event> Consumer<T> gameListener(String modId, Consumer<T> listener, boolean contain, java.util.function.BooleanSupplier loaded) {
        return event -> {
            boolean cameraAngles = event.getClass().getName().equals("net.neoforged.neoforge.client.event.ViewportEvent$ComputeCameraAngles");
            if (cameraAngles) {
                if (IN_COMPUTE_CAMERA_ANGLES.get()) return;
                IN_COMPUTE_CAMERA_ANGLES.set(Boolean.TRUE);
            }
            try {
                listener.accept(event);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                boolean contained = contain && (!loaded.getAsBoolean() || containedGameEvent(event.getClass()));
                failGame(modId, event.getClass().getSimpleName(), t, contained);
                if (!contained) sneaky(t);
                skipAsForgeDid(event);
            } finally {
                if (cameraAngles) IN_COMPUTE_CAMERA_ANGLES.set(Boolean.FALSE);
            }
        };
    }

    /**
     * A contained failure in an overlay's Pre event: Forge's catch around the overlay skipped its rendering and the later Pre listeners for that frame;
     * cancelling does the same here (listeners that do not receive cancelled events are skipped, the layer is not drawn).
     */
    static void skipAsForgeDid(Event event) {
        if (event instanceof net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre pre) pre.setCanceled(true);
    }

    static boolean containedGameEvent(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) if (CONTAINED_GAME_EVENTS.contains(c.getName())) return true;
        return false;
    }

    private static final java.util.Set<String> GAME_REPORTED = ConcurrentHashMap.newKeySet();

    static void failGame(String modId, String eventName, Throwable t, boolean contained) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        boolean link = org.kylepitcock.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t);
        LegacyProblems.record(link ? LegacyProblems.Kind.LOAD_FAILURE : LegacyProblems.Kind.RUNTIME_ERROR, modId, eventName, root.toString());
        if (!GAME_REPORTED.add(modId + "|" + eventName)) return;
        String version = Forge1201Runtime.sourceVersion(modId);
        if (contained) LOG.error("Legacy {} mod {} threw in its {} handler ({}); the failure is contained, so this mod's part of it is missing. If it repeats, "
                + "report it with latest.log", version, modId, eventName, link ? "it uses something 1.21.1 lacks" : "not a missing API", t);
        else LOG.error("Legacy {} mod {} threw in its {} handler ({}); the event continues to fail as it would have", version, modId, eventName,
                link ? "it uses something 1.21.1 lacks" : "not a missing API", t);
    }

    /**
     * Mod-bus events whose handlers only add to a collection (pack finders, registrations of renderers, colors, layers, attributes, capabilities...). A
     * handler that throws there loses only its own mod's additions, so after loading too (AddPackFindersEvent is posted again on every world creation) a
     * translated mod's failure is put on the mod (runtime error, with the event name) and the event goes on. Every other mod-bus event still rethrows
     * after loading: a half-done handler there can leave shared state inconsistent. Nested event types are listed by their binary name.
     */
    static final java.util.Set<String> ADDITIVE_MOD_EVENTS = java.util.Set.of(
            "net.neoforged.neoforge.event.AddPackFindersEvent",
            "net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent",
            "net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent",
            "net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent",
            "net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent",
            "net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent",
            "net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent",
            "net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent",
            "net.neoforged.neoforge.client.event.RegisterColorHandlersEvent",
            "net.neoforged.neoforge.client.event.RegisterEntitySpectatorShadersEvent",
            "net.neoforged.neoforge.client.event.RegisterGuiLayersEvent",
            "net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent",
            "net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent",
            "net.neoforged.neoforge.client.event.RegisterMenuScreensEvent",
            "net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent",
            "net.neoforged.neoforge.client.event.RegisterShadersEvent",
            "net.neoforged.neoforge.client.event.EntityRenderersEvent",
            "net.neoforged.neoforge.client.event.ModelEvent$RegisterAdditional");

    static boolean additiveModEvent(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) if (ADDITIVE_MOD_EVENTS.contains(c.getName())) return true;
        return false;
    }

    static <T extends Event> Consumer<T> legacyListener(String modId, Consumer<T> listener, boolean containLoadFailures) {
        return legacyListener(modId, listener, containLoadFailures, () -> loadingDone, LoadGuard1201::additiveModEvent);
    }

    static <T extends Event> Consumer<T> legacyListener(String modId, Consumer<T> listener, boolean containLoadFailures, java.util.function.BooleanSupplier loaded,
            java.util.function.Predicate<Class<?>> additive) {
        return event -> {
            // Forge 1.20.1 never emitted equipment changes for the new BODY slot.
            if (event instanceof LivingEquipmentChangeEvent change && !legacyEquipmentSlot(change.getSlot())) return;
            try {
                if (event instanceof net.neoforged.neoforge.event.LootTableLoadEvent loot) {
                    // which mod's handler leaves a null pool entry (dropped later by LootNullEntries1201, the loss goes to this mod)
                    int before = org.kylepitcock.legacyconnector.v1_20_1.migrate.LootNullEntries1201.nullCount(loot.getTable());
                    listener.accept(event);
                    if (org.kylepitcock.legacyconnector.v1_20_1.migrate.LootNullEntries1201.nullCount(loot.getTable()) > before) {
                        org.kylepitcock.legacyconnector.v1_20_1.migrate.LootNullEntries1201.noteAdder(loot.getName(), modId);
                    }
                } else {
                    listener.accept(event);
                }
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                if (event instanceof ContainedLegacyEvent) {
                    containedOnce(modId, event.getClass().getSimpleName(), t);
                    return;
                }
                if (!(event instanceof IModBusEvent) && containedGameEvent(event.getClass())) {
                    failGame(modId, event.getClass().getSimpleName(), t, true);
                    skipAsForgeDid(event);
                    return;
                }
                if (!containLoadFailures || !(event instanceof IModBusEvent)) sneaky(t);
                else if (!loaded.getAsBoolean()) fail(modId, event.getClass().getSimpleName(), t);
                else if (additive.test(event.getClass())) failGame(modId, event.getClass().getSimpleName(), t, true);
                else sneaky(t);
            }
        };
    }

    private static final java.util.Set<String> CONTAINED = ConcurrentHashMap.newKeySet();

    /** A legacy listener of a {@link ContainedLegacyEvent} threw: the stack once per mod and event, the rest of the listeners still run. */
    private static void containedOnce(String modId, String eventName, Throwable t) {
        if (CONTAINED.add(modId + " " + eventName)) {
            LOG.warn("Legacy mod {} threw in its {} listener; the failure is contained (logged once), the other listeners and the server go on", modId, eventName, t);
        }
    }

    private static boolean legacyEquipmentSlot(EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND, OFFHAND, FEET, LEGS, CHEST, HEAD -> true;
            default -> false;
        };
    }

    /**
     * Called by the catch block the loader wraps around a mod's mod-bus handler: swallows the exception when it belongs to a translated mod that is
     * still loading, rethrows it otherwise.
     */
    public static void contain(Object event, Throwable t) {
        String mod = activeMod();
        if (loadingDone && !(t instanceof VirtualMachineError) && enabled() && mod != null && Forge1201Runtime.modIds().contains(mod)
                && event instanceof IModBusEvent && additiveModEvent(event.getClass())) {
            failGame(mod, event.getClass().getSimpleName(), t, true);
            return;
        }
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, event == null ? "?" : event.getClass().getSimpleName(), t);
    }

    /**
     * A translated mod's {@code @Mod} constructor threw (the loader wraps its body, after the {@code super(...)} call): put on that mod, so FML does not
     * stop the start and refuse every later event to every mod. A native mod, a failure after loading or with containment off is thrown again.
     */
    public static void containConstruction(String mod, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, "construction", t);
    }

    /**
     * NeoForge's {@code ModLoader.postEventWrapContainerInModOrder} for the registry events: each mod in order, as the active container. A handler of a
     * translated mod that throws there (its {@code DeferredRegister}, a scanned subscriber: the handlers the other guards do not reach) would stop the
     * event for every mod after it, and the game then rolls every registry back to vanilla. While the game loads, such a failure is put on its mod (log,
     * problems, quarantine) and the next mod still gets the event; a failure of any other mod stops the start as before.
     * <p>Like NeoForge (and Forge 1.20.1), the event goes out one priority phase at a time across all mods: every mod's HIGHEST listeners, then every
     * mod's HIGH listeners, and so on. A LOWEST listener of one mod (Registrate's {@code onRegisterLate}) must see the NORMAL registrations of every
     * other mod; posting each mod's whole bus in turn broke that (native mods found other mods' blocks unbound when their items registered). A mod that
     * failed in one phase gets no later phase of the same event.
     */
    public static void postInModOrder(Event event) {
        if (!(event instanceof IModBusEvent)) return;
        ModLoadingContext context = ModLoadingContext.get();
        java.util.Set<String> failed = new java.util.HashSet<>();
        postAtEachPriority(phase -> net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
            if (failed.contains(container.getModId())) return;
            context.setActiveContainer(container);
            try {
                org.kylepitcock.legacyconnector.core.SafeLog.repairAfter("before registry callback " + container.getModId());
                container.acceptEvent(phase, (Event & IModBusEvent) event);
            } catch (RuntimeException | LinkageError t) {
                String mod = container.getModId();
                org.kylepitcock.legacyconnector.core.SafeLog.repairAfter(mod + " (" + event.getClass().getSimpleName() + ")");
                if (loadingDone || !enabled() || !Forge1201Runtime.modIds().contains(mod)) throw t;
                failed.add(mod);
                fail(mod, event.getClass().getSimpleName(), t);
            } finally {
                context.setActiveContainer(null);
                // one thread runs every mod's handlers: a mod that broke log4j's state would make every later mod's log calls throw
                org.kylepitcock.legacyconnector.core.SafeLog.repairAfter(container.getModId() + " (" + event.getClass().getSimpleName() + ")");
            }
        }));
    }

    static void postAtEachPriority(Consumer<EventPriority> dispatch) {
        for (EventPriority priority : EventPriority.values()) dispatch.accept(priority);
    }

    /**
     * Forge 1.20.1's {@code ModLoader.postEventWithWrapInModOrder(event, pre, post)}: each mod in order, {@code pre} and {@code post} around its bus (the
     * caller sets the active container there). A translated mod that throws while the game loads (in its handler or in the caller's {@code pre}/{@code post})
     * has the failure put on it and the next mod still gets the event; a failure of any other mod, or after loading, propagates as on Forge.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <E extends Event> void postInModOrder(E event, java.util.function.BiConsumer<ModContainer, E> pre, java.util.function.BiConsumer<ModContainer, E> post) {
        if (!(event instanceof IModBusEvent)) return;
        java.util.Set<String> failed = new java.util.HashSet<>();
        for (EventPriority phase : EventPriority.values()) {
            net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
                if (failed.contains(container.getModId())) return;
                boolean inPost = false;
                try {
                    if (pre != null) pre.accept(container, event);
                    container.acceptEvent(phase, (Event & IModBusEvent) event);
                    inPost = true;
                    if (post != null) post.accept(container, event);
                } catch (RuntimeException | LinkageError t) {
                    String mod = container.getModId();
                    if (loadingDone || !enabled() || !Forge1201Runtime.modIds().contains(mod)) throw t;
                    failed.add(mod);
                    fail(mod, event.getClass().getSimpleName(), t);
                    if (post != null && !inPost) {
                        try {
                            post.accept(container, event);
                        } catch (RuntimeException | LinkageError ignored) {
                            // the failure is already on this mod
                        }
                    }
                }
            });
        }
    }

    /**
     * Forge's {@code ModLoader.get().postEvent(event)} of a translated mod (a library posting its own mod bus event to every mod, often from inside its
     * own handler): each mod in order, like NeoForge's {@code ModLoader.postEvent}, but a listener of a translated mod that throws while the game loads
     * is put on that mod and the next mod still gets the event; before, the failure travelled back through the poster and stopped the start. The
     * active mod is left as it is (the poster's). Returns false when containment does not apply; the caller then posts as NeoForge does.
     */
    public static boolean postToEachMod(Event event) {
        if (!(event instanceof IModBusEvent) || !containsRegisterEvents()) return false;
        java.util.Set<String> failed = new java.util.HashSet<>();
        for (EventPriority phase : EventPriority.values()) {
            net.neoforged.fml.ModList.get().forEachModInOrder(container -> {
                if (failed.contains(container.getModId())) return;
                try {
                    container.acceptEvent(phase, (Event & IModBusEvent) event);
                } catch (RuntimeException | LinkageError t) {
                    String mod = container.getModId();
                    if (!Forge1201Runtime.modIds().contains(mod)) throw t;
                    failed.add(mod);
                    fail(mod, event.getClass().getSimpleName(), t);
                }
            });
        }
        return true;
    }

    /** Whether {@link #postInModOrder} replaces NeoForge's loop: translated mods are hosted and containment is on. */
    public static boolean containsRegisterEvents() {
        return enabled() && !loadingDone && !Forge1201Runtime.modIds().isEmpty();
    }

    private static boolean enabled() {
        return !Flags.NO_LOAD_CONTAINMENT.on();
    }

    /** Whether load failures of translated mods are contained (off: FML's own paths, as for a native mod). */
    public static boolean containmentEnabled() {
        return enabled();
    }

    /**
     * One {@code @EventBusSubscriber} class of a translated mod could not be loaded or registered ({@link AutoSubscribers1201}, {@code subscribeStatics}):
     * put on that mod like a failing handler (a link failure leaves the mod out on the next launch, any other exception keeps it), and the mod's other
     * subscriber classes still register. A native mod, a failure after loading or with containment off is thrown again, as FML would have failed.
     */
    public static void containSubscriber(String mod, String className, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || mod == null || !Forge1201Runtime.modIds().contains(mod)) {
            sneaky(t);
            return;
        }
        fail(mod, "@EventBusSubscriber class " + className, t);
    }

    /**
     * A registry freezes with objects that were built and never registered (vanilla fails the whole start with "Some intrusive holders were not
     * registered"). Objects whose class belongs to a translated mod are the trace of a registration that failed and was contained (the mod's register
     * handler threw before it registered them): they are left out of the freeze and put on that mod as a runtime error, the mod is kept. Returns the
     * objects to drop; the rest keep vanilla's failure. Nothing is dropped for a native mod, after loading or with containment off.
     */
    public static java.util.Set<Object> containUnregistered(String registry, java.util.Collection<Object> pending) {
        if (Forge1201Runtime.modIds().isEmpty()) return java.util.Set.of();
        return containUnregistered(registry, pending, LoadGuard1201::builderOf);
    }

    static java.util.Set<Object> containUnregistered(String registry, java.util.Collection<Object> pending, java.util.function.Function<Object, String> modOf) {
        java.util.Set<Object> drop = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (loadingDone || !enabled()) return drop;
        Map<String, java.util.List<String>> byMod = new java.util.LinkedHashMap<>();
        for (Object value : pending) {
            if (value == null) continue;
            String mod = modOf.apply(value);
            if (mod == null) continue;
            drop.add(value);
            java.util.List<String> names = byMod.computeIfAbsent(mod, k -> new java.util.ArrayList<>());
            if (names.size() < 10) names.add(value.getClass().getName());
        }
        byMod.forEach((mod, names) -> fail(mod, "registration (" + registry + ")",
                new IllegalStateException("built and never registered, left out of the registry: " + names)));
        return drop;
    }

    private static final Map<Object, String> BUILT_BY = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    /**
     * A built-in registry made a holder for a new object (every block, item, ... does in its constructor): while mods load, the translated mod whose code
     * built it is remembered, so an object of a vanilla class ({@code new Item(...)}) that never gets registered is put on that mod at the freeze.
     */
    public static void noteBuilt(Object value) {
        if (value == null || loadingDone || !enabled() || Forge1201Runtime.modIds().isEmpty()) return;
        String mod = WALKER.walk(frames -> frames.map(f -> f.getDeclaringClass()).filter(c -> !isPlatform(c.getName())).map(LoadGuard1201::translatedModOf)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null));
        if (mod != null) BUILT_BY.put(value, mod);
    }

    private static boolean isPlatform(String n) {
        return n.startsWith("java.") || n.startsWith("jdk.") || n.startsWith("sun.") || n.startsWith("net.minecraft.") || n.startsWith("net.neoforged.")
                || n.startsWith("org.kylepitcock.") || n.startsWith("legacyconnector.") || n.startsWith("com.mojang.");
    }

    /** The translated mod an object belongs to: its class's jar, else the mod whose code built it ({@link #noteBuilt}). */
    static String builderOf(Object value) {
        String mod = translatedModOf(value.getClass());
        return mod != null ? mod : BUILT_BY.get(value);
    }

    private static final Map<String, String> MOD_OF_MODULE = new ConcurrentHashMap<>();

    /** The translated mod whose jar holds {@code c}, or null. */
    public static String translatedModOf(Class<?> c) {
        String module = c.getModule().getName();
        if (module == null) return null;
        String mod = MOD_OF_MODULE.computeIfAbsent(module, LoadGuard1201::translatedModOfModule);
        return mod.isEmpty() ? null : mod;
    }

    private static String translatedModOfModule(String module) {
        try {
            for (var file : net.neoforged.fml.ModList.get().getModFiles()) {
                if (!module.equals(file.moduleName())) continue;
                for (var info : file.getMods()) if (Forge1201Runtime.modIds().contains(info.getModId())) return info.getModId();
            }
        } catch (RuntimeException e) {
            // no mod list yet: not attributable
        }
        return "";
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void sneaky(Throwable t) throws E {
        throw (E) t;
    }

    /** Whether deferred work ({@code enqueueWork}) of this mod is guarded: a translated mod, containment on, the game still loading. */
    public static boolean guardsWork(String mod) {
        return mod != null && enabled() && !loadingDone && Forge1201Runtime.modIds().contains(mod);
    }

    /** Deferred work of a translated mod threw while the game loads: put on that mod (see {@link #guardsWork}); otherwise rethrown. */
    public static void containWork(String mod, Throwable t) {
        if (!guardsWork(mod)) sneaky(t);
        fail(mod, "deferred setup", t);
    }

    /**
     * A failure the layer contained itself while posting a legacy event to one hosted mod (no loader-made catch around that handler): recorded and
     * quarantined like a contained one. Not for mods the layer does not host, nor after loading.
     */
    public static boolean recordContained(String modId, String eventName, Throwable t) {
        if (t instanceof VirtualMachineError || loadingDone || !enabled() || modId == null || !Forge1201Runtime.modIds().contains(modId)) return false;
        fail(modId, eventName, t);
        return true;
    }

    /**
     * Whether the class comes from a hosted mod whose loading failed and was contained: objects it built and never registered are left over from
     * the failure.
     */
    public static boolean ofFailedMod(Class<?> c) {
        if (FAILED.isEmpty() || c == null) return false;
        String module = c.getModule().getName();
        if (module == null) return false;
        for (String id : FAILED.keySet()) {
            var container = net.neoforged.fml.ModList.get().getModContainerById(id).orElse(null);
            if (container != null && module.equals(container.getModInfo().getOwningFile().moduleName())) return true;
        }
        return false;
    }

    static void fail(String modId, String eventName, Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String reason = (eventName + ": " + root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage())).replaceAll("\\s+", " ").trim();
        if (reason.length() > 200) reason = reason.substring(0, 200) + "...";
        boolean first = FAILED.putIfAbsent(modId, reason) == null;
        String version = Forge1201Runtime.sourceVersion(modId);
        if (!org.kylepitcock.legacyconnector.v1_20_1.migrate.FailureAttribution1201.isLinkFailure(t)) {
            // an exception in the mod's own code (not a missing API): contained, the mod is kept (it may come from another mod or from the layer)
            LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, modId, eventName, root.toString());
            if (first) LOG.error("Legacy {} mod {} threw in its {} handler; the failure is contained and the mod may be incomplete. It is not a missing API, "
                    + "so the mod is kept; if it repeats, report it with latest.log", version, modId, eventName, t);
            else LOG.error("Legacy {} mod {} threw again in its {} handler: {}", version, modId, eventName, root.toString());
            return;
        }
        LegacyProblems.record(LegacyProblems.Kind.LOAD_FAILURE, modId, eventName, root.toString());
        if (first) {
            LOG.error("Legacy {} mod {} cannot run here ({} in its {} handler); the failure is contained, the mod may be incomplete and is left out on the next launch",
                    version, modId, root.getClass().getSimpleName(), eventName, t);
            try {
                Quarantine.recordNow(modId, reason);
            } catch (RuntimeException e) {
                LOG.warn("Could not quarantine {}: {}", modId, e.toString());
            }
        } else {
            LOG.error("Mod {} threw again in its {} handler: {}", modId, eventName, root.toString());
        }
    }
}
