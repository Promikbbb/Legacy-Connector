package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * Jade 11 (1.20.1) calls against Jade 15 (1.21.1).
 *
 * <p>Jade 11 let a plugin register several providers with the same uid for one class and ran all of them; Jade 15 refuses that
 * when loading completes ("Duplicate UID"), which stops the game. Legacy registrations therefore go through {@link #register}: per
 * registration, lookup kind, class and uid the first provider registers a merged provider that calls every provider registered
 * under that key in registration order, as Jade 11 did.
 */
public final class JadeCompat {
    private JadeCompat() {
    }

    /** {@code ITooltip.getElementHelper()} became the static {@code IElementHelper.get()}. */
    public static IElementHelper elementHelper(ITooltip tooltip) {
        return IElementHelper.get();
    }

    /** {@code ITooltip.remove(ResourceLocation)} returned nothing; the new one reports whether a line was removed. */
    public static void remove(ITooltip tooltip, ResourceLocation tag) {
        tooltip.remove(tag);
    }

    public static void registerBlockDataProvider(IWailaCommonRegistration reg, IServerDataProvider<BlockAccessor> provider, Class<?> target) {
        register(reg, "blockData", target, provider, (uid, first) -> new MergedData<BlockAccessor>(uid, first), m -> reg.registerBlockDataProvider(m, target));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityDataProvider(IWailaCommonRegistration reg, IServerDataProvider<EntityAccessor> provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        register(reg, "entityData", target, provider, (uid, first) -> new MergedData<EntityAccessor>(uid, first), m -> reg.registerEntityDataProvider(m, entity));
    }

    @SuppressWarnings("unchecked")
    public static void registerBlockComponent(IWailaClientRegistration reg, IBlockComponentProvider provider, Class<?> target) {
        Class<? extends Block> block = (Class<? extends Block>) target;
        IComponentProvider<BlockAccessor> typed = provider;
        register(reg, "blockComponent", target, typed, (uid, first) -> new MergedComponent<BlockAccessor>(uid, first), m -> reg.registerBlockComponent(m, block));
    }

    @SuppressWarnings("unchecked")
    public static void registerBlockIcon(IWailaClientRegistration reg, IBlockComponentProvider provider, Class<?> target) {
        Class<? extends Block> block = (Class<? extends Block>) target;
        IComponentProvider<BlockAccessor> typed = provider;
        register(reg, "blockIcon", target, typed, (uid, first) -> new MergedComponent<BlockAccessor>(uid, first), m -> reg.registerBlockIcon(m, block));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityComponent(IWailaClientRegistration reg, IEntityComponentProvider provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        IComponentProvider<EntityAccessor> typed = provider;
        register(reg, "entityComponent", target, typed, (uid, first) -> new MergedComponent<EntityAccessor>(uid, first), m -> reg.registerEntityComponent(m, entity));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityIcon(IWailaClientRegistration reg, IEntityComponentProvider provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        IComponentProvider<EntityAccessor> typed = provider;
        register(reg, "entityIcon", target, typed, (uid, first) -> new MergedComponent<EntityAccessor>(uid, first), m -> reg.registerEntityIcon(m, entity));
    }

    /** Merged providers per registration object (Jade may build a new one when it reloads plugins), keyed by kind, class and uid. */
    private static final Map<Object, Map<List<Object>, Merged<?>>> MERGED = new IdentityHashMap<>();

    interface Merged<P> {
        void add(P provider);
    }

    @SuppressWarnings("unchecked")
    static <P extends snownee.jade.api.IJadeProvider, M extends Merged<P>> void register(Object registration, String kind, Class<?> target,
            P provider, java.util.function.BiFunction<ResourceLocation, P, M> create, Consumer<M> registerNative) {
        ResourceLocation uid = provider.getUid();
        M created;
        synchronized (MERGED) {
            Map<List<Object>, Merged<?>> byKey = MERGED.computeIfAbsent(registration, r -> new HashMap<>());
            List<Object> key = List.of(kind, target, String.valueOf(uid));
            Merged<?> existing = byKey.get(key);
            if (existing != null) {
                ((Merged<P>) existing).add(provider);
                return;
            }
            created = create.apply(uid, provider);
            byKey.put(key, created);
        }
        registerNative.accept(created);
    }

    /** Server data providers sharing a uid: each appends to the same tag, as each did under Jade 11. */
    static final class MergedData<A extends Accessor<?>> implements IServerDataProvider<A>, Merged<IServerDataProvider<A>> {
        private final ResourceLocation uid;
        final List<IServerDataProvider<A>> parts = new CopyOnWriteArrayList<>();

        MergedData(ResourceLocation uid, IServerDataProvider<A> first) {
            this.uid = uid;
            parts.add(first);
        }

        @Override
        public void add(IServerDataProvider<A> provider) {
            parts.add(provider);
        }

        @Override
        public ResourceLocation getUid() {
            return uid;
        }

        @Override
        public int getDefaultPriority() {
            return parts.get(0).getDefaultPriority();
        }

        @Override
        public void appendServerData(CompoundTag data, A accessor) {
            for (IServerDataProvider<A> p : parts) {
                if (p.shouldRequestData(accessor)) p.appendServerData(data, accessor);
            }
        }

        @Override
        public boolean shouldRequestData(A accessor) {
            for (IServerDataProvider<A> p : parts) {
                if (p.shouldRequestData(accessor)) return true;
            }
            return false;
        }
    }

    /** Tooltip or icon providers sharing a uid: tooltips append in registration order; icons chain through each provider. */
    static final class MergedComponent<A extends Accessor<?>> implements IComponentProvider<A>, Merged<IComponentProvider<A>> {
        private final ResourceLocation uid;
        final List<IComponentProvider<A>> parts = new CopyOnWriteArrayList<>();

        MergedComponent(ResourceLocation uid, IComponentProvider<A> first) {
            this.uid = uid;
            parts.add(first);
        }

        @Override
        public void add(IComponentProvider<A> provider) {
            parts.add(provider);
        }

        @Override
        public ResourceLocation getUid() {
            return uid;
        }

        @Override
        public int getDefaultPriority() {
            return parts.get(0).getDefaultPriority();
        }

        @Override
        public boolean isRequired() {
            for (IComponentProvider<A> p : parts) {
                if (p.isRequired()) return true;
            }
            return false;
        }

        @Override
        public boolean enabledByDefault() {
            return parts.get(0).enabledByDefault();
        }

        @Override
        public void appendTooltip(ITooltip tooltip, A accessor, IPluginConfig config) {
            for (IComponentProvider<A> p : parts) p.appendTooltip(tooltip, accessor, config);
        }

        @Override
        public IElement getIcon(A accessor, IPluginConfig config, IElement current) {
            IElement icon = current;
            for (IComponentProvider<A> p : parts) icon = p.getIcon(accessor, config, icon);
            return icon;
        }
    }

    /** For tests: the providers merged under one key, or an empty list. */
    static List<?> mergedParts(Object registration, String kind, Class<?> target, ResourceLocation uid) {
        synchronized (MERGED) {
            Merged<?> m = MERGED.getOrDefault(registration, Map.of()).get(List.of(kind, target, String.valueOf(uid)));
            if (m instanceof MergedData<?> d) return new ArrayList<>(d.parts);
            if (m instanceof MergedComponent<?> c) return new ArrayList<>(c.parts);
            return List.of();
        }
    }

    /**
     * Jade 11 (1.20.1) handed {@code JadeTooltipCollectedCallback.onTooltipCollected} the collected tooltip; Jade 15 (1.21.1) hands the box element that
     * holds it. A 1.20.1 callback (a lambda: lib-lambdas.tsv; an implementing class: lib-bridges.tsv) gets the box's tooltip, the one Jade 11 passed.
     * Without it Jade's client tick threw AbstractMethodError on the first looked-at block and the game crashed.
     */
    public static ITooltip boxTooltip(snownee.jade.api.ui.IBoxElement box) {
        return box == null ? null : box.getTooltip();
    }

    /**
     * Jade 11's {@code JadeBeforeRenderCallback.beforeRender(tooltip, rect, graphics, accessor, colorSetting)} is Jade 15's
     * {@code beforeRender(box, tooltipRect, graphics, accessor)} (lib-lambdas.tsv, lib-bridges.tsv): the tooltip is the box's, the rectangle the
     * tooltip rectangle's own, and the colour setting a fresh {@link JadeColorSetting1201} with the current theme (see there for what is lost).
     */
    public static net.minecraft.client.renderer.Rect2i tooltipRect(snownee.jade.api.ui.TooltipRect rect) {
        return rect == null ? null : rect.rect;
    }

    @SuppressWarnings("unchecked")
    public static JadeColorSetting1201 colorSetting(snownee.jade.api.ui.IBoxElement box) {
        JadeColorSetting1201 setting = new JadeColorSetting1201();
        try {
            setting.theme.setValue(snownee.jade.api.config.IWailaConfig.get().getOverlay().getTheme());
        } catch (RuntimeException | LinkageError e) {
            // no config yet: the theme stays empty
        }
        return setting;
    }

    /**
     * Jade 11's {@code new SimpleToolHandler(name, blockTag, tools...)}: Jade 15 builds it with {@code create(uid, tools)} and tells the effective
     * tool from the tools themselves ({@code isCorrectToolForDrops}). The uid is the name in the registering mod's namespace (a name with a namespace
     * keeps it). LOSS: the block tag, which Jade 11 tested first, is not consulted.
     */
    public static snownee.jade.addon.harvest.SimpleToolHandler newSimpleToolHandler(String name,
            net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blocks, net.minecraft.world.item.Item... tools) {
        net.minecraft.resources.ResourceLocation uid = name.indexOf(':') >= 0 ? net.minecraft.resources.ResourceLocation.parse(name)
                : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.neoforged.fml.ModLoadingContext.get().getActiveNamespace(), name);
        if (tools.length == 0) {
            // a tool kind none of whose items exist in this game: Jade 15 refuses an empty handler, and the throw in a plugin's static initializer
            // took the whole plugin down; a handler that names no tool keeps the plugin's other providers
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Jade").warn("Jade tool handler {} has no tools in this game; it names no tool", uid);
            return new NoTools(uid);
        }
        return snownee.jade.addon.harvest.SimpleToolHandler.create(uid, java.util.List.of(tools));
    }

    /** A Jade tool handler with no tools: matches no block, shows no tool. */
    static final class NoTools extends snownee.jade.addon.harvest.SimpleToolHandler {
        NoTools(net.minecraft.resources.ResourceLocation uid) {
            super(uid, java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)), true);
        }

        @Override
        public net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                net.minecraft.core.BlockPos pos) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        protected net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public java.util.List<net.minecraft.world.item.ItemStack> getTools() {
            return java.util.List.of();
        }
    }
}
