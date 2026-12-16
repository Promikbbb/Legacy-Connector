package legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BaseCapability;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 1.20.1's {@code getCapability(cap, side)} on block entities, entities and stacks, over NeoForge 1.21.1. The translator redirects every such call
 * here ({@code forge-call-rewrites.tsv}):
 * <ul>
 *   <li>a legacy class that declares {@code getCapability} implements the facade {@link ICapabilityProvider} (added by the translator) and answers itself;</li>
 *   <li>providers attached through {@link AttachCapabilitiesEvent} are asked next;</li>
 *   <li>for the capabilities NeoForge has counterparts of (items, fluids, energy) the NeoForge lookup is the last resort, so other mods' handlers are reached.</li>
 * </ul>
 * In the other direction {@code Forge1201Runtime} registers NeoForge providers for every legacy block entity type that call back into the legacy
 * {@code getCapability}, so NeoForge-side code (hoppers, pipes of other mods) sees legacy containers.
 */
public final class Caps1201 {
    private Caps1201() {
    }

    /** The providers attached to an object, with the dispatcher that saves the serializable ones (null without any). */
    private static final class Attached {
        final List<ICapabilityProvider> providers = new java.util.concurrent.CopyOnWriteArrayList<>();
        CapabilityDispatcher saved;
    }

    /**
     * Implemented (by mixins) by entities, block entities, chunks and stacks: they carry their providers themselves. A provider usually refers back to
     * its object, so a map keyed weakly by the object kept every one of them alive for the rest of the session.
     */
    public interface Holder1201 {
        Object legacyconnector$caps();

        void legacyconnector$caps(Object caps);
    }

    /** Providers of the other objects (levels), by identity. */
    private static final Map<Object, Attached> ATTACHED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static Attached state(Object object) {
        return object instanceof Holder1201 h ? (Attached) h.legacyconnector$caps() : ATTACHED.get(object);
    }

    /** {@code obj.getCapability(cap, side)}. */
    public static <T> LazyOptional<T> getCapability(Object recv, Capability<T> cap, Direction side) {
        if (recv instanceof ICapabilityProvider p) return p.getCapability(cap, side);
        return nativeGet(recv, cap, side, true);
    }

    /**
     * {@code obj.getCapability(cap)}. A provider is asked through its own one-argument method: a mod may put its logic there and make the sided form
     * delegate to it (Iron's Spells {@code PlayerMagicProvider}); going through the sided form from here recursed until the stack overflowed.
     */
    public static <T> LazyOptional<T> getCapability(Object recv, Capability<T> cap) {
        if (recv instanceof ICapabilityProvider p) return p.getCapability(cap);
        return nativeGet(recv, cap, null, true);
    }

    /**
     * {@code getCapability(cap, side)} of a game object (entity, block entity, stack, chunk) that its class does not override: what is attached to it,
     * then NeoForge's capabilities. Forge 1.20.1's game objects were providers themselves; the layer's mixins make them implement the facade again with
     * this as the body, so a mod that hands one around as a provider keeps the object itself (a later cast back to the entity works).
     */
    public static <T> LazyOptional<T> objectGetCapability(Object recv, Capability<T> cap, Direction side) {
        return nativeGet(recv, cap, side, true);
    }

    /** {@code super.getCapability(cap, side)} of a legacy class whose parent is a Minecraft class: what the base object offers by itself. */
    public static <T> LazyOptional<T> superGetCapability(Object recv, Capability<T> cap, Direction side) {
        LazyOptional<T> found = nativeGet(recv, cap, side, false);
        if (!found.isPresent() && selfProvidingTemplate(recv)) return new HandlerProvider(recv).getCapability(cap, side);
        return found;
    }

    /**
     * Forge's fluid handler templates for item stacks ({@code FluidHandlerItemStack}, {@code ...Simple}, {@code FluidBucketWrapper}) were capability
     * providers of themselves: {@code initCapabilities} returned such a handler and its {@code getCapability} answered {@code FLUID_HANDLER_ITEM} with it.
     * NeoForge's templates are no providers, so a legacy subclass that passes other capabilities to {@code super.getCapability} still answers itself.
     */
    private static boolean selfProvidingTemplate(Object recv) {
        return recv instanceof net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack
                || recv instanceof net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple
                || recv instanceof net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
    }

