package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's mutable {@code FoodProperties.effects} list (an accessor's {@code add} gave the food one more effect): {@link LegacyFoodFields#effects}. */
class LegacyFoodEffects1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void addingAPairGivesTheFoodAnotherEffect() {
        FoodProperties food = new FoodProperties(4, 2.0F, false, 1.6F, Optional.empty(), List.of());
        Supplier<MobEffectInstance> regen = () -> new MobEffectInstance(MobEffects.REGENERATION, 100);
        List<Object> effects = LegacyFoodFields.effects(food);
        effects.add(Pair.of(regen, 1.0F));
        assertEquals(1, effects.size());
        FoodProperties now = LegacyFoodFields.current(food);
        assertEquals(1, now.effects().size());
        assertSame(regen, now.effects().get(0).effectSupplier());
        assertEquals(1.0F, now.effects().get(0).probability());
        @SuppressWarnings("unchecked")
        Pair<Supplier<MobEffectInstance>, Float> read = (Pair<Supplier<MobEffectInstance>, Float>) effects.get(0);
        assertSame(regen, read.getFirst());
        effects.remove(0);
        assertEquals(0, LegacyFoodFields.current(food).effects().size());
    }

    @Test
    void vanillasPairOfAnInstanceIsAcceptedToo() {
        FoodProperties.PossibleEffect e = LegacyFoodFields.possibleEffect(Pair.of(new MobEffectInstance(MobEffects.HUNGER, 600), 0.3F));
        assertEquals(0.3F, e.probability());
        assertEquals(600, e.effect().getDuration());
    }
}
