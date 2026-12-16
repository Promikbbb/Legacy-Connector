package org.kylepitcock.legacyconnector.v1_20_1;

import java.lang.annotation.ElementType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.fml.javafmlmod.AutomaticEventSubscriber;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@code @EventBusSubscriber} classes of a translated 1.20.1 mod, registered by the layer instead of FML's {@code AutomaticEventSubscriber}, so that one
 * class that cannot be loaded or registered is contained ({@link LoadGuard1201#containSubscriber}) instead of stopping the whole start with FML's "Failed to
 * register automatic subscribers". Everything else is FML 4's behaviour:
 * <ul>
 *   <li>the same moment: the mod's generated entry class calls {@link #inject} as the last step of its constructor, which is where FML's
 *       {@code constructMod} calls {@code inject} next, and in the scan data's order;</li>
 *   <li>the same choice of classes: a class goes to the mod its {@code modid} names, without one to the mod whose {@code @Mod} class it is, else to every mod
 *       of the file that registers ({@code getOrDefault("modid", ...)} as FML does); a class whose {@code value} (dist) does not include this side is skipped
 *       and never loaded;</li>
 *   <li>the same registration: the {@code @SubscribeEvent} methods decide the bus (mod-bus events go to the mod's bus, the others to the game bus; a class
 *       with both is registered per method), as FML 4 does; its {@code bus} attribute is not read, as FML 4 does not read it.</li>
 * </ul>
 * FML would then register the same classes a second time: the first mod of a file to get here takes the file's {@code @EventBusSubscriber} entries out of
 * the scan data FML's {@code inject} reads (the same object, {@code IModFile.getScanResult()}), and every mod of the file registers from that taken list.
 * Native mods and files shared with a native mod stay on FML's path, as does everything when load containment is off. A mod of another language
 * provider (Kotlin for Forge) gets that provider's rule for Kotlin {@code object} subscribers: the object's instance is registered ({@link #registerObject}).
 */
public final class AutoSubscribers1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Subscribers");
    static final Type SUBSCRIBER = Type.getType(EventBusSubscriber.class);
    static final Type MOD = Type.getType(Mod.class);
    /** The entries taken from each file's scan data, in its order (the scan data object is the file's own: identity). */
    private static final Map<ModFileScanData, List<ModFileScanData.AnnotationData>> TAKEN = new IdentityHashMap<>();

    private AutoSubscribers1201() {}

    /** Called by a translated mod's generated entry class at the end of its constructor (see {@code ModConstructors1201.entryClasses}). */
    public static void inject(Class<?> entry) {
        if (!LoadGuard1201.containmentEnabled()) return; // FML registers them as it always did
        ModContainer container;
        try {
            container = ModLoadingContext.get().getActiveContainer();
        } catch (RuntimeException e) {
            return;
        }
        if (container == null || !Forge1201Runtime.modIds().contains(container.getModId())) return;
        IModFileInfo file = container.getModInfo().getOwningFile();
        if (file == null || file.getFile() == null) return;
        for (IModInfo mod : file.getMods()) if (!Forge1201Runtime.modIds().contains(mod.getModId())) return; // a file shared with a native mod: FML's path
        ModFileScanData scan = file.getFile().getScanResult();
        if (scan == null || !declaresMod(scan, entry.getName())) return; // the active container is not this entry's mod: leave it to FML
        if (!everyModHasAnEntry(scan)) return; // another mod of the file has no entry: its provider registers the file's subscribers
        String modId = container.getModId();
        // a mod of another language provider (Kotlin for Forge) registers Kotlin objects by their instance, as that provider does
        boolean objects = !(container instanceof net.neoforged.fml.javafmlmod.FMLModContainer);
        register(modId, take(scan), modClasses(scan), entry.getModule().getClassLoader(), net.neoforged.fml.loading.FMLEnvironment.dist,
                container.getEventBus(), net.neoforged.fml.loading.FMLLoader.getBindings().getGameBus(), objects,
                (className, t) -> LoadGuard1201.containSubscriber(modId, className, t));
    }

    private static boolean declaresMod(ModFileScanData scan, String className) {
        for (ModFileScanData.AnnotationData a : scan.getAnnotations())
            if (MOD.equals(a.annotationType()) && a.targetType() == ElementType.TYPE && a.clazz().getClassName().equals(className)) return true;
        return false;
    }

    /**
     * Before any mod is constructed (single-threaded, {@code CommonModLoader.begin}): takes the subscriber entries of every file of translated mods out of
     * its scan data. Taking them at the end of each mod's constructor raced with other mods constructing in parallel that read all scan data (Refined
     * Storage's API.deliver: ConcurrentModificationException, run 43); {@link #inject} answers the taken lists.
     */
    public static void takeAllBeforeConstruction() {
        if (!LoadGuard1201.containmentEnabled()) return;
        try {
            var files = net.neoforged.fml.loading.LoadingModList.get();
            if (files == null) return;
            for (var info : files.getModFiles()) {
                if (info == null || info.getFile() == null || info.getMods().isEmpty()) continue;
                boolean translated = true;
                for (IModInfo mod : info.getMods()) if (!Forge1201Runtime.modIds().contains(mod.getModId())) translated = false;
                if (!translated) continue; // a file shared with a native mod: FML's path
                ModFileScanData scan = info.getFile().getScanResult();
                if (scan != null && everyModHasAnEntry(scan)) take(scan);
            }
        } catch (RuntimeException e) {
            LOG.warn("Could not take the event subscribers of translated mods before construction: {}", e.toString());
        }
    }

    /**
     * Every {@code @Mod} of the file sits on a generated entry class ({@code <Main>_LcModEntry}, ModConstructors1201), whose constructor calls
     * {@link #inject}. A mod class that got no entry (a Scala object constructed by its language provider) never calls it: taking that file's
     * subscribers lost every one of them (geometry loaders, colour handlers, client setup), so the file stays on FML's or its provider's path.
     */
    public static boolean everyModHasAnEntry(ModFileScanData scan) {
        boolean any = false;
        for (ModFileScanData.AnnotationData a : scan.getAnnotations()) {
            if (!MOD.equals(a.annotationType()) || a.targetType() != ElementType.TYPE) continue;
            any = true;
            if (!a.clazz().getClassName().endsWith("_LcModEntry")) return false;
        }
        return any;
    }

    /** Takes the file's {@code @EventBusSubscriber} entries out of its scan data, once; later calls answer the same list. */
    static List<ModFileScanData.AnnotationData> take(ModFileScanData scan) {
        synchronized (TAKEN) {
            List<ModFileScanData.AnnotationData> taken = TAKEN.get(scan);
            if (taken != null) return taken;
            taken = new ArrayList<>();
            synchronized (scan) {
                var it = scan.getAnnotations().iterator();
                while (it.hasNext()) {
                    ModFileScanData.AnnotationData a = it.next();
                    if (SUBSCRIBER.equals(a.annotationType()) && a.targetType() == ElementType.TYPE) {
                        taken.add(a);
                        it.remove();
                    }
                }
            }
            taken = List.copyOf(taken);
            TAKEN.put(scan, taken);
            return taken;
        }
    }

    /** FML's map from {@code @Mod} class name to mod id, read from the same scan data. */
    static Map<String, String> modClasses(ModFileScanData scan) {
        Map<String, String> out = new HashMap<>();
        for (ModFileScanData.AnnotationData a : scan.getAnnotations()) {
            if (MOD.equals(a.annotationType()) && a.annotationData().get("value") instanceof String id) out.put(a.clazz().getClassName(), id);
        }
        return out;
    }

    /**
     * FML 4's {@code AutomaticEventSubscriber.inject} for one mod over the taken entries, each class on its own: a failure goes to {@code contain} (class
     * name, exception) and the next class is registered.
     */
    static void register(String modId, List<ModFileScanData.AnnotationData> subscribers, Map<String, String> modClasses, ClassLoader loader, Dist dist,
            IEventBus modBus, IEventBus gameBus, BiConsumer<String, Throwable> contain) {
        register(modId, subscribers, modClasses, loader, dist, modBus, gameBus, false, contain);
    }

    /** @param objects the mod's language provider registers Kotlin {@code object} subscribers by their instance (Kotlin for Forge) */
    static void register(String modId, List<ModFileScanData.AnnotationData> subscribers, Map<String, String> modClasses, ClassLoader loader, Dist dist,
            IEventBus modBus, IEventBus gameBus, boolean objects, BiConsumer<String, Throwable> contain) {
        for (ModFileScanData.AnnotationData a : subscribers) {
            EnumSet<Dist> sides = AutomaticEventSubscriber.getSides(a.annotationData().get("value"));
            String className = a.clazz().getClassName();
            Object target = a.annotationData().getOrDefault("modid", modClasses.getOrDefault(className, modId));
            if (!modId.equals(target) || !sides.contains(dist)) continue;
            try {
                Class<?> type = Class.forName(className, true, loader);
                Object instance = objects ? objectInstance(type) : null;
                if (instance != null) registerObject(modId, instance, modBus, gameBus);
                else registerClass(modId, type, modBus, gameBus);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                contain.accept(className, t);
            }
        }
    }

    /** The {@code INSTANCE} of a Kotlin {@code object} (no public constructor, a static final {@code INSTANCE} of its own type), else null. */
    static Object objectInstance(Class<?> type) throws IllegalAccessException {
        if (type.getConstructors().length != 0) return null;
        java.lang.reflect.Field f;
        try {
            f = type.getDeclaredField("INSTANCE");
        } catch (NoSuchFieldException e) {
            return null;
        }
        int mods = f.getModifiers();
        if (f.getType() != type || !Modifier.isStatic(mods) || !Modifier.isFinal(mods)) return null;
        f.setAccessible(true);
        return f.get(null);
    }

    /**
     * Kotlin for Forge 5's registration of an {@code object} subscriber: its {@code @SubscribeEvent} functions decide the bus; the instance is registered on
     * the mod bus or the game bus, and an object with both kinds per function.
     */
    private static void registerObject(String modId, Object instance, IEventBus modBus, IEventBus gameBus) {
        List<Method> modListeners = new ArrayList<>();
        List<Method> gameListeners = new ArrayList<>();
        for (Method m : instance.getClass().getDeclaredMethods()) {
            if (!m.isAnnotationPresent(SubscribeEvent.class)) continue;
            if (m.getParameterCount() != 1 || !Event.class.isAssignableFrom(m.getParameterTypes()[0]))
                throw new IllegalArgumentException("Method " + m + " annotated with @SubscribeEvent must have only one parameter that is an Event subtype");
            (IModBusEvent.class.isAssignableFrom(m.getParameterTypes()[0]) ? modListeners : gameListeners).add(m);
        }
        // mod-bus functions each get a guarded listener (see registerClass); game-bus ones keep the bus's own registration. A target already on a bus
        // (the mod registered it by hand first) is not added again, as Forge's register returned for a target it had (Subscriptions1201)
        if (!modListeners.isEmpty() && Subscriptions1201.claim(modBus, instance)) for (Method m : modListeners) addMember(modBus, instance, m, modId, false);
        if (!gameListeners.isEmpty() && Subscriptions1201.claim(gameBus, instance)) for (Method m : gameListeners) addMember(gameBus, instance, m, modId, true);
        LOG.debug("Registered Kotlin object subscriber {}", instance.getClass().getName());
    }

    /**
     * The listeners already added, per bus (method and instance). EventBus.register(target) returned early for a target it already had, so a subscriber
     * class injected twice ran once; addListener has no such check (in the ATM9 run a second registration of a CraftingHelper ingredient type crashed
     * registry init). Keyed by bus identity: one entry per mod bus and the game bus, which live as long as the game.
     */
    private static final Map<IEventBus, java.util.Set<List<Object>>> ADDED = java.util.Collections.synchronizedMap(new IdentityHashMap<>());

    /** Identity of a listener instance: an object's own equals/hashCode must not merge two instances. */
    private record IdentityKey(Object instance) {
        @Override
        public boolean equals(Object o) {
            return o instanceof IdentityKey k && k.instance == instance;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(instance);
        }
    }

    @SuppressWarnings("unchecked")
    private static void addMember(IEventBus bus, Object instance, Method m, String guardedMod, boolean gameBus) {
        java.util.Set<List<Object>> added = ADDED.computeIfAbsent(bus, b -> java.util.concurrent.ConcurrentHashMap.newKeySet());
        if (!added.add(List.of(m, instance == null ? m.getDeclaringClass() : new IdentityKey(instance)))) return;
        SubscribeEvent sub = m.getAnnotation(SubscribeEvent.class);
        m.setAccessible(true);
        java.util.function.Consumer<Event> call = event -> {
            try {
                m.invoke(instance, event);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw AutoSubscribers1201.<RuntimeException>sneaky(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
        java.util.function.Consumer<Event> listener = guardedMod == null ? call : gameBus ? LoadGuard1201.guardGame(guardedMod, call) : LoadGuard1201.guard(guardedMod, call);
        Class<? extends Event> type = (Class<? extends Event>) m.getParameterTypes()[0];
        // addListener refuses an abstract event; Forge delivered every subclass's event to it (as busRegister does for a mod's own register)
        List<Class<? extends Event>> types = Modifier.isAbstract(type.getModifiers()) ? legacyconnector.v1_20_1.ForgeApi1201.concreteEvents(type) : List.of(type);
        for (Class<? extends Event> t : types) bus.addListener(sub.priority(), sub.receiveCanceled(), (Class<Event>) t, listener);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E sneaky(Throwable t) throws E {
        throw (E) t;
    }

    private static void registerClass(String modId, Class<?> type, IEventBus modBus, IEventBus gameBus) {
        List<Method> modListeners = new ArrayList<>();
        List<Method> gameListeners = new ArrayList<>();
        for (Method m : type.getDeclaredMethods()) {
            if (!m.isAnnotationPresent(SubscribeEvent.class)) continue;
            if (!Modifier.isStatic(m.getModifiers()))
                throw new IllegalArgumentException("Method " + m + " annotated with @SubscribeEvent is non-static. @EventBusSubscriber can only be used with static methods.");
            if (m.getParameterCount() != 1 || !Event.class.isAssignableFrom(m.getParameterTypes()[0]))
                throw new IllegalArgumentException("Method " + m + " annotated with @SubscribeEvent must have only one parameter that is an Event subtype");
            (IModBusEvent.class.isAssignableFrom(m.getParameterTypes()[0]) ? modListeners : gameListeners).add(m);
        }
        // each mod-bus method is a listener of its own behind the load guard: NeoForge posts the client registration events (block colours, key mappings,
        // renderers) from Minecraft's constructor through FML's ModLoader.postEvent, which stops the game at the first handler that throws; a translated
        // mod's handler that cannot run (a VerifyError) is put on its mod instead, as its other mod-bus handlers are
        // a class already on a bus (the mod registered it by hand first) is not added again; a later register of it by the mod is a no-op (Subscriptions1201)
        // each game-bus method too, behind the game guard: a failure while loading or in a world's data setup (loot tables, commands) is put on the
        // mod and contained instead of failing the world load for every mod; other failures are counted on the mod and thrown again
        if (!modListeners.isEmpty() && Subscriptions1201.claim(modBus, type)) for (Method m : modListeners) addMember(modBus, null, m, modId, false);
        if (!gameListeners.isEmpty() && Subscriptions1201.claim(gameBus, type)) for (Method m : gameListeners) addMember(gameBus, null, m, modId, true);
        LOG.debug("Registered @EventBusSubscriber class {}", type.getName());
    }
}
