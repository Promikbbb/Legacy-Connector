package org.kylepitcock.legacyconnector;

import org.kylepitcock.legacyconnector.core.flags.Flags;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylepitcock.legacyconnector.core.LegacyLifecycle;
import org.kylepitcock.legacyconnector.core.LegacyMods;
import org.kylepitcock.legacyconnector.core.data.CompatComponents;
import org.kylepitcock.legacyconnector.core.network.LegacyNetwork;
import org.kylepitcock.legacyconnector.core.pack.CoreData;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.kylepitcock.legacyconnector.core.worldgen.LegacyWorldGenFeature;
import org.kylepitcock.legacyconnector.v1_7_10.Assets1710;
import org.kylepitcock.legacyconnector.v1_7_10.Data1710;
import org.kylepitcock.legacyconnector.v1_7_10.Platform1710;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.CreativeTabBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.FuelBridge;

/**
 * Runtime half of MC Compatibility. Legacy mods themselves are discovered, translated and handed to FML by the
 * loader service (see the {@code :loader} project); this mod provides the legacy APIs they now link against and
 * drives their lifecycle.
 */
@Mod(LegacyConnector.MOD_ID)
public final class LegacyConnector {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Test");
    public static final String MOD_ID = "legacyconnector";

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> BETA_ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173VanillaArrow>> BETA_VANILLA_ARROW =
            BETA_ENTITIES.register("vanilla_arrow_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173VanillaArrow>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173VanillaArrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5F,0.5F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:vanilla_arrow_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow>> BETA_ARROW =
            BETA_ENTITIES.register("arrow_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5F,0.5F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:arrow_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow>> BETA_THROWN =
            BETA_ENTITIES.register("thrown_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Arrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.25F,0.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:thrown_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Entity>> BETA_ENTITY =
            BETA_ENTITIES.register("entity_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Entity>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Entity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.25F,.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:entity_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Lightning>> BETA_LIGHTNING =
            BETA_ENTITIES.register("lightning_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Lightning>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Lightning::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0F,0F).clientTrackingRange(64).updateInterval(1).build("legacyconnector:lightning_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173ItemEntity>> BETA_ITEM_ENTITY =
            BETA_ENTITIES.register("item_entity_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173ItemEntity>of(org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173ItemEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.25F,.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:item_entity_b1_7_3"));
    public static final DeferredHolder<Feature<?>, LegacyWorldGenFeature> LEGACY_WORLDGEN =
            FEATURES.register("legacy_worldgen", () -> new LegacyWorldGenFeature(NoneFeatureConfiguration.CODEC));
    static {
        FEATURES.register("legacy_biome", () -> new org.kylepitcock.legacyconnector.core.worldgen.LegacyBiomeFeature(NoneFeatureConfiguration.CODEC));
        // one per legacy world generator (configured features generated by core.worldgen.LegacyGenerators)
        FEATURES.register("legacy_generator", org.kylepitcock.legacyconnector.core.worldgen.LegacyGeneratorFeature::new);
        FEATURES.register("legacy_generator_deep", org.kylepitcock.legacyconnector.core.worldgen.LegacyGeneratorDeepFeature::new);
        // 1.7.10 deep layer: one placed feature per legacy IWorldGenerator (DeepLayer1710)
        FEATURES.register("legacy_worldgen_deep", org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyDeepWorldGenFeature::new);
    }

    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MOD_ID);
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.biome.BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, MOD_ID);

    /** {@code legacyconnector:terrain_1165}: the biome depth and scale of 1.16 noise settings the loader approximated (Terrain1165). */
    // 1.16 surface builders of mods, run as a surface rule (LegacySurfaceRule1165)
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.SurfaceRules.RuleSource>> MATERIAL_RULES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.MATERIAL_RULE, MOD_ID);
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.DensityFunction>> DENSITY_FUNCTION_TYPES =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, MOD_ID);

