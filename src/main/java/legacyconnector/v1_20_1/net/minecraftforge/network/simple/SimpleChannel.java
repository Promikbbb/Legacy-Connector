package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.PacketDistributor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Forge 1.20.1's {@code SimpleChannel} over NeoForge 1.21.1's payload system. A channel is one payload type (the channel's name as its id); a message is
 * the message index plus whatever the mod's own encoder writes, so the mod's {@code encode}/{@code decode} methods work unchanged. The payload types are
 * registered when NeoForge fires {@link RegisterPayloadHandlersEvent} ({@link #registerAll}); messages may be added to a channel until then and after.
 */
public class SimpleChannel {
    private static final List<SimpleChannel> CHANNELS = new ArrayList<>();

    private final ResourceLocation name;
    private final String version;
    private final CustomPacketPayload.Type<Payload> type;
    private final Map<Integer, IndexedMessageCodec.MessageHandler<?>> byIndex = new ConcurrentHashMap<>();
    private final Map<Class<?>, IndexedMessageCodec.MessageHandler<?>> byClass = new ConcurrentHashMap<>();

    /** Forge's constructor from a network instance ({@code Optional.map(SimpleChannel::new)} after {@code NetworkRegistry.findTarget}). */
    public SimpleChannel(legacyconnector.v1_20_1.net.minecraftforge.network.NetworkInstance instance) {
        this(instance.getChannelName(), instance.networkProtocolVersion(), instance.clientAcceptedVersions(), instance.serverAcceptedVersions());
    }

    public SimpleChannel(ResourceLocation name, Supplier<String> version, Predicate<String> clientAccepts, Predicate<String> serverAccepts) {
        this.name = name;
        this.version = version.get();
        this.type = new CustomPacketPayload.Type<>(name);
        // NetworkDirection.buildPacket: bytes a mod encoded itself (with encodeMessage) become a payload of this channel
        legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.register(name, (data, index) -> {
            byte[] bytes = new byte[data.readableBytes()];
            data.getBytes(data.readerIndex(), bytes);
            return new Payload(index, bytes);
        });
        // new ClientboundCustomPayloadPacket(name, buffer): Forge's wire format, the message index first
        legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.registerWire(name,
                wire -> wire.length == 0 ? null : new Payload(wire[0] & 0xFF, java.util.Arrays.copyOfRange(wire, 1, wire.length)));
        synchronized (CHANNELS) {
            CHANNELS.add(this);
        }
    }

    /**
     * The channels of one name, in creation order. Forge kept one {@code NetworkInstance} per name and a second {@code SimpleChannel} built on it (a library
     * shaded into another mod, relocated, asking {@code NetworkRegistry.findTarget} first: GeckoLib 3 in Ars Nouveau) listened on the same channel with its
     * own message indices; every packet reached every such channel, and each decoded the indices it knew. NeoForge takes one payload type per name, so
     * the first channel registers it and a packet goes to all of them ({@link #handle}).
     */
    private List<SimpleChannel> siblings() {
        List<SimpleChannel> out = new ArrayList<>();
        synchronized (CHANNELS) {
            for (SimpleChannel c : CHANNELS) if (c.name.equals(name)) out.add(c);
        }
        return out;
    }

    /** The first channel created under this name, or null: {@code NetworkRegistry.findTarget}. */
    public static SimpleChannel existing(ResourceLocation name) {
        synchronized (CHANNELS) {
            for (SimpleChannel c : CHANNELS) if (c.name.equals(name)) return c;
        }
        return null;
    }

    /** The protocol version the channel was created with. */
    public String version() {
        return version;
    }

    public ResourceLocation getName() {
        return name;
    }

    // ---- login messages ---------------------------------------------------------------------------------------------------

    /**
     * A message type Forge 1.20.1 sent while the client logged in ({@code markAsLoginPacket} / {@code buildLoginPacketList}): the server built the messages
     * with the generator and the client's consumer (usually {@code HandshakeHandler.indexFirst}) answered them. NeoForge 1.21.1 has no login-phase custom
     * messages; the configuration phase is its counterpart, so {@link #registerLoginTasks} sends them there.
     */
    record LoginMessage(IndexedMessageCodec.MessageHandler<?> handler, Function<Boolean, ? extends List<?>> generator, BiConsumer<Object, Integer> indexSetter) {}

    private final List<LoginMessage> loginMessages = new java.util.concurrent.CopyOnWriteArrayList<>();

    @SuppressWarnings("unchecked")
    void addLoginMessage(IndexedMessageCodec.MessageHandler<?> handler, Function<Boolean, ? extends List<?>> generator, BiConsumer<?, Integer> indexSetter) {
        loginMessages.add(new LoginMessage(handler, generator, (BiConsumer<Object, Integer>) indexSetter));
    }

    /**
     * Called by the runtime on {@link net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent} (once per connecting client): one configuration
     * task per channel with login messages. The task sends every generated message (the index a mod reads with its {@code loginIndex} getter is set first) and
     * then finishes at once; the client's answers (Forge waited for them) arrive in the configuration or play phase and go to the mod's consumers as usual.
     */
    public static void registerLoginTasks(net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent event) {
        List<SimpleChannel> channels;
        synchronized (CHANNELS) {
            channels = new ArrayList<>(CHANNELS);
        }
        for (SimpleChannel c : channels) {
            if (!c.loginMessages.isEmpty()) event.register(c.new LoginTask(event.getListener()));
        }
    }

    /** The messages of one connection, in Forge's order: message types by registration, each type's generated list in order. */
    List<Payload> loginPayloads(boolean isLocal) {
        List<Payload> out = new ArrayList<>();
        int index = 0;
        for (LoginMessage m : loginMessages) {
            List<?> generated = m.generator().apply(isLocal);
            if (generated == null) continue;
            for (Object o : generated) {
                Object message = loginMessageOf(o);
                if (message == null) continue;
                if (m.indexSetter() != null) m.indexSetter().accept(message, index);
                index++;
                out.add(new Payload(m.handler(), message));
            }
        }
        return out;
    }

    /** An element of a login packet list: Forge's {@code Pair<String, MSG>} (Apache Commons; DataFixerUpper's in some builds) or the message itself. */
    static Object loginMessageOf(Object element) {
        if (element instanceof org.apache.commons.lang3.tuple.Pair<?, ?> p) return p.getRight();
        if (element instanceof com.mojang.datafixers.util.Pair<?, ?> p) return p.getSecond();
        return element;
    }

    private final class LoginTask implements net.neoforged.neoforge.network.configuration.ICustomConfigurationTask {
        private final net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener listener;
        private final net.minecraft.server.network.ConfigurationTask.Type taskType;

        LoginTask(net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener listener) {
            this.listener = listener;
            this.taskType = new net.minecraft.server.network.ConfigurationTask.Type(name.getNamespace() + ":" + name.getPath() + "/legacy_login");
        }

        @Override
        public void run(java.util.function.Consumer<CustomPacketPayload> sender) {
            try {
                // a client without this channel (another mod set) gets nothing, as Forge skipped channels the client did not have
                if (listener.hasChannel(type)) {
                    for (Payload p : loginPayloads(listener.getConnection().isMemoryConnection())) sender.accept(p);
                }
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Login messages of channel {} could not be sent: {}", name, e.toString());
            } finally {
                listener.finishCurrentTask(taskType);
            }
        }

        @Override
        public net.minecraft.server.network.ConfigurationTask.Type type() {
            return taskType;
        }
    }

    // ---- registration with NeoForge ---------------------------------------------------------------------------------------

    /** The payload of every message of the channel. */
    public final class Payload implements CustomPacketPayload, legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.WireBytes {
        final IndexedMessageCodec.MessageHandler<?> handler;
        final Object message;
        /** A message the mod encoded itself ({@code buildPacket}): index and bytes are written as they are. */
        final byte[] raw;
        final int rawIndex;

        /** The packet buffer kept alive for the handler, or null. */
        volatile io.netty.buffer.ByteBuf heldBuffer;

        Payload(IndexedMessageCodec.MessageHandler<?> handler, Object message) {
            this.handler = handler;
            this.message = message;
            this.raw = null;
            this.rawIndex = 0;
        }

        Payload(int index, byte[] raw) {
            this.handler = null;
            this.message = null;
            this.raw = raw;
            this.rawIndex = index;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return type;
        }

        /** The bytes Forge's packet held: the message index, then the encoded message. */
        @Override
        public byte[] wireBytes() {
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                if (raw != null) {
                    buf.writeByte(rawIndex);
                    buf.writeBytes(raw);
                } else {
                    buf.writeByte(handler.index);
                    handler.encode(message, buf);
                }
                byte[] out = new byte[buf.readableBytes()];
                buf.readBytes(out);
                return out;
            } finally {
                buf.release();
            }
        }
    }

    /** Called by the runtime on {@link RegisterPayloadHandlersEvent}: registers every channel created so far. */
    public static void registerAll(RegisterPayloadHandlersEvent event) {
        for (SimpleChannel c : toRegister()) c.register(event);
    }

    /**
     * The channels to register: the first of each name. Two copies of one library (a jar of its own and a copy shaded into another mod) each create
     * the library's channel; NeoForge refuses a payload type registered twice, and that refusal fails the whole network setup. The later copy's
     * channel is left out (its messages travel through the first one's type) and logged.
     */
    static List<SimpleChannel> toRegister() {
        List<SimpleChannel> channels;
        synchronized (CHANNELS) {
            channels = new ArrayList<>(CHANNELS);
        }
        List<SimpleChannel> out = new ArrayList<>();
        java.util.Set<ResourceLocation> names = new java.util.HashSet<>();
        for (SimpleChannel c : channels) {
            if (names.add(c.name)) out.add(c);
            else org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Network channel {} was created twice (two copies of one library?); only the first is registered", c.name);
        }
        return out;
    }

    private boolean registered;

    private void register(RegisterPayloadHandlersEvent event) {
        if (registered) return;
        registered = true;
        // a second channel of the same name (see siblings): the first one's payload type carries its messages too
        List<SimpleChannel> siblings = siblings();
        if (siblings.get(0) != this) {
            if (!loginMessages.isEmpty()) siblings.get(0).loginMessages.addAll(loginMessages);
            return;
        }
        StreamCodec<FriendlyByteBuf, Payload> codec = StreamCodec.of(this::encode, this::decode);
        // A channel with login messages (markAsLoginPacket / buildLoginPacketList; added by then: NeoForge fires this event after the setup events) is also
        // registered for the configuration phase, where those messages travel (registerLoginTasks), as Forge 1.20.1 sent them during login. Every other
        // channel stays play-only, so a join through a proxy or from a client without the mod sees no extra configuration-phase channel.
        var registrar = event.registrar(version).optional();
        if (loginMessages.isEmpty()) registrar.playBidirectional(type, codec, this::handle);
        else registrar.commonBidirectional(type, codec, this::handle);
    }

    private void encode(FriendlyByteBuf buf, Payload payload) {
        if (payload.raw != null) {
            buf.writeByte(payload.rawIndex);
            buf.writeBytes(payload.raw);
            return;
        }
        buf.writeByte(payload.handler.index);
        payload.handler.encode(payload.message, buf);
    }

    Payload decode(FriendlyByteBuf buf) {
        int index = buf.readByte() & 0xFF;
        // several channels share the name: the message stays bytes until each of them decodes it with its own index table (handle)
        if (siblings().size() > 1) {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new Payload(index, bytes);
        }
        IndexedMessageCodec.MessageHandler<?> h = byIndex.get(index);
        if (h == null) throw new IllegalStateException("Unknown message index " + index + " on channel " + name);
        // Forge decoded on the network thread with the buffer retained and released it after the handler: a decoder may keep the buffer and retain() it
        // later (SpectreLib's config sync does). NeoForge releases the buffer when this decode returns, so it is held until the handler is done.
        FriendlyByteBuf view = PacketBufferLifetime.payloadView(buf);
        boolean held = PacketBufferLifetime.hold(view);
        Payload payload;
        try {
            payload = new Payload(h, h.decode(view));
        } catch (RuntimeException | Error e) {
            PacketBufferLifetime.release(view, held);
            throw e;
        }
        PacketBufferLifetime.reportLeftover(view, String.valueOf(name), payload.message);
        logFlightTrace("decoded", payload.message, "inbound");
        payload.heldBuffer = held ? view : null;
        return payload;
    }

    private void handle(Payload payload, IPayloadContext ctx) {
        if (payload.handler == null && payload.raw != null) {
            handleShared(payload, ctx);
            return;
        }
        String direction = ctx.flow().isServerbound() ? "serverbound" : "clientbound";
        logFlightTrace("payload-received", payload.message, direction);
        try {
            payload.handler.handle(payload.message, new NetworkEvent.Context(ctx));
        } finally {
            PacketBufferLifetime.release(payload.heldBuffer, payload.heldBuffer != null);
        }
        logFlightTrace("message-consumer-dispatched", payload.message, direction);
    }

    /** A packet of a name several channels share: each channel that knows the index decodes its own copy and handles it, as Forge's listeners did. */
    private void handleShared(Payload payload, IPayloadContext ctx) {
        boolean known = false;
        for (SimpleChannel c : siblings()) {
            IndexedMessageCodec.MessageHandler<?> h = c.byIndex.get(payload.rawIndex);
            if (h == null) continue;
            known = true;
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(payload.raw));
            c.handle(c.new Payload(h, h.decode(buf)), ctx);
        }
        if (!known) throw new IllegalStateException("Unknown message index " + payload.rawIndex + " on channel " + name);
    }

    private void logFlightTrace(String stage, Object message, String direction) {
        legacyconnector.v1_20_1.compat.PalladiumFlightDebugCompat.traceNetwork(stage, name, message, direction);
        if (!NET_TRACE.isEmpty() && message != null && (NET_TRACE.contains("*") || NET_TRACE.contains(name.getNamespace()))) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/NetTrace").info("{} {} {} {} thread={}", stage, name, direction, message.getClass().getName(),
                    Thread.currentThread().getName());
        }
    }

    public static boolean netTraceOn() {
        return !NET_TRACE.isEmpty();
    }

    /** {@code -Dlegacyconnector.netTrace=ns1,ns2} (or {@code *}): logs each send, receipt and handling of these channels' messages with the thread. */
    static final java.util.Set<String> NET_TRACE = java.util.Set.of(java.util.Objects.requireNonNullElse(org.kylepitcock.legacyconnector.core.flags.Flags.NET_TRACE.get(), "").split(",")).stream()
            .filter(x -> !x.isBlank()).collect(java.util.stream.Collectors.toUnmodifiableSet());

    // ---- Forge's API --------------------------------------------------------------------------------------------------------

    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(int index, Class<MSG> messageType, BiConsumer<MSG, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, MSG> decoder, BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
        return registerMessage(index, messageType, encoder, decoder, consumer, Optional.empty());
    }

    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(int index, Class<MSG> messageType, BiConsumer<MSG, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, MSG> decoder, BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, Optional<NetworkDirection> direction) {
        logFlightTrace("message-registered-index-" + index, messageType, "registry");
        IndexedMessageCodec.MessageHandler<MSG> h = new IndexedMessageCodec.MessageHandler<>(index, messageType, encoder, decoder, consumer);
        byIndex.put(index, h);
        byClass.put(messageType, h);
        return h;
    }

    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id) {
        return new MessageBuilder<>(this, type, id);
    }

    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id, NetworkDirection direction) {
        return new MessageBuilder<>(this, type, id);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Payload wrap(Object msg) {
        IndexedMessageCodec.MessageHandler<?> h = byClass.get(msg.getClass());
        if (h == null) throw new IllegalArgumentException("Message " + msg.getClass().getName() + " is not registered on channel " + name);
        return new Payload(h, msg);
    }

    /** {@code channel.encodeMessage(msg, buffer)}: writes the message the way {@code send} would and returns its index (for {@code NetworkDirection.buildPacket}). */
    public <MSG> int encodeMessage(MSG message, FriendlyByteBuf buf) {
        IndexedMessageCodec.MessageHandler<?> h = byClass.get(message.getClass());
        if (h == null) throw new IllegalArgumentException("Message " + message.getClass().getName() + " is not registered on channel " + name);
        h.encode(message, buf);
        return h.index;
    }

    public void sendToServer(Object message) {
        logFlightTrace("sendToServer", message, "client-to-server");
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(wrap(message));
    }

    public void send(PacketDistributor.PacketTarget target, Object message) {
        logFlightTrace("send-target", message, target.getClass().getName());
        target.send(wrap(message));
    }

    /** {@code channel.sendTo(msg, connection, direction)}: straight to one connection. */
    public <MSG> void sendTo(MSG message, net.minecraft.network.Connection manager, NetworkDirection direction) {
        logFlightTrace("sendTo", message, direction.name());
        Payload payload = wrap(message);
        manager.send(direction == NetworkDirection.PLAY_TO_SERVER || direction == NetworkDirection.LOGIN_TO_SERVER
                ? new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload)
                : new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload));
    }

    public <MSG> void reply(MSG message, NetworkEvent.Context context) {
        logFlightTrace("reply", message, context.getDirection().name());
        context.mcc$delegate().reply(wrap(message));
    }

    public net.minecraft.network.protocol.Packet<?> toVanillaPacket(Object message, NetworkDirection direction) {
        return new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(wrap(message));
    }

    public boolean isRemotePresent(net.minecraft.network.Connection manager) {
        return true;
    }

    /** {@code channel.messageBuilder(Msg.class, id).encoder(..).decoder(..).consumerMainThread(..).add()}. */
    public static final class MessageBuilder<MSG> {
        private final SimpleChannel channel;
        private final Class<MSG> type;
        private final int id;
        private BiConsumer<MSG, FriendlyByteBuf> encoder;
        private Function<FriendlyByteBuf, MSG> decoder;
        private BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer;
        private Function<Boolean, ? extends List<?>> loginPackets;
        private BiConsumer<MSG, Integer> loginIndexSetter;

        MessageBuilder(SimpleChannel channel, Class<MSG> type, int id) {
            this.channel = channel;
            this.type = type;
            this.id = id;
        }

        public MessageBuilder<MSG> encoder(BiConsumer<MSG, FriendlyByteBuf> encoder) {
            this.encoder = encoder;
            return this;
        }

        public MessageBuilder<MSG> decoder(Function<FriendlyByteBuf, MSG> decoder) {
            this.decoder = decoder;
            return this;
        }

        public MessageBuilder<MSG> consumerNetworkThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            return this;
        }

        public MessageBuilder<MSG> consumerMainThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            return this;
        }

        /** Forge's boolean-returning handler form: the result says whether the packet was handled (it always is here). */
        @FunctionalInterface
        public interface ToBooleanBiFunction<A, B> {
            boolean applyAsBool(A a, B b);

            /** Retain the older facade entry point while Forge's lambda SAM remains applyAsBool. */
            default boolean apply(A a, B b) {
                return applyAsBool(a, b);
            }
        }

        public MessageBuilder<MSG> consumerNetworkThread(ToBooleanBiFunction<MSG, Supplier<NetworkEvent.Context>> handler) {
            this.consumer = (msg, ctx) -> {
                if (handler.applyAsBool(msg, ctx)) ctx.get().setPacketHandled(true);
            };
            return this;
        }

        /**
         * A login message whose list is one instance made with the type's no-argument constructor (Forge's default generator). A list the mod gives with
         * {@link #buildLoginPacketList} is kept. Sent in the configuration phase ({@link SimpleChannel#registerLoginTasks}).
         */
        public MessageBuilder<MSG> markAsLoginPacket() {
            if (loginPackets == null) {
                loginPackets = isLocal -> {
                    try {
                        java.lang.reflect.Constructor<MSG> c = type.getDeclaredConstructor();
                        c.setAccessible(true);
                        return List.of(c.newInstance());
                    } catch (ReflectiveOperationException e) {
                        throw new RuntimeException("Inaccessible no-arg constructor for message " + type.getName(), e);
                    }
                };
            }
            return this;
        }

        /** The setter is called with the message's position in the login sequence before it is sent (the getter is the mod's own business). */
        public MessageBuilder<MSG> loginIndex(Function<MSG, Integer> getter, BiConsumer<MSG, Integer> setter) {
            this.loginIndexSetter = setter;
            return this;
        }

        /** The login messages of one connection ({@code isLocal}: the integrated server's own client): Forge's {@code List<Pair<String, MSG>>}. */
        public MessageBuilder<MSG> buildLoginPacketList(Function<Boolean, List<org.apache.commons.lang3.tuple.Pair<String, MSG>>> generator) {
            this.loginPackets = generator;
            return this;
        }

        public MessageBuilder<MSG> noResponse() {
            return this;
        }

        public void add() {
            IndexedMessageCodec.MessageHandler<MSG> h = channel.registerMessage(id, type, encoder, decoder, consumer);
            if (loginPackets != null) channel.addLoginMessage(h, loginPackets, loginIndexSetter);
        }
    }
}
