package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Helpers behind the rows the ATM 9 link audit asked for: the 1.20.1 behaviour of members 1.21.1 removed. */
class LinkAuditGaps1201Test {
    @Test
    void crossbowPitchesAreThe1201Volley() {
        float[] p = Members1201Compat.crossbowShotPitches(RandomSource.create(7));
        assertEquals(3, p.length);
        assertEquals(1.0F, p[0]);
        for (int i = 1; i < 3; i++) assertTrue(p[i] > 0.43F && p[i] < 1.2F, "pitch " + p[i]);
    }

    @Test
    void bufBytesAreTheWrittenOnes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(64));
        buf.writeByte(1).writeByte(2).writeByte(3);
        buf.readByte();
        assertArrayEquals(new byte[]{1, 2, 3}, Members1201Compat.bufBytesWithCorrectSize(buf));
    }

    @Test
    void attachEventKeepsItsListeners() {
        var event = new legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent<>(Object.class, new Object());
        Runnable r = () -> { };
        event.addListener(r);
        assertEquals(java.util.List.of(r), event.getListeners());
    }

    @Test
    void forgeModLoaderHasItsLog4jLogger() throws ReflectiveOperationException {
        var f = Class.forName("legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader").getDeclaredField("LOGGER");
        f.setAccessible(true);
        assertNotNull(f.get(null));
        assertTrue(f.get(null) instanceof org.apache.logging.log4j.core.Logger);
    }
}
