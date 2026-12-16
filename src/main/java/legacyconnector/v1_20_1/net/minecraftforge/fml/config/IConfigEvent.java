package legacyconnector.v1_20_1.net.minecraftforge.fml.config;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

/**
 * Forge 1.20.1's config event interface ({@code IConfigEvent.loading(config)}, then {@code container.dispatchConfigEvent(event)}): a mod that loads a config by
 * hand fires its loading event itself (a "preload" config read in the mod constructor, before FML loads common configs). NeoForge 1.21.1 has only the
 * {@link ModConfigEvent} classes, so the factories wrap one of those; {@code dispatchConfigEvent} hands it to the container.
 * <p>
 * The factories take {@code Object}: the config may be a mod's own {@code ModConfig} subclass, which the loader moves to {@link LegacyModConfig}
 * ({@code ModConfigSubclass1201} rewrites the call descriptors). A config that FML does not track gets a detached FML config with the same spec, file name and
 * container ({@link LegacyModConfig#modConfigOf}), so listeners read the right spec and file name.
 */
public interface IConfigEvent {
    ModConfig getConfig();

    /** The NeoForge event this stands for (Forge's {@code self()} cast the event to itself). */
    @SuppressWarnings("unchecked")
    default <T extends Event> T self() {
        return (T) event();
    }

    /** The NeoForge event that is posted. */
    ModConfigEvent event();

    static IConfigEvent loading(Object config) {
        return new Of(new ModConfigEvent.Loading(LegacyModConfig.modConfigOf(config)));
    }

    static IConfigEvent reloading(Object config) {
        return new Of(new ModConfigEvent.Reloading(LegacyModConfig.modConfigOf(config)));
    }

    static IConfigEvent unloading(Object config) {
        return new Of(new ModConfigEvent.Unloading(LegacyModConfig.modConfigOf(config)));
    }

    /**
     * Forge's table of the three factories ({@code Bindings.getConfigConfiguration().get().reloading().apply(config)}: a mod that reloads a config by hand
     * fires the event the way FML would).
     */
    record ConfigConfig(java.util.function.Function<Object, IConfigEvent> loading, java.util.function.Function<Object, IConfigEvent> reloading,
            java.util.function.Function<Object, IConfigEvent> unloading) {
        public static final ConfigConfig FACTORIES = new ConfigConfig(IConfigEvent::loading, IConfigEvent::reloading, IConfigEvent::unloading);
    }

    /** The event of a factory. */
    record Of(ModConfigEvent event) implements IConfigEvent {
        @Override
        public ModConfig getConfig() {
            return event.getConfig();
        }
    }
}
