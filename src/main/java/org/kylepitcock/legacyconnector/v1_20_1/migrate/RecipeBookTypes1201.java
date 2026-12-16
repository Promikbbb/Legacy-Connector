package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import com.google.common.base.CaseFormat;
import com.mojang.datafixers.util.Pair;
import net.minecraft.stats.RecipeBookSettings;
import net.minecraft.world.inventory.RecipeBookType;
import org.kylepitcock.legacyconnector.core.LegacyEnums;
import org.slf4j.LoggerFactory;

/**
 * A recipe book type a 1.20.1 mod adds at run time ({@code RecipeBookType.create}) also gets its save keys. {@code RecipeBookSettings} names each type's
 * two NBT keys once, when the class initializes ({@code TAG_FIELDS}); NeoForge adds keys there only for types of FML's enum extension. A type added later
 * had none: a player's saved settings were read without it, and copying them into the player's recipe book (which goes through every type) threw, so the
 * player could not be placed in the world ("Invalid player data", ATM9 client run 84). The keys are NeoForge's form for extension types:
 * {@code is<Name>GuiOpen}, {@code is<Name>FilteringCraftable}.
 */
public final class RecipeBookTypes1201 {
    private RecipeBookTypes1201() {
    }

    @SuppressWarnings("unchecked")
    public static void addTagFields(RecipeBookType type) {
        try {
            Field f = RecipeBookSettings.class.getDeclaredField("TAG_FIELDS");
            f.setAccessible(true);
            Map<RecipeBookType, Pair<String, String>> current = (Map<RecipeBookType, Pair<String, String>>) f.get(null);
            if (current.containsKey(type)) return;
            Map<RecipeBookType, Pair<String, String>> next = new HashMap<>(current);
            next.put(type, keys(type));
            LegacyEnums.setFailsafeFieldValue(f, null, Map.copyOf(next));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("Could not add the recipe book save keys of {}: {}", type, e.toString());
        }
    }

    static Pair<String, String> keys(RecipeBookType type) {
        String name = CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.UPPER_CAMEL, type.name());
        return Pair.of("is" + name + "GuiOpen", "is" + name + "FilteringCraftable");
    }
}
