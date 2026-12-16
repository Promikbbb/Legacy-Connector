package org.kylepitcock.legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.compat.PalladiumFlightDebugCompat;
import legacyconnector.v1_20_1.net.minecraftforge.client.ConfigScreenHandler$ConfigScreenFactory;
import legacyconnector.v1_20_1.net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import legacyconnector.v1_20_1.net.minecraftforge.client.event.RenderGuiOverlayEvent;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import legacyconnector.v1_20_1.net.minecraftforge.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client-only part of {@link Forge1201Runtime} (kept apart so the server never loads client classes). */
final class Forge1201Client {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");

    private Forge1201Client() {
    }

    static void init(IEventBus modBus) {
        boolean flightDiagnosticsEnabled = PalladiumFlightDebugCompat.isEnabled();
        if (flightDiagnosticsEnabled) {
            // This observer is owned by Legacy Connector, not by PalladiumCore's translated nested jar.
            // It proves whether the NeoForge client event bus itself receives the relevant key input.
            NeoForge.EVENT_BUS.addListener(Forge1201Client::onKeyInput);
        }
        PalladiumFlightDebugCompat.logClientBootstrap(flightDiagnosticsEnabled);

        NeoForge.EVENT_BUS.addListener(Forge1201Client::onClientTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Client::onClientTickPost);
        modBus.addListener(Forge1201Client::onRegisterLayers);
        modBus.addListener(Forge1201Client::onClientSetup);
        // Forge 1.20.1 model loader names in models made at runtime (forge:empty, forge:fluid_container...)
        modBus.addListener(ForgeModelLoaders1201::register);
        // Forge 1.18.2 client events and registries (forward stage B): key bindings, tooltip factories, model registry, stitch, level-last
        org.kylepitcock.legacyconnector.v1_18_2.client.Client1182.install(modBus, Forge1201Runtime.modIds());
        // Forge 1.16.5 item renderers given with the item properties (forward stage A1)
        org.kylepitcock.legacyconnector.v1_16_5.migrate.Client1165.install(modBus);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Client::onLayerPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Forge1201Client::onLayerPost);
    }

    private static void onKeyInput(InputEvent.Key event) {
        PalladiumFlightDebugCompat.logKeyEvent("LegacyConnector NeoForge.EVENT_BUS", event);
    }

    private static void onClientTickPre(ClientTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.START));
    }

    private static void onClientTickPost(ClientTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
    }

    /** Forge's overlay registration event goes to the mods that listen to it, on their own mod buses. */
    private static void onRegisterLayers(RegisterGuiLayersEvent event) {
        for (String id : Forge1201Runtime.modIds()) {
            ModList.get().getModContainerById(id).ifPresent(c -> {
                try {
                    c.getEventBus().post(new RegisterGuiOverlaysEvent(event, id));
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed in its overlay registration: {}", id, ex.toString());
                }
            });
        }
    }

    /** {@code ConfigScreenFactory} extension points become NeoForge's {@code IConfigScreenFactory}. */
    private static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        for (String id : Forge1201Runtime.modIds()) {
            ModList.get().getModContainerById(id).ifPresent(c -> c.getCustomExtension(ConfigScreenHandler$ConfigScreenFactory.class).ifPresent(f ->
                    c.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> f.screenFunction().apply(Minecraft.getInstance(), parent))));
        }
    }

    private static void onLayerPre(RenderGuiLayerEvent.Pre e) {
        VanillaGuiOverlay overlay = VanillaGuiOverlay.byLayer(e.getName());
        if (overlay == null) return;
        var window = Minecraft.getInstance().getWindow();
        var old = new RenderGuiOverlayEvent.Pre(window, e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false), overlay.type());
        if (NeoForge.EVENT_BUS.post(old).isCanceled()) e.setCanceled(true);
        restoreBlendFunc();
    }

    private static void onLayerPost(RenderGuiLayerEvent.Post e) {
        VanillaGuiOverlay overlay = VanillaGuiOverlay.byLayer(e.getName());
        if (overlay == null) return;
        NeoForge.EVENT_BUS.post(new RenderGuiOverlayEvent.Post(Minecraft.getInstance().getWindow(), e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false), overlay.type()));
        restoreBlendFunc();
    }

    /** Forge 1.20.1 drew each overlay from the default blend function, so legacy overlay handlers (often ones that cancel a layer and draw their own)
     *  leave whatever function they set. NeoForge 1.21.1 layers inherit it instead, and the next layer (the hotbar after a custom crosshair) draws
     *  with it: put the default back after the legacy handlers ran, as vanilla's own layers do. */
    private static void restoreBlendFunc() {
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    }
}
