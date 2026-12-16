package org.kylepitcock.legacyconnector.v1_18_2.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge 36 to 40 mods call setRegistryName on their loot modifier serializers with this class as the return type. An integration merge once
 * dropped these overloads and every such loot modifier failed to link (NoSuchMethodError), so their presence is pinned here.
 */
class GlobalLootModifierSerializer1182RegistryNameTest {
    @Test
    void theTypedSetRegistryNameOverloadsExist() throws NoSuchMethodException {
        Class<?> c = GlobalLootModifierSerializer1182.class;
        for (Method m : new Method[] {
                c.getMethod("setRegistryName", ResourceLocation.class),
                c.getMethod("setRegistryName", String.class),
                c.getMethod("setRegistryName", String.class, String.class)}) {
            assertEquals(c, m.getReturnType(), m.toString());
        }
    }
}
