package org.kylepitcock.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.Test;

class TwinOres1165Test {

    @Test
    void classifiesStoneOresAndExcludesNonStoneVariants() {
        assertTrue(TwinOres1165.isStoneOrePath("copper_ore"));
        assertTrue(TwinOres1165.isStoneOrePath("ore_tin"));
        assertTrue(TwinOres1165.isStoneOrePath("mythril_ore"));
        assertTrue(TwinOres1165.isStoneOrePath("silver_ores"));

        assertFalse(TwinOres1165.isStoneOrePath("deepslate_copper_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("copper_ore_deepslate"));
        assertFalse(TwinOres1165.isStoneOrePath("nether_quartz_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("end_ruby_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("blackstone_gold_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_berry_bush"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_washer"));
        assertFalse(TwinOres1165.isStoneOrePath("raw_copper_block"));
        assertFalse(TwinOres1165.isStoneOrePath("copper_ingot"));
        assertFalse(TwinOres1165.isStoneOrePath("stone_bricks"));
    }

    @Test
    void extendsOverworldOreHeightBelowZeroAndScalesCount() {
        List<PlacementModifier> original = List.of(
                CountPlacement.of(8),
                InSquarePlacement.spread(),
                HeightRangePlacement.uniform(VerticalAnchor.absolute(0), VerticalAnchor.absolute(64)));

        List<PlacementModifier> adapted = TwinOres1165.extendOreHeightBelowZero(original);
        assertEquals(3, adapted.size());

        CountPlacement count = assertInstanceOf(CountPlacement.class, adapted.get(0));
        JsonObject countJson = CountPlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, count).getOrThrow().getAsJsonObject();
        int newCount = countJson.get("count").getAsInt();
        assertTrue(newCount > 8, "Expected count to scale above 8, got " + newCount);

        HeightRangePlacement height = assertInstanceOf(HeightRangePlacement.class, adapted.get(2));
        JsonObject heightJson = HeightRangePlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, height)
                .getOrThrow().getAsJsonObject().getAsJsonObject("height");
        assertEquals(0, heightJson.getAsJsonObject("min_inclusive").get("above_bottom").getAsInt());
        assertEquals(64, heightJson.getAsJsonObject("max_inclusive").get("absolute").getAsInt());
    }

    @Test
    void leavesHighAltitudeAndAlreadyDeepRangesAlone() {
        List<PlacementModifier> highOre = List.of(
                CountPlacement.of(4),
                HeightRangePlacement.uniform(VerticalAnchor.absolute(48), VerticalAnchor.absolute(128)));
        List<PlacementModifier> adaptedHigh = TwinOres1165.extendOreHeightBelowZero(highOre);
        HeightRangePlacement h = assertInstanceOf(HeightRangePlacement.class, adaptedHigh.get(1));
        JsonObject hj = HeightRangePlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, h)
                .getOrThrow().getAsJsonObject().getAsJsonObject("height");
        assertEquals(48, hj.getAsJsonObject("min_inclusive").get("absolute").getAsInt());
    }
}
