package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;

/**
 * The client helpers of round three ({@link Round3Compat}): the client model baking signatures and the layer-event renderer lookup. They were in the common
 * class until a dedicated server linked it for a network call: the verifier loaded {@code TextureAtlasSprite} to check {@code ContentsSprite} against it,
 * and the server refuses client classes.
 */
public final class Round3ClientCompat {
    private Round3ClientCompat() {}

    /** {@code EntityRenderersEvent.AddLayers.getRenderer(type)}: 1.20.1 promised a {@code LivingEntityRenderer}; 1.21.1 returns a generic {@code EntityRenderer}. */
    public static LivingEntityRenderer<?, ?> addLayersRenderer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        EntityRenderer<?> renderer = event.getRenderer(type);
        return renderer instanceof LivingEntityRenderer<?, ?> living ? living : null;
    }

    /** The animation section of a sprite as a resource metadata (the 1.20.1 {@code SpriteContents} constructor took the section itself). */
    public static ResourceMetadata spriteMeta(AnimationMetadataSection animation) {
        if (animation == null) return ResourceMetadata.EMPTY;
        return new ResourceMetadata() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<T> getSection(MetadataSectionSerializer<T> serializer) {
                return serializer == AnimationMetadataSection.SERIALIZER ? Optional.of((T) animation) : Optional.empty();
            }
        };
    }

    /** A sprite that only carries the contents of one frame: 1.20.1's item element helpers took the {@code SpriteContents}, 1.21.1's take the atlas sprite. */
    private static final class ContentsSprite extends TextureAtlasSprite {
        ContentsSprite(SpriteContents contents) {
            super(ResourceLocation.withDefaultNamespace("textures/atlas/blocks.png"), contents, contents.width(), contents.height(), 0, 0);
        }
    }

    /** {@code UnbakedGeometryHelper.createUnbakedItemElements(layer, contents)}. */
    public static List<BlockElement> itemElements(int layer, SpriteContents contents) {
        return UnbakedGeometryHelper.createUnbakedItemElements(layer, new ContentsSprite(contents));
    }

    /** {@code UnbakedGeometryHelper.createUnbakedItemMaskElements(layer, contents)}. */
    public static List<BlockElement> itemMaskElements(int layer, SpriteContents contents) {
        return UnbakedGeometryHelper.createUnbakedItemMaskElements(layer, new ContentsSprite(contents));
    }

    /** {@code UnbakedGeometryHelper.createUnbakedItemElements(layer, contents, faceData)}. */
    public static List<BlockElement> itemElements(int layer, SpriteContents contents, net.neoforged.neoforge.client.model.ExtraFaceData faceData) {
        return UnbakedGeometryHelper.createUnbakedItemElements(layer, new ContentsSprite(contents), faceData);
    }

    /** {@code UnbakedGeometryHelper.createUnbakedItemMaskElements(layer, contents, faceData)}. */
    public static List<BlockElement> itemMaskElements(int layer, SpriteContents contents, net.neoforged.neoforge.client.model.ExtraFaceData faceData) {
        return UnbakedGeometryHelper.createUnbakedItemMaskElements(layer, new ContentsSprite(contents), faceData);
    }
}
