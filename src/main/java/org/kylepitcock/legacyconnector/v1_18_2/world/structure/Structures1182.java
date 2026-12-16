package org.kylepitcock.legacyconnector.v1_18_2.world.structure;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/** Calls of a 1.18.2 jar on structure classes whose shape changed with the 1.19 structure rework (forward stage B, {@code mc-calls.tsv}). */
public final class Structures1182 {
    private Structures1182() {}

    private static volatile IForgeRegistry<?> structureFeatures;

    /** The view of each structure type that is no 1.18.2 structure feature (vanilla's, a native mod's): one per type, made on first use. */
    private static final Map<StructureType<?>, VanillaStructureFeature1182> VIEWS = Collections.synchronizedMap(new IdentityHashMap<>());

    /** How {@link #structureFeatures} sees the structure type registry: a 1.18.2 feature as itself, any other type as its view. */
    private static final ForgeRegistryWrapper.View VIEW = new ForgeRegistryWrapper.View() {
        @Override
        public Object legacy(Object raw) {
            return raw instanceof StructureType<?> type ? feature(type) : null;
        }

        @Override
        public Object raw(Object legacy) {
            return legacy instanceof VanillaStructureFeature1182 view ? view.type() : legacy;
        }
    };

    /**
     * Forge 1.18.2's {@code ForgeRegistries.STRUCTURE_FEATURES}: the structure type registry, where 1.18.2's structure features go. A mod listing it casts
     * each entry to {@code StructureFeature} (ATM7 run 71: Structures Compass's command), so 1.21.1's own types are listed as their views
     * ({@link #feature}), under their own ids, as 1.18.2 listed vanilla's structure features next to the mods' ones.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry structureFeatures() {
        IForgeRegistry<?> r = structureFeatures;
        if (r == null) {
            synchronized (Structures1182.class) {
                if (structureFeatures == null) structureFeatures = new ForgeRegistryWrapper(BuiltInRegistries.STRUCTURE_TYPE, VIEW);
                r = structureFeatures;
            }
        }
        return r;
    }

    /** The 1.18.2 structure feature a structure type is: a 1.18.2 feature itself, any other type its view (the same object every time); null for null. */
    public static StructureFeature1182<?> feature(StructureType<?> type) {
        if (type == null) return null;
        if (type instanceof StructureFeature1182<?> own) return own;
        return VIEWS.computeIfAbsent(type, VanillaStructureFeature1182::new);
    }

    /**
     * {@code ((ConfiguredStructureFeature) structure).feature} of 1.18.2 code (loader {@code StructureFeatureRead1182Pass}): a 1.18.2 structure's own
     * feature, any other structure's type as a 1.18.2 feature ({@link #feature}); null for null.
     */
    public static StructureFeature1182<?> featureOf(net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (structure == null) return null;
        if (structure instanceof ConfiguredStructureFeature1182<?> own) return own.feature;
        return feature(structure.type());
    }

    /**
     * {@code StructureFeatureManager.startsForFeature(sectionPos, predicate)} (1.18.2): 1.19 named it {@code startsForStructure} and keyed it by the chunk.
     * The predicate was written for 1.18.2 configured features, so its translated form casts to {@link ConfiguredStructureFeature1182}: a structure that
     * is no such feature (vanilla's, a native mod's) is asked too, and counts as not matching where the predicate cannot take it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.List<net.minecraft.world.level.levelgen.structure.StructureStart> startsForFeature(net.minecraft.world.level.StructureManager manager,
            net.minecraft.core.SectionPos section, java.util.function.Predicate predicate) {
        java.util.function.Predicate<net.minecraft.world.level.levelgen.structure.Structure> p = structure -> {
            try {
                return predicate.test(structure);
            } catch (ClassCastException e) {
                return false;
            }
        };
        return manager.startsForStructure(section.chunk(), p);
    }

    /** Registers 1.18.2's vanilla jigsaw features as structure types of the layer (their structures are written as data with these type ids). */
    public static void install(net.neoforged.bus.api.IEventBus layerBus) {
        layerBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE, helper -> {
            helper.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "village_1182"), StructureFeature1182.VILLAGE);
            helper.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "pillager_outpost_1182"), StructureFeature1182.PILLAGER_OUTPOST);
            helper.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "bastion_remnant_1182"), StructureFeature1182.BASTION_REMNANT);
        }));
    }

    /** {@code new StructureStart(feature, chunk, references, pieces)}. */
    public static StructureStart newStart(ConfiguredStructureFeature1182<?> feature, ChunkPos chunk, int references, PiecesContainer pieces) {
        return new StructureStart(feature, chunk, references, pieces);
    }

    /** {@code StructureStart.getFeature()}: the 1.18.2 configured structure of the start, or null for a structure that is not one. */
    public static ConfiguredStructureFeature1182<?> getFeature(StructureStart start) {
        return start.getStructure() instanceof ConfiguredStructureFeature1182<?> c ? c : null;
    }
}
