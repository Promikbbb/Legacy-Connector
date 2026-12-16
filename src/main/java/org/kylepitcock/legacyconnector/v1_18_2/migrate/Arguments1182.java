package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Minecraft 1.18.2's {@code ArgumentTypes.register(name, Class, ArgumentSerializer)}: a mod's command argument type. 1.19 moved them to the
 * {@code command_argument_type} registry with an {@code ArgumentTypeInfo} each; the call is queued and registered during NeoForge's
 * {@code RegisterEvent} through {@link Info}, which answers with the mod's own serializer. A call after that event is reported and left out.
 */
public final class Arguments1182 {
    private record Pending(ResourceLocation name, Class<?> type, ArgumentSerializer1182<?> serializer) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<ResourceLocation, ArgumentSerializer1182<?>> LATE_BY_ID = new ConcurrentHashMap<>();
    private static final Map<Class<?>, ResourceLocation> LATE_ID_BY_CLASS = new ConcurrentHashMap<>();
    private static final LateInfo LATE_INFO = new LateInfo();
    private static boolean registered;

    private Arguments1182() {}

    public static void install(IEventBus layerBus) {
        layerBus.addListener(Arguments1182::onRegister);
    }

    /** {@code ArgumentTypes.register(String, Class, ArgumentSerializer)}; 1.18.2 read the name as a resource location ("minecraft:" without a namespace). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void register(String name, Class<?> type, ArgumentSerializer1182<?> serializer) {
        ResourceLocation id = ResourceLocation.parse(name);
        // a side-by-side copy's argument types (registered later under the layer): the native build registers its own
        if (org.kylepitcock.legacyconnector.v1_20_1.SideBySideRegistry1201.leaveOut(id)) return;
        if (registered) {
            // 1.16.5-1.18.2 mods commonly call ArgumentTypes.register() during FMLCommonSetupEvent (after RegisterEvent froze registries).
            // Route them through the pre-registered dispatcher ArgumentTypeInfo so ClientboundCommandsPacket serializes them cleanly.
            LATE_BY_ID.put(id, serializer);
            LATE_ID_BY_CLASS.put(type, id);
            ArgumentTypeInfos.registerByClass((Class) type, LATE_INFO);
            return;
        }
        PENDING.add(new Pending(id, type, serializer));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static synchronized void onRegister(RegisterEvent e) {
        if (!e.getRegistryKey().equals(Registries.COMMAND_ARGUMENT_TYPE)) return;
        registered = true;
        e.register(Registries.COMMAND_ARGUMENT_TYPE,
                ResourceLocation.fromNamespaceAndPath("legacyconnector", "late_argument_1182"),
                () -> LATE_INFO);
        for (Pending p : PENDING) {
            Info info = new Info(p.serializer());
            e.register(Registries.COMMAND_ARGUMENT_TYPE, p.name(), () -> info);
            ArgumentTypeInfos.registerByClass((Class) p.type(), info);
        }
        PENDING.clear();
    }

    /** An {@code ArgumentTypeInfo} that keeps the argument itself as its template and lets the 1.18.2 serializer write and read it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final class Info implements ArgumentTypeInfo<ArgumentType<?>, Info.Template> {
        private final ArgumentSerializer1182 serializer;

        Info(ArgumentSerializer1182<?> serializer) {
            this.serializer = serializer;
        }

        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
            serializer.serializeToNetwork(template.argument, buf);
        }

        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            return new Template((ArgumentType<?>) serializer.deserializeFromNetwork(buf));
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
            serializer.serializeToJson(template.argument, json);
        }

        @Override
        public Template unpack(ArgumentType<?> argument) {
            return new Template(argument);
        }

        public final class Template implements ArgumentTypeInfo.Template<ArgumentType<?>> {
            final ArgumentType<?> argument;

            Template(ArgumentType<?> argument) {
                this.argument = argument;
            }

            @Override
            public ArgumentType<?> instantiate(CommandBuildContext context) {
                return argument;
            }

            @Override
            public ArgumentTypeInfo<ArgumentType<?>, ?> type() {
                return Info.this;
            }
        }
    }

    /**
     * Dispatcher {@code ArgumentTypeInfo} pre-registered during {@link RegisterEvent} for 1.16.5–1.18.2 argument types registered later
     * (typically in {@code FMLCommonSetupEvent}). Prefixes the network payload with the argument's {@link ResourceLocation} id and delegates
     * to the mod's own {@link ArgumentSerializer1182}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final class LateInfo implements ArgumentTypeInfo<ArgumentType<?>, LateInfo.Template> {
        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
            buf.writeResourceLocation(template.id);
            template.serializer.serializeToNetwork(template.argument, buf);
        }

        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            ResourceLocation id = buf.readResourceLocation();
            ArgumentSerializer1182 serializer = LATE_BY_ID.get(id);
            if (serializer == null) {
                throw new IllegalStateException("Unknown late 1.18.2 command argument type: " + id);
            }
            return new Template(id, serializer, (ArgumentType<?>) serializer.deserializeFromNetwork(buf));
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
            template.serializer.serializeToJson(template.argument, json);
        }

        @Override
        public Template unpack(ArgumentType<?> argument) {
            ResourceLocation id = LATE_ID_BY_CLASS.get(argument.getClass());
            if (id == null) {
                for (Class<?> c = argument.getClass().getSuperclass(); c != null && id == null; c = c.getSuperclass()) {
                    id = LATE_ID_BY_CLASS.get(c);
                }
            }
            ArgumentSerializer1182 serializer = id != null ? LATE_BY_ID.get(id) : null;
            if (id == null || serializer == null) {
                throw new IllegalStateException("Unregistered late 1.18.2 command argument type: " + argument.getClass().getName());
            }
            return new Template(id, serializer, argument);
        }

        public final class Template implements ArgumentTypeInfo.Template<ArgumentType<?>> {
            final ResourceLocation id;
            final ArgumentSerializer1182 serializer;
            final ArgumentType<?> argument;

            Template(ResourceLocation id, ArgumentSerializer1182 serializer, ArgumentType<?> argument) {
                this.id = id;
                this.serializer = serializer;
                this.argument = argument;
            }

            @Override
            public ArgumentType<?> instantiate(CommandBuildContext context) {
                return argument;
            }

            @Override
            public ArgumentTypeInfo<ArgumentType<?>, ?> type() {
                return LateInfo.this;
            }
        }
    }
}
