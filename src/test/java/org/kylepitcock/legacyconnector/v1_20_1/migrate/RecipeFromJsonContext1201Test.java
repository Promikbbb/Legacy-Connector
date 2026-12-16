package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's {@code RecipeSerializer.fromJson(id, json, context)}: a mod that reads recipes through it (a recipe scripting mod reads the whole pack so)
 * reaches the serializer's legacy method with its own context; the two-argument form passes the empty one.
 */
class RecipeFromJsonContext1201Test {
    /** A legacy serializer that only has Forge's three-argument method, and records what it was called with. */
    private static final class ContextSerializer implements RecipeSerializer<Recipe<?>> {
        ResourceLocation id;
        JsonObject json;
        ICondition.IContext context;

        @SuppressWarnings("unused") // called reflectively, as the translated mod's method
        public Recipe<?> fromJson(ResourceLocation id, JsonObject json, ICondition.IContext context) {
            this.id = id;
            this.json = json;
            this.context = context;
            return null;
        }

        @Override
        public MapCodec<Recipe<?>> codec() {
            return null;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Recipe<?>> streamCodec() {
            return null;
        }
    }

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("lctest", "a_recipe");

    @Test
    void theCallersContextReachesTheLegacyMethod() {
        ContextSerializer serializer = new ContextSerializer();
        JsonObject json = new JsonObject();
        ICondition.IContext context = new ICondition.IContext() {
            @Override
            public <T> java.util.Map<ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> getAllTags(
                    net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry) {
                return java.util.Map.of();
            }
        };
        RecipeCompat.fromJson(serializer, ID, json, context);
        assertEquals(ID, serializer.id);
        assertSame(json, serializer.json);
        assertSame(context, serializer.context);
    }

    @Test
    void theTwoArgumentFormPassesTheEmptyContext() {
        ContextSerializer serializer = new ContextSerializer();
        RecipeCompat.fromJson(serializer, ID, new JsonObject());
        assertSame(ICondition.IContext.EMPTY, serializer.context);
    }
}
