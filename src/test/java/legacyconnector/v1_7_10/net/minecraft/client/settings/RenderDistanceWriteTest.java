package legacyconnector.v1_7_10.net.minecraft.client.settings;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A legacy write of the render distance: 1.7.10's crash guard (lower to 16) keeps a larger modern setting, every other write applies. */
class RenderDistanceWriteTest {
    @Test
    void loweringToTheLegacyMaximumKeepsALargerDistance() {
        assertTrue(GameSettings.keepsLargerDistance(24, 16));
        assertTrue(GameSettings.keepsLargerDistance(32, 16));
    }

    @Test
    void otherWritesApply() {
        assertFalse(GameSettings.keepsLargerDistance(16, 16), "already 16");
        assertFalse(GameSettings.keepsLargerDistance(8, 16), "raising to 16");
        assertFalse(GameSettings.keepsLargerDistance(24, 12), "a mod lowering it below 16 on purpose");
        assertFalse(GameSettings.keepsLargerDistance(12, 24), "raising past 16");
    }
}
