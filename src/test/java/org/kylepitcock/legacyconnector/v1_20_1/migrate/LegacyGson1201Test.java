package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** A legacy mod's Gson reads game objects its 1.20.1 build wrote under SRG field names. */
class LegacyGson1201Test {
    /** A config POJO as a mod writes it with its own Gson. */
    static final class Shader {
        ResourceLocation texShaderLocation;
        ResourceLocation other;
    }

    @Test
    void aResourceLocationWrittenWithSrgFieldNamesIsReadAgain() {
        Gson gson = LegacyGson.create(new GsonBuilder().setPrettyPrinting());
        Shader s = gson.fromJson("{\"texShaderLocation\": {\"f_135804_\": \"darkmode\", \"f_135805_\": \"dark_position_tex\"},"
                + " \"other\": \"mod:name\"}", Shader.class);
        assertEquals(ResourceLocation.fromNamespaceAndPath("darkmode", "dark_position_tex"), s.texShaderLocation);
        assertEquals(ResourceLocation.fromNamespaceAndPath("mod", "name"), s.other, "the string form is read too");
    }

    @Test
    void theMojangNamedFormStillRoundTrips() {
        Gson gson = LegacyGson.newGson();
        Shader s = new Shader();
        s.texShaderLocation = ResourceLocation.fromNamespaceAndPath("a", "b");
        Shader back = gson.fromJson(gson.toJson(s), Shader.class);
        assertEquals(s.texShaderLocation, back.texShaderLocation);
        assertNull(back.other);
    }

    @Test
    void theModsOwnAdapterForAGameTypeStaysInCharge() {
        Gson gson = LegacyGson.create(new GsonBuilder().registerTypeAdapter(ResourceLocation.class,
                (JsonSerializer<ResourceLocation>) (value, type, ctx) -> new JsonPrimitive("custom")));
        Shader s = new Shader();
        s.texShaderLocation = ResourceLocation.fromNamespaceAndPath("a", "b");
        assertTrue(gson.toJson(s).contains("\"custom\""));
    }

    @Test
    void srgKeysOfOtherGameObjectsAreRenamedFromTheTable() {
        LegacyGson.useFields(Map.of("f_123285_", "x", "f_135804_", "namespace"));
        try {
            JsonObject renamed = LegacyGson.renameSrgKeys(JsonParser.parseString("{\"f_123285_\": 3, \"keep\": 1, \"f_999_\": 2}").getAsJsonObject());
            assertEquals(3, renamed.get("x").getAsInt());
            assertEquals(1, renamed.get("keep").getAsInt());
            assertEquals(2, renamed.get("f_999_").getAsInt(), "an id the table does not know stays");
        } finally {
            LegacyGson.useFields(null);
        }
    }
}
