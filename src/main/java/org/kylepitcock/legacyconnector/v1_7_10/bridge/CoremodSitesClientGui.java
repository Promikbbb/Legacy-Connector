package org.kylepitcock.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext;
import org.kylepitcock.legacyconnector.v1_7_10.gui.LegacyMenu;

/**
 * Client GUI, music and profiler places of 1.7.10's coremod sites (after {@link CoremodSitesClient}): whether clouds render, the creative
 * inventory's background draw, the stack drawn at the pointer of a container screen, the background music starting, and the profiler's section
 * start. Client classes only: initialised on the client, by the start report ({@link #touch}) or by the first mixin that asks. Every place is keyed
 * by the 1.7.10 method; no mod is known here.
 *
 * <p>Views offered: the shim's {@code GameSettings} with the fields the hooks read copied from the modern options first (and the fields a hook changed
 * written back), a {@code GuiContainerCreative} / {@code GuiContainer} stand-in of the modern container screen (corner, size, screen size, the
 * open container), the legacy tab of the selected modern tab, a snapshot {@code GuiTextField} of the search box, a music {@code PositionedSoundRecord}
 * bound to the modern music instance (so the hook's own {@code playSound} plays exactly the game's music) and a {@code MusicTicker} carrying the
 * music manager's delay.</p>
 */
public final class CoremodSitesClientGui {
    private CoremodSitesClientGui() {}

    private static final Class<?> SETTINGS = legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.class;
    private static final Class<?> GUI_CONTAINER = legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer.class;
    private static final Class<?> STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;

    /** GameSettings.shouldRenderClouds: the hook answers whether clouds render. Value: the options. */
    public static final Site CLOUDS = CoremodSites.site("clouds rendered", new Class<?>[] {SETTINGS},
            "net/minecraft/client/settings/GameSettings.func_74309_c()Z#const:4").returns(boolean.class);

