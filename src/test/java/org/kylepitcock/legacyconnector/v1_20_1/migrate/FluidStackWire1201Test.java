package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * {@code FriendlyByteBuf.writeFluidStack}/{@code readFluidStack} reach the layer through two table rows: a direct call on the buffer class
 * ({@link ApiCompat}) and a call or method reference on {@code IFriendlyByteBufExtension} ({@link Round4Compat}). A mod that writes through one and reads
 * through the other (Create's fluid tag ingredient: {@code forEach(buf::writeFluidStack)}, then {@code buf.readFluidStack()}) needs both to use one wire
 * form; before, the reader found an NBT tag id in codec bytes and the client could not decode the recipe list.
 */
class FluidStackWire1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // NeoForge marks the fluid registry synced while it starts; a bare bootstrap does not, and the stream codec refuses unsynced ids
        var sync = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("sync");
        sync.setAccessible(true);
        sync.set(net.minecraft.core.registries.BuiltInRegistries.FLUID, true);
    }

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY),
                ConnectionType.NEOFORGE);
    }

    @Test
    void writtenThroughTheExtensionReadThroughTheBufferClass() {
        var buf = buffer();
        Round4Compat.writeFluidStack((net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension) buf, new FluidStack(Fluids.WATER, 250));
        Round4Compat.writeFluidStack((net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension) buf, FluidStack.EMPTY);
        buf.writeVarInt(42);
        FluidStack water = ApiCompat.readFluidStack(buf);
        assertEquals(Fluids.WATER, water.getFluid());
        assertEquals(250, water.getAmount());
        assertTrue(ApiCompat.readFluidStack(buf).isEmpty());
        assertEquals(42, buf.readVarInt(), "the reader consumed exactly what the writer wrote");
    }

    @Test
    void writtenThroughTheBufferClassReadThroughTheExtension() {
        var buf = buffer();
        ApiCompat.writeFluidStack(buf, new FluidStack(Fluids.LAVA, 1000));
        buf.writeVarInt(7);
        FluidStack lava = Round4Compat.readFluidStack((net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension) buf);
        assertEquals(Fluids.LAVA, lava.getFluid());
        assertEquals(1000, lava.getAmount());
        assertEquals(7, buf.readVarInt());
    }
}
