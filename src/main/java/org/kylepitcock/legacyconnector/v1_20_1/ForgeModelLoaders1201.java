package org.kylepitcock.legacyconnector.v1_20_1;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.DynamicFluidContainerModel;
import net.neoforged.neoforge.client.model.ElementsModel;
import net.neoforged.neoforge.client.model.EmptyModel;
import net.neoforged.neoforge.client.model.ItemLayerModel;
import net.neoforged.neoforge.client.model.SeparateTransformsModel;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.obj.ObjLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's built-in model loaders under their Forge names. The loader converts the model files inside a translated jar to the
 * {@code neoforge:} names, but models made while the game runs (a pack's client scripts adding generated model JSON, a mod writing its
 * models into a runtime resource pack) still name {@code forge:empty}, {@code forge:fluid_container}...: NeoForge 1.21.1 has the same
 * loaders under {@code neoforge:}, so the Forge names are registered as aliases of them. The Forge parent models
 * ({@code forge:item/default}...) are model files of the layer that point at NeoForge's.
 */
final class ForgeModelLoaders1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");

    /** Forge 1.20.1 loader name (path in {@code forge:}) -> the NeoForge 1.21.1 loader (path in {@code neoforge:}). */
    static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("empty", "empty"),
            Map.entry("elements", "elements"),
            Map.entry("obj", "obj"),
            Map.entry("fluid_container", "fluid_container"),
            Map.entry("bucket", "fluid_container"),
            Map.entry("composite", "composite"),
            Map.entry("item_layers", "item_layers"),
            Map.entry("item-layers", "item_layers"),
            Map.entry("separate_transforms", "separate_transforms"),
            Map.entry("separate-transforms", "separate_transforms"));

    private ForgeModelLoaders1201() {
    }

    static void register(ModelEvent.RegisterGeometryLoaders event) {
        for (Map.Entry<String, String> alias : ALIASES.entrySet()) {
            IGeometryLoader<?> loader = neoForgeLoader(alias.getValue());
            if (loader == null) continue;
            try {
                event.register(ResourceLocation.fromNamespaceAndPath("forge", alias.getKey()), loader);
            } catch (RuntimeException taken) {
                // another mod already answers the Forge name: its loader stays
                LOG.debug("Model loader forge:{} is registered already: {}", alias.getKey(), taken.toString());
            }
        }
    }

    /** NeoForge's own loader of that name (the instances {@code ClientNeoForgeMod} registers). */
    static IGeometryLoader<?> neoForgeLoader(String name) {
        return switch (name) {
            case "empty" -> EmptyModel.LOADER;
            case "elements" -> ElementsModel.Loader.INSTANCE;
            case "obj" -> ObjLoader.INSTANCE;
            case "fluid_container" -> DynamicFluidContainerModel.Loader.INSTANCE;
            case "composite" -> CompositeModel.Loader.INSTANCE;
            case "item_layers" -> ItemLayerModel.Loader.INSTANCE;
            case "separate_transforms" -> SeparateTransformsModel.Loader.INSTANCE;
            default -> null;
        };
    }
}
