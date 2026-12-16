package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;

/**
 * Writes to the fields of a 1.20.1 {@code FoodProperties} ({@code mc-calls.tsv} rows {@code $set$fastFood}, {@code $set$saturationModifier}, and their
 * reads). Mods widened them with an access transformer and changed a vanilla food in place at common setup ({@code Foods.COOKIE.fastFood = true}): every
 * item holding that object changed with it. In 1.21.1 the food is an immutable record held as the {@code FOOD} component of the items' default components,
 * so the write builds a changed copy and puts it into the default components of every item that holds the object (or the copy a former write made of it).
 * Items built after the write still get the object they were given; the writes seen run at common setup, after the items exist.
 */
public final class LegacyFoodFields {
    private LegacyFoodFields() {}

    /** The latest copy made of a food object a mod changed, by the object the mod holds. */
    private static final Map<FoodProperties, FoodProperties> CURRENT = new IdentityHashMap<>();

    private static volatile Field components;

    /** The food as the mod's writes left it. */
    public static synchronized FoodProperties current(FoodProperties food) {
        return CURRENT.getOrDefault(food, food);
    }

    /** {@code food.fastFood = fast}: fast food took 16 ticks to eat, other food 32 (the 1.21.1 eating times 0.8 s and 1.6 s). */
    public static void setFastFood(FoodProperties food, boolean fast) {
        change(food, f -> new FoodProperties(f.nutrition(), f.saturation(), f.canAlwaysEat(), fast ? 0.8F : 1.6F, f.usingConvertsTo(), f.effects()));
    }

    public static boolean fastFood(FoodProperties food) {
        return MiscCompat.isFastFood(current(food));
    }

    /** {@code food.saturationModifier = modifier}: 1.20.1 gave {@code nutrition * modifier * 2} saturation, 1.21.1 stores that amount. */
    public static void setSaturationModifier(FoodProperties food, float modifier) {
        change(food, f -> new FoodProperties(f.nutrition(), FoodConstants.saturationByModifier(f.nutrition(), modifier), f.canAlwaysEat(), f.eatSeconds(),
                f.usingConvertsTo(), f.effects()));
    }

    public static float saturationModifier(FoodProperties food) {
        FoodProperties f = current(food);
        return f.nutrition() == 0 ? 0.0F : f.saturation() / (f.nutrition() * 2.0F);
    }

    /**
     * {@code food.effects} read as Forge 1.20.1's mutable {@code List<Pair<Supplier<MobEffectInstance>, Float>>} (the builder's own list, so a mod that added
     * to it at common setup gave the food one more effect: Twilight Delight's accessor adds an effect to Twilight Forest's Meef Stroganoff). 1.21.1 holds an
     * immutable list of {@code PossibleEffect}: the view reads it and a change writes a changed copy of the food, as {@link #setFastFood} does.
     */
    public static java.util.List<Object> effects(FoodProperties food) {
        return new java.util.AbstractList<>() {
            @Override
            public Object get(int index) {
                FoodProperties.PossibleEffect e = current(food).effects().get(index);
                return com.mojang.datafixers.util.Pair.of(e.effectSupplier(), e.probability());
            }

            @Override
            public int size() {
                return current(food).effects().size();
            }

            @Override
            public void add(int index, Object element) {
                FoodProperties.PossibleEffect added = possibleEffect(element);
                editEffects(food, list -> list.add(index, added));
            }

            @Override
            public Object set(int index, Object element) {
                Object old = get(index);
                FoodProperties.PossibleEffect replaced = possibleEffect(element);
                editEffects(food, list -> list.set(index, replaced));
                return old;
            }

            @Override
            public Object remove(int index) {
                Object old = get(index);
                editEffects(food, list -> list.remove(index));
                return old;
            }
        };
    }

    /** A 1.20.1 effect entry: Forge's {@code Pair<Supplier<MobEffectInstance>, Float>}, or vanilla's {@code Pair<MobEffectInstance, Float>}. */
    @SuppressWarnings("unchecked")
    static FoodProperties.PossibleEffect possibleEffect(Object element) {
        if (element instanceof FoodProperties.PossibleEffect e) return e;
        if (!(element instanceof com.mojang.datafixers.util.Pair<?, ?> pair)) throw new ClassCastException("not a food effect: " + element);
        Object effect = pair.getFirst();
        java.util.function.Supplier<net.minecraft.world.effect.MobEffectInstance> supplier = effect instanceof net.minecraft.world.effect.MobEffectInstance instance
                ? () -> new net.minecraft.world.effect.MobEffectInstance(instance)
                : (java.util.function.Supplier<net.minecraft.world.effect.MobEffectInstance>) effect;
        return new FoodProperties.PossibleEffect(supplier, pair.getSecond() instanceof Number n ? n.floatValue() : 1.0F);
    }

    private static void editEffects(FoodProperties food, java.util.function.Consumer<java.util.List<FoodProperties.PossibleEffect>> edit) {
        change(food, f -> {
            java.util.List<FoodProperties.PossibleEffect> list = new java.util.ArrayList<>(f.effects());
            edit.accept(list);
            return new FoodProperties(f.nutrition(), f.saturation(), f.canAlwaysEat(), f.eatSeconds(), f.usingConvertsTo(), java.util.List.copyOf(list));
        });
    }

    private static synchronized void change(FoodProperties food, UnaryOperator<FoodProperties> edit) {
        FoodProperties before = current(food);
        FoodProperties after = edit.apply(before);
        CURRENT.put(food, after);
        for (Item item : BuiltInRegistries.ITEM) {
            FoodProperties held = item.components().get(DataComponents.FOOD);
            if (held != null && (held == before || held == food)) setFood(item, after);
        }
    }

    private static void setFood(Item item, FoodProperties food) {
        try {
            Field f = components;
            if (f == null) {
                f = Item.class.getDeclaredField("components");
                f.setAccessible(true);
                components = f;
            }
            f.set(item, DataComponentMap.builder().addAll(item.components()).set(DataComponents.FOOD, food).build());
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("The food of " + BuiltInRegistries.ITEM.getKey(item) + " could not be changed", e);
        }
    }
}
