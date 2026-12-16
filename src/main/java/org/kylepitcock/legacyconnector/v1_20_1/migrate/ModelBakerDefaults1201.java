package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/**
 * NeoForge's {@code IModelBakerExtension} methods for a 1.20.1 mod's own {@link ModelBaker} (a wrapper a model hands to its parts while baking), which
 * implements only what 1.20.1 asked for: {@code getModel} and {@code bake(location, state)} (Forge: plus {@code bake(location, state, sprites)} and the
 * texture getter). Reached from {@code mc-defaults.tsv}; client only.
 */
public final class ModelBakerDefaults1201 {
    private ModelBakerDefaults1201() {}

    /** 1.20.1 bakers had no top-level (blockstate variant) models to hand out. */
    public static UnbakedModel getTopLevelModel(Object baker, ModelResourceLocation location) {
        return null;
    }

    /** The model at {@code location} (the baker's own {@code getModel}) baked with the given sprites, as the game's baker does. */
    public static BakedModel bake(Object baker, ResourceLocation location, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        ModelBaker self = (ModelBaker) baker;
        UnbakedModel model = self.getModel(location);
        return model == null ? null : model.bake(self, sprites, state);
    }

    /** A model baked through this baker without caching (what the game's baker does for it). */
    public static BakedModel bakeUncached(Object baker, UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        return model.bake((ModelBaker) baker, sprites, state);
    }

    /** The block atlas lookup (what {@code Material.sprite()} reads). */
    public static Function<Material, TextureAtlasSprite> getModelTextureGetter(Object baker) {
        return Material::sprite;
    }
}
