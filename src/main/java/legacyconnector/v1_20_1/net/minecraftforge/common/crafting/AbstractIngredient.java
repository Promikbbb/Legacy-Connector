package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/**
 * Forge 1.20.1's base class of custom ingredients. {@code Ingredient} is final in 1.21.1 (the access transformer of the layer opens it), and custom
 * ingredients are an {@link ICustomIngredient} registered with a type. A subclass written for 1.20.1 is therefore an {@code Ingredient} whose custom part is
 * a {@link Bridge} that forwards to it: its own {@code test}, {@code getItems}, {@code isSimple} keep working, and the type (codec and network form) is made
 * from its 1.20.1 {@link IIngredientSerializer} by {@link CraftingHelper#typeFor}.
 */
public abstract class AbstractIngredient extends Ingredient {
    private final List<Ingredient.Value> values;

    protected AbstractIngredient() {
        this(Stream.empty());
    }

    protected AbstractIngredient(Stream<? extends Ingredient.Value> values) {
        super(new Bridge());
        ((Bridge) getCustomIngredient()).owner = this;
        List<Ingredient.Value> list = new ArrayList<>();
        values.forEach(list::add);
        this.values = list;
    }

    /** The serializer of this ingredient type (1.20.1 had it on {@code Ingredient}). */
    public abstract IIngredientSerializer<? extends Ingredient> getSerializer();

    public final boolean checkInvalidation() {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleCompat.checkInvalidation(this);
    }

    protected final void markValid() {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleCompat.markValid(this);
    }

    /** Dispatch the old invalidation hook, including overrides on legacy ingredients. */
    public final void mcc$invalidate() {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleCompat.invalidate(this);
        invalidate();
    }

    protected void invalidate() {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleCompat.invalidate(this);
    }

    /** The 1.20.1 JSON form; subclasses override it. */
    public JsonElement toJson() {
        return new JsonObject();
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack == null) return false;
        for (ItemStack candidate : getItems()) if (ItemStack.isSameItem(candidate, stack)) return true;
        return false;
    }

    @Override
    public ItemStack[] getItems() {
        Set<ItemStack> out = new LinkedHashSet<>();
        for (Ingredient.Value v : values) out.addAll(v.getItems());
        return out.toArray(new ItemStack[0]);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    /** The {@link ICustomIngredient} NeoForge sees: everything goes to the 1.20.1 subclass. */
    public static final class Bridge implements ICustomIngredient {
        Ingredient owner;
        IIngredientSerializer<?> serializer;

        public Bridge() {
        }

        /** For an ingredient that extends {@code Ingredient} directly (Farmers Delight's tool action ingredient) and is read by a 1.20.1 serializer. */
        public Bridge(Ingredient owner, IIngredientSerializer<?> serializer) {
            this.owner = owner;
            this.serializer = serializer;
        }

        public Ingredient owner() {
            return owner;
        }

        private static final java.lang.reflect.Field CUSTOM_INGREDIENT = ingredientField("customIngredient");
        private static final java.lang.reflect.Field VALUES = ingredientField("values");

        private static java.lang.reflect.Field ingredientField(String name) {
            try {
                java.lang.reflect.Field f = Ingredient.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }

        /**
         * The values a 1.20.1 ingredient subclass was built with, as its {@code values} field read on 1.20.1: an {@code AbstractIngredient}'s own list, the
         * real field of a direct subclass made custom by {@link #adopt}; null for any other ingredient.
         */
        public static Ingredient.Value[] legacyValuesOf(Ingredient ingredient) {
            if (ingredient instanceof AbstractIngredient a) return a.values.toArray(new Ingredient.Value[0]);
            if (ingredient == null || ingredient.getClass() == Ingredient.class || VALUES == null) return null;
            try {
                return (Ingredient.Value[]) VALUES.get(ingredient);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }

        private Ingredient.Value[] ownerValues() {
            try {
                return VALUES == null ? new Ingredient.Value[0] : (Ingredient.Value[]) VALUES.get(owner);
            } catch (ReflectiveOperationException e) {
                return new Ingredient.Value[0];
            }
        }

        /** Owners whose own method is running through this bridge (a subclass calling {@code super.test}... lands in the bridge again). */
        private static final ThreadLocal<java.util.Set<Ingredient>> ACTIVE =
                ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

        /** True when the owner extends {@code Ingredient} directly and was made custom by {@link #adopt}: its inherited methods come back here. */
        private boolean adopted;

        /**
         * The custom part of an ingredient a 1.20.1 serializer returned. An ingredient class that extends {@code Ingredient} directly (Silent Gear's
         * material ingredient, PneumaticCraft's fluid ingredient) called the stream constructor with no values: 1.21.1 sees an empty vanilla ingredient and
         * its map codec rejects it ("Cannot serialize empty ingredient using the map codec"). Such an ingredient gets this bridge as its custom part, so it is
         * a custom ingredient of the serializer's type (its own class is still what the codec answers, {@link #toVanilla}).
         */
        public static Bridge adopt(Ingredient ingredient, IIngredientSerializer<?> serializer) {
            Bridge bridge = new Bridge(ingredient, serializer);
            if (ingredient.getClass() != Ingredient.class && !ingredient.isCustom() && CUSTOM_INGREDIENT != null && VALUES != null) {
                try {
                    CUSTOM_INGREDIENT.set(ingredient, bridge);
                    bridge.adopted = true;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // stays a vanilla ingredient
                }
            }
            return bridge;
        }

        private boolean enter() {
            return !adopted || ACTIVE.get().add(owner);
        }

        private void exit() {
            if (adopted) ACTIVE.get().remove(owner);
        }

        /** The values the owner was built with (what 1.20.1's {@code Ingredient} answered when a subclass called {@code super}). */
        private Stream<ItemStack> valueItems() {
            return Arrays.stream(ownerValues()).flatMap(v -> v.getItems().stream());
        }

        /**
         * The ingredient the codec answers for this custom part: the 1.20.1 ingredient object itself (its own class, which the mod casts to: PneumaticCraft's
         * {@code FluidIngredient}), not a new vanilla {@code Ingredient} around this bridge (NeoForge's default).
         */
        @Override
        public Ingredient toVanilla() {
            return owner != null ? owner : ICustomIngredient.super.toVanilla();
        }

        /** The 1.20.1 JSON form of the ingredient, if it has one. */
        public JsonElement toJson() {
            if (owner instanceof AbstractIngredient a) return a.toJson();
            try {
                return (JsonElement) owner.getClass().getMethod("toJson").invoke(owner);
            } catch (ReflectiveOperationException | ClassCastException e) {
                return new JsonObject();
            }
        }

        @Override
        public boolean test(ItemStack stack) {
            if (!enter()) {
                if (stack == null) return false;
                if (ownerValues().length == 0) return stack.isEmpty();
                return valueItems().anyMatch(candidate -> candidate.is(stack.getItem()));
            }
            try {
                return owner.test(stack);
            } finally {
                exit();
            }
        }

        @Override
        public Stream<ItemStack> getItems() {
            if (!enter()) return valueItems();
            try {
                return Arrays.stream(owner.getItems());
            } finally {
                exit();
            }
        }

        @Override
        public boolean isSimple() {
            if (!enter()) return true;
            try {
                return owner.isSimple();
            } finally {
                exit();
            }
        }

        @Override
        public IngredientType<?> getType() {
            return CraftingHelper.typeFor(serializer != null ? serializer : ((AbstractIngredient) owner).getSerializer());
        }
    }
}
