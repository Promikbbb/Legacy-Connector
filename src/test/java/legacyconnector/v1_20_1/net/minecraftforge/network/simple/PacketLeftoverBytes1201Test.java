package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1 dropped bytes a legacy decoder left unread; 1.21.1 rejects such a packet, so the decoder reads a view and the packet counts as read. */
class PacketLeftoverBytes1201Test {
    @Test
    void aDecoderThatLeavesBytesStillLeavesThePacketFullyRead() {
        FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
        packet.writeByte(7);
        packet.writeInt(42);
        packet.writeLong(99L);
        packet.readByte();   // the channel's message index

        FriendlyByteBuf view = PacketBufferLifetime.payloadView(packet);
        assertFalse(packet.isReadable(), "the game's packet decoder sees no bytes left over");
        assertEquals(42, view.readInt(), "the mod's decoder reads its message from the view");
        assertEquals(8, view.readableBytes(), "what it leaves unread stays in the view");

        boolean held = PacketBufferLifetime.hold(view);
        assertEquals(2, packet.refCnt(), "holding the view keeps the packet's memory alive until the handler is done");
        PacketBufferLifetime.release(view, held);
        assertEquals(1, packet.refCnt());
    }
}
