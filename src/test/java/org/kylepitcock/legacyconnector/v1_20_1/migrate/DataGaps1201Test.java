package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The 1.20.1 data behaviour the ATM 9 run logs asked for: text JSON with bare numbers, enchantment predicates by key. */
class DataGaps1201Test {
    @Test
    void bareNumbersAndBooleansAreLiteralText() {
        var in = JsonParser.parseString("{\"text\":1,\"extra\":[true,{\"text\":2.5}]}");
        var out = MiscCompat.legacyText(in).getAsJsonObject();
        assertEquals("1", out.get("text").getAsString());
        assertTrue(out.getAsJsonArray("extra").get(0).getAsJsonPrimitive().isString());
        assertEquals("2.5", out.getAsJsonArray("extra").get(1).getAsJsonObject().get("text").getAsString());
        assertEquals("7", MiscCompat.legacyText(JsonParser.parseString("7")).getAsString());
    }

    @Test
    void plainTextJsonIsUntouched() {
        var in = JsonParser.parseString("{\"text\":\"a\",\"color\":\"red\"}");
        assertSame(in, MiscCompat.legacyText(in));
    }

    @Test
    void anEnchantmentSetMatchesByKey() {
        var key = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("silk_touch"));
        var set = new LiveKeyHolderSet<>(Registries.ENCHANTMENT, List.of(key));
        assertTrue(set.contains(net.minecraft.core.Holder.Reference.createStandAlone(null, key)));
        var other = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("fortune"));
        assertFalse(set.contains(net.minecraft.core.Holder.Reference.createStandAlone(null, other)));
        assertTrue(set.unwrapKey().isEmpty());
    }
}
