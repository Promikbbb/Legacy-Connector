package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1 made an empty stack of a null item, and Forge an empty fluid stack of a null fluid (logged); 1.21.1 and NeoForge throw. A mod whose registry
 * field is not filled yet, or whose optional compat item is absent, kept going.
 */
class NullStacks1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aNullItemMakesAnEmptyStack() {
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null));
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null, 4));
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null, 4, null));
        ItemStack apples = MiddleCompat.newStack(Items.APPLE, 3);
        assertEquals(Items.APPLE, apples.getItem());
        assertEquals(3, apples.getCount());
        assertEquals(1, MiddleCompat.newStack(Items.APPLE).getCount());
    }

    @Test
    void aNullFluidMakesAnEmptyFluidStack() {
        assertTrue(ApiCompat.newFluidStack(null, 1000).isEmpty());
        assertTrue(ApiCompat.fluidWithTag(null, 1000, null).isEmpty());
        FluidStack water = ApiCompat.newFluidStack(Fluids.WATER, 250);
        assertEquals(Fluids.WATER, water.getFluid());
        assertEquals(250, water.getAmount());
    }

    @Test
    void translatableArgumentsThatCannotBeSentBecomeTheirString() {
        var pos = new net.minecraft.core.BlockPos(1, 2, 3);
        var c = MiscCompat.translatable("k", pos, 5, null, net.minecraft.network.chat.Component.literal("x"));
        Object[] args = ((net.minecraft.network.chat.contents.TranslatableContents) c.getContents()).getArgs();
        assertEquals(pos.toString(), args[0]);
        assertEquals(5, args[1]);
        assertEquals("null", args[2]);
        assertTrue(args[3] instanceof net.minecraft.network.chat.Component);
        var json = net.minecraft.network.chat.Component.Serializer.toJson(c, net.minecraft.core.RegistryAccess.EMPTY);
        assertTrue(json.contains("BlockPos"), json);
    }

    @Test
    void aTabBackgroundSuffixKeepsItsOwnExtension() {
        assertEquals("minecraft:textures/gui/container/creative_inventory/tab_botania.png", Round5Compat.tabBackground("botania.png").toString());
        assertEquals("minecraft:textures/gui/container/creative_inventory/tab_items.png", Round5Compat.tabBackground("items").toString());
    }
}