    /**
     * GuiContainerCreative.drawGuiContainerBackgroundLayer: stands in for the background {@code drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize,
     * ySize)}. Values: the GUI, the six draw arguments, the selected tab, the search field, the tab page.
     */
    public static final Site CREATIVE_BACKGROUND = CoremodSites.site("creative inventory background",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative.class, int.class, int.class, int.class, int.class,
                    int.class, int.class, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.class,
                    legacyconnector.v1_7_10.net.minecraft.client.gui.GuiTextField.class, int.class},
            "net/minecraft/client/gui/inventory/GuiContainerCreative.func_146976_a(FII)V#replace:func_73729_b(IIIIII)V");

    /**
     * GuiContainer.drawScreen: stands in for the first {@code drawItemStack} (the stack at the pointer). Values: the GUI, the stack, x, y (GUI
     * coordinates), the count text, the item renderer, the font, the stack being spread by touch dragging (null: none).
     */
    public static final Site CURSOR_STACK = CoremodSites.site("stack drawn at the pointer",
            new Class<?>[] {GUI_CONTAINER, STACK, int.class, int.class, String.class,
                    legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem.class,
                    legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.class, STACK},
            "net/minecraft/client/gui/inventory/GuiContainer.func_73863_a(IIF)V#replace:func_146982_a(Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V");

    /** MusicTicker.update: stands in for {@code SoundHandler.playSound} of the music it chose. Values: the sound handler, the music, the ticker. */
    public static final Site MUSIC_PLAY = CoremodSites.site("background music started",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.class, legacyconnector.v1_7_10.net.minecraft.client.audio.ISound.class,
                    legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.class},
            "net/minecraft/client/audio/MusicTicker.func_73660_a()V#replace:func_147682_a(Lnet/minecraft/client/audio/ISound;)V");

    /** Profiler.startSection, first thing (before 1.7.10's own "profiling enabled" check). Value: the 1.7.10 section name. */
    public static final Site PROFILE = CoremodSites.site("profiler section started", new Class<?>[] {String.class},
            "net/minecraft/profiler/Profiler.func_76320_a(Ljava/lang/String;)V#head");

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    // ---- options mirror

    private static legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings settings() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** The values copied into the legacy options before a hook ran (to write back only what the hook changed). */
    private record Mirror(boolean clouds, boolean fancy, int thirdPerson) {}

    /** Copies the modern options into the 1.7.10 fields hooks read (the shim's options are otherwise a snapshot of 1.7.10's defaults). */
    private static Mirror pull(legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings s, Options o) {
        s.clouds = o.cloudStatus().get() != CloudStatus.OFF;
        s.fancyGraphics = o.graphicsMode().get() != GraphicsStatus.FAST;
        legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$set$thirdPersonView(s, o.getCameraType().ordinal());
        return new Mirror(s.clouds, s.fancyGraphics, legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(s));
    }

    /** Writes the fields a hook changed back to the modern options (1.7.10's options were the game's own). */
    private static void push(legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings s, Options o, Mirror before) {
        if (s.clouds != before.clouds()) o.cloudStatus().set(!s.clouds ? CloudStatus.OFF : s.fancyGraphics ? CloudStatus.FANCY : CloudStatus.FAST);
        if (s.fancyGraphics != before.fancy()) o.graphicsMode().set(s.fancyGraphics ? GraphicsStatus.FANCY : GraphicsStatus.FAST);
        if (legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(s) != before.thirdPerson()) {
            var types = net.minecraft.client.CameraType.values();
            o.setCameraType(types[Math.floorMod(legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(s), types.length)]);
        }
    }

    // ---- CLOUDS

    private static boolean inCloudHook;

    /**
     * {@link #CLOUDS} at the end of {@code Options.getCloudsType}, which is 1.7.10's rule ({@code renderDistanceChunks >= 4 && clouds}) on the
     * modern options: the hook's true keeps or turns on clouds (fancy or fast as the graphics setting is; 1.7.10 had one on/off switch), false turns
     * them off. Asked only while a level is shown (1.7.10 asked while rendering the world) and on the game's thread.
     */
    public static CloudStatus clouds(Options options, CloudStatus modern) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (inCloudHook || modern == null || mc == null || mc.level == null || !mc.isSameThread() || !CLOUDS.active()) return modern;
        var s = settings();
        if (s == null) return modern;
        inCloudHook = true; // a handler asking shouldRenderClouds() again gets the game's answer
        try {
            Mirror before = pull(s, options);
            Object[] a = CLOUDS.answer(s);
            push(s, options, before);
            if (a == null || !(a[0] instanceof Boolean render)) return modern;
            if (!render) return CloudStatus.OFF;
            if (modern != CloudStatus.OFF) return modern;
            CloudStatus chosen = options.cloudStatus().get();
            return chosen != CloudStatus.OFF ? chosen : options.graphicsMode().get() == GraphicsStatus.FAST ? CloudStatus.FAST : CloudStatus.FANCY;
        } finally {
            inCloudHook = false;
        }
    }

    // ---- container screen views

    /** A stand-in of a modern container screen as 1.7.10's {@code GuiContainer}: its corner, size, the screen size and the open container. */
    private static final class ContainerView extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer {
        ContainerView() {
            super(null);
        }

        void sync(AbstractContainerScreen<?> screen) {
            mcc$initView(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft(), screen.width, screen.height);
            guiLeft = screen.getGuiLeft();
            guiTop = screen.getGuiTop();
            xSize = screen.getXSize();
            ySize = screen.getYSize();
            inventorySlots = openContainer();
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        }
    }

    /** The modern creative inventory as 1.7.10's {@code GuiContainerCreative} (mods test {@code gui instanceof GuiContainerCreative}). */
    private static final class CreativeView extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative {
        CreativeView() {
            super(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft()));
        }

        void sync(AbstractContainerScreen<?> screen) {
            mcc$initView(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft(), screen.width, screen.height);
            guiLeft = screen.getGuiLeft();
            guiTop = screen.getGuiTop();
            xSize = screen.getXSize();
            ySize = screen.getYSize();
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.inventory.Container openContainer() {
        var player = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        return player == null ? null : legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.mcc$get$openContainer(player);
    }

    private static AbstractContainerScreen<?> viewScreen;
    private static legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer view;

    /** The legacy GUI a screen hosts, else the stand-in of the screen (the same object while it stays open). Game thread only. */
    private static legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer guiOf(AbstractContainerScreen<?> screen) {
        if (screen.getMenu() instanceof LegacyMenu menu && menu.clientGui() instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui) {
            return gui;
        }
        if (viewScreen != screen || view == null) {
            view = screen instanceof CreativeModeInventoryScreen ? new CreativeView() : new ContainerView();
            viewScreen = screen;
        }
        if (view instanceof CreativeView c) c.sync(screen);
        else ((ContainerView) view).sync(screen);
        return view;
    }

    // ---- CREATIVE_BACKGROUND

    private static final Map<CreativeModeTab, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs> LEGACY_TABS = new IdentityHashMap<>();
    private static int legacyTabsKnown = -1;

    /** The legacy tab of a modern tab: a mod's tab, a built-in tab (the first of the 1.7.10 tabs merged into it) or a mirrored tab; null for tabs 1.7.10 never had. */
    private static legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs legacyTab(CreativeModeTab modern) {
        var all = legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.creativeTabArray;
        int count = 0;
        for (var t : all) if (t != null) count++;
        if (count != legacyTabsKnown) {
            LEGACY_TABS.clear();
            for (var tab : all) {
                if (tab == null) continue;
                ResourceLocation id;
                try {
                    id = CreativeTabBridge.modernTabId(tab);
                    if (id == null) {
                        String vanilla = tab.mcc$vanillaTab();
                        id = vanilla == null ? null : ResourceLocation.tryParse(vanilla);
                    }
                } catch (RuntimeException | LinkageError e) {
                    id = null;
                }
                CreativeModeTab m = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
                if (m != null) LEGACY_TABS.putIfAbsent(m, tab);
            }
            legacyTabsKnown = count;
        }
        return LEGACY_TABS.get(modern);
    }

    /**
     * {@link #CREATIVE_BACKGROUND} for the background blit of the creative screen: true when a hook stood in for it (the game's blit is then left
     * out). The tab's background is bound for the legacy draw first, as 1.7.10 bound it before this call. Tabs 1.7.10 had no counterpart of are left
     * to the game.
     */
    public static boolean creativeBackground(CreativeModeInventoryScreen screen, GuiGraphics graphics, CreativeModeTab selected, ResourceLocation texture,
            int x, int y, int u, int v, int w, int h, EditBox searchBox, int page) {
        if (graphics == null || selected == null || !CREATIVE_BACKGROUND.active()) return false;
        var tab = legacyTab(selected);
        if (tab == null) return false;
        var gui = guiOf(screen);
        if (!(gui instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative creative)) return false; // a legacy-hosted screen
        legacyconnector.v1_7_10.net.minecraft.client.gui.GuiTextField field = null;
        if (searchBox != null) {
            field = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiTextField(legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.INSTANCE,
                    searchBox.getX(), searchBox.getY(), searchBox.getWidth(), searchBox.getHeight());
            field.setMaxStringLength(Math.max(32, searchBox.getValue().length()));
            field.setText(searchBox.getValue());
            field.setFocused(searchBox.isFocused());
        }
        // 1.7.10's blit coordinates are absolute (the background layer drew before the GUI translation): the pose here is the screen's
        RenderContext.beginGui(graphics);
        try {
            legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager()
                    .bindTexture(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(texture.getNamespace(), texture.getPath()));
            return CREATIVE_BACKGROUND.stands(creative, x, y, u, v, w, h, tab, field, page);
        } finally {
            RenderContext.end();
        }
    }

    // ---- CURSOR_STACK

    /**
     * {@link #CURSOR_STACK} for the carried stack of a container screen (the pose is at the screen's corner, as 1.7.10's drawScreen translated it):
     * true when a hook drew it in place of the game.
     */
    public static boolean cursorStack(AbstractContainerScreen<?> screen, GuiGraphics graphics, ItemStack stack, int x, int y, String text, ItemStack dragging) {
        if (graphics == null || stack == null || stack.isEmpty() || !CURSOR_STACK.active()) return false;
        var gui = guiOf(screen);
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        var dragged = dragging == null || dragging.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(dragging);
        graphics.pose().pushPose();
        RenderContext.beginGui(graphics);
        try {
            return CURSOR_STACK.stands(gui, view, x, y, text, legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem.getInstance(),
                    legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.INSTANCE, dragged);
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }

    // ---- MUSIC_PLAY

    /** The modern music events under 1.7.10's names (the reverse of the shim sound handler's renames). */
    private static final Map<String, String> LEGACY_MUSIC = Map.of("music.creative", "music.game.creative", "music.end", "music.game.end",
            "music.dragon", "music.game.end.dragon", "music.credits", "music.game.end.credits", "music.nether.nether_wastes", "music.game.nether");

    /**
     * {@link #MUSIC_PLAY} for the music the music manager starts: true when a hook stood in for the play call (it played the music through
     * {@code SoundHandler.playSound}, which plays this very instance, or held it back). {@code delay} is the manager's song delay at that point.
     */
    public static boolean musicStarted(SoundInstance music, int delay) {
        if (music == null || !MUSIC_PLAY.active()) return false;
        ResourceLocation id = music.getLocation();
        String path = id.getNamespace().equals("minecraft") ? LEGACY_MUSIC.getOrDefault(id.getPath(), id.getPath()) : id.getPath();
        var record = legacyconnector.v1_7_10.net.minecraft.client.audio.PositionedSoundRecord.func_147673_a(
                new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(id.getNamespace(), path));
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var ticker = new legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker(mc) {
            {
                this.timeUntilNextMusic = delay;
                this.currentMusic = record;
            }
        };
        var handler = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE;
        handler.mcc$bind(record, music);
        try {
            return MUSIC_PLAY.stands(handler, record, ticker);
        } finally {
            handler.mcc$bind(null, null);
        }
    }

    // ---- PROFILE

    /**
     * Section names the modern game opens that 1.7.10 opened under the same (or the given) name, once per frame, tick or level tick: client
     * frame and tick, world rendering, HUD parts, server tick. Sections the modern game opens per entity or per chunk (ai, move, travel,
     * thunder, tickBlocks...) are left out: a hook call per entity section costs a binding call each, and no 1.7.10 watcher of the local corpus
     * listens to them. Names whose modern section means something else (blocks, update, cleanup, reloading) are left out too.
     */
    private static final Map<String, String> SECTIONS = new HashMap<>();

    static {
        for (String same : new String[] {"root", "scheduledExecutables", "tick", "sound", "render", "display", "mouse", "gameRenderer", "gui", "gameMode",
                "textures", "keyboard", "levelRenderer", "level", "animateTick", "particles", "pendingConnection", "pick", "center", "camera", "hand",
                "clear", "culling", "sky", "terrain", "entities", "blockentities", "blockEntities", "destroyProgress", "outline", "weather", "clouds",
                "lightTex", "debug", "chat", "bossHealth", "demo", "sleep", "overlayMessage", "health", "armor", "food", "air", "expBar", "expLevel",
                "jumpBar", "mountHealth", "levels", "save", "tallying", "players", "connection", "timeSync", "chunkSource", "tickPending"}) {
            SECTIONS.put(same, same);
        }
        SECTIONS.put("neoforge_render_last", "FRenderLast");
        SECTIONS.put("compile_sections", "updatechunks");
        SECTIONS.put("translucent", "water");
    }

    /** The HUD drawing a section is opened in (set by the GUI mixins around their profiler call), and its thread. */
    private static GuiGraphics sectionGui;
    private static Thread sectionGuiThread;

    /** Opens (graphics) or closes (the previous value) the GUI draw a profiler section starts in; returns the previous one. */
    public static GuiGraphics guiSection(GuiGraphics graphics) {
        GuiGraphics previous = sectionGui;
        sectionGui = graphics;
        sectionGuiThread = graphics == null ? null : Thread.currentThread();
        return previous;
    }

    /** Threads inside a combined profiler's push (both halves push; the hook runs once, for the combined one). */
    private static final java.util.concurrent.atomic.AtomicInteger TEEING = new java.util.concurrent.atomic.AtomicInteger();
    private static final ThreadLocal<int[]> TEE_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** {@link #PROFILE} for a section a profiler opens (active, inactive or combined: 1.7.10 ran the hook with profiling off too). */
    public static void section(String name) {
        if (name == null) return;
        String legacy = SECTIONS.get(name); // O(1), no allocation for the sections 1.7.10 had no counterpart of
        if (legacy == null) return;
        if (TEEING.get() > 0 && TEE_DEPTH.get()[0] > 0) return;
        if (!PROFILE.active()) return;
        GuiGraphics gui = sectionGuiThread == Thread.currentThread() ? sectionGui : null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        boolean gameThread = mc != null && mc.isSameThread();
        var s = gameThread ? settings() : null;
        Mirror before = s != null ? pull(s, mc.options) : null;
        if (gui != null) RenderContext.beginGui(gui);
        try {
            PROFILE.fire(legacy);
        } finally {
            if (gui != null) RenderContext.end();
            if (before != null) push(s, mc.options, before);
        }
    }

    /** A combined profiler's push: the hook runs once here, the two halves it pushes to do not run it again. */
    public static void teeSection(String name, Runnable push) {
        section(name);
        int[] depth = TEE_DEPTH.get();
        depth[0]++;
        TEEING.incrementAndGet();
        try {
            push.run();
        } finally {
            TEEING.decrementAndGet();
            depth[0]--;
        }
    }
}
