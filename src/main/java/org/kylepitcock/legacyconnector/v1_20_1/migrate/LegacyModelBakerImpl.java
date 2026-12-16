package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.BiFunction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/**
 * The model baker with 1.20.1's constructor {@code (ModelBakery, BiFunction<ResourceLocation, Material, TextureAtlasSprite>, ResourceLocation)}, for
 * code that looks the constructor up reflectively ({@code getDeclaredConstructor}; a direct {@code new} goes through
 * {@code Round10ClientCompat.newModelBaker}). 1.21.1's takes a {@code TextureGetter} keyed by model location and a {@code ModelResourceLocation}.
 */
public class LegacyModelBakerImpl extends ModelBakery.ModelBakerImpl {
    public LegacyModelBakerImpl(ModelBakery bakery, BiFunction<ResourceLocation, Material, TextureAtlasSprite> sprites, ResourceLocation location) {
        bakery.super((modelLocation, material) -> sprites.apply(modelLocation.id(), material), ModelResourceLocation.standalone(location));
    }
}
