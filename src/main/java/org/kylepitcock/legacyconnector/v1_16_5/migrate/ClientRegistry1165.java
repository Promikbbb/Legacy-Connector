package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36's {@code net.minecraftforge.fml.client.registry.ClientRegistry} (the loader renames it to this class, {@code forward/1.16.5/forge-classes.tsv}).
 * Key bindings and entity shaders go to the later Forge's {@code ClientRegistry} of the layer; a block entity renderer bound with its dispatcher factory
 * becomes a 1.17+ provider in vanilla's {@code BlockEntityRenderers}, the dispatcher taken from the provider context.
 */
public final class ClientRegistry1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
    private static final BlockEntityRenderer<BlockEntity> NOOP_BER = (BlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) -> {};

    private ClientRegistry1165() {}

    public static void registerKeyBinding(KeyMapping key) {
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.registerKeyBinding(key);
    }

    public static void registerEntityShader(Class<?> entityClass, ResourceLocation shader) {
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.registerEntityShader(entityClass, shader);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends BlockEntity> void bindTileEntityRenderer(BlockEntityType<T> type,
            Function<? super BlockEntityRenderDispatcher, ? extends BlockEntityRenderer<? super T>> factory) {
        BlockEntityRenderers.register(type, context -> {
            try {
                BlockEntityRenderer renderer = (BlockEntityRenderer) factory.apply(context.getBlockEntityRenderDispatcher());
                if (renderer != null) return renderer;
            } catch (Throwable t) {
                String key = type + ":" + t.getClass().getName();
                if (LOGGED.add(key)) {
                    LOG.error("Legacy 1.16.5 block entity renderer factory for {} failed; using empty fallback so resource reload can finish", type, t);
                }
            }
            return NOOP_BER;
        });
    }
}
