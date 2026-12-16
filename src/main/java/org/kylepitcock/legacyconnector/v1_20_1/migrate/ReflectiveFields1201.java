package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * {@code ObfuscationReflectionHelper.getPrivateValue/setPrivateValue} of a translated mod (stage D rows, 1.20.1 and older) on a game field that 1.21.1
 * no longer has in that shape. The same fields read or written directly go through the virtual field rows of {@code mc-calls.tsv}
 * ({@code $get$name}/{@code $set$name}); a reflective access by name answers with those same views here, every other name goes to NeoForge's helper.
 * <ul>
 *   <li>{@code RecipeManager.recipes}: recipes by type, then id (1.21.1 keeps a multimap of holders, {@code byType}), {@link LegacyRecipeMaps}.</li>
 *   <li>{@code RecipeManager.byName}: recipes by id as bare recipes (1.21.1 holds {@code RecipeHolder}s).</li>
 *   <li>{@code Item.maxDamage}, {@code Item.maxStackSize}: the item's default data components ({@link ItemComponentFields1201}).</li>
 * </ul>
 */
public final class ReflectiveFields1201 {
    private ReflectiveFields1201() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object getPrivateValue(Class cls, Object instance, String name) {
        Object view = view(cls, instance, name);
        if (view != null) return view;
        return net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(cls, instance, name);
    }

    /** True when the write was taken by a virtual field; false sends it to NeoForge's helper. */
    @SuppressWarnings("rawtypes")
    static boolean setVirtual(Class cls, Object instance, Object value, String name) {
        java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(cls, name);
        if (component != null) {
            ItemComponentFields1201.set(component, instance, value);
            return true;
        }
        if (instance instanceof RecipeManager manager && RecipeManager.class.isAssignableFrom(cls) && "recipes".equals(name) && value instanceof Map map) {
            Round6Compat.setRecipes(manager, map);
            return true;
        }
        return false;
    }

    private static Object view(Class<?> cls, Object instance, String name) {
        java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(cls, name);
        if (component != null) return ItemComponentFields1201.get(component, instance);
        if (instance instanceof RecipeManager manager && cls != null && RecipeManager.class.isAssignableFrom(cls)) {
            if ("recipes".equals(name)) return LegacyRecipeMaps.recipes(manager);
            if ("byName".equals(name)) return LegacyRecipeMaps.byName(manager);
        }
        // loot fields that were arrays in 1.20.1 and are lists now: the array form the direct field reads already get (mc-calls.tsv rows)
        if (instance instanceof net.minecraft.world.level.storage.loot.LootPool pool) {
            if ("entries".equals(name)) return Round6Compat.poolEntries(pool);
            if ("conditions".equals(name)) return Round11Compat.poolConditions(pool);
        }
        if (instance instanceof net.minecraft.world.level.storage.loot.LootTable table && "functions".equals(name)) return Round11Compat.tableFunctions(table);
        if (instance instanceof net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer single && "functions".equals(name)) {
            return Round11Compat.entryFunctions(single);
        }
        if (instance instanceof net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer entry && "conditions".equals(name)) {
            return Round11Compat.entryConditions(entry);
        }
        return null;
    }
}
