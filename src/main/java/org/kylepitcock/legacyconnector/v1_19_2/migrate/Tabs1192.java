package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creative tabs of 1.19.2 mods on 1.21.1 ({@code mc-calls.tsv} stage 2 rows). In 1.19.2 an item named its tab in its properties
 * ({@code new Item.Properties().tab(MY_TAB)}) and a tab listed every item whose category it was ({@code fillItemList}, {@code Item.fillItemCategory}); since
 * 1.19.3 tabs are registry entries whose contents are built by a callback. Here:
 * <ul>
 *   <li>{@link #tab} remembers the tab of a {@code Item.Properties}; the item made from them takes it ({@link #onItemCreated}, from a mixin on
 *   {@code Item}'s constructor), which {@code getItemCategory()} and {@code allowedIn} answer from;</li>
 *   <li>every tab a mod makes ({@link LegacyCreativeModeTab1192}) is registered as a real tab (namespace of the mod being constructed, path from the label),
 *   whose icon is the mod's {@code makeIcon()} and whose contents are the mod's {@code fillItemList}, by default the 1.19.2 walk over all items;</li>
 *   <li>items in a vanilla tab ({@code CreativeModeTab.TAB_MISC}...) are added to the 1.21.1 tab that took its content.</li>
 * </ul>
 * A mod's own overrides of the old methods ({@code fillItemCategory}, {@code allowedIn}, Forge's {@code getCreativeTabs}) are no overrides any more on 1.21.1;
 * they are found by name and descriptor and called ({@link #dispatch}).
 */
public final class Tabs1192 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final String TAB = "org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192";

    private Tabs1192() {}

    /** Properties a tab was set on (weak keys: a mod keeps static properties objects around, most die after the constructor ran). */
    private static final Map<Item.Properties, LegacyCreativeModeTab1192> PROPERTY_TABS = Collections.synchronizedMap(new WeakHashMap<>());
    /** The tab of items in a host without the {@code Item} mixin (unit tests, tools); in the game the item's own {@link Category} field holds it. */
    private static final Map<Item, LegacyCreativeModeTab1192> ITEM_TABS = new ConcurrentHashMap<>();

    /**
     * {@code Item}'s 1.19.2 {@code category} field, given back to {@code Item} by {@code ItemTab1192Mixin} with the legacy tab as its type. Mods that
     * reached it by reflection (the declared field of {@code Item} whose type is {@code CreativeModeTab}, or its name) read and set the tab this class uses.
     */
    public interface Category {
        @Nullable LegacyCreativeModeTab1192 legacyconnector$category();

        void legacyconnector$setCategory(@Nullable LegacyCreativeModeTab1192 tab);
    }
    /** Tabs mods made, in order. */
    private static final List<LegacyCreativeModeTab1192> TABS = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean anyTab;
    private static volatile boolean hooked;
    /** True once the creative tab registry took its entries: a tab made later cannot be registered, its items go to Ingredients. */
    private static volatile boolean registryDone;

    // ------------------------------------------------------------------ item side (mc-calls rows)

    /** {@code Item.Properties.tab(tab)}. */
    public static Item.Properties tab(Item.Properties properties, @Nullable LegacyCreativeModeTab1192 tab) {
        if (tab != null) {
            anyTab = true;
            PROPERTY_TABS.put(properties, tab);
            hook();
        } else {
            PROPERTY_TABS.remove(properties);
        }
        return properties;
    }

    /** Called at the end of {@code Item}'s constructor: the item takes the tab of its properties. */
    public static void onItemCreated(Item item, Item.Properties properties) {
        if (!anyTab) return;
        LegacyCreativeModeTab1192 tab = PROPERTY_TABS.get(properties);
        if (tab == null) return;
        if (item instanceof Category c) c.legacyconnector$setCategory(tab);
        else ITEM_TABS.put(item, tab);
    }

    /** {@code Item.getItemCategory()} (and the {@code Item.category} field). */
    @Nullable
    public static LegacyCreativeModeTab1192 getItemCategory(Item item) {
        return item instanceof Category c ? c.legacyconnector$category() : ITEM_TABS.get(item);
    }

    /** Forge's {@code IForgeItem.getCreativeTabs()} default: the item's category, if it has one. */
    public static Collection<LegacyCreativeModeTab1192> getCreativeTabs(Item item) {
        LegacyCreativeModeTab1192 tab = getItemCategory(item);
        return tab == null ? List.of() : Collections.singletonList(tab);
    }

    /** {@code Item.allowedIn(tab)} as Forge 1.19.2 had it: one of {@code getCreativeTabs()} (the mod's override counts), or the category or the search tab. */
    public static boolean allowedIn(Item item, LegacyCreativeModeTab1192 tab) {
        Collection<?> tabs = dispatchCreativeTabs(item);
        for (Object t : tabs) if (t == tab) return true;
        LegacyCreativeModeTab1192 category = getItemCategory(item);
        return category != null && (tab == LegacyCreativeModeTab1192.TAB_SEARCH || tab == category);
    }

    /** {@code super.fillItemCategory(tab, items)} from a mod's {@code Item} (the 1.19.2 bodies of {@code Item} and {@code BlockItem}). */
    public static void fillItemCategory(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        if (!dispatchAllowedIn(item, tab)) return;
        if (item instanceof BlockItem blockItem) {
            dispatchBlockFill(blockItem.getBlock(), tab, items);
        } else {
            items.add(new ItemStack(item));
        }
    }

    /** {@code Block.fillItemCategory(tab, items)}: the block's item stack. */
    public static void fillItemCategory(Block block, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        items.add(new ItemStack(block));
    }

    // ------------------------------------------------------------------ the mod's own overrides

    private record Overrides(@Nullable Method fill, @Nullable Method allowedIn, @Nullable Method creativeTabs) {}

    private static final Map<Class<?>, Overrides> OVERRIDES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<Method>> BLOCK_FILL = new ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> UNLISTABLE = ConcurrentHashMap.newKeySet();

    private static Overrides overrides(Class<?> c) {
        return OVERRIDES.computeIfAbsent(c, k -> new Overrides(find(k, "fillItemCategory", 2), find(k, "allowedIn", 1), find(k, "getCreativeTabs", 0)));
    }

    /** The method a mod class (not Minecraft's) declares with that name and the old tab signature, nearest first. */
    @Nullable
    static Method find(Class<?> c, String name, int params) {
        for (Class<?> k = c; k != null && k != Item.class && k != Block.class && k != Object.class; k = k.getSuperclass()) {
            Method[] declared;
            try {
                declared = k.getDeclaredMethods();
            } catch (RuntimeException | LinkageError e) {
                // a class with a client-only method (an item colour handler) cannot list its methods on a dedicated server: the dist cleaner refuses
                // the client class its signature names. That class's own overrides are not found; its superclasses still are.
                if (UNLISTABLE.add(k)) LOG.debug("1.19.2 creative tabs: cannot list the methods of {}: {}", k.getName(), e.toString());
                continue;
            }
            for (Method m : declared) {
                if (!m.getName().equals(name) || m.getParameterCount() != params || m.isBridge()) continue;
                Class<?>[] p = m.getParameterTypes();
                boolean ok = switch (name) {
                    case "fillItemCategory" -> p[0].getName().equals(TAB) && p[1] == NonNullList.class;
                    case "allowedIn" -> p[0].getName().equals(TAB) && m.getReturnType() == boolean.class;
                    default -> Collection.class.isAssignableFrom(m.getReturnType());
                };
                if (!ok) continue;
                try {
                    m.setAccessible(true);
                    return m;
                } catch (RuntimeException e) {
                    LOG.debug("1.19.2 creative tabs: cannot call {}.{}: {}", k.getName(), name, e.toString());
                    return null;
                }
            }
        }
        return null;
    }

    /** {@code item.fillItemCategory(tab, items)}: the mod's override, else the 1.19.2 default. */
    public static void dispatchFill(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        Method m = overrides(item.getClass()).fill();
        if (m == null) {
            fillItemCategory(item, tab, items);
            return;
        }
        invoke(m, item, tab, items);
    }

    public static boolean dispatchAllowedIn(Item item, LegacyCreativeModeTab1192 tab) {
        Method m = overrides(item.getClass()).allowedIn();
        if (m == null) return allowedIn(item, tab);
        Object r = invoke(m, item, tab);
        return r instanceof Boolean b && b;
    }

    public static Collection<?> dispatchCreativeTabs(Item item) {
        Method m = overrides(item.getClass()).creativeTabs();
        if (m == null) return getCreativeTabs(item);
        Object r = invoke(m, item);
        return r instanceof Collection<?> c ? c : List.of();
    }

    public static void dispatchBlockFill(Block block, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        Method m = BLOCK_FILL.computeIfAbsent(block.getClass(), k -> Optional.ofNullable(find(k, "fillItemCategory", 2))).orElse(null);
        if (m == null) fillItemCategory(block, tab, items);
        else invoke(m, block, tab, items);
    }

    private static Object invoke(Method m, Object receiver, Object... args) {
        try {
            return m.invoke(receiver, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) throw re;
            if (cause instanceof Error er) throw er;
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ the tab side

    /** The namespace of the mod being constructed (a tab is a static field of the mod's classes, made while its mod loads). */
    @Nullable
    static String activeNamespace() {
        try {
            String ns = ModLoadingContext.get().getActiveNamespace();
            return ns == null || ns.equals("minecraft") ? null : ns;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    static void created(LegacyCreativeModeTab1192 tab) {
        anyTab = true;
        TABS.add(tab);
        hook();
        if (registryDone) LOG.warn("1.19.2 creative tab {} was made after the creative tabs were registered: its items are shown in Ingredients", tab.getLabel());
    }

    /** The 1.19.2 {@code CreativeModeTab.fillItemList}: every registered item adds what it shows in this tab. */
    static void fillDefault(LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == net.minecraft.world.item.Items.AIR) continue;
            try {
                dispatchFill(item, tab, items);
            } catch (RuntimeException e) {
                LOG.warn("1.19.2 creative tab {}: {} failed to list its stacks: {}", tab.getLabel(), BuiltInRegistries.ITEM.getKey(item), e.toString());
            }
        }
    }

    /** The id a mod's tab is registered with: {@code <mod>:<label in lower case>}, made unique. */
    static ResourceLocation tabId(@Nullable String owner, String label, Set<ResourceLocation> taken) {
        String ns = owner == null || !ResourceLocation.isValidNamespace(owner) ? "legacyconnector" : owner;
        String path = sanitize(label);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, path);
        for (int i = 2; taken.contains(id); i++) id = ResourceLocation.fromNamespaceAndPath(ns, path + "_" + i);
        taken.add(id);
        return id;
    }

    static String sanitize(String label) {
        String s = label == null ? "" : label.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) b.append(ResourceLocation.validPathChar(c) ? c : '_');
        return b.isEmpty() ? "tab" : b.toString();
    }

    /** Adds the listeners on Legacy Connector's mod bus the first time a 1.19.2 tab or tabbed item appears. */
    static void hook() {
        if (hooked) return;
        synchronized (Tabs1192.class) {
            if (hooked) return;
            hooked = true;
            IEventBus bus = null;
            try {
                ModList list = ModList.get();
                if (list != null) bus = list.getModContainerById("legacyconnector").map(ModContainer::getEventBus).orElse(null);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("1.19.2 creative tabs: no mod bus ({})", e.toString());
            }
            if (bus == null) return;   // unit tests, tools
            bus.addListener(Tabs1192::onRegister);
            bus.addListener(Tabs1192::onBuildContents);
        }
    }

    static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) return;
        Set<ResourceLocation> taken = new HashSet<>();
        List<LegacyCreativeModeTab1192> tabs;
        synchronized (TABS) {
            tabs = new ArrayList<>(TABS);
        }
        for (LegacyCreativeModeTab1192 tab : tabs) {
            if (tab.modern != null) continue;
            ResourceLocation id = tabId(tab.owner, tab.getLabel(), taken);
            event.register(Registries.CREATIVE_MODE_TAB, id, () -> {
                CreativeModeTab.Builder b = CreativeModeTab.builder().title(tab.getDisplayName()).icon(tab::getIconItem)
                        .displayItems((params, output) -> {
                            for (ItemStack stack : contents(tab)) output.accept(stack);
                        });
                if (tab.customBackground()) b.backgroundTexture(tab.getBackgroundImage());
                if (!tab.showTitle()) b.hideTitle();
                if (!tab.canScroll()) b.noScrollBar();
                CreativeModeTab made = b.build();
                tab.modern = made;
                return made;
            });
        }
        registryDone = true;
    }

    /** The stacks of a legacy tab: its {@code fillItemList}, one of each stack, count 1, as a 1.21.1 tab accepts them. */
    static List<ItemStack> contents(LegacyCreativeModeTab1192 tab) {
        NonNullList<ItemStack> list = NonNullList.create();
        try {
            tab.fillItemList(list);
        } catch (RuntimeException e) {
            LOG.warn("1.19.2 creative tab {} failed to list its items: {}", tab.getLabel(), e.toString());
        }
        Set<ItemStack> seen = ItemStackLinkedSet.createTypeAndComponentsSet();
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : list) {
            if (s == null || s.isEmpty()) continue;
            ItemStack one = s.copyWithCount(1);
            if (seen.add(one)) out.add(one);
        }
        return out;
    }

    /** Items whose tab is a vanilla one join the 1.21.1 tab that took its content; a mod tab that could not be registered goes to Ingredients. */
    static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        ResourceKey<CreativeModeTab> key = event.getTabKey();
        List<LegacyCreativeModeTab1192> sources = new ArrayList<>();
        for (LegacyCreativeModeTab1192 t : LegacyCreativeModeTab1192.TABS) {
            if (t instanceof LegacyCreativeModeTab1192.Vanilla && key.equals(t.modernKey()) && t != LegacyCreativeModeTab1192.TAB_SEARCH
                    && t != LegacyCreativeModeTab1192.TAB_HOTBAR && t != LegacyCreativeModeTab1192.TAB_INVENTORY && !sources.contains(t)) sources.add(t);
        }
        if (key.equals(CreativeModeTabs.INGREDIENTS)) {
            synchronized (TABS) {
                for (LegacyCreativeModeTab1192 t : TABS) if (t.modern == null) sources.add(t);
            }
        }
        for (LegacyCreativeModeTab1192 source : sources) {
            List<ItemStack> stacks;
            if (source instanceof LegacyCreativeModeTab1192.Vanilla) {
                // only the mods' items: vanilla's own are already in the 1.21.1 tab
                NonNullList<ItemStack> list = NonNullList.create();
                for (Item item : BuiltInRegistries.ITEM) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                    if (id == null || id.getNamespace().equals("minecraft")) continue;
                    try {
                        dispatchFill(item, source, list);
                    } catch (RuntimeException e) {
                        LOG.warn("1.19.2 creative tab {}: {} failed to list its stacks: {}", source.getLabel(), id, e.toString());
                    }
                }
                stacks = new ArrayList<>();
                Set<ItemStack> seen = ItemStackLinkedSet.createTypeAndComponentsSet();
                for (ItemStack s : list) if (!s.isEmpty() && seen.add(s.copyWithCount(1))) stacks.add(s.copyWithCount(1));
            } else {
                stacks = contents(source);
            }
            for (ItemStack s : stacks) {
                if (!event.getParentEntries().contains(s) && !event.getSearchEntries().contains(s)) event.accept(s);
            }
        }
    }
}