    static {
        DENSITY_FUNCTION_TYPES.register("terrain_1165", () -> org.kylepitcock.legacyconnector.v1_16_5.world.Terrain1165.CODEC);
        MATERIAL_RULES.register("surface_builder_1165", () -> org.kylepitcock.legacyconnector.v1_16_5.world.LegacySurfaceRule1165.CODEC);
        // Mod dimensions (see org.kylepitcock.legacyconnector.v1_7_10.dimension): ids "legacyconnector:legacy".
        CHUNK_GENERATORS.register("legacy", () -> org.kylepitcock.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.CODEC);
        CHUNK_GENERATORS.register("legacy_end", () -> org.kylepitcock.legacyconnector.v1_7_10.dimension.LegacyEndChunkGenerator.CODEC);
        CHUNK_GENERATORS.register("legacy_1122", () -> org.kylepitcock.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.CODEC);
        CHUNK_GENERATORS.register("legacy_b173", () -> org.kylepitcock.legacyconnector.vb1_7_3.dimension.ChunkGeneratorB173.CODEC);
        BIOME_SOURCES.register("legacy", () -> org.kylepitcock.legacyconnector.v1_7_10.dimension.LegacyBiomeSource.CODEC);
        CHUNK_GENERATORS.register("legacy_1122_switch", () -> org.kylepitcock.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.CODEC);
        BIOME_SOURCES.register("legacy_1122_switch", () -> org.kylepitcock.legacyconnector.v1_12_2.dimension.SwitchBiomeSource1122.CODEC);
        BIOME_SOURCES.register("legacy_1122", () -> org.kylepitcock.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.CODEC);
        BIOME_SOURCES.register("legacy_b173", () -> org.kylepitcock.legacyconnector.vb1_7_3.dimension.BiomeSourceB173.CODEC);
        // World presets of legacy mod world types: the overworld multi-noise source with the world type's legacy biome layers.
        BIOME_SOURCES.register("legacy_layers", () -> org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyLayeredBiomeSource.CODEC);
    }

    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, MOD_ID);

    static {
        // What legacy world generators build in place, recorded as locatable structures (core.worldgen.LegacyGeneratorStructures).
        // Registered always, so recorded starts load even with structures.locatable=false.
        STRUCTURE_TYPES.register("legacy_generator_structure", () -> {
            net.minecraft.world.level.levelgen.structure.StructureType<org.kylepitcock.legacyconnector.core.worldgen.LegacyGeneratorStructure> t =
                    () -> org.kylepitcock.legacyconnector.core.worldgen.LegacyGeneratorStructure.CODEC;
            org.kylepitcock.legacyconnector.core.worldgen.LegacyGeneratorStructure.TYPE = t;
            return t;
        });
        STRUCTURE_PIECES.register("legacy_marker", () -> {
            net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType t =
                    org.kylepitcock.legacyconnector.core.worldgen.LegacyMarkerPiece::new;
            org.kylepitcock.legacyconnector.core.worldgen.LegacyMarkerPiece.TYPE = t;
            return t;
        });
    }

    private static final DeferredRegister<net.minecraft.advancements.CriterionTrigger<?>> TRIGGERS = DeferredRegister.create(Registries.TRIGGER_TYPE, MOD_ID);

    static {
        // The criteria of 1.12.2 advancements that use a trigger a mod registered itself (v1_12_2.advancement.LegacyTrigger1122).
        TRIGGERS.register("legacy", () -> org.kylepitcock.legacyconnector.v1_12_2.advancement.LegacyTrigger1122.INSTANCE);
    }

    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylepitcock.legacyconnector.v1_7_10.gui.LegacyMenu>> LEGACY_MENU_1_7_10 =
            MENUS.register("legacy_1_7_10", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylepitcock.legacyconnector.v1_7_10.bridge.GuiBridge::clientMenu));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylepitcock.legacyconnector.v1_12_2.gui.LegacyMenu1122>> LEGACY_MENU_1_12_2 =
            MENUS.register("legacy_1_12_2", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylepitcock.legacyconnector.v1_12_2.bridge.GuiBridge1122::clientMenu));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Menu>> LEGACY_MENU_B1_7_3 =
            MENUS.register("legacy_b1_7_3", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylepitcock.legacyconnector.vb1_7_3.LegacyB173Menu::client));

    public LegacyConnector(IEventBus modBus, ModContainer container) {
        BETA_ENTITIES.register(modBus);
        // what the mixin plugin found during class transforms (it must not load the report classes there)
        org.kylepitcock.legacyconnector.mixinplugin.LegacyMixinPlugin.recordDroppedInjections();
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent.class,
                e -> org.kylepitcock.legacyconnector.mixinplugin.LegacyMixinPlugin.recordDroppedInjections());
        if (!Flags.FORGE1201_MODS.get("").isEmpty()) {
            org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.init(modBus);
            // translated 1.20.1 jars are plain NeoForge mods: the problems collector knows them by id
            for (String id : org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.modIds()) org.kylepitcock.legacyconnector.core.problems.LegacyProblems.markLegacyNamespace(id);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("Legacy Connector {} (runtime) loaded",
                container.getModInfo().getVersion());
        String switches = org.kylepitcock.legacyconnector.core.flags.Flags.nonDefaultSummary();
        if (!switches.isEmpty()) org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("Legacy Connector switches set to a non-default value: {}", switches);
        org.kylepitcock.legacyconnector.core.DirectMemoryGuard.start();
        org.kylepitcock.legacyconnector.core.LegacyLogFilter.install();
        org.kylepitcock.legacyconnector.core.EntityCensus.register();
        org.kylepitcock.legacyconnector.v1_7_10.bridge.BreakingTool.register(); // LegacyItems.breakingTool for every block break
        org.kylepitcock.legacyconnector.core.ExitWatchdog.install();
        org.kylepitcock.legacyconnector.core.problems.LegacyProblems.register(modBus);
        org.kylepitcock.legacyconnector.core.LegacyCrashInfo.register();
        org.kylepitcock.legacyconnector.core.scripts.LegacyScripts.register(); // legacy pack scripts as data pack recipes and tags
        {
            java.util.Set<String> forge1201 = new java.util.HashSet<>(java.util.Arrays.asList(Flags.FORGE1201_MODS.get("").split(",")));
            forge1201.remove("");
            org.kylepitcock.legacyconnector.core.Quarantine.install(forge1201);
            if (!forge1201.isEmpty()) org.kylepitcock.legacyconnector.v1_20_1.migrate.FailureAttribution1201.install(modBus);
            // the template-less smithing recipe of 1.19.2 and older under its old id, for recipes made at run time (scripts, world data packs); keyed by
            // the config switch, not the mod set: a synced registry entry must be the same on a client and a server whose mod sets differ (client-only mods)
            if (!"false".equalsIgnoreCase(org.kylepitcock.legacyconnector.core.LegacyConfig.currentValue("experimental.forge1201", "true").trim())) {
                org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacySmithingSerializer1192.register(modBus);
            }
        }
        org.kylepitcock.legacyconnector.core.SilentFailureChecks.register();
        org.kylepitcock.legacyconnector.core.SelfTestWatchdogGuard.register();
        LegacyMods.registerPlatform(new Platform1710());
        LegacyMods.registerPlatform(new org.kylepitcock.legacyconnector.v1_12_2.Platform1122());
        LegacyMods.registerPlatform(new org.kylepitcock.legacyconnector.vb1_7_3.PlatformB173());
        org.kylepitcock.legacyconnector.vb1_7_3.GameHookNetworkB173.install();
        org.kylepitcock.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.register(modBus);
        org.kylepitcock.legacyconnector.vb1_7_3.PlayerApiLifecycleB173.install(modBus);
        org.kylepitcock.legacyconnector.vb1_7_3.PlayerInventoryNetworkB173.install();

        CompatComponents.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.vb1_7_3.SpawnOverrideModifierB173.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.vb1_7_3.BetaMetadataIngredient.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.core.recipe.OversizedCraftingRecipe.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.core.recipe.StrictShapedRecipe.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyCraftingRecipe.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.register(modBus);
        org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyShapedCraftingRecipe.SERIALIZER.getId(); // class init registers the serializer
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodChestLoot.SERIALIZER.getId(); // class init adds the serializer to the register
        org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyFishingLoot.REGISTER.register(modBus);
        org.kylepitcock.legacyconnector.core.emulation.LegacyEmulationLoot.REGISTER.register(modBus);
        modBus.addListener(org.kylepitcock.legacyconnector.core.emulation.LegacyEmulation::onBuildTab);
        // messages NeoForge (1.20.1) mods send to legacy mods, delivered at NeoForge's IMC phase
        modBus.addListener(org.kylepitcock.legacyconnector.core.crossversion.CrossImc::deliverModern);
        org.kylepitcock.legacyconnector.core.emulation.LegacyEmulation.init();
        FEATURES.register(modBus);
        org.kylepitcock.legacyconnector.v1_17_1.world.Features1171.register(modBus);
        org.kylepitcock.legacyconnector.v1_16_5.world.TwinOres1165.register(modBus);
        org.kylepitcock.legacyconnector.v1_17_1.world.structure.Structures1171.install();   // 1.17 structure sets from code (forward stage A2)   // 1.17 decorated features and patches (forward stage A2)
        CHUNK_GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
        DENSITY_FUNCTION_TYPES.register(modBus);
        MATERIAL_RULES.register(modBus);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        TRIGGERS.register(modBus);
        modBus.addListener(org.kylepitcock.legacyconnector.core.worldgen.BiomePlacement::onCommonSetup);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts::onAttributeCreation);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge::onModifyDefaultComponents);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_12_2.entity.Hosts1122::onAttributeCreation);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts::onSpawnPlacements);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_12_2.entity.Hosts1122::onSpawnPlacements);
        MENUS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (e.getRegistryKey().equals(Registries.MENU)) {
                org.kylepitcock.legacyconnector.v1_7_10.bridge.GuiBridge.setMenuType(LEGACY_MENU_1_7_10.get());
                org.kylepitcock.legacyconnector.v1_12_2.bridge.GuiBridge1122.setMenuType(LEGACY_MENU_1_12_2.get());
                org.kylepitcock.legacyconnector.vb1_7_3.MenusB173.setMenuType(LEGACY_MENU_B1_7_3.get());
            }
        });
        modBus.addListener(LegacyConnector::registerCapabilities);
        // legacy chunk loader tickets (ForgeChunkManager, all versions) are forced chunks of NeoForge's own manager
        modBus.addListener(org.kylepitcock.legacyconnector.core.LegacyChunkLoading::register);
        org.kylepitcock.legacyconnector.core.LegacyChunkLoading.init();
        // Optional: Create's contraption movement checks follow the legacy piston rules (also used by Create Aeronautics).
        if (org.kylepitcock.legacyconnector.core.NativeMods.isLoaded("create")) org.kylepitcock.legacyconnector.compat.create.CreateCompat.init();
        // Optional: the chunks of Sable / Create Aeronautics ships join the legacy lists of loaded chunks and tile entities.
        if (org.kylepitcock.legacyconnector.core.NativeMods.isLoaded("sable")) org.kylepitcock.legacyconnector.compat.sable.SableCompat.init();
        if (org.kylepitcock.legacyconnector.core.NativeMods.isLoaded("biolith")) org.kylepitcock.legacyconnector.compat.biolith.BiolithEnd.init();
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.core.client.StitchedAtlases.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.core.client.FrameStallLog.register();
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.v1_7_10.client.Client1710.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.v1_12_2.client.Client1122.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.vb1_7_3.client.ClientB173.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.client.LegacyConnectorClient.register(container);
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.core.pack.ModernizedTextures.register();
        // LOWEST: legacy loading runs after every modern mod registered its own entries for that registry.
        modBus.addListener(EventPriority.LOWEST, LegacyLifecycle::onRegister);
        modBus.addListener(LegacyLifecycle::onCommonSetup);
        modBus.addListener(LegacyLifecycle::onLoadComplete);
        modBus.addListener(LegacyLifecycle::onInterModEnqueue);
        modBus.addListener(GeneratedPack::onAddPackFinders);
        modBus.addListener(org.kylepitcock.legacyconnector.core.pack.GameResourcesFolderPack::onAddPackFinders);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_7_10.LegacyModPacks::onAddPackFinders);
        modBus.addListener(LegacyNetwork::onRegisterPayloads);
        org.kylepitcock.legacyconnector.core.network.LightRecheck.install();
        // per-mod work that hooks the game itself (compat/mods)
        org.kylepitcock.legacyconnector.compat.mods.ModHooks.install();
        org.kylepitcock.legacyconnector.vb1_7_3.PlayerMotionB173.init();
        org.kylepitcock.legacyconnector.vb1_7_3.BetaRidingB173.init();
        org.kylepitcock.legacyconnector.vb1_7_3.AudioB173.init();
        org.kylepitcock.legacyconnector.vb1_7_3.DimensionsB173.install();
        org.kylepitcock.legacyconnector.vb1_7_3.BetaDeferredGenData.install();
        org.kylepitcock.legacyconnector.vb1_7_3.KeyBindingsB173.install();
        org.kylepitcock.legacyconnector.vb1_7_3.ReachB173.install();
        org.kylepitcock.legacyconnector.vb1_7_3.CombatTargetsB173.install();
        modBus.addListener(CreativeTabBridge::onBuildContents);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_12_2.bridge.CreativeTabBridge1122::onBuildContents);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_7_10.entity.LegacySpawnEggs::addToTab);

        GeneratedPack.addContributor(new CoreData());
        GeneratedPack.addContributor(new org.kylepitcock.legacyconnector.vb1_7_3.AudioB173());
        GeneratedPack.addContributor(new Data1710());
        GeneratedPack.addContributor(new org.kylepitcock.legacyconnector.v1_12_2.Data1122());
        GeneratedPack.addContributor(new org.kylepitcock.legacyconnector.v1_12_2.Assets1122());
        GeneratedPack.addContributor(new Assets1710());
        GeneratedPack.addContributor(new org.kylepitcock.legacyconnector.vb1_7_3.AssetsB173());
        GeneratedPack.addContributor(new org.kylepitcock.legacyconnector.vb1_7_3.MobTexturesB173());
        GeneratedPack.addContributor((type,out)->{if(type==net.minecraft.server.packs.PackType.SERVER_DATA){org.kylepitcock.legacyconnector.vb1_7_3.SpawnRulesB173.contribute(out);org.kylepitcock.legacyconnector.vb1_7_3.AdvancementsB173.contribute(out);org.kylepitcock.legacyconnector.vb1_7_3.RecordsB173.contribute(out);org.kylepitcock.legacyconnector.vb1_7_3.DimensionsB173.contribute(out);}});
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type != net.minecraft.server.packs.PackType.SERVER_DATA) return;
            org.kylepitcock.legacyconnector.compat.Compat1710.beforeRecipes();
            org.kylepitcock.legacyconnector.v1_7_10.bridge.RecipeBridge.generate(out);
        });
        // not in the bottom recipe pack: these override vanilla recipes
        GeneratedPack.addContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylepitcock.legacyconnector.v1_6_4.bridge.VanillaReplacements.generate(out);
        });
        org.kylepitcock.legacyconnector.compat.Compat1710.register();
        GeneratedPack.addRecipeContributor(org.kylepitcock.legacyconnector.v1_7_10.bridge.Achievements1710::contribute);
        // library bridges under compat/ (generated pack parts, capabilities, client hooks)
        org.kylepitcock.legacyconnector.compat.LibraryCompat.init(modBus);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.Achievements1710.register();
        org.kylepitcock.legacyconnector.core.worldgen.LegacyStructureIndex.register();
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylepitcock.legacyconnector.v1_12_2.bridge.RecipeBridge1122.generate(out);
        });
        org.kylepitcock.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylepitcock.legacyconnector.v1_7_10.bridge.RecipeBridge::changedSinceGenerate);
        org.kylepitcock.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylepitcock.legacyconnector.v1_12_2.bridge.RecipeBridge1122::changedSinceGenerate);
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylepitcock.legacyconnector.vb1_7_3.RecipesB173.generate(out);
        });
        // last of the recipe contributors (opt-in, oreDictionary.sameThings): the same thing from different mods shares a tag, and the legacy recipes above take any of it
        org.kylepitcock.legacyconnector.v1_7_10.bridge.SameThings1710.register();
        org.kylepitcock.legacyconnector.v1_12_2.bridge.SameThings1122.register();
        GeneratedPack.addRecipeContributor(org.kylepitcock.legacyconnector.core.recipe.SameThings::contribute);

        IEventBus game = NeoForge.EVENT_BUS;
        // translated 1.20.1 mods read enchantments in their tags-updated handlers: the registries of that reload are the ones to read from (before the server exists)
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.TagsUpdatedEvent e) -> {
            org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext.remember(e.getRegistryAccess());
            org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleCompat.invalidateAll();
        });
        org.kylepitcock.legacyconnector.core.LevelReleases.register(game);
        org.kylepitcock.legacyconnector.core.WorldStateReset.register(game);
        org.kylepitcock.legacyconnector.core.DimensionWeather.register(game);
        org.kylepitcock.legacyconnector.core.pack.LegacyRecipeSync.register(game);
        EventBridge1710.register(game);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ForgeEvents1710.register(game);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.DimensionPhysics1710.register(game);
        org.kylepitcock.legacyconnector.v1_12_2.bridge.DimensionPhysics1122.register(game);
        org.kylepitcock.legacyconnector.v1_7_10.compat.chromaticraft.ChromaDimensionBarriers.register(game);
        org.kylepitcock.legacyconnector.v1_12_2.entity.Entities1122.register(game);
        org.kylepitcock.legacyconnector.v1_12_2.bridge.FluidBridge1122.register(game);
        org.kylepitcock.legacyconnector.vb1_7_3.SelfTestB173.register(game);
        org.kylepitcock.legacyconnector.vb1_7_3.MobsB173.registerEvents(modBus,game);
        org.kylepitcock.legacyconnector.vb1_7_3.AnimalsB173.registerEvents(modBus);
        org.kylepitcock.legacyconnector.vb1_7_3.SpawnSchedulerB173.register(game);
        org.kylepitcock.legacyconnector.vb1_7_3.BlockHeightmapsB173.register(game);
        // issue 113: nothing of the previous world's component encodings (failed ones included) is carried into the next world of the same session
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylepitcock.legacyconnector.core.StackHolders.clearEncoderCache());
        // legacy commands and 1.12.2 permission nodes as NeoForge permission nodes (core/permission)
        org.kylepitcock.legacyconnector.core.permission.NativePermissions.listen();
        // renamed legacy biomes (core/NameMappings): their old ids resolve in the server's biome registry before any level reads a chunk
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylepitcock.legacyconnector.core.NameMappings.addAliases(
                org.kylepitcock.legacyconnector.core.NameMappings.Kind.BIOME, e.getServer().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)));
        // the names legacy content resolved to (core/NameMappings), for the player to look up instead of guessing numbers
        game.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
            try {
                for (int id : legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$modDimensions().keySet())
                    org.kylepitcock.legacyconnector.v1_7_10.dimension.LegacyDimensions.id(id);
            } catch (Throwable t) {
                LOGGER.debug("legacy dimension names not decided", t);
            }
            try {
                // subtypes whose names need the client's languages or a loaded world (core/LearnedNames)
                org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.learnSubtypeNames();
            } catch (Throwable t) {
                LOGGER.debug("subtype names not learned", t);
            }
            org.kylepitcock.legacyconnector.core.NameMappings.writeResolved(
                    net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("legacyconnector").resolve("names.txt"));
        });
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylepitcock.legacyconnector.core.StackHolders.clearEncoderCache());
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> {
            if (!e.getServer().isDedicatedServer()) return;
            // Legacy mods start non-daemon thread pools (IC2 and others) they never stop, which keep a stopped dedicated server's JVM alive.
            Thread exit = new Thread(() -> {
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException ex) {
                    return;
                }
                StringBuilder names = new StringBuilder();
                for (Thread t : Thread.getAllStackTraces().keySet()) {
                    if (t.isAlive() && !t.isDaemon() && t != Thread.currentThread() && !t.getName().equals("main")) names.append(' ').append(t.getName());
                }
                LOGGER.info("The server has stopped and saved; exiting now. Threads that would have kept the JVM alive:{}", names);
                System.exit(0);
            }, "legacyconnector-exit");
            exit.setDaemon(true);
            exit.start();
        });
        org.kylepitcock.legacyconnector.core.ConfigPacketSizes.register(game);
        org.kylepitcock.legacyconnector.core.MixinSelfCheckHook.register(game);
        org.kylepitcock.legacyconnector.core.DevConsoles.register(game);
        org.kylepitcock.legacyconnector.core.TickProfile.register(game);
        org.kylepitcock.legacyconnector.core.DimensionTour.register(game);
        int stopTicks = Flags.AUTOSTOP_TICKS.getInt(0);
        if (stopTicks > 0) {
            int[] ticks = {0};
            if (Flags.AUTOSTOP_SPRINT.on()) {
                // the self tests are done once the world is unfrozen: the ticks left only run the world (census, tick errors) and need no wall time
                org.kylepitcock.legacyconnector.v1_7_10.entity.SelfTestClock.whenReleased(server -> {
                    int left = stopTicks - ticks[0];
                    if (left > 0 && server.tickRateManager().requestGameToSprint(left + 20)) LOGGER.info("Test autostop: sprinting the {} ticks left", left);
                });
                // a later test that freezes the world again gets its ticks at the normal pace
                org.kylepitcock.legacyconnector.v1_7_10.entity.SelfTestClock.whenFrozen(server -> server.tickRateManager().stopSprinting());
            }
            game.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
                if (++ticks[0] != stopTicks) return;
                org.kylepitcock.legacyconnector.v1_6_4.bridge.SelfTest164.report();
                LOGGER.info("Test autostop after {} ticks: saving and stopping", stopTicks);
                long chunks = 0;
                for (var level : e.getServer().getAllLevels()) chunks += level.getChunkSource().getLoadedChunksCount();
                Runtime rt = Runtime.getRuntime();
                LOGGER.info("Before the stop: {} chunks loaded, heap {} MB used of {} MB", chunks, (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20);
                long start = System.nanoTime();
                Thread watch = new Thread(() -> {
                    try {
                        Thread.sleep(120_000);
                    } catch (InterruptedException ex) {
                        return;
                    }
                    LOGGER.error("Server still saving 120 s after the stop request");
                    Thread.getAllStackTraces().forEach((t, st) -> {
                        StringBuilder sb = new StringBuilder(t.getName());
                        for (StackTraceElement f : st) sb.append("\n\tat ").append(f);
                        LOGGER.error("{}", sb);
                    });
                }, "autostop-watchdog");
                watch.setDaemon(true);
                watch.start();
                e.getServer().halt(false);
                LOGGER.info("Stop requested in {} ms", (System.nanoTime() - start) / 1_000_000);
            });
        }
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ChestLootBridge1710.register(game);
        game.addListener(FuelBridge::onBurnTime);
        if (FMLEnvironment.dist.isClient()) EventBridge1710.registerClient(game);
    }

    /** Hoppers, comparators-by-capability and modern item pipes can use legacy tile entity inventories. */
    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // public addon API: addons' rules are asked first, then the 1.12.2 built-ins (see api/LegacyCapabilities)
        org.kylepitcock.legacyconnector.api.internal.CapabilityRules.apply(event);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.EnergyBridge.registerCapabilities(event);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.ForeignEnergy1710.registerItems(event);
        org.kylepitcock.legacyconnector.v1_7_10.bridge.FluidBridge.registerCapabilities(event);
        org.kylepitcock.legacyconnector.v1_12_2.bridge.ItemCapabilities1122.register(event);
        // after the legacy item capabilities: a mod's own bucket with a legacy fluid capability answers through it
        org.kylepitcock.legacyconnector.v1_12_2.bridge.FluidBridge1122.registerCapabilities(event);
        org.kylepitcock.legacyconnector.v1_12_2.bridge.EnergyBridge1122.registerItems(event);
        var type = org.kylepitcock.legacyconnector.v1_7_10.bridge.TileEntityBridge.type();
        if (type == null) return;
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, type, (be, side) ->
                org.kylepitcock.legacyconnector.api.internal.BuiltinAdapters.inventory1710(be.legacy(), side, be));
    }
}
