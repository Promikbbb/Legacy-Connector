package org.kylepitcock.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Forge 1.12 blockstate item transforms (ForgeBlockStateV1) as modern display sections. */
class ForgeItemTransform1122Test {
    private static JsonObject display(String transform) {
        return Assets1122.forgeTransformDisplay(JsonParser.parseString(transform).getAsJsonObject());
    }

    private static void near(double expected, JsonArray a, int i) {
        assertEquals(expected, a.get(i).getAsDouble(), 1e-3, a.toString());
    }

    @Test
    void theBaseScaleAppliesUnderEveryPerspectiveAndArrayScalesAreRead() {
        // the shape of an OBJ water wheel's inventory variant: a base scale for the model, a gui section with an array scale and a rotation
        JsonObject d = display("{\"scale\":[0.125,0.125,0.125],\"gui\":{\"scale\":[1.5,1.5,1.5],\"rotation\":[{\"y\":215}]},"
                + "\"fixed\":{\"scale\":[1.6,1.6,1.6]}}");
        JsonArray gui = d.getAsJsonObject("gui").getAsJsonArray("scale");
        for (int i = 0; i < 3; i++) near(0.1875, gui, i);
        // 215 degrees about y comes back as the same rotation
        JsonArray rot = d.getAsJsonObject("gui").getAsJsonArray("rotation");
        org.joml.Quaternionf q = new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(rot.get(0).getAsDouble()),
                (float) Math.toRadians(rot.get(1).getAsDouble()), (float) Math.toRadians(rot.get(2).getAsDouble()));
        org.joml.Quaternionf want = new org.joml.Quaternionf().rotationY((float) Math.toRadians(215));
        assertTrue(Math.abs(Math.abs(q.dot(want)) - 1) < 1e-4, rot.toString());
        for (int i = 0; i < 3; i++) near(0.2, d.getAsJsonObject("fixed").getAsJsonArray("scale"), i);
        // a perspective the file leaves out gets the base alone
        for (int i = 0; i < 3; i++) near(0.125, d.getAsJsonObject("ground").getAsJsonArray("scale"), i);
        assertEquals(8, d.size());
    }

    @Test
    void translationIsInSixteenthsAndScaledByTheView() {
        JsonObject d = display("{\"gui\":{\"translation\":[0.125,-0.375,0],\"scale\":2}}");
        JsonObject gui = d.getAsJsonObject("gui");
        near(2, gui.getAsJsonArray("translation"), 0);
        near(-6, gui.getAsJsonArray("translation"), 1);
        near(2, gui.getAsJsonArray("scale"), 1);
        assertFalse(d.has("ground"), "without a base, only the listed perspectives are written");
    }

    @Test
    void theOlderThirdpersonKeyCoversBothHandsTheLeftMirrored() {
        JsonObject d = display("{\"thirdperson\":{\"translation\":[0.25,0,0],\"scale\":0.5}}");
        near(4, d.getAsJsonObject("thirdperson_righthand").getAsJsonArray("translation"), 0);
        near(-4, d.getAsJsonObject("thirdperson_lefthand").getAsJsonArray("translation"), 0);
        assertFalse(d.has("thirdperson"));
    }

    @Test
    void aBaseOnlyTransformKeepsTheModelsOwnViews() {
        // a cube item model whose gui view turns it 30/225 at 0.625, under a variant transform of base scale 0.33 alone (a coke oven item):
        // Forge drew the model's own view of the scaled model, not the model face on
        var own = java.util.Map.of("gui", Assets1122.displayMatrix(JsonParser.parseString(
                "{\"rotation\":[30,225,0],\"scale\":[0.625,0.625,0.625]}").getAsJsonObject()));
        JsonObject d = Assets1122.forgeTransformDisplay(JsonParser.parseString("{\"scale\":0.33}").getAsJsonObject(), own);
        for (int i = 0; i < 3; i++) near(0.625 * 0.33, d.getAsJsonObject("gui").getAsJsonArray("scale"), i);
        JsonArray rot = d.getAsJsonObject("gui").getAsJsonArray("rotation");
        org.joml.Quaternionf q = new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(rot.get(0).getAsDouble()),
                (float) Math.toRadians(rot.get(1).getAsDouble()), (float) Math.toRadians(rot.get(2).getAsDouble()));
        org.joml.Quaternionf want = new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0);
        assertTrue(Math.abs(Math.abs(q.dot(want)) - 1) < 1e-4, rot.toString());
        // a view the model does not have gets the base alone
        for (int i = 0; i < 3; i++) near(0.33, d.getAsJsonObject("ground").getAsJsonArray("scale"), i);
    }

    @Test
    void aFullyNamedInventoryVariantDrawsTheItem() {
        // a machine block of three cubes whose defaults name a block preset and whose inventory variant scales it to one block (as Forge drew it)
        JsonObject file = JsonParser.parseString("{\"forge_marker\":1,\"defaults\":{\"transform\":\"forge:default-block\",\"model\":\"test:three_cubed\","
                + "\"textures\":{\"side\":\"test:blocks/oven\"}},\"variants\":{\"type\":{\"oven\":{},\"furnace\":{\"textures\":{\"side\":\"test:blocks/furnace\"}}},"
                + "\"inventory,type=furnace\":[{\"textures\":{\"front\":\"test:blocks/furnace_front\"},\"transform\":{\"scale\":0.33}}]}}").getAsJsonObject();
        JsonObject model = Assets1122.itemModelOfVariant(file, "test:device", "inventory,type=furnace");
        JsonObject textures = model.getAsJsonObject("textures");
        assertEquals("test:blocks/furnace", textures.get("side").getAsString());
        assertEquals("test:blocks/furnace_front", textures.get("front").getAsString());
        for (int i = 0; i < 3; i++) near(0.33, model.getAsJsonObject("display").getAsJsonObject("ground").getAsJsonArray("scale"), i);
        // a block state of the same file never takes the inventory variant
        JsonObject oven = Assets1122.itemModelOfVariant(file, "test:device", "type=furnace");
        assertFalse(oven.getAsJsonObject("textures").has("front"));
    }
}
