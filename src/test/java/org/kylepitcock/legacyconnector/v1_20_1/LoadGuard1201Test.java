package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.Round6Compat;
import org.junit.jupiter.api.Test;

class LoadGuard1201Test {
    public static final class ListenerEvent extends Event {}

    /** A registry freezing with objects of a translated mod's failed registration drops those (put on the mod) and keeps everyone else's for vanilla. */
    @Test
    void unregisteredObjectsOfATranslatedModAreLeftOutAndTheRestKeepVanillasFailure() {
        Object ofMod = new StringBuilder("translated");
        Object ofNative = new java.util.ArrayList<>();
        java.util.Set<Object> drop = LoadGuard1201.containUnregistered("minecraft:block", java.util.List.of(ofMod, ofNative),
                o -> o == ofMod ? "somemod" : null);
        org.junit.jupiter.api.Assertions.assertEquals(1, drop.size());
        org.junit.jupiter.api.Assertions.assertTrue(drop.contains(ofMod));
        org.junit.jupiter.api.Assertions.assertTrue(LoadGuard1201.failed().get("somemod").contains("built and never registered"));
    }

    @Test
    void nonEventTypeFallsBackToInferredListenerRegistration() {
        var bus = BusBuilder.builder().build();
        var seen = new ArrayList<ListenerEvent>();
        Consumer<ListenerEvent> listener = new Consumer<ListenerEvent>() {
            @Override
            public void accept(ListenerEvent event) {
                seen.add(event);
            }
        };
        ForgeApi1201.addListenerSafeTyped(bus, listener, String.class);

        var event = new ListenerEvent();
        bus.post(event);
        assertEquals(List.of(event), seen);
    }

    @Test
    void legacyEquipmentIterationCanIndexAnOriginalSixSlotCache() {
        EquipmentSlot[] slots = Round6Compat.legacyEquipmentSlots();
        assertEquals(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
                EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD), List.of(slots));
        boolean[] visited = new boolean[6];
        for (EquipmentSlot slot : slots) visited[slot.ordinal()] = true;
        for (boolean visit : visited) assertTrue(visit);
        slots[0] = EquipmentSlot.BODY;
        assertSame(EquipmentSlot.MAINHAND, Round6Compat.legacyEquipmentSlots()[0]);
        assertTrue(List.of(EquipmentSlot.values()).contains(EquipmentSlot.BODY));
    }

    @Test
    void legacyEquipmentListenerDoesNotReceiveModernSlotsEvenWithContainmentDisabled() {
        for (boolean containment : List.of(false, true)) {
            var seen = new ArrayList<EquipmentSlot>();
            Consumer<LivingEquipmentChangeEvent> original = event -> seen.add(event.getSlot());
            var legacy = LoadGuard1201.legacyListener("test", original, containment);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                legacy.accept(new LivingEquipmentChangeEvent(null, slot, null, null));
            }
            assertEquals(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
                    EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD), seen);
            assertSame(original, LoadGuard1201.guard(null, original));
        }
    }

    @Test
    void registerDispatchVisitsEveryNeoForgeEventPriorityInNativeOrder() {
        List<EventPriority> seen = new ArrayList<>();
        LoadGuard1201.postAtEachPriority(seen::add);
        assertEquals(List.of(EventPriority.values()), seen);
    }

    /**
     * A game-bus handler of a translated mod's subscriber: after loading, a failure in a world's data setup (a loot table handler) is contained and
     * counted on the mod; any other game event's failure is counted and thrown again. While loading, every failure is contained.
     */
    @Test
    void gameBusFailuresAreContainedInDataSetupAndRethrownElsewhere() {
        Consumer<Event> throwing = event -> { throw new IllegalStateException("handler broke"); };
        var loot = new net.neoforged.neoforge.event.LootTableLoadEvent(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "chests/x"), null);

        LoadGuard1201.gameListener("gamemod", throwing, true, () -> true).accept(loot);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.gameListener("gamemod", throwing, true, () -> true).accept(new ListenerEvent()));
        LoadGuard1201.gameListener("gamemod", throwing, true, () -> false).accept(new ListenerEvent());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.gameListener("gamemod", throwing, false, () -> true).accept(loot), "containment off: as the bus would have");
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.RegisterCommandsEvent.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.level.LevelEvent.Load.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.event.level.LevelEvent.Unload.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class));
        assertTrue(LoadGuard1201.containedGameEvent(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class));
        assertTrue(!LoadGuard1201.containedGameEvent(ListenerEvent.class));
        assertTrue(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.count("gamemod", org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR) >= 2, "counted on the mod (once per event)");
    }

    public static final class AdditiveModEvent extends Event implements net.neoforged.fml.event.IModBusEvent {}
    public static final class OtherModEvent extends Event implements net.neoforged.fml.event.IModBusEvent {}

    @Test
    void additiveModBusFailuresAfterLoadingAreContainedAndOthersRethrown() {
        Consumer<Event> throwing = event -> { throw new IllegalStateException("handler broke"); };
        java.util.function.Predicate<Class<?>> additive = c -> c == AdditiveModEvent.class;

        LoadGuard1201.legacyListener("additivemod", throwing, true, () -> true, additive).accept(new AdditiveModEvent());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.legacyListener("additivemod", throwing, true, () -> true, additive).accept(new OtherModEvent()), "not additive: rethrown");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> LoadGuard1201.legacyListener("additivemod", throwing, false, () -> true, additive).accept(new AdditiveModEvent()), "containment off");
        assertTrue(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.count("additivemod", org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR) >= 1);

        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.event.AddPackFindersEvent.class));
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block.class), "subclasses count");
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class));
        assertTrue(LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class));
        assertTrue(!LoadGuard1201.additiveModEvent(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult.class), "edits shared models: rethrown");
        assertTrue(!LoadGuard1201.additiveModEvent(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class));
        for (String name : LoadGuard1201.ADDITIVE_MOD_EVENTS) {
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> Class.forName(name, false, LoadGuard1201Test.class.getClassLoader()), name);
        }
    }

    /** Forge 1.20.1 caught each overlay's failure (Pre handler included): the overlay is skipped for the frame, the client does not crash. */
    @Test
    void aFailingOverlayPreHandlerSkipsTheOverlayAsForgeDid() {
        Consumer<Event> throwing = event -> { throw new java.util.NoSuchElementException("No value present"); };
        var pre = new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre(null, null, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "hud"), null);
        LoadGuard1201.gameListener("hudmod", throwing, true, () -> true).accept(pre);
        assertTrue(pre.isCanceled(), "the overlay is not drawn this frame");
        var post = new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post(null, null, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("m", "hud"), null);
        LoadGuard1201.gameListener("hudmod", throwing, true, () -> true).accept(post);
    }
}
