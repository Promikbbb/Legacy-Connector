package legacyconnector.v1_20_1.net.minecraftforge.client.event;

import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Forge 1.20.1's overlay registration event (mod bus); posted to each legacy mod from NeoForge's {@code RegisterGuiLayersEvent}, which it forwards to. */
public class RegisterGuiOverlaysEvent extends Event implements IModBusEvent {
    private final RegisterGuiLayersEvent delegate;
    private final String namespace;

    public RegisterGuiOverlaysEvent(RegisterGuiLayersEvent delegate, String namespace) {
        this.delegate = delegate;
        this.namespace = namespace;
    }

    private ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(namespace != null ? namespace : ModLoadingContext.get().getActiveNamespace(), name);
    }

    private static final java.util.Set<ResourceLocation> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Forge 1.20.1's ForgeGui rendered each overlay in a try/catch ("Error rendering overlay"): one that throws loses that frame, the game goes on. */
    static LayeredDraw.Layer layer(ResourceLocation id, IGuiOverlay overlay) {
        return (graphics, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            try {
                overlay.render(ForgeGui.mcc$instance(), graphics, delta.getGameTimeDeltaPartialTick(false), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            } catch (Exception e) {
                if (FAILED.add(id)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Overlay").error("Error rendering overlay '{}' (logged once; Forge 1.20.1 skipped a failing overlay the same way)", id, e);
                org.kylepitcock.legacyconnector.core.problems.LegacyProblems.record(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR, id.getNamespace(), "overlay " + id, e.toString());
            }
        };
    }

    public void registerBelowAll(String name, IGuiOverlay overlay) {
        delegate.registerBelowAll(id(name), layer(id(name), overlay));
    }

    public void registerBelow(ResourceLocation other, String name, IGuiOverlay overlay) {
        delegate.registerBelow(other, id(name), layer(id(name), overlay));
    }

    public void registerAbove(ResourceLocation other, String name, IGuiOverlay overlay) {
        delegate.registerAbove(other, id(name), layer(id(name), overlay));
    }

    public void registerAboveAll(String name, IGuiOverlay overlay) {
        delegate.registerAboveAll(id(name), layer(id(name), overlay));
    }
}
