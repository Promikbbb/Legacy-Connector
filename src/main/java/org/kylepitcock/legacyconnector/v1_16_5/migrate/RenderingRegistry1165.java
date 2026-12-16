package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36's {@code net.minecraftforge.fml.client.registry.RenderingRegistry} (removed in Forge 37; the loader renames it to this class): an entity renderer
 * factory taking the dispatcher becomes a 1.17+ provider in vanilla's {@code EntityRenderers}, the dispatcher taken from the provider context.
 * Failures in a legacy renderer factory are logged once and replaced with a no-op renderer so they never abort {@code EntityRenderDispatcher}'s reload.
 */
public final class RenderingRegistry1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private RenderingRegistry1165() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends Entity> void registerEntityRenderingHandler(EntityType<T> type, IRenderFactory1165<? super T> factory) {
        EntityRenderers.register(type, context -> {
            try {
                EntityRenderer renderer = (EntityRenderer) factory.createRenderFor(context.getEntityRenderDispatcher());
                if (renderer != null) return renderer;
            } catch (Throwable t) {
                String key = type + ":" + t.getClass().getName();
                if (LOGGED.add(key)) {
                    LOG.error("Legacy 1.16.5 entity renderer factory for {} failed; using empty fallback so resource reload can finish", type, t);
                }
            }
            return new NoopEntityRenderer(context);
        });
    }

    private static final class NoopEntityRenderer extends EntityRenderer<Entity> {
        private static final ResourceLocation MISSING = ResourceLocation.withDefaultNamespace("missingno");

        NoopEntityRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(Entity entity) {
            return MISSING;
        }
    }
}
