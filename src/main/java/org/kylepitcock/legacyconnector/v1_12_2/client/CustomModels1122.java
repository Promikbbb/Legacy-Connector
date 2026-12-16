package org.kylepitcock.legacyconnector.v1_12_2.client;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraft.client.resources.model.BakedModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Models of the mods' custom model loaders (OBJ-style loaders, connected textures, multi-layer models...), wired in as 1.12's
 * ModelLoader did: every model location of a 1.12.2 mod block or item that a loader accepts is loaded through it; its textures are
 * stitched into the block atlas, and it is baked and drawn in place of the game's model. Also keeps the models being baked, so
 * {@code IModel.bake} of a game model during ModelBakeEvent sees this bake's models.
 */
public final class CustomModels1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models1122");
    private static volatile Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> baking;

    private CustomModels1122() {}

    /** The models of the bake in progress (ModelBakeEvent), or null. */
    public static Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> baking() {
        return baking;
    }

    static void setBaking(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models) {
        baking = models;
    }

    private static boolean anyLoader() {
        return !org.kylepitcock.legacyconnector.v1_12_2.bridge.ClientRegistrations1122.modelLoaders().isEmpty();
    }

    /** Registers the textures of loader models with the block atlas (run before it is stitched). */
    static void registerTextures() {
        if (!anyLoader()) return;
        int models = 0;
        int visited = 0;
        var locations = Models1122.allLocations();
        EarlyPackProgress.stage("Loading legacy models", locations.size());
        for (String key : locations.keySet()) {
            EarlyPackProgress.tick(++visited);
            IModel model = load(key);
            if (model == null) continue;
            models++;
            try {
                registerTextures(model, new java.util.HashSet<>());
                var child = childOf(key);
                if (child == null) continue;
                for (String other : LoaderChildModel1122.overrideKeys(child)) {
                    IModel overridden = load(other);
                    if (overridden != null) registerTextures(overridden, new java.util.HashSet<>());
                }
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("listing the textures of the model " + key, e);
            }
        }
        int variants = 0;
        var loaderVariants = org.kylepitcock.legacyconnector.v1_12_2.Assets1122.loaderVariants();
        visited = 0;
        EarlyPackProgress.stage("Loading legacy block variants", loaderVariants.size());
        for (var variant : loaderVariants) {
            EarlyPackProgress.tick(++visited);
            IModel model = loadVariant(variant);
            if (model == null) continue;
            variants++;
            try {
                registerTextures(model, new java.util.HashSet<>());
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("listing the textures of the model " + variant.ns() + ":" + variant.path(), e);
            }
        }
        var loaderSubs = org.kylepitcock.legacyconnector.v1_12_2.Assets1122.loaderSubs();
        visited = 0;
        EarlyPackProgress.stage("Loading legacy submodels", loaderSubs.size());
        for (var sub : loaderSubs) {
            EarlyPackProgress.tick(++visited);
            IModel model = loadLoaderModel(sub.ns(), sub.path(), sub.source());
            if (model == null) continue;
            try {
                registerTextures(model, new java.util.HashSet<>());
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("listing the textures of the submodel " + sub.ns() + ":" + sub.path(), e);
            }
        }
        if (models > 0) LOG.info("{} 1.12.2 model location(s) come from custom model loaders", models);
        if (variants > 0) LOG.info("{} 1.12.2 block variant(s) are models of custom model loaders", variants);
    }

    /** The textures of a model and of all its dependencies (asked of the registry, so plain ones are baked as standalone models). */
    private static void registerTextures(IModel model, java.util.Set<IModel> seen) {
        if (!seen.add(model)) return;
        for (ResourceLocation texture : model.getTextures()) Sprites1122.register(texture.toString());
        for (ResourceLocation dependency : model.getDependencies()) registerTextures(ModelLoaderRegistry.getModelOrMissing(dependency), seen);
    }

    /**
     * The loader model of a blockstate variant, set up as Forge's variant loader did: the loader's model, retextured with the variant's
     * textures, given the variant's custom data (a map of JSON strings).
     */
    private static IModel loadVariant(org.kylepitcock.legacyconnector.v1_12_2.Assets1122.LoaderVariant variant) {
        return loadLoaderModel(variant.ns(), variant.path(), variant.source());
    }

    private static IModel loadLoaderModel(String ns, String path, com.google.gson.JsonObject source) {
        String key = ns + ":models/" + path;
        try {
            IModel model = ModelLoaderRegistry.getModel(new ResourceLocation(ns, "models/" + path));
            var textures = com.google.common.collect.ImmutableMap.<String, String>builder();
            if (source.has("textures") && source.get("textures").isJsonObject()) {
                for (var t : source.getAsJsonObject("textures").entrySet()) {
                    if (t.getValue().isJsonPrimitive()) textures.put(t.getKey(), t.getValue().getAsString());
                }
            }
            var retexture = textures.build();
            if (!retexture.isEmpty()) model = model.retexture(retexture);
            var custom = com.google.common.collect.ImmutableMap.<String, String>builder();
            if (source.has("custom") && source.get("custom").isJsonObject()) {
                for (var c : source.getAsJsonObject("custom").entrySet()) custom.put(c.getKey(), c.getValue().toString());
            }
            var customData = custom.build();
            if (!customData.isEmpty()) model = model.process(customData);
            return model;
        } catch (Exception | LinkageError e) {
            RenderErrors1122.report("loading the model " + key, e);
            return null;
        }
    }

    /**
     * Bakes a loader model of a blockstate variant: with the variant's transform and x/y rotation as its model state, as Forge's variant loader
     * did.
     */
    private static IBakedModel bakeVariantModel(IModel model, com.google.gson.JsonObject source) {
        return model.bake(variantState(model, source.get("transform"), rotation(source, "x"), rotation(source, "y")), DefaultVertexFormats.BLOCK,
                ModelLoader.defaultTextureGetter());
    }

    /**
     * The model state Forge's variant loader baked a variant's model with: the variant's {@code "transform"} (ForgeBlockStateV1's
     * TransformDeserializer) and its x/y rotation; the model's own default state when the variant has neither. An OBJ model bakes the base of the
     * transform into its vertices and answers the per-view transforms from it (Immersive Engineering's multiblock items: base scale 0.125 to
     * 0.25, without it they drew at the size of the machine).
     */
    static legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState variantState(IModel model, com.google.gson.JsonElement transform, int x,
            int y) {
        legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state = transformState(transform);
        if (x != 0 || y != 0) {
            var rotation = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation.getModelRotation(x, y);
            state = state == null ? rotation : new legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelStateComposition(state, rotation);
        }
        return state != null ? state : model.getDefaultState();
    }

    /**
     * A Forge 1.12 blockstate {@code "transform"} as a model state, or null for none: a name ({@code forge:default-block}, {@code x90_y180}) or an
     * object of view transforms ({@code gui}, {@code thirdperson_righthand}, ..., and the older {@code thirdperson}/{@code firstperson}) and a base
     * TRSR (its other keys). Every part is about the block centre, as Forge's deserializer moved it.
     */
    static legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState transformState(com.google.gson.JsonElement transform) {
        if (transform == null || transform.isJsonNull()) return null;
        if (transform.isJsonPrimitive()) {
            return legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1.Transforms.get(transform.getAsString()).orElse(null);
        }
        if (!transform.isJsonObject()) return null;
        var views = new java.util.EnumMap<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType,
                legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation>(
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.class);
        com.google.gson.JsonObject base = new com.google.gson.JsonObject();
        for (var e : transform.getAsJsonObject().entrySet()) {
            var type = viewType(e.getKey());
            if (type == null) {
                base.add(e.getKey(), e.getValue());
            } else if (e.getValue().isJsonObject()) {
                views.put(type, centred(org.kylepitcock.legacyconnector.v1_12_2.Assets1122.trsr(e.getValue().getAsJsonObject())));
            }
        }
        var baseTrsr = base.size() == 0 ? legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.identity()
                : centred(org.kylepitcock.legacyconnector.v1_12_2.Assets1122.trsr(base));
        if (views.isEmpty()) return baseTrsr;
        return new legacyconnector.v1_12_2.net.minecraftforge.client.model.SimpleModelState(com.google.common.collect.ImmutableMap.copyOf(views),
                java.util.Optional.of(baseTrsr));
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType viewType(String key) {
        var types = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.class;
        return switch (key) {
            case "thirdperson", "thirdperson_righthand" -> Enum.valueOf(types, "THIRD_PERSON_RIGHT_HAND");
            case "thirdperson_lefthand" -> Enum.valueOf(types, "THIRD_PERSON_LEFT_HAND");
            case "firstperson", "firstperson_righthand" -> Enum.valueOf(types, "FIRST_PERSON_RIGHT_HAND");
            case "firstperson_lefthand" -> Enum.valueOf(types, "FIRST_PERSON_LEFT_HAND");
            case "head" -> Enum.valueOf(types, "HEAD");
            case "gui" -> Enum.valueOf(types, "GUI");
            case "ground" -> Enum.valueOf(types, "GROUND");
            case "fixed" -> Enum.valueOf(types, "FIXED");
            default -> null;
        };
    }

    /** A JOML matrix about the block centre as Forge's TRSR about the corner (TRSRTransformation.blockCenterToCorner). */
    private static legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation centred(org.joml.Matrix4f j) {
        var m = new javax.vecmath.Matrix4f(j.m00(), j.m10(), j.m20(), j.m30(), j.m01(), j.m11(), j.m21(), j.m31(), j.m02(), j.m12(), j.m22(), j.m32(),
                j.m03(), j.m13(), j.m23(), j.m33());
        return legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.blockCenterToCorner(
                new legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation(m));
    }

    private static int rotation(com.google.gson.JsonObject source, String key) {
        if (!source.has(key) || !source.get(key).isJsonPrimitive()) return 0;
        try {
            return Math.floorMod((int) (Math.round(source.get(key).getAsDouble() / 90.0) * 90), 360);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** A variant's model and its submodels, drawn together (Forge's MultiModel). */
    private static final class CompositeBaked extends legacyconnector.v1_12_2.net.minecraftforge.client.model.BakedModelWrapper<IBakedModel> {
        private final java.util.List<IBakedModel> extra;

        CompositeBaked(IBakedModel base, java.util.List<IBakedModel> extra) {
            super(base);
            this.extra = extra;
        }

        @Override
        public java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad> getQuads(
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, long rand) {
            var all = new java.util.ArrayList<>(super.getQuads(state, side, rand));
            for (IBakedModel m : extra) all.addAll(m.getQuads(state, side, rand));
            return all;
        }
    }

    /** The locations of the loader models baked for states beyond a block's metadata. */
    private static final java.util.Set<net.minecraft.client.resources.model.ModelResourceLocation> STATE_MODELS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean isStateModel(net.minecraft.client.resources.model.ModelResourceLocation location) {
        return location != null && STATE_MODELS.contains(location);
    }

    /** Bakes the loader models of the block variants no json describes, as the models of their metadata states. */
    private static void bakeVariants(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models) {
        var subs = org.kylepitcock.legacyconnector.v1_12_2.Assets1122.loaderSubs();
        for (var variant : org.kylepitcock.legacyconnector.v1_12_2.Assets1122.loaderVariants()) {
            IModel model = loadVariant(variant);
            if (model == null) continue;
            try {
                if (!(org.kylepitcock.legacyconnector.core.host.HostRegistries.get(net.minecraft.core.registries.BuiltInRegistries.BLOCK, variant.block()) instanceof
                        org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122Block block)) continue;
                IBakedModel baked = bakeVariantModel(model, variant.source());
                if (baked == null) continue;
                // Forge's variant loader drew the variant's submodels with it (each with its own rotation and custom data)
                java.util.List<IBakedModel> extra = new java.util.ArrayList<>();
                for (var sub : subs) {
                    if (!sub.block().equals(variant.block()) || sub.meta() != variant.meta() || !java.util.Objects.equals(sub.state(), variant.state())) continue;
                    IModel subModel = loadLoaderModel(sub.ns(), sub.path(), sub.source());
                    IBakedModel subBaked = subModel == null ? null : bakeVariantModel(subModel, sub.source());
                    if (subBaked != null) extra.add(subBaked);
                }
                if (!extra.isEmpty()) baked = new CompositeBaked(baked, extra);
                if (variant.state() != null) {
                    // a state beyond the block's metadata (a connection): its own model, chosen by the actual state (ActualStateModels1122)
                    var location = Models1122.stateLocations().get(org.kylepitcock.legacyconnector.v1_12_2.bridge.StatesBridge1122.canonical(variant.state()));
                    if (location != null) {
                        models.put(location, Models1122.modern(baked));
                        STATE_MODELS.add(location);
                    }
                    continue;
                }
                var state = org.kylepitcock.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(block.stateForMeta(variant.meta()));
                BakedModel modern = Models1122.modern(baked);
                models.put(net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state), modern);
                // the values that no state is saved as are drawn as the state the block reads them as (Assets1122.metaAliases)
                int[] alias = org.kylepitcock.legacyconnector.v1_12_2.Assets1122.metaAliases(variant.block());
                if (alias != null) {
                    for (int m = 0; m < 16; m++) {
                        if (m == variant.meta() || alias[m] != variant.meta()) continue;
                        var other = org.kylepitcock.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(block.stateForMeta(m));
                        models.put(net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(other), modern);
                    }
                }
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("Could not bake the loader model {}:{} of {} meta {} ({}): {}", variant.ns(), variant.path(), variant.block(), variant.meta(),
                        variant.source(), ex.toString(), ex);
            }
        }
    }

    /** Bakes the loader models and puts them in place of the game's models of the same locations. */
    static void bakeInto(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models) {
        if (!anyLoader()) return;
        LoaderChildModel1122.clearOverrides();
        STATE_MODELS.clear();
        VARIANT_OF.clear();
        bakeVariants(models);
        for (var e : Models1122.allLocations().entrySet()) {
            IModel model = load(e.getKey());
            if (model == null) continue;
            try {
                BakedModel modern = bakeItem(model);
                if (modern == null) continue;
                modern = LoaderChildModel1122.wrap(modern, childOf(e.getKey()), key -> {
                    IModel other = load(key);
                    BakedModel overridden = other == null ? null : bakeItem(other);
                    return overridden == null ? null : LoaderChildModel1122.wrap(overridden, childOf(key), none -> null);
                });
                for (var location : e.getValue()) models.put(location, modern);
            } catch (RuntimeException | LinkageError ex) {
                RenderErrors1122.report("baking the model " + e.getKey(), ex);
            }
        }
    }

    /** The blockstate variant each item model of {@link #load} was set up from (its transform is the model state the item is baked with). */
    private static final Map<IModel, ItemVariant> VARIANT_OF = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    private static BakedModel bakeItem(IModel model) {
        ItemVariant variant = VARIANT_OF.get(model);
        var state = variant == null ? model.getDefaultState() : variantState(model, variant.transform(), variant.x(), variant.y());
        IBakedModel baked = model.bake(state, DefaultVertexFormats.ITEM, ModelLoader.defaultTextureGetter());
        return baked == null ? null : Models1122.modern(baked);
    }

    /** The item json of a legacy location whose parent a loader makes (the loader model was taken for it), or null. */
    private static com.google.gson.JsonObject childOf(String key) {
        try {
            ModelResourceLocation mrl = new ModelResourceLocation(key);
            if (!"inventory".equals(mrl.getVariant()) || ModelLoaderRegistry.mcc$loaderFor(mrl) != null) return null;
            ResourceLocation item = new ResourceLocation(mrl.getNamespace(), "models/item/" + mrl.getPath());
            if (ModelLoaderRegistry.mcc$loaderFor(item) != null || loaderParent(item) == null) return null;
            return LoaderChildModel1122.childJson(item);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * The original parent of a plain json model (the loader keeps a parent no valid id can hold under {@code legacyconnector:legacy_parent}) when
     * a custom loader accepts it, or null.
     */
    private static ResourceLocation loaderParent(ResourceLocation location) {
        if (location instanceof ModelResourceLocation) return null;
        String path = location.getPath();
        if (!path.startsWith("models/")) return null;
        try {
            var resource = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager()
                    .getResource(new ResourceLocation(location.getNamespace(), path.endsWith(".json") ? path : path + ".json"));
            String raw;
            try (java.io.Reader reader = new java.io.InputStreamReader(resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                var value = json.get("legacyconnector:legacy_parent");
                if (value == null || !value.isJsonPrimitive()) return null;
                raw = value.getAsString();
            }
            ResourceLocation parent = new ResourceLocation(raw);
            String parentPath = parent.getPath();
            ResourceLocation actual = parentPath.startsWith("models/") ? parent : new ResourceLocation(parent.getNamespace(), "models/" + parentPath);
            return ModelLoaderRegistry.mcc$loaderFor(actual) != null ? parent : null;
        } catch (java.io.IOException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * The loader model of a block's {@code inventory} blockstate variant ({@code "inventory": [{}]} with {@code defaults.model} a loader file such as
     * Mekanism's glow_panel.obj.mek) for an item registered at {@code mod:block#inventory} that has no item json: Forge loaded that variant for the
     * item. Without it the item drew the plain converted model and lost the loader model's own item transforms (Mekanism's glow panels).
     * An item registered at another variant of the blockstate file ({@code mod:block#normal}) gets that variant's model the same way.
     */
    /** The blockstate variant an item is registered at: its loader model, with the textures and custom data of the defaults and the variant. */
    private record ItemVariant(ResourceLocation model, com.google.common.collect.ImmutableMap<String, String> textures,
            com.google.common.collect.ImmutableMap<String, String> custom, com.google.gson.JsonElement transform, int x, int y) {
        /** The model set up as Forge's variant loader did: retextured, then given the custom data (Techguns' OBJ guns need their flip-v). */
        IModel apply(IModel loaded) {
            IModel out = loaded;
            if (!textures.isEmpty()) out = out.retexture(textures);
            if (!custom.isEmpty()) out = out.process(custom);
            return out;
        }
    }

    private static ItemVariant itemVariant(String key) {
        try {
            ModelResourceLocation mrl = new ModelResourceLocation(key);
            String name = mrl.getVariant();
            var json = org.kylepitcock.legacyconnector.v1_12_2.Assets1122.originalBlockstate(mrl.getNamespace(), mrl.getPath());
            if (json == null) return null;
            var variants = json.has("variants") && json.get("variants").isJsonObject() ? json.getAsJsonObject("variants") : null;
            if (variants == null || !variants.has(name)) return null;
            String model = null;
            var inv = variants.get(name);
            if (inv.isJsonArray() && inv.getAsJsonArray().size() > 0) inv = inv.getAsJsonArray().get(0);
            if (inv.isJsonObject() && inv.getAsJsonObject().has("model")) model = inv.getAsJsonObject().get("model").getAsString();
            if (model == null && json.has("defaults") && json.get("defaults").isJsonObject() && json.getAsJsonObject("defaults").has("model")) {
                model = json.getAsJsonObject("defaults").get("model").getAsString();
            }
            if (model == null) return null;
            ResourceLocation parsed = new ResourceLocation(model);
            // a blockstate's models live under models/block/ (the variant loader's folder), unless the name already gives a folder
            String path = parsed.getPath();
            if (!path.startsWith("block/") && !path.startsWith("item/")) path = "block/" + path;
            ResourceLocation actual = new ResourceLocation(parsed.getNamespace(), "models/" + path);
            if (ModelLoaderRegistry.mcc$loaderFor(actual) == null) return null;
            // the defaults' textures and custom data, then the variant's own on top (Forge's ForgeBlockStateV1 merge)
            java.util.Map<String, String> textures = new java.util.LinkedHashMap<>();
            java.util.Map<String, String> custom = new java.util.LinkedHashMap<>();
            com.google.gson.JsonElement transform = null;
            int x = 0, y = 0;
            for (var part : new com.google.gson.JsonElement[] {json.get("defaults"), inv}) {
                if (part == null || !part.isJsonObject()) continue;
                var o = part.getAsJsonObject();
                // the variant's transform and rotation replace the defaults' (the item's model state: an OBJ item's size and its views)
                if (o.has("transform")) transform = o.get("transform");
                if (o.has("x")) x = rotation(o, "x");
                if (o.has("y")) y = rotation(o, "y");
                if (o.has("textures") && o.get("textures").isJsonObject()) {
                    for (var t : o.getAsJsonObject("textures").entrySet()) if (t.getValue().isJsonPrimitive()) textures.put(t.getKey(), t.getValue().getAsString());
                }
                if (o.has("custom") && o.get("custom").isJsonObject()) {
                    for (var c : o.getAsJsonObject("custom").entrySet()) custom.put(c.getKey(), c.getValue().toString());
                }
            }
            return new ItemVariant(actual, com.google.common.collect.ImmutableMap.copyOf(textures), com.google.common.collect.ImmutableMap.copyOf(custom),
                    transform, x, y);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The loader model of a legacy location string ({@code domain:path#variant}), or null when no loader takes it. */
    static IModel load(String key) {
        ResourceLocation location;
        ResourceLocation fallback = null;
        ItemVariant variant = null;
        try {
            ModelResourceLocation mrl = Models1122.originalLocation(key);
            if (mrl == null) mrl = new ModelResourceLocation(key);
            location = mrl;
            if ("inventory".equals(mrl.getVariant())) {
                // an item's model: Forge loaded the file models/item/<path> (ModelLoader.getItemLocation, then ModelLoaderRegistry's actual location)
                // and gave that plain location to the custom loaders (Tinkers' Construct reads its .tmat/.tcon json from it)
                String path = mrl.getPath();
                ResourceLocation itemLocation = new ResourceLocation(mrl.getNamespace(), path.startsWith("models/") ? path : "models/item/" + path);
                if (ModelLoaderRegistry.mcc$loaderFor(mrl) == null) {
                    location = itemLocation;
                } else if (ModelLoaderRegistry.mcc$loaderFor(itemLocation) != null) {
                    // a loader that accepts by file extension takes both (Tinkers' .tmat: the MRL has no json to read): the item json first, then
                    // the MRL itself, which a loader that accepts "mod:name" by its plain path (Lycanites' equipment parts) is given
                    location = itemLocation;
                    fallback = mrl;
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (ModelLoaderRegistry.mcc$loaderFor(location) == null) {
            // a json model whose parent a loader makes ("parent": "mod:item/internal/x$from_item(mod:x)"): Forge loaded parents through the
            // loaders too, so the item draws the loader's model (the modern bakery cannot, the name is no valid id)
            ResourceLocation parent = loaderParent(location);
            if (parent == null) {
                variant = itemVariant(key);
                if (variant != null) parent = variant.model();
            }
            if (parent == null) return null;
            location = parent;
        }
        try {
            IModel model = ModelLoaderRegistry.getModel(location);
            if (variant != null && model != ModelLoaderRegistry.getMissingModel()) {
                model = variant.apply(model);
                VARIANT_OF.put(model, variant);
            }
            if (fallback != null && model == ModelLoaderRegistry.getMissingModel()) return ModelLoaderRegistry.getModel(fallback);
            return model;
        } catch (Exception | LinkageError e) {
            if (fallback != null) {
                try {
                    return ModelLoaderRegistry.getModel(fallback);
                } catch (Exception | LinkageError e2) {
                    // reported below with the first failure
                }
            }
            RenderErrors1122.report("loading the model " + key, e);
            return null;
        }
    }
}
