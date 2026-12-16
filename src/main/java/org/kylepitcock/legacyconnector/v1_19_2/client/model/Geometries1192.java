package org.kylepitcock.legacyconnector.v1_19_2.client.model;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

/**
 * Forge 41-43's {@code IUnbakedGeometry} on NeoForge 1.21.1: {@code bake(context, ModelBakery, sprites, state, overrides, location)} and
 * {@code getMaterials(context, modelGetter, errors)} became {@code bake(context, ModelBaker, sprites, state, overrides)} and
 * {@code resolveParents(modelGetter, context)} in 1.19.3. A mod's geometry keeps its old methods; forward stage C makes it implement {@link Bake} /
 * {@link Materials} and gives it the new ones, which call these helpers. Calls of the old methods go through {@link #callBake} / {@link #callGetMaterials}.
 */
public final class Geometries1192 {
    private Geometries1192() {}

    /** A mod's geometry with the Forge 43 {@code bake}. */
    public interface Bake {
        BakedModel bake(IGeometryBakingContext context, ModelBakery bakery, Function<Material, TextureAtlasSprite> spriteGetter, ModelState state,
                ItemOverrides overrides, ResourceLocation location);
    }

    /** A mod's geometry with the Forge 43 {@code getMaterials}, which also resolved the parent models. */
    public interface Materials {
        Collection<Material> getMaterials(IGeometryBakingContext context, Function<ResourceLocation, UnbakedModel> modelGetter,
                Set<Pair<String, String>> missingTextureErrors);
    }

    /**
     * The 1.21.1 {@code bake} of a mod's geometry: its own Forge 43 {@code bake}, with this baker as the one its bakery calls reach. The context is
     * typed Object: the generated method passes NeoForge parameter types as Object (Mc1201Migration.viaInterface).
     */
    public static BakedModel bake(Object self, Object context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
            ModelState state, ItemOverrides overrides) {
        IGeometryBakingContext ctx = (IGeometryBakingContext) context;
        return Bakery1192.with(baker, () -> ((Bake) self).bake(ctx, null, spriteGetter, state, overrides, location(ctx)));
    }

    /** The 1.21.1 {@code resolveParents} of a mod's geometry: its own {@code getMaterials}, which asked the getter for the parents (context as Object, see above). */
    public static void resolveParents(Object self, Function<ResourceLocation, UnbakedModel> modelGetter, Object context) {
        ((Materials) self).getMaterials((IGeometryBakingContext) context, modelGetter, new HashSet<>());
    }

    /** {@code geometry.bake(context, bakery, sprites, state, overrides, location)} on any geometry. */
    @SuppressWarnings("rawtypes")
    public static BakedModel callBake(IUnbakedGeometry geometry, IGeometryBakingContext context, ModelBakery bakery,
            Function<Material, TextureAtlasSprite> spriteGetter, ModelState state, ItemOverrides overrides, ResourceLocation location) {
        if (geometry instanceof Bake legacy) return legacy.bake(context, bakery, spriteGetter, state, overrides, location);
        return geometry.bake(context, Bakery1192.baker(), spriteGetter, state, overrides);
    }

    /** {@code geometry.getMaterials(context, modelGetter, errors)} on any geometry: a 1.21.1 geometry resolves its parents and names no textures. */
    @SuppressWarnings("rawtypes")
    public static Collection<Material> callGetMaterials(IUnbakedGeometry geometry, IGeometryBakingContext context,
            Function<ResourceLocation, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        if (geometry instanceof Materials legacy) return legacy.getMaterials(context, modelGetter, missingTextureErrors);
        geometry.resolveParents(modelGetter, context);
        return List.of();
    }

    private static ResourceLocation location(IGeometryBakingContext context) {
        ResourceLocation id = ResourceLocation.tryParse(context.getModelName());
        return id != null ? id : ResourceLocation.fromNamespaceAndPath("legacyconnector", "unnamed_model");
    }
}
