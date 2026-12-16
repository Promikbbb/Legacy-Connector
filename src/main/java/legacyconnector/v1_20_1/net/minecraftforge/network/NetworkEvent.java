package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Forge 1.20.1's packet event; only its {@link Context} is used by mods (it is what a message consumer receives). */
public class NetworkEvent extends Event {
    private final Context context;
    private final net.minecraft.network.FriendlyByteBuf payload;

    public NetworkEvent(Context context) {
        this(null, context);
    }

    public NetworkEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
        this.context = context;
        this.payload = payload;
    }

    public net.minecraft.network.FriendlyByteBuf getPayload() {
        return payload;
    }

    public Supplier<Context> getSource() {
        return () -> context;
    }

    /** Forge's event for a custom payload SENT BY THE CLIENT (it reaches the server; Forge names these events after the sender): posted to the listeners of an {@code EventNetworkChannel} with the raw bytes. */
    public static class ClientCustomPayloadEvent extends NetworkEvent {
        public ClientCustomPayloadEvent(Context context) {
            super(context);
        }

        public ClientCustomPayloadEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /** A custom payload sent by the server (it reaches the client; see {@link ClientCustomPayloadEvent}). */
    public static class ServerCustomPayloadEvent extends NetworkEvent {
        public ServerCustomPayloadEvent(Context context) {
            super(context);
        }

        public ServerCustomPayloadEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /**
     * Forge's login-phase form of {@link ServerCustomPayloadEvent}. 1.21.1 has no custom payloads in the login phase (the configuration phase took that
     * role), so it is never posted; it exists because handlers test {@code event instanceof ServerCustomPayloadLoginEvent} on every payload.
     */
    public static class ServerCustomPayloadLoginEvent extends ServerCustomPayloadEvent {
        public ServerCustomPayloadLoginEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /** The login-phase form of {@link ClientCustomPayloadEvent}; never posted (see {@link ServerCustomPayloadLoginEvent}). */
    public static class ClientCustomPayloadLoginEvent extends ClientCustomPayloadEvent {
        public ClientCustomPayloadLoginEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    public static class GatherLoginPayloadsEvent extends NetworkEvent {
        public GatherLoginPayloadsEvent(Context context) {
            super(context);
        }
    }

    public static class LoginPayloadEvent extends NetworkEvent {
        public LoginPayloadEvent(Context context) {
            super(context);
        }
    }

    /** What a message handler gets: the direction, the sending player, the main-thread queue. Backed by NeoForge's payload context. */
    public static class Context {
        private final IPayloadContext delegate;
        private final NetworkDirection direction;
        private boolean handled;

        public Context(IPayloadContext delegate) {
            this.delegate = delegate;
            // the configuration phase carries what Forge sent while logging in (login messages of a SimpleChannel)
            boolean login = delegate.protocol() == net.minecraft.network.ConnectionProtocol.CONFIGURATION;
            this.direction = delegate.flow().isServerbound() ? (login ? NetworkDirection.LOGIN_TO_SERVER : NetworkDirection.PLAY_TO_SERVER)
                    : (login ? NetworkDirection.LOGIN_TO_CLIENT : NetworkDirection.PLAY_TO_CLIENT);
        }

        public NetworkDirection getDirection() {
            return direction;
        }

        /** The player who sent a serverbound message; null for clientbound ones. */
        public ServerPlayer getSender() {
            if (!delegate.flow().isServerbound()) return null;
            try {
                return delegate.player() instanceof ServerPlayer p ? p : null;
            } catch (UnsupportedOperationException e) {
                return null; // configuration phase: the player does not exist yet (Forge's login phase had none either)
            }
        }

        public CompletableFuture<Void> enqueueWork(Runnable runnable) {
            if (!legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel.netTraceOn()) return delegate.enqueueWork(runnable);
            String queuedOn = Thread.currentThread().getName();
            return delegate.enqueueWork(() -> {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/NetTrace").info("work queued on {} runs on {}: {}", queuedOn, Thread.currentThread().getName(),
                        runnable.getClass().getName());
                runnable.run();
            });
        }

        public <T> CompletableFuture<T> enqueueWork(Supplier<T> supplier) {
            return delegate.enqueueWork(supplier);
        }

        public void setPacketHandled(boolean handled) {
            this.handled = handled;
        }

        public boolean getPacketHandled() {
            return handled;
        }

        public net.minecraft.network.Connection getNetworkManager() {
            return delegate.connection();
        }

        /** The NeoForge context (not part of Forge's API). */
        public IPayloadContext mcc$delegate() {
            return delegate;
        }
    }
}
