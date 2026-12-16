package legacyconnector.v1_20_1;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;

/**
 * The long tail of small Forge 1.20.1 event and hook methods whose NeoForge 1.21.1 form changed shape (a float became a
 * {@code DeltaTracker}, a getter was renamed, a value moved into the registry-aware overload). Reached from
 * {@code forward/1.20.1/forge-call-rewrites.tsv} with a {@code Tail.} prefix on the helper name; instance calls get the receiver first.
 */
public final class ForgeApiTail1201 {

    /**
     * {@code EntityAttributeCreationEvent.put(type, attributes)}: a side-by-side library copy (next to its native build) puts the same entity types the native
     * build already put (its entity types are the native ones), and NeoForge refuses a second entry ("Duplicate DefaultAttributes entry"). The copy's
     * duplicate is ignored.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void attributeCreationPut(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent event, net.minecraft.world.entity.EntityType type,
            net.minecraft.world.entity.ai.attributes.AttributeSupplier attributes) {
        // the active container is not set while the mod bus dispatches: the caller's relocated package (SideBySide) tells the copy
        Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
        try {
            event.put(type, attributes);
        } catch (IllegalStateException duplicate) {   // the copy loads after the native build: the native attributes are in, an entity only the copy has is not
            if (!caller.getName().startsWith("legacyconnector_relocated.")) throw duplicate;
        }
    }
    private ForgeApiTail1201() {}

    // ---- living / player events

    /** Looting is an enchantment effect on the damage source's weapon now; the event no longer carries a level. */
    public static int lootingLevel(LivingDropsEvent event) {
        return 0;
    }

    /** Forge's {@code OnDatapackSyncEvent.getPlayers()}: the player that joined, or everyone after a {@code /reload}. */
    public static java.util.List<net.minecraft.server.level.ServerPlayer> datapackSyncPlayers(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        return event.getRelevantPlayers().toList();
    }

    public static void criticalSetDamageModifier(CriticalHitEvent event, float modifier) {
        event.setDamageMultiplier(modifier);
    }

    public static float criticalGetDamageModifier(CriticalHitEvent event) {
        return event.getDamageMultiplier();
    }

    public static void changeTargetSet(LivingChangeTargetEvent event, LivingEntity target) {
        event.setNewAboutToBeSetTarget(target);
    }

    public static LivingEntity changeTargetGet(LivingChangeTargetEvent event) {
        return event.getNewAboutToBeSetTarget();
    }

    public static MobEffect removeEffect(MobEffectEvent.Remove event) {
        return event.getEffect().value();
    }

    public static BlockState bonemealBlock(BonemealEvent event) {
        return event.getState();
    }

    /** The eye height is part of the entity dimensions now. */
    public static void sizeSetNewEyeHeight(EntityEvent.Size event, float eyeHeight) {
        EntityDimensions size = event.getNewSize();
        if (size != null) event.setNewSize(size.withEyeHeight(eyeHeight));
    }

    public static float sizeGetNewEyeHeight(EntityEvent.Size event) {
        EntityDimensions size = event.getNewSize();
        return size == null ? 0.0F : size.eyeHeight();
    }

    // ---- energy

    public static Tag energySerialize(EnergyStorage storage) {
        return storage.serializeNBT(RegistryAccess.EMPTY);
    }

    public static void energyDeserialize(EnergyStorage storage, Tag tag) {
        storage.deserializeNBT(RegistryAccess.EMPTY, tag);
    }

    // ---- items

