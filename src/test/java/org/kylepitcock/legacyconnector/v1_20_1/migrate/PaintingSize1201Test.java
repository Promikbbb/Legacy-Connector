package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.PaintingVariant;
import org.junit.jupiter.api.Test;

/** Legacy paintings were sized in pixels until 1.20.4; 1.21.1 counts blocks (1 to 16). */
class PaintingSize1201Test {
    @Test
    void pixelSizesBecomeBlocks() {
        assertEquals(1, RoundCompat.paintingBlocks(16));
        assertEquals(2, RoundCompat.paintingBlocks(32));
        assertEquals(4, RoundCompat.paintingBlocks(64));
        assertEquals(1, RoundCompat.paintingBlocks(8)); // less than a block rounds up
        assertEquals(2, RoundCompat.paintingBlocks(24));
        assertEquals(16, RoundCompat.paintingBlocks(512)); // 1.21.1's limit
        assertEquals(1, RoundCompat.paintingBlocks(0));
    }

    @Test
    void theOldGettersAnswerPixels() {
        PaintingVariant v = new PaintingVariant(2, 3, ResourceLocation.withDefaultNamespace("kebab"));
        assertEquals(32, RoundCompat.paintingWidth(v));
        assertEquals(48, RoundCompat.paintingHeight(v));
    }
}
