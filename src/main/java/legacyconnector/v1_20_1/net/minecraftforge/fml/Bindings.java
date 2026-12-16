package legacyconnector.v1_20_1.net.minecraftforge.fml;

import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 1.20.1's {@code Bindings}, the FML hook that hands out the game event bus. Some mods take the bus from here instead of from
 * {@code MinecraftForge.EVENT_BUS}; NeoForge 1.21.1 has no such class, so its one public use maps to {@link NeoForge#EVENT_BUS}.
 */
public final class Bindings {
    private Bindings() {}

    public static Supplier<IEventBus> getForgeBus() {
        return () -> NeoForge.EVENT_BUS;
    }

    /** The config event factories (Forge: FML's own, handed over at startup). */
    public static Supplier<legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.ConfigConfig> getConfigConfiguration() {
        return () -> legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.ConfigConfig.FACTORIES;
    }
}