    /** Forge's relaxed stacking: same item and same data. */
    public static boolean canItemStacksStackRelaxed(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || !a.isStackable()) return false;
        return net.minecraft.world.item.ItemStack.isSameItemSameComponents(a, b);
    }

    public static net.minecraft.world.level.material.Fluid fluidGetRawFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
        return stack.getFluid();
    }

    // ---- interaction events

    private static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result fromTri(net.neoforged.neoforge.common.util.TriState s) {
        return s == net.neoforged.neoforge.common.util.TriState.TRUE ? legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW
                : s == net.neoforged.neoforge.common.util.TriState.FALSE ? legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY
                : legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
    }

    private static net.neoforged.neoforge.common.util.TriState toTri(legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        return r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW ? net.neoforged.neoforge.common.util.TriState.TRUE
                : r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY ? net.neoforged.neoforge.common.util.TriState.FALSE
                : net.neoforged.neoforge.common.util.TriState.DEFAULT;
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result leftClickGetUseBlock(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e) {
        return fromTri(e.getUseBlock());
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result leftClickGetUseItem(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e) {
        return fromTri(e.getUseItem());
    }

    public static void leftClickSetUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e,
            legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        e.setUseBlock(toTri(r));
    }

    public static void leftClickSetUseItem(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e,
            legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result r) {
        e.setUseItem(toTri(r));
    }

    /**
     * Forge's base event carried the cancellation result; only the right-click events do now. For the others (the empty clicks, the left click on a block)
     * the result is kept beside the event, so a listener that sets it and a later one that reads it agree as in 1.20.1; nothing in 1.21.1 acts on it, as
     * Forge's own hooks ignored it for those events.
     */
    public static void interactSetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent e, net.minecraft.world.InteractionResult result) {
        if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock b) b.setCancellationResult(result);
        else if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem i) i.setCancellationResult(result);
        else if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract x) x.setCancellationResult(result);
        else synchronized (CANCELLATION_RESULTS) {
            CANCELLATION_RESULTS.put(e, result);
        }
    }

    /** 1.20.1 {@code PlayerInteractEvent.getCancellationResult()}: PASS until a listener set one, as Forge's field. */
    public static net.minecraft.world.InteractionResult interactGetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent e) {
        if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock b) return b.getCancellationResult();
        if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem i) return i.getCancellationResult();
        if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract x) return x.getCancellationResult();
        synchronized (CANCELLATION_RESULTS) {
            return CANCELLATION_RESULTS.getOrDefault(e, net.minecraft.world.InteractionResult.PASS);
        }
    }

    public static void interactSetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty e, net.minecraft.world.InteractionResult result) {
        interactSetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e, result);
    }

    public static net.minecraft.world.InteractionResult interactGetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty e) {
        return interactGetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e);
    }

    public static net.minecraft.world.InteractionResult interactGetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickEmpty e) {
        return interactGetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e);
    }

    public static net.minecraft.world.InteractionResult interactGetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e) {
        return interactGetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e);
    }

    private static final java.util.Map<net.neoforged.neoforge.event.entity.player.PlayerInteractEvent, net.minecraft.world.InteractionResult> CANCELLATION_RESULTS = new java.util.WeakHashMap<>();

    // ---- attributes

    private static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> holder(net.minecraft.world.entity.ai.attributes.Attribute a) {
        return net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(a);
    }

    @SuppressWarnings("unchecked")
    public static void attributeAdd(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent e, net.minecraft.world.entity.EntityType<?> type,
            net.minecraft.world.entity.ai.attributes.Attribute attribute) {
        e.add((net.minecraft.world.entity.EntityType<? extends LivingEntity>) type, holder(attribute));
    }

    @SuppressWarnings("unchecked")
    public static void attributeAddValue(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent e, net.minecraft.world.entity.EntityType<?> type,
            net.minecraft.world.entity.ai.attributes.Attribute attribute, double value) {
        e.add((net.minecraft.world.entity.EntityType<? extends LivingEntity>) type, holder(attribute), value);
    }

    @SuppressWarnings("unchecked")
    public static boolean attributeHas(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent e, net.minecraft.world.entity.EntityType<?> type,
            net.minecraft.world.entity.ai.attributes.Attribute attribute) {
        return e.has((net.minecraft.world.entity.EntityType<? extends LivingEntity>) type, holder(attribute));
    }

    public static void interactSetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e,
            net.minecraft.world.InteractionResult result) {
        interactSetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e, result);
    }

    public static void interactSetCancellationResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickEmpty e,
            net.minecraft.world.InteractionResult result) {
        interactSetCancellationResult((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent) e, result);
    }

    // ---- fml event bus subscriber: Bus.bus() was a supplier of the bus

    /**
     * {@code ParallelDispatchEvent.enqueueWork} of a 1.20.1 mod. A side-by-side copy beside its native build registers none of its content (the native
     * build owns those ids), so its deferred setup (screens, renderers, item properties for that content) meets unbound holders: such a task's failure is
     * logged and skipped instead of failing the loading stage. A hosted mod's own deferred work that throws is contained like its handlers (the mod is
     * quarantined, the start goes on); FML ran it after the handlers, outside the guard around them.
     */
    @SuppressWarnings("unchecked")
    public static java.util.concurrent.CompletableFuture<Void> enqueueWork(Object receiver, Runnable work) {
        // the rewrite key matches every enqueueWork(Runnable) of a NeoForge-side owner; only lifecycle events get the guard
        if (!(receiver instanceof net.neoforged.fml.event.lifecycle.ParallelDispatchEvent event))
            return (java.util.concurrent.CompletableFuture<Void>) otherEnqueueWork(receiver, Runnable.class, work);
        String unit = ForgeApi1201.copyBesideNative(work.getClass());
        String mod = org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
        return event.enqueueWork(() -> {
            try {
                work.run();
            } catch (VirtualMachineError fatal) {
                throw fatal;
            } catch (RuntimeException | Error e) {
                if (unit != null && !(e instanceof Error && !(e instanceof LinkageError))) copyWorkSkipped(unit, e);
                else if (!org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.recordContained(mod, "deferred work", e)) throw e;
            }
        });
    }

    /** {@code enqueueWork} of any other receiver (packet contexts, the 1.20.1 {@code NetworkEvent.Context} facade): its own public method, unchanged. */
    private static java.util.concurrent.CompletableFuture<?> otherEnqueueWork(Object receiver, Class<?> taskType, Object work) {
        if (receiver instanceof legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent.Context context)
            return taskType == Runnable.class ? context.enqueueWork((Runnable) work) : context.enqueueWork((java.util.function.Supplier<?>) work);
        if (receiver instanceof net.neoforged.neoforge.network.handling.IPayloadContext context)
            return taskType == Runnable.class ? context.enqueueWork((Runnable) work) : context.enqueueWork((java.util.function.Supplier<?>) work);
        try {
            java.lang.reflect.Method m = receiver.getClass().getMethod("enqueueWork", taskType);
            return (java.util.concurrent.CompletableFuture<?>) m.invoke(receiver, work);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("enqueueWork on " + receiver.getClass().getName(), e);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> java.util.concurrent.CompletableFuture<T> enqueueWork(Object receiver, java.util.function.Supplier<T> work) {
        if (!(receiver instanceof net.neoforged.fml.event.lifecycle.ParallelDispatchEvent event))
            return (java.util.concurrent.CompletableFuture<T>) otherEnqueueWork(receiver, java.util.function.Supplier.class, work);
        String unit = ForgeApi1201.copyBesideNative(work.getClass());
        String mod = org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
        return event.enqueueWork(() -> {
            try {
                return work.get();
            } catch (VirtualMachineError fatal) {
                throw fatal;
            } catch (RuntimeException | Error e) {
                if (unit != null && !(e instanceof Error && !(e instanceof LinkageError))) copyWorkSkipped(unit, e);
                else if (!org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.recordContained(mod, "deferred work", e)) throw e;
                return null;
            }
        });
    }

    private static void copyWorkSkipped(String unit, Throwable e) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").warn(
                "Deferred setup task of {} skipped: {} (the native build owns this content; the copy only serves 1.20.1 addons)", unit, e.toString());
    }

    /** {@code ModLoadingContext.getActiveContainer()}: a language provider that cleared the context while the mod runs answers with the calling mod. */
    public static net.neoforged.fml.ModContainer activeContainer(net.neoforged.fml.ModLoadingContext context) {
        return legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(context);
    }

    /**
     * {@code ModLoadingContext.getActiveNamespace()} in mod code, with the same fallback. In a side-by-side copy it is the original mod id: the copy registers
     * under that namespace and compares it with its MODID constant (Immersive Engineering's "Restricted fields may only be set by ...").
     */
    public static String activeNamespace(net.neoforged.fml.ModLoadingContext context) {
        return ForgeApi1201.originalNamespace(legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeNamespace(context));
    }

    public static java.util.function.Supplier<net.neoforged.bus.api.IEventBus> busBus(net.neoforged.fml.common.EventBusSubscriber.Bus bus) {
        if (bus == net.neoforged.fml.common.EventBusSubscriber.Bus.MOD) {
            return () -> legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get()).getEventBus();
        }
        return () -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
    }

    // ---- block break experience: no longer part of the event (it is a drop now); the value is kept per event so a handler reads back what it set

    private static final java.util.Map<Object, Integer> EXP = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static int breakGetExpToDrop(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) {
        return EXP.getOrDefault(e, 0);
    }

    public static void breakSetExpToDrop(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e, int exp) {
        EXP.put(e, exp);
    }

    public static int commonHooksLootingLevel(net.minecraft.world.entity.Entity target, net.minecraft.world.entity.Entity killer,
            net.minecraft.world.damagesource.DamageSource source) {
        return 0;
    }

    public static net.minecraft.core.Registry<?> registerEventVanillaRegistry(net.neoforged.neoforge.registries.RegisterEvent e) {
        return e.getRegistry();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.registries.DeferredHolder holderCreateWithNamespace(net.minecraft.resources.ResourceLocation name,
            net.minecraft.resources.ResourceKey registry, String modid) {
        return net.neoforged.neoforge.registries.DeferredHolder.create(registrationKey(registry), name);
    }

    /**
     * The registry a 1.20.1 registration under {@code key} goes to. Enchantments were a static registry in 1.20.1 ({@code Registries.ENCHANTMENT}, the same
     * key as {@code ForgeRegistries.Keys.ENCHANTMENTS}); 1.21.1 made them data driven, and the mods' enchantment objects live in the layer's registry of
     * legacy enchantments ({@code LegacyEnchantments}). A holder made under the vanilla key would look for a registry that is not there and throw on its
     * first read ("Registry not present").
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.resources.ResourceKey registrationKey(net.minecraft.resources.ResourceKey key) {
        return net.minecraft.core.registries.Registries.ENCHANTMENT.equals(key) ? org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY : key;
    }

    /**
     * {@code RegistryObject.create(name, registryName, modid)} (also {@code createOptional}): the registry given by its name. Forge's own registries
     * ({@code forge:fluid_type}...) are NeoForge's ({@code neoforge:}) when one of that name exists.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.registries.DeferredHolder holderCreateWithRegistryName(net.minecraft.resources.ResourceLocation name,
            net.minecraft.resources.ResourceLocation registryName, String modid) {
        return net.neoforged.neoforge.registries.DeferredHolder.create((net.minecraft.resources.ResourceKey) net.minecraft.resources.ResourceKey.createRegistryKey(
                hostRegistryName(registryName)), name);
    }

    static net.minecraft.resources.ResourceLocation hostRegistryName(net.minecraft.resources.ResourceLocation registryName) {
        if (registryName.getNamespace().equals("forge")) {
            net.minecraft.resources.ResourceLocation neo = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("neoforge", registryName.getPath());
            if (neoForgeRegistryNames().contains(neo)) return neo;
        }
        return registryName;
    }

    private static volatile java.util.Set<net.minecraft.resources.ResourceLocation> neoForgeRegistryNames;

    /** The names in {@code NeoForgeRegistries.Keys} (static: a holder is made while mods are constructed, before NeoForge adds its registries). */
    private static java.util.Set<net.minecraft.resources.ResourceLocation> neoForgeRegistryNames() {
        java.util.Set<net.minecraft.resources.ResourceLocation> names = neoForgeRegistryNames;
        if (names != null) return names;
        names = new java.util.HashSet<>();
        for (java.lang.reflect.Field f : net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != net.minecraft.resources.ResourceKey.class) continue;
            try {
                names.add(((net.minecraft.resources.ResourceKey<?>) f.get(null)).location());
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return neoForgeRegistryNames = java.util.Set.copyOf(names);
    }

    /** {@code NewRegistryEvent.create(builder, onCreate)}: the callback gets the registry as soon as it exists (registries are bound at once here). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Supplier newRegistryCreateCallback(net.neoforged.neoforge.registries.NewRegistryEvent event,
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder builder, java.util.function.Consumer onCreate) {
        java.util.function.Supplier supplier = ForgeApi1201.newRegistryCreate(event, builder);
        Object made = supplier.get();   // null: a side-by-side copy's registry the native build has not made yet
        if (onCreate != null && made != null) onCreate.accept(made);
        return supplier;
    }

    // ---- spawning, bone meal, buckets, brewing

    public static net.minecraft.world.entity.SpawnGroupData onFinalizeSpawn(net.minecraft.world.entity.Mob mob, net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType type, net.minecraft.world.entity.SpawnGroupData data,
            net.minecraft.nbt.CompoundTag tag) {
        return net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(mob, level, difficulty, type, data);
    }

    /** Forge's {@code onFinalizeSpawnSpawner(mob, level, difficulty, data, tag, spawner)}: the event of a spawner spawn (type SPAWNER) that NeoForge fires with the owning spawner. */
    public static net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent onFinalizeSpawnSpawner(net.minecraft.world.entity.Mob mob,
            net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.SpawnGroupData data,
            net.minecraft.nbt.CompoundTag tag, net.minecraft.world.level.BaseSpawner spawner) {
        return net.neoforged.neoforge.event.EventHooks.finalizeMobSpawnSpawner(mob, level, difficulty, net.minecraft.world.entity.MobSpawnType.SPAWNER, data,
                (net.neoforged.neoforge.common.extensions.IOwnedSpawner) (Object) spawner, false);
    }

    /**
     * Forge's {@code doPlayerHarvestCheck(player, state, success)}: posts {@code PlayerEvent.HarvestCheck}. APPROXIMATION: the old call carried no position, so the
     * event gets the player's level and block position.
     */
    public static boolean doPlayerHarvestCheck(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.block.state.BlockState state, boolean success) {
        var event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(player, state, player.level(), player.blockPosition(), success);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.canHarvest();
    }

    /** Forge's result: -1 cancelled, 1 bone meal used up, 0 nothing special. */
    public static int onApplyBonemeal(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.item.ItemStack stack) {
        var event = net.neoforged.neoforge.event.EventHooks.fireBonemealEvent(player, level, pos, state, stack);
        if (event.isCanceled()) return -1;
        if (event.isSuccessful()) {
            stack.shrink(1);
            return 1;
        }
        return 0;
    }

    /** Forge's bucket event could replace the result; no handler means null (the vanilla use goes on). */
    public static net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> onBucketUse(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level, net.minecraft.world.item.ItemStack stack, net.minecraft.world.phys.HitResult target) {
        return null;
    }

    /** Brewing recipes are registered through RegisterBrewingRecipesEvent now; recipes added the old way are kept and replayed into the real brewing recipes (LegacyBrewing). */
    public static boolean brewAddRecipe(net.minecraft.world.item.crafting.Ingredient ingredient, net.minecraft.world.item.crafting.Ingredient input, net.minecraft.world.item.ItemStack output) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyBrewing.addRecipe(ingredient, input, output);
    }

    public static java.util.List brewGetRecipes() {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyBrewing.recipes();
    }

    // ---- item pickup, sleeping and sapling growth hooks of Forge's ForgeEventFactory

    /** Forge's result of the pickup event: -1 denied, 1 forced, 0 the vanilla rule. */
    public static int onItemPickup(net.minecraft.world.entity.item.ItemEntity item, net.minecraft.world.entity.player.Player player) {
        var pre = net.neoforged.neoforge.event.EventHooks.fireItemPickupPre(item, player);
        return switch (pre.canPickup()) {
            case TRUE -> 1;
            case FALSE -> -1;
            default -> 0;
        };
    }

    public static void firePlayerItemPickupEvent(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.item.ItemEntity item,
            net.minecraft.world.item.ItemStack copy) {
        net.neoforged.neoforge.event.EventHooks.fireItemPickupPost(item, player, copy);
    }

    /** Forge's sleeping time check: an event could allow or deny; without one sleeping is possible at night. 1.21.1 has no such event, so the vanilla rule decides. */
    public static boolean fireSleepingTimeCheck(net.minecraft.world.entity.player.Player player, java.util.Optional<net.minecraft.core.BlockPos> sleepingLocation) {
        return !player.level().isDay();
    }

    /** Forge's sleep-in-bed event: a problem that stops the sleep, or null. NeoForge's {@code CanPlayerSleepEvent} answers it. */
    public static net.minecraft.world.entity.player.Player.BedSleepingProblem onPlayerSleepInBed(net.minecraft.world.entity.player.Player player,
            java.util.Optional<net.minecraft.core.BlockPos> pos) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && pos.isPresent()) {
            return net.neoforged.neoforge.event.EventHooks.canPlayerStartSleeping(sp, pos.get(),
                    com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().orElse(null);
        }
        return null;
    }

    /** Forge's sapling growth event, fired through NeoForge's block grow feature event; a cancellation shows as the DENY result the old API had. */
    public static legacyconnector.v1_20_1.net.minecraftforge.event.level.SaplingGrowTreeEvent fireBlockGrowFeature(net.minecraft.world.level.LevelAccessor level,
            net.minecraft.util.RandomSource random, net.minecraft.core.BlockPos pos, net.minecraft.core.Holder<?> feature) {
        @SuppressWarnings({"unchecked", "rawtypes"})
        var real = net.neoforged.neoforge.event.EventHooks.fireBlockGrowFeature(level, random, pos, (net.minecraft.core.Holder) feature);
        var event = new legacyconnector.v1_20_1.net.minecraftforge.event.level.SaplingGrowTreeEvent(level, random, pos);
        if (real.isCanceled()) ForgeApi1201.eventSetResult(event, legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY);
        return event;
    }

    /**
     * {@code Stats.makeCustomStat(name, formatter)}: 1.20.1 parsed the name as a resource location (a mod passed {@code "modid:stat"}); 1.21.1 puts it behind the
     * {@code minecraft} namespace, which rejects the colon.
     */
    public static net.minecraft.resources.ResourceLocation makeCustomStat(String name, net.minecraft.stats.StatFormatter formatter) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.parse(name);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT, id, id);
        net.minecraft.stats.Stats.CUSTOM.get(id, formatter);
        return id;
    }

    /** {@code BuiltInLootTables.all()}: a set of locations in 1.20.1, of resource keys in 1.21.1 (the same erased type, so a mod's lambda failed with a ClassCastException). */
    public static java.util.Set<net.minecraft.resources.ResourceLocation> builtInLootTableIds() {
        java.util.Set<net.minecraft.resources.ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (var key : net.minecraft.world.level.storage.loot.BuiltInLootTables.all()) out.add(key.location());
        return out;
    }

    /** {@code Ingredient.Value.serialize()} (an item or tag entry as JSON; 1.21.1 describes them through the value codec). */
    public static com.google.gson.JsonObject ingredientValueSerialize(net.minecraft.world.item.crafting.Ingredient.Value value) {
        com.google.gson.JsonElement json = net.minecraft.world.item.crafting.Ingredient.Value.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, value)
                .getOrThrow(msg -> new IllegalStateException(msg));
        return json.getAsJsonObject();
    }

    // ---- mod list

    /**
     * {@code ModList.get().isLoaded(id)} before FML has built the mod list (a mixin reaching a mod class initializer during the vanilla registry bootstrap, which 1.21.1
     * runs before any mod loads): the loading list answers, as Forge's mod list was complete from the start.
     */
    public static boolean modListIsLoaded(net.neoforged.fml.ModList list, String modId) {
        if (list != null) return list.isLoaded(modId);
        var loading = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        return loading != null && loading.getModFileById(modId) != null;
    }

    /**
     * {@code LoadingModList.getModFileById("forge")}: Forge's own mod file (a mixin config plugin reading the Forge version before deciding which compatibility mixins
     * apply). NeoForge's file is the same thing under the id {@code neoforge}; its version is answered as the Forge 1.20.1 build ({@link #modFileVersionString}).
     */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo loadingFileById(net.neoforged.fml.loading.LoadingModList list, String modId) {
        return list.getModFileById("forge".equals(modId) ? "neoforge" : modId);
    }

    /** {@code ModFileInfo.versionString()}: NeoForge's own file reports the Forge 1.20.1 version (mods gate on "47.x or higher"), any other file its own. */
    public static String modFileVersionString(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        for (var mod : file.getMods()) {
            if ("neoforge".equals(mod.getModId())) return legacyconnector.v1_20_1.net.minecraftforge.versions.forge.ForgeVersion.FORGE_VERSION;
        }
        return file.versionString();
    }

    /**
     * Forge 1.20.1's {@code ModFileScanData.getTargets()}: the mods of the scanned file by id (Forge mapped each to its language loader). NeoForge has no
     * such map; mods use it to ask whether a scan belongs to a mod ({@code getTargets().get(modId) != null}, Titanium's plugin and annotation lookup), so
     * the file's own mods answer, each with its mod info as the non-null value.
     */
    public static java.util.Map<String, Object> scanDataTargets(net.neoforged.neoforgespi.language.ModFileScanData data) {
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (net.neoforged.neoforgespi.language.IModFileInfo file : data.getIModInfoData()) {
            for (net.neoforged.neoforgespi.language.IModInfo mod : file.getMods()) out.putIfAbsent(mod.getModId(), mod);
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    /** {@code ModList.get().getModFileById(id)}, with the same early fallback as {@link #modListIsLoaded}. */
    public static net.neoforged.neoforgespi.language.IModFileInfo modListFileById(net.neoforged.fml.ModList list, String modId) {
        if (list != null) return list.getModFileById(modId);
        var loading = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        return loading == null ? null : loading.getModFileById(modId);
    }


    /** {@code ModList.getModContainerByObject(mod)} (removed in NeoForge): the container whose jar holds the class of the mod instance. */
    public static java.util.Optional<? extends net.neoforged.fml.ModContainer> modContainerByObject(net.neoforged.fml.ModList list, Object mod) {
        if (mod == null) return java.util.Optional.empty();
        String name = mod.getClass().getName();
        for (net.neoforged.fml.ModContainer c : list.getSortedMods()) {
            var scan = c.getModInfo().getOwningFile().getFile().getScanResult();
            if (scan == null) continue;
            for (var data : scan.getClasses()) {
                if (data.clazz().getClassName().equals(name)) return java.util.Optional.of(c);
            }
        }
        return java.util.Optional.empty();
    }

    // ---- the mods folder

    /**
     * Forge 1.20.1 loaded every mod from {@code mods/}; Legacy Connector takes 1.20.1 jars from {@code mods/1.20.1/}. A mod that finds its own jar (or
     * its add-ons' jars) by listing the mods folder ({@code new File("./mods").listFiles()}, {@code Files.list}) sees the jars of that subfolder too,
     * after the folder's own entries, as it did on Forge. Any other folder lists as before.
     */
    public static java.io.File[] fileListFiles(java.io.File dir) {
        return withLegacyJars(dir, dir.listFiles(), f -> true, modsDir());
    }

    public static java.io.File[] fileListFiles(java.io.File dir, java.io.FileFilter filter) {
        return withLegacyJars(dir, dir.listFiles(filter), f -> filter == null || filter.accept(f), modsDir());
    }

    public static java.io.File[] fileListFiles(java.io.File dir, java.io.FilenameFilter filter) {
        return withLegacyJars(dir, dir.listFiles(filter), f -> filter == null || filter.accept(f.getParentFile(), f.getName()), modsDir());
    }

    public static java.util.stream.Stream<java.nio.file.Path> filesList(java.nio.file.Path dir) throws java.io.IOException {
        return filesList(dir, modsDir());
    }

    static java.util.stream.Stream<java.nio.file.Path> filesList(java.nio.file.Path dir, java.nio.file.Path mods) throws java.io.IOException {
        java.util.stream.Stream<java.nio.file.Path> own = java.nio.file.Files.list(dir);
        // a folder inside a jar (a mod listing its own bundled packs) is never the mods folder, and has no File to compare
        if (mods == null || dir.getFileSystem() != java.nio.file.FileSystems.getDefault() || !sameDir(dir.toFile(), mods)) return own;
        java.nio.file.Path legacy = mods.resolve(LEGACY_FOLDER);
        if (!java.nio.file.Files.isDirectory(legacy)) return own;
        // the subfolder's paths under the caller's own spelling of the mods folder (a relative "./mods" stays relative)
        java.util.List<java.nio.file.Path> extra = new java.util.ArrayList<>();
        try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.list(legacy)) {
            s.filter(java.nio.file.Files::isRegularFile).forEach(f -> extra.add(dir.resolve(LEGACY_FOLDER).resolve(f.getFileName().toString())));
        }
        return java.util.stream.Stream.concat(own, extra.stream()).onClose(own::close);
    }

    static final String LEGACY_FOLDER = "1.20.1";

    static java.io.File[] withLegacyJars(java.io.File dir, java.io.File[] listed, java.util.function.Predicate<java.io.File> accept, java.nio.file.Path mods) {
        if (listed == null || mods == null || !sameDir(dir, mods)) return listed;
        java.io.File[] legacy = new java.io.File(dir, LEGACY_FOLDER).listFiles(java.io.File::isFile);
        if (legacy == null || legacy.length == 0) return listed;
        java.util.List<java.io.File> all = new java.util.ArrayList<>(java.util.Arrays.asList(listed));
        for (java.io.File f : legacy) if (accept.test(f)) all.add(f);
        return all.toArray(new java.io.File[0]);
    }

    private static boolean sameDir(java.io.File dir, java.nio.file.Path mods) {
        try {
            return dir.toPath().toAbsolutePath().normalize().equals(mods);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static java.nio.file.Path modsDir() {
        try {
            return net.neoforged.fml.loading.FMLPaths.MODSDIR.get().toAbsolutePath().normalize();
        } catch (RuntimeException | LinkageError e) {
            return null;   // FML paths not set up (a test, a tool run outside the game): nothing to add
        }
    }

    /**
     * {@code DataPackRegistryEvent.NewRegistry.dataPackRegistry(key, codec, networkCodec)}: in 1.20.1 the network codec only ever read what the server wrote
     * with it. On 1.21.1 a client that has the same data pack as the server (always so in singleplayer, and on a server with the same mods) reads the
     * pack's own JSON files with it ("known packs"), and a codec made for the wire fails on them ("Failed to parse local data": a required field the files
     * never have). Syncing with the full codec instead failed too when that codec refers to a registry the client does not have ("#minecraft:village" as a
     * set of structures). The registry keeps the mod's network codec and is sent in full, as in 1.20.1 ({@code FullySyncedRegistries1201}).
     */
    /**
     * Forge's {@code VanillaPacketSplitter.appendPackets(protocol, flow, packet, out)}: the packet, split into parts when it is over the vanilla limit. NeoForge
     * 1.21.1 splits an oversized packet on the connection itself (GenericPacketSplitter), so the packet goes on whole and is split as it is sent.
     */
    public static void vanillaPacketSplitterAppend(net.minecraft.network.ConnectionProtocol protocol, net.minecraft.network.protocol.PacketFlow flow,
            net.minecraft.network.protocol.Packet<?> packet, java.util.List<? super net.minecraft.network.protocol.Packet<?>> out) {
        out.add(packet);
    }

    public static <T> void dataPackRegistryFullSync(net.neoforged.neoforge.registries.DataPackRegistryEvent.NewRegistry event,
            net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> key, com.mojang.serialization.Codec<T> codec,
            com.mojang.serialization.Codec<T> networkCodec) {
        if (networkCodec != null) org.kylepitcock.legacyconnector.v1_20_1.migrate.FullySyncedRegistries1201.add(key);
        event.dataPackRegistry(key, codec, networkCodec);
        DATA_PACK_REGISTRY_LOG.info("Data-pack registry {} added by a legacy 1.20.1 mod (codec {}, synced {})", key.location(),
                codec == null ? "missing" : "set", networkCodec != null);
    }

    private static final org.slf4j.Logger DATA_PACK_REGISTRY_LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries");

    /**
     * {@code ForgeHooks.loadLootTable(gson, name, data, custom)}: a loot table read from JSON a mod loads itself (loot injections, its own data folders), with
     * its id set as Forge did. The mod's Gson is not used: the 1.21.1 table is read by its codec, over the running game's registries.
     */
    public static net.minecraft.world.level.storage.loot.LootTable loadLootTable(com.google.gson.Gson gson, net.minecraft.resources.ResourceLocation name,
            com.google.gson.JsonElement data, boolean custom) {
        net.minecraft.world.level.storage.loot.LootTable table = org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyLootDeserializers.createLootTableSerializer()
                .create().fromJson(data, net.minecraft.world.level.storage.loot.LootTable.class);
        if (table != null && name != null && table.getLootTableId() == null) table.setLootTableId(name);
        return table;
    }
    // ---- LivingBreatheEvent: Forge 1.20.1 had canRefillAir beside the refill amount; NeoForge refills by the amount whenever the entity can breathe

    /** {@code setCanRefillAir(false)}: no refill this tick; {@code true}: Forge's default refill of 4 when nothing refills. */
    public static void breatheSetCanRefillAir(net.neoforged.neoforge.event.entity.living.LivingBreatheEvent e, boolean canRefill) {
        if (!canRefill) e.setRefillAirAmount(0);
        else if (e.getRefillAirAmount() <= 0) e.setRefillAirAmount(4);
    }

    public static boolean breatheCanRefillAir(net.neoforged.neoforge.event.entity.living.LivingBreatheEvent e) {
        return e.getRefillAirAmount() > 0;
    }
}
