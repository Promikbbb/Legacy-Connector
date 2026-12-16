package org.kylepitcock.legacyconnector.core;

import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.commands.Commands;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The development-only command check that {@code CommandsValidateDeferMixin} moved past mod loading: runs {@code Commands.validate()} once when the
 * first server starts (every registry is filled by then) and logs what it finds instead of stopping the game, since a production game never runs it.
 * The command tree is built over that server's registries, as the real one is: vanilla's check builds it over the vanilla registries only, so a
 * mod's command argument over its own data-pack registry ({@code ResourceArgument.resource(context, key)}) threw "Registry ... not found" there,
 * which no game ever hits. The check itself (every argument type registered) is vanilla's.
 */
public final class DeferredCommandsValidation {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final AtomicBoolean PENDING = new AtomicBoolean();

    private DeferredCommandsValidation() {
    }

    public static void defer() {
        if (!PENDING.compareAndSet(false, true)) return;
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> run(event.getServer()));
    }

    static void run(net.minecraft.server.MinecraftServer server) {
        if (!PENDING.compareAndSet(true, false)) return;
        try {
            if (server == null) {
                Commands.validate();
            } else {
                validate(server.registryAccess());
            }
            LOG.info("Command validation (development check, deferred past mod loading): ok");
        } catch (RuntimeException e) {
            LOG.error("Command validation (development check, deferred past mod loading; a production game does not run it) failed: {}", e.getMessage());
        }
    }

    /** {@code Commands.validate()} over {@code registries} instead of the vanilla ones (without its ambiguity log). */
    static void validate(net.minecraft.core.HolderLookup.Provider registries) {
        Commands commands = new Commands(Commands.CommandSelection.ALL, Commands.createValidationContext(registries));
        java.util.Set<com.mojang.brigadier.arguments.ArgumentType<?>> unknown = new java.util.HashSet<>();
        for (com.mojang.brigadier.arguments.ArgumentType<?> type
                : net.minecraft.commands.synchronization.ArgumentUtils.findUsedArgumentTypes(commands.getDispatcher().getRoot())) {
            if (!net.minecraft.commands.synchronization.ArgumentTypeInfos.isClassRecognized(type.getClass())) unknown.add(type);
        }
        if (!unknown.isEmpty()) {
            LOG.warn("Missing type registration for following arguments:\n {}", unknown.stream().map(Object::toString).collect(java.util.stream.Collectors.joining(",\n")));
            throw new IllegalStateException("Unregistered argument types");
        }
    }
}
