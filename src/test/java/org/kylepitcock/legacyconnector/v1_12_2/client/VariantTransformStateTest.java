package org.kylepitcock.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import org.junit.jupiter.api.Test;

/** A Forge 1.12 blockstate variant's "transform" as the model state its loader model is baked with. */
class VariantTransformStateTest {
    private static float scaleOf(legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation t) {
        return t.mcc$joml().getScale(new org.joml.Vector3f()).y;
    }

    @Test
    void aBaseTransformIsTheBaseOfTheState() {
        // an OBJ multiblock item: one TRSR for every view, baked into the vertices
        var state = CustomModels1122.transformState(JsonParser.parseString(
                "{\"scale\": 0.1875, \"rotation\": [{\"x\": 20}, {\"y\": -45}], \"translation\": [0, -0.25, 0]}"));
        var base = state.apply(Optional.empty());
        assertTrue(base.isPresent());
        assertEquals(0.1875F, scaleOf(base.get()), 1.0E-4F);
        assertFalse(state.apply(Optional.of(TransformType.GUI)).isPresent(), "no view of its own");
    }

    @Test
    void viewTransformsAreKeptBesideTheBase() {
        var state = CustomModels1122.transformState(JsonParser.parseString("{\"scale\": 0.5, \"gui\": {\"scale\": 1.5}}"));
        assertEquals(0.5F, scaleOf(state.apply(Optional.empty()).get()), 1.0E-4F);
        assertEquals(1.5F, scaleOf(state.apply(Optional.of(TransformType.GUI)).get()), 1.0E-4F);
    }

    @Test
    void aNamedTransformIsForgesPreset() {
        var state = CustomModels1122.transformState(JsonParser.parseString("\"forge:default-block\""));
        assertEquals(0.625F, scaleOf(state.apply(Optional.of(TransformType.GUI)).get()), 1.0E-4F);
        assertNull(CustomModels1122.transformState(null));
    }
}