    public static <T> LazyOptional<T> superGetCapability(Object recv, Capability<T> cap) {
        return superGetCapability(recv, cap, null);
    }

    /** Objects whose legacy capabilities a NeoForge provider of the layer is asking on this thread (see {@link #bridged}). */
    private static final ThreadLocal<java.util.Set<Object>> BRIDGING = ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * The NeoForge capability providers the layer registers for legacy block entities, entities and items ask the object's Forge {@code getCapability}.
     * An object whose class does not override it answers with {@link #objectGetCapability}, which ends by asking NeoForge, which asks the same provider
     * again: the server overflowed its stack ticking such an entity (a mob of a pack mod looked up an item handler). While a provider asks an object, the
     * object's own body does not ask NeoForge again (its attached providers still answer), and a nested ask for the same object answers nothing.
     */
    public static <T> T bridged(Object object, java.util.function.Supplier<T> ask) {
        java.util.Set<Object> busy = BRIDGING.get();
        if (!busy.add(object)) return null;
        try {
            return ask.get();
        } finally {
            busy.remove(object);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> LazyOptional<T> nativeGet(Object recv, Capability<T> cap, Direction side, boolean askNeoForge) {
        List<ICapabilityProvider> attached = attached(recv);
        if (attached != null) {
            for (ICapabilityProvider p : attached) {
                // a handler may attach the object itself (it is its own provider, as on Forge): asking it again would not end
                if (p == recv) continue;
                LazyOptional<T> lo = p.getCapability(cap, side);
                if (lo.isPresent()) return lo;
            }
        }
        // a capability field a mod never filled (Forge compared it by identity, so its providers answered nothing): no NeoForge capability to ask
        if (!askNeoForge || cap == null || BRIDGING.get().contains(recv)) return LazyOptional.empty();
        Object instance = null;
        if (recv instanceof BlockEntity be && cap.mcc$block != null && be.getLevel() != null) {
            BlockCapability c = cap.mcc$block;
            instance = c.getCapability(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, context(c, side));
        } else if (recv instanceof Entity e && cap.mcc$entity != null) {
            EntityCapability c = cap.mcc$entity;
            instance = c.getCapability(e, context(c, side));
        } else if (recv instanceof ItemStack stack && cap.mcc$item != null) {
            ItemCapability c = cap.mcc$item;
            instance = c.getCapability(stack, context(c, side));
        }
        return LazyOptional.ofNullable((T) instance);
    }

    private static Object context(BaseCapability<?, ?> c, Direction side) {
        return c.contextClass() == Direction.class ? side : null;
    }

    // ---- attaching --------------------------------------------------------------------------------------------------------

    /** The providers of an object, attaching them on the first query (Forge did it when the object was created; stacks and block entities are too many to hook). */
    private static List<ICapabilityProvider> attached(Object recv) {
        if (recv == null || recv instanceof ItemStack stack && stack.isEmpty()) return null;
        Attached a = state(recv);
        if (a == null) {
            attach(recv);
            a = state(recv);
        }
        return a == null ? null : a.providers;
    }

    /**
     * Fires Forge's {@code AttachCapabilitiesEvent} for an object once and remembers the providers the listeners added. For a stack the item's own
     * {@code initCapabilities} comes first. Handlers that declare their object type (the generic argument of the event) only see matching objects: the
     * translator puts an {@code instanceof} guard at the head of such handlers, {@code ForgeApi1201.busAddGenericListener} filters the rest.
     */
    public static <T> void attach(T object) {
        if (state(object) != null) return;
        Attached attached = new Attached();
        List<ICapabilityProvider> providers = attached.providers;
        // before the event: a handler asking for a capability of the object must not attach again
        if (object instanceof Holder1201 h) h.legacyconnector$caps(attached);
        else ATTACHED.put(object, attached);
        if (object instanceof ItemStack stack && stack.getItem() instanceof InitCapabilities1201 init) {
            Object made = init.initCapabilities(stack, null); // typed Object: no cast, see asProvider
            if (made != null) providers.add(asProvider(made));
        }
        AttachCapabilitiesEvent<T> event = new AttachCapabilitiesEvent<>(object);
        try {
            NeoForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("An AttachCapabilitiesEvent handler failed for {}: {}", object.getClass().getName(), e.toString());
            }
        }
        providers.addAll(event.getCapabilities().values());
        CapabilityDispatcher saved = new CapabilityDispatcher(event.getCapabilities(), List.of());
        if (saved.hasWriters()) attached.saved = saved;
    }

    private record HandlerProvider(Object made) implements ICapabilityProvider {
        @Override
        @SuppressWarnings("unchecked")
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            boolean answers = cap == (Object) ForgeCapabilities.FLUID_HANDLER && made instanceof IFluidHandler
                    || cap == (Object) ForgeCapabilities.FLUID_HANDLER_ITEM && made instanceof IFluidHandlerItem
                    || cap == (Object) ForgeCapabilities.ITEM_HANDLER && made instanceof IItemHandler
                    || cap == (Object) ForgeCapabilities.ENERGY && made instanceof IEnergyStorage;
            return answers ? LazyOptional.of(() -> (T) made) : LazyOptional.empty();
        }
    }

    /** The serializable providers attached to an object, by their ids (what Forge saved as {@code ForgeCaps}), or null. */
    static CapabilityDispatcher saved(Object object) {
        Attached a = state(object);
        return a == null ? null : a.saved;
    }

    private static boolean warned;
    private static final ThreadLocal<Boolean> DELEGATING = new ThreadLocal<>();

    /**
     * The object a mod handed over as a capability provider, as one. Forge 1.20.1's fluid container templates ({@code FluidHandlerItemStack},
     * {@code FluidHandlerItemStackSimple}, {@code FluidBucketWrapper}) were providers themselves, answering {@code FLUID_HANDLER_ITEM} with
     * the handler; the translator renames them to NeoForge's templates, which are only handlers, so a mod's {@code initCapabilities} returning
     * one reached the layer as a non-provider (a ClassCastException when a stack was asked for a capability). Such a handler answers that
     * capability again. Forge 1.20.1 also made the game objects providers (stacks, entities, block entities, levels, chunks): handed over
     * as one, such an object answers through the layer's own lookup. Anything else answers nothing.
     */
    /** {@code o instanceof ICapabilityProvider} as Forge 1.20.1 answered it: a provider, or a game object Forge made one (see {@link #asProvider}). */
    public static boolean isProvider(Object o) {
        return o instanceof ICapabilityProvider || o instanceof ItemStack || o instanceof Entity || o instanceof BlockEntity
                || o instanceof net.minecraft.world.level.Level || o instanceof net.minecraft.world.level.chunk.LevelChunk;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ICapabilityProvider asProvider(Object o) {
        if (o == null || o instanceof ICapabilityProvider) return (ICapabilityProvider) o;
        if (o instanceof ItemStack || o instanceof Entity || o instanceof BlockEntity || o instanceof net.minecraft.world.level.Level
                || o instanceof net.minecraft.world.level.chunk.LevelChunk) {
            return new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    // a provider standing for the object it is attached to would ask itself again
                    if (DELEGATING.get() == Boolean.TRUE) return LazyOptional.empty();
                    DELEGATING.set(Boolean.TRUE);
                    try {
                        return Caps1201.getCapability(o, cap, side);
                    } finally {
                        DELEGATING.remove();
                    }
                }
            };
        }
        // a handler the mod returned (Forge's handler templates were providers of themselves): it answers the capabilities of its type
        return new HandlerProvider(o);
    }

    /** Implemented (by the translator) by every item class that declares Forge's {@code initCapabilities(stack, nbt)}. */
    public interface InitCapabilities1201 {
        ICapabilityProvider initCapabilities(ItemStack stack, net.minecraft.nbt.CompoundTag nbt);
    }

    /** The provider an item's {@code initCapabilities} made for a stack (for the NeoForge-side bridge), or null. */
    public static ICapabilityProvider itemProvider(ItemStack stack) {
        List<ICapabilityProvider> list = attached(stack);
        if (list == null || list.isEmpty()) return null;
        return new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                for (ICapabilityProvider p : list) {
                    LazyOptional<T> lo = p.getCapability(cap, side);
                    if (lo.isPresent()) return lo;
                }
                return LazyOptional.empty();
            }
        };
    }
}
