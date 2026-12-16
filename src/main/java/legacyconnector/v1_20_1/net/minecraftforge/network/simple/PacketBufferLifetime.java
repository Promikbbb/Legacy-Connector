package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import io.netty.buffer.ByteBuf;

/**
 * Forge 1.20.1 kept a packet's buffer alive until its handler had run, so a decoder or handler could keep the buffer and {@code retain()} it. NeoForge
 * releases the buffer when the decode returns: the channel retains it once more and releases that reference after the handler. A buffer that is already
 * released cannot be held (nothing can be read from it either).
 */
final class PacketBufferLifetime {
    private PacketBufferLifetime() {}

    /** @return true when a reference was taken (to be given back with {@link #release}) */
    static boolean hold(ByteBuf buf) {
        if (buf == null || buf.refCnt() <= 0) return false;
        try {
            buf.retain();
            return true;
        } catch (io.netty.util.IllegalReferenceCountException e) {
            return false;
        }
    }

    static void release(ByteBuf buf, boolean held) {
        if (held && buf != null && buf.refCnt() > 0) buf.release();
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Network");
    private static final java.util.Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The rest of a legacy packet as its own buffer for the mod's decoder; the packet's buffer counts as fully read. Forge 1.20.1 handed the decoder the
     * payload's own buffer, so bytes the decoder left unread were dropped with it; 1.21.1 rejects a packet with bytes left over and disconnects ("was
     * larger than I expected, found N bytes extra", ATM9 pack run). The view shares the packet's memory: {@link #hold} on it keeps that alive.
     */
    static net.minecraft.network.FriendlyByteBuf payloadView(net.minecraft.network.FriendlyByteBuf buf) {
        ByteBuf rest = buf.readSlice(buf.readableBytes());
        if (buf instanceof net.minecraft.network.RegistryFriendlyByteBuf r) return new net.minecraft.network.RegistryFriendlyByteBuf(rest, r.registryAccess());
        return new net.minecraft.network.FriendlyByteBuf(rest);
    }

    /** Logs once per message kind that its decoder left bytes unread (dropped, as Forge did). */
    static void reportLeftover(net.minecraft.network.FriendlyByteBuf view, String channel, Object message) {
        int left = view.readableBytes();
        if (left <= 0) return;
        String kind = channel + " " + (message == null ? "null" : message.getClass().getName());
        if (REPORTED.add(kind)) LOG.info("Legacy packet {} left {} byte(s) unread; dropped, as Forge 1.20.1 did (logged once)", kind, left);
    }
}
