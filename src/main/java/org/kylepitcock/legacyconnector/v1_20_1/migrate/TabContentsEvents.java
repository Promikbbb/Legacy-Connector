package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet;
import net.neoforged.neoforge.common.util.MutableHashedLinkedMap;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Forge 1.20.1's {@code new BuildCreativeModeTabContentsEvent(tab, key, parameters, entries)}: mods built the event over their own entry map, posted
 * it and read the map back (to list every item the tabs hold). NeoForge 1.21.1's event keeps a parent and a search set instead; the event is built
 * over sets seeded from the map, and after the post ({@code ModLoader.postEvent}) the map gets the sets' contents back.
 */
public final class TabContentsEvents {
    private TabContentsEvents() {}

    private static final Map<BuildCreativeModeTabContentsEvent, MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility>> MAPS =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static BuildCreativeModeTabContentsEvent newEvent(CreativeModeTab tab, ResourceKey<CreativeModeTab> key,
            CreativeModeTab.ItemDisplayParameters parameters, MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility> entries) {
        InsertableLinkedOpenCustomHashSet<ItemStack> parent = new InsertableLinkedOpenCustomHashSet<>(ItemStackLinkedSet.TYPE_AND_TAG);
        InsertableLinkedOpenCustomHashSet<ItemStack> search = new InsertableLinkedOpenCustomHashSet<>(ItemStackLinkedSet.TYPE_AND_TAG);
        for (Map.Entry<ItemStack, CreativeModeTab.TabVisibility> e : entries) {
            CreativeModeTab.TabVisibility v = e.getValue();
            if (v != CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY) parent.add(e.getKey());
            if (v != CreativeModeTab.TabVisibility.PARENT_TAB_ONLY) search.add(e.getKey());
        }
        BuildCreativeModeTabContentsEvent event = new BuildCreativeModeTabContentsEvent(tab, key, parameters, parent, search);
        MAPS.put(event, entries);
        return event;
    }

    /** After a post: the map of an event built by {@link #newEvent} holds what the listeners left in the event's sets. */
    public static void posted(Object event) {
        if (!(event instanceof BuildCreativeModeTabContentsEvent e)) return;
        MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility> map = MAPS.remove(e);
        if (map == null) return;
        copyBack(e.getParentEntries(), e.getSearchEntries(), map);
    }

    static void copyBack(java.util.Set<ItemStack> parent, java.util.Set<ItemStack> search,
            MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility> map) {
        List<ItemStack> old = new ArrayList<>();
        for (Map.Entry<ItemStack, CreativeModeTab.TabVisibility> entry : map) old.add(entry.getKey());
        for (ItemStack s : old) map.remove(s);
        for (ItemStack s : parent) map.put(s, search.contains(s) ? CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS : CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
        for (ItemStack s : search) if (!parent.contains(s)) map.put(s, CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
    }
}
