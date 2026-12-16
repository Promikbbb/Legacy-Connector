package org.kylepitcock.legacyconnector.v1_20_1;

import org.kylepitcock.legacyconnector.core.flags.Flags;
import java.util.Map;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.TickEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime half of the Forge 1.20.1 facades ({@code legacyconnector/v1_20_1}): turns NeoForge 1.21.1's events into the old events the translated mods listen
 * to (tick events, the capability registration event) and exposes the capabilities of legacy block entities and entities to NeoForge. Created by the
 * runtime mod when the loader translated at least one Forge 1.20.1 jar ({@code legacyconnector.forge1201.mods}).
 */
public final class Forge1201Runtime {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static volatile Set<String> modIds;

    private Forge1201Runtime() {
    }

    public static void init(IEventBus modBus) {
        Set<String> modIds = modIds();
        LOG.info("Forge 1.20.1 facades active for {} mod(s): {}", modIds.size(), modIds);
        modBus.addListener(Forge1201Runtime::onRegisterCapabilities);
        // packets of 1.20.1 Architectury mods to clients whose ids the server never declared
        org.kylepitcock.legacyconnector.v1_20_1.migrate.ArchitecturyNetCompat.install();
        modBus.addListener(Forge1201Runtime::onLoadComplete);
        // Forge 1.20.1 registry ids 1.21.1 renamed or dropped (attributes, a loot condition, the NBT ingredients): aliases and stand-in types
        modBus.addListener(ForgeIds1201::onRegister);
        // server configs read while the first data packs load (trade events): NeoForge fires those before the world's configs load
        org.kylepitcock.legacyconnector.v1_20_1.migrate.EarlyServerConfigs1201.install(modBus, modIds);
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) -> LoadGuard1201.loadingDone());
        // Forge 1.20.1's ModLoader.hasCompletedState: each native lifecycle event means the states before it are done
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("CONFIG_LOAD"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("COMMON_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("COMMON_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("SIDED_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.InterModProcessEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("ENQUEUE_IMC"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("PROCESS_IMC"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("NETWORK_LOCK"));
        // Forge filled @ObjectHolder fields after each registry's event
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> ObjectHolders1201.inject());
        // vanilla states a refused block override took over after its registration go back to the vanilla block
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> legacyconnector.v1_20_1.ForgeApi1201.returnRefusedStates());
        // registries fire one after another for all mods: by a later registry's event the pot patterns of every mod are in
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> org.kylepitcock.legacyconnector.v1_20_1.migrate.PotPatterns1201.fix());
        // Forge 1.18.2's RegistryEvent.Register<T> for jars hosted through forward stage B (before the deferred entries and holders of the same registry)
        org.kylepitcock.legacyconnector.v1_18_2.Registry1182.install(modBus, modIds);
        // stairs whose base block (Forge's private stateSupplier, set by reflection) and liquid blocks whose fluid was a supplier: written once it answers
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (!e.getRegistryKey().equals(net.minecraft.core.registries.Registries.BLOCK)) {
                org.kylepitcock.legacyconnector.v1_20_1.migrate.StairBases1201.resolvePending();
                org.kylepitcock.legacyconnector.v1_20_1.migrate.LiquidBlocks1201.resolvePending();
            }
        });
        // Forge 36's RegistryEvent.NewRegistry (forward stage A1): mods make their own registries during NeoForge's NewRegistryEvent
        org.kylepitcock.legacyconnector.v1_16_5.migrate.Registry1165.install(modBus, modIds);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper.flushDeferred(e));
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments::onNewRegistry);
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.registries.RegisterEvent e) ->
                org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments.onRegister(e, modIds()));
        org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyComponents.COMPONENTS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (e.getRegistryKey().equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS)) {
                e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS,
                        helper -> legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.flushConditions(helper::register));
            }
            if (e.getRegistryKey().equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
                e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES,
                        helper -> legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.flushTypes(helper::register));
            }
        });
        modBus.addListener((net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.registerControllers(e, modIds));
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantments::contribute);
        // music discs: a jukebox_song data pack entry per legacy RecordItem plus the item's default jukebox_playable component
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyJukeboxSongs::onModifyDefaultComponents);
        // the main-hand modifiers 1.20.1 swords and tools set in their constructors: the item's default attribute_modifiers component
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyItemModifiers::onModifyDefaultComponents);
        // Item.maxDamage / maxStackSize written by reflection while mods load: the item's default max_damage / max_stack_size components
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemComponentFields1201::onModifyDefaultComponents);
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyJukeboxSongs::contribute);
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylepitcock.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201::contribute);
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylepitcock.legacyconnector.v1_20_1.migrate.DungeonMobs1201::contribute);
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addLateContributor(org.kylepitcock.legacyconnector.v1_20_1.migrate.LenientData1201::contribute);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel::registerAll);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel::registerAll);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyLibChannel::registerAll);
        // raw custom payloads on channels no 1.20.1 channel object owns; login messages of SimpleChannels (configuration phase)
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyRawPayload::register);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel::registerLoginTasks);
        // loot tables are parsed before the server exists: the handlers of legacy mods read enchantments through the registries of this reload
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.LootTableLoadEvent e) ->
                org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext.remember(e.getRegistries()));
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onServerTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onLevelTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onEntityJoin);
        LegacyQueries1201.enable(NeoForge.EVENT_BUS);
        legacyconnector.v1_20_1.CapsSave1201.enable(NeoForge.EVENT_BUS);
        Forge1201Events.init();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Forge1201Client.init(modBus);
    }

    /** The "1.20.1 content registered" line of the server self test (mirrors the 1.12.2 one). */
    private static void onLoadComplete(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        ObjectHolders1201.finish();
        StringBuilder sb = new StringBuilder();
        int blocks = 0;
        int items = 0;
        int entities = 0;
        int blockEntities = 0;
        for (String id : new java.util.TreeSet<>(modIds())) {
            int b = count(BuiltInRegistries.BLOCK, id);
            int i = count(BuiltInRegistries.ITEM, id);
            int e = count(BuiltInRegistries.ENTITY_TYPE, id);
            int t = count(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
            blocks += b;
            items += i;
            entities += e;
            blockEntities += t;
            sb.append("\n  ").append(id).append(": ").append(b).append(" blocks, ").append(i).append(" items, ").append(e).append(" entities, ").append(t).append(" block entity types");
        }
        // FML stops the start at the first phase in which a mod fails (the failed mods are in the "Loading errors encountered" block of the log): reaching load
        // complete means every translated mod constructed and registered; tools/dev/verify/verify.py reads this line as mods_loaded_1201 / mods_failed_1201
        int contained = LoadGuard1201.failedCount();
        if (contained > 0) LOG.error("Legacy 1.20.1 mods whose load-phase handlers threw (contained, left out on the next launch): {}", LoadGuard1201.failed());
        LOG.info("Legacy 1.20.1 mods: {} loaded, {} failed", modIds().size() - contained, contained);
        // a block item registered before its block resolved (a supplier read too early) answers getBlock() null: other mods iterating the items throw
        java.util.List<String> blockless = new java.util.ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == null) blockless.add(String.valueOf(BuiltInRegistries.ITEM.getKey(item)) + " (" + item.getClass().getName() + ")");
        }
        if (!blockless.isEmpty()) LOG.error("Block items without a block ({}): {}", blockless.size(), blockless);
        LOG.info("1.20.1 content registered: {} blocks, {} items, {} entity types, {} block entity types in {} mod(s){}", blocks, items, entities, blockEntities, modIds().size(), sb);
    }

    private static int count(net.minecraft.core.Registry<?> registry, String namespace) {
        int n = 0;
        for (var key : registry.keySet()) if (key.getNamespace().equals(namespace)) n++;
        return n;
    }

    /**
     * The translated 1.20.1 mods. Read from the loader's flag on first use, not in {@link #init}: mods are constructed in parallel, and one that registers
     * listeners before this mod's constructor ran must already count as translated (its handlers get the load guard and Forge's register order).
     */
    public static Set<String> modIds() {
        Set<String> ids = modIds;
        if (ids == null) {
            Set<String> read = new HashSet<>(Arrays.asList(Flags.FORGE1201_MODS.get("").split(",")));
            read.remove("");
            modIds = ids = java.util.Collections.unmodifiableSet(read);
        }
        return ids;
    }

    private static volatile Map<String, String> sources;

    /**
     * The Minecraft version a translated mod was made for: "1.20.1", or the older version of a jar hosted through the 1.20.1 pipeline (1.16.5 to 1.19.2), as
     * the loader recorded it. Messages name the version the user installed.
     */
    public static String sourceVersion(String modId) {
        Map<String, String> s = sources;
        if (s == null) {
            Map<String, String> read = new java.util.HashMap<>();
            for (String e : Flags.FORGE1201_SOURCES.get("").split(",")) {
                int eq = e.indexOf('=');
                if (eq > 0) read.put(e.substring(0, eq), e.substring(eq + 1));
            }
            sources = s = java.util.Collections.unmodifiableMap(read);
        }
        return s.getOrDefault(modId, "1.20.1");
    }

    // ---- tick events ------------------------------------------------------------------------------------------------------

    private static void onServerTickPre(ServerTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.START, e::hasTime));
    }

    private static void onServerTickPost(ServerTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.END, e::hasTime));
    }

    private static void onLevelTickPre(LevelTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.LevelTickEvent(side(e.getLevel().isClientSide), TickEvent.Phase.START, e.getLevel(), e::hasTime));
    }

    private static void onLevelTickPost(LevelTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(new TickEvent.LevelTickEvent(side(e.getLevel().isClientSide), TickEvent.Phase.END, e.getLevel(), e::hasTime));
    }

    private static void onPlayerTickPre(PlayerTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, e.getEntity()));
    }

    private static void onPlayerTickPost(PlayerTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, e.getEntity()));
    }

    static LogicalSide side(boolean clientSide) {
        return clientSide ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }

    // ---- capabilities -----------------------------------------------------------------------------------------------------

    private static void onEntityJoin(EntityJoinLevelEvent e) {
        Caps1201.attach(e.getEntity());
    }

    private static void onRegisterCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // Forge's registration event goes to the mods that listen to it, on their own mod buses
        for (String id : modIds) {
            ModList.get().getModContainerById(id).ifPresent(c -> {
                try {
                    c.getEventBus().post(new RegisterCapabilitiesEvent());
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed in its capability registration: {}", id, ex.toString());
                }
            });
        }
        // legacy block entities and entities answer getCapability themselves: make NeoForge ask them
        int types = 0;
        for (var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace())) continue;
            var type = entry.getValue();
            bridge(event, type, Capabilities.ItemHandler.BLOCK, ForgeCapabilities.ITEM_HANDLER);
            bridge(event, type, Capabilities.FluidHandler.BLOCK, ForgeCapabilities.FLUID_HANDLER);
            bridge(event, type, Capabilities.EnergyStorage.BLOCK, ForgeCapabilities.ENERGY);
            types++;
        }
        for (var entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace())) continue;
            var type = entry.getValue();
            bridgeEntity(event, type, Capabilities.ItemHandler.ENTITY, ForgeCapabilities.ITEM_HANDLER);
            bridgeEntity(event, type, Capabilities.FluidHandler.ENTITY, ForgeCapabilities.FLUID_HANDLER);
            bridgeEntity(event, type, Capabilities.EnergyStorage.ENTITY, ForgeCapabilities.ENERGY);
        }
        // legacy items that declare initCapabilities(stack, nbt): the provider of the stack answers NeoForge's item capabilities too
        int items = 0;
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace()) || !(entry.getValue() instanceof Caps1201.InitCapabilities1201)) continue;
            bridgeItem(event, entry.getValue(), Capabilities.ItemHandler.ITEM, ForgeCapabilities.ITEM_HANDLER);
            bridgeItem(event, entry.getValue(), Capabilities.FluidHandler.ITEM, ForgeCapabilities.FLUID_HANDLER_ITEM);
            bridgeItem(event, entry.getValue(), Capabilities.EnergyStorage.ITEM, ForgeCapabilities.ENERGY);
            items++;
        }
        if (org.kylepitcock.legacyconnector.core.NativeMods.isLoaded("curios")) {
            try {
                org.kylepitcock.legacyconnector.v1_20_1.migrate.CuriosCompat.registerCapabilities(event);
            } catch (LinkageError e) {
                // the loaded Curios is not the 1.21.1 one this bridge is written for (a 1.20.1 copy a mod bundles, translated because no 1.21.1 build is
                // installed): that copy keeps its own 1.20.1 capability, the bridge stays out
                LOG.warn("Curios item capabilities are not bridged: the installed Curios is not the NeoForge 1.21.1 build ({}); install Curios for 1.21.1", e.toString());
            }
        }
        LOG.info("Capabilities of {} legacy block entity type(s) and {} item(s) are visible to NeoForge", types, items);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridge(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.level.block.entity.BlockEntityType type,
            BlockCapability neo, Capability forge) {
        event.registerBlockEntity(neo, type, (be, side) -> {
            if (!(be instanceof ICapabilityProvider p)) return null;
            return Caps1201.bridged(be, () -> p.getCapability(forge, (net.minecraft.core.Direction) side).resolve().orElse(null));
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridgeItem(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.item.Item item,
            net.neoforged.neoforge.capabilities.ItemCapability neo, Capability forge) {
        event.registerItem(neo, (stack, ctx) -> {
            ICapabilityProvider p = Caps1201.itemProvider((net.minecraft.world.item.ItemStack) stack);
            return p == null ? null : Caps1201.bridged(stack, () -> p.getCapability(forge, null).resolve().orElse(null));
        }, item);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridgeEntity(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.entity.EntityType type,
            EntityCapability neo, Capability forge) {
        event.registerEntity(neo, type, (entity, ctx) -> {
            if (!(entity instanceof ICapabilityProvider p)) return null;
            return Caps1201.bridged(entity, () -> p.getCapability(forge, ctx instanceof net.minecraft.core.Direction d ? d : null).resolve().orElse(null));
        });
    }
}
