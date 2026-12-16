package legacyconnector.v1_20_1.net.minecraftforge.fml;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * Forge 1.20.1's {@code ModLoader}: a singleton ({@code ModLoader.get()}) with instance methods. NeoForge 1.21.1's class has static methods only, and its
 * events must be mod bus events; an event that is not one is not posted (nothing listens to it on a mod bus).
 */
public final class ModLoader {
    /** Forge 1.20.1's {@code ModLoader.LOGGER} (log4j): mods reach it by reflection for the log4j LoggerContext. Public so reflection needs no module opening. */
    public static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("net.minecraftforge.fml.ModLoader");
    private static final ModLoader INSTANCE = new ModLoader();

    private ModLoader() {
    }

    public static ModLoader get() {
        return INSTANCE;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Event> void postEvent(T event) {
        if (!org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.postToEachMod(event) && event instanceof IModBusEvent)
            net.neoforged.fml.ModLoader.postEvent((Event & IModBusEvent) event);
        org.kylepitcock.legacyconnector.v1_20_1.migrate.TabContentsEvents.posted(event);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Event> void postEventWrapContainerInModOrder(T event) {
        if (event instanceof IModBusEvent) net.neoforged.fml.ModLoader.postEventWrapContainerInModOrder((Event & IModBusEvent) event);
    }

    /**
     * {@code ModLoader.get().postEventWithWrapInModOrder(event, pre, post)}: the event to every mod's bus in mod order, {@code pre} and {@code post} called
     * around each mod (libraries make that mod the active container there, so its registrations get its namespace). A library re-posts its own
     * per-registry event this way from the {@code RegisterEvent}; without the method its whole register phase failed. A translated mod whose handler
     * throws while the game loads has the failure put on it and the next mod still gets the event (as {@code LoadGuard1201.postInModOrder}). An event
     * that is not a mod bus event is not posted.
     */
    public <T extends Event> void postEventWithWrapInModOrder(T event, java.util.function.BiConsumer<net.neoforged.fml.ModContainer, T> pre,
            java.util.function.BiConsumer<net.neoforged.fml.ModContainer, T> post) {
        if (event instanceof IModBusEvent) org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.postInModOrder(event, pre, post);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Event> T postEventWithReturn(T event) {
        if (!org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.postToEachMod(event) && event instanceof IModBusEvent)
            net.neoforged.fml.ModLoader.postEvent((Event & IModBusEvent) event);
        org.kylepitcock.legacyconnector.v1_20_1.migrate.TabContentsEvents.posted(event);
        return event;
    }

    /**
     * {@code ModLoader.get().runEventGenerator(container -> event)}: one event per mod, built from that mod's container and sent to that mod's own bus
     * (Cracker's Wither Storm and CrackersLib gather per-mod registrations this way). An event that is not a mod bus event is not posted.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Event> void runEventGenerator(java.util.function.Function<net.neoforged.fml.ModContainer, T> generator) {
        for (net.neoforged.fml.ModContainer container : net.neoforged.fml.ModList.get().getSortedMods()) {
            T event = generator.apply(container);
            if (event instanceof IModBusEvent) container.acceptEvent((Event & IModBusEvent) event);
        }
    }

    public static boolean isDataGenRunning() {
        return net.neoforged.neoforge.data.loading.DatagenModLoader.isRunningDataGen();
    }

    /** Whether no loading error has happened so far. */
    public static boolean isLoadingStateValid() {
        return !net.neoforged.fml.ModLoader.hasErrors();
    }

    /** {@code ModLoader.get().addWarning(warning)}: listed on the loading warnings screen. */
    public void addWarning(ModLoadingWarning warning) {
        net.neoforged.fml.ModLoader.addLoadingIssue(warning.toIssue());
    }

    public boolean hasErrors() {
        return net.neoforged.fml.ModLoader.hasErrors();
    }

    /** Forge 1.20.1's loading states in the order they complete (the state names mods pass to {@link #hasCompletedState}). */
    static final java.util.List<String> STATES = java.util.List.of("CONSTRUCT", "CREATE_REGISTRIES", "OBJECT_HOLDERS", "INJECT_CAPABILITIES",
            "UNFREEZE_DATA", "LOAD_REGISTRIES", "CONFIG_LOAD", "COMMON_SETUP", "SIDED_SETUP", "ENQUEUE_IMC", "PROCESS_IMC", "COMPLETE", "FREEZE_DATA",
            "NETWORK_LOCK");

    /** How many of {@link #STATES} have completed, moved forward by the native lifecycle events ({@code Forge1201Runtime}). */
    private static volatile int completed;

    /** The layer's lifecycle listeners: every state up to and including {@code state} has completed. */
    public static void completed(String state) {
        int i = STATES.indexOf(state) + 1;
        if (i > completed) completed = i;
    }

    /**
     * {@code ModLoader.get().hasCompletedState("LOAD_REGISTRIES")} (Moonlight loads its configs at once when the registries are in, or queues them). An unknown
     * name answers false, as Forge's did.
     */
    public boolean hasCompletedState(String state) {
        return completedState(state, completed, registriesLoaded());
    }

    /**
     * Forge 1.20.1 loaded the registries before the CLIENT and COMMON configs (states LOAD_REGISTRIES, then CONFIG_LOAD); NeoForge 1.21.1 too
     * ({@code CommonModLoader.begin}: registry initialization, then config loading), but it fires no lifecycle event in between. Once NeoForge says the
     * registries are in, every state up to LOAD_REGISTRIES has completed: Moonlight's config {@code Loading} handler asks for it while NeoForge loads the
     * COMMON configs and refused to go on ("Some OTHER mod has forcefully loaded ALL other mods configs") when the answer was still false.
     */
    static boolean completedState(String state, int completedStates, boolean registriesLoaded) {
        int i = STATES.indexOf(state);
        if (i < 0) return false;
        int done = registriesLoaded ? Math.max(completedStates, STATES.indexOf("LOAD_REGISTRIES") + 1) : completedStates;
        return i < done;
    }

    private static boolean registriesLoaded() {
        try {
            return net.neoforged.neoforge.internal.CommonModLoader.areRegistriesLoaded();
        } catch (LinkageError e) {
            return false;
        }
    }
}
