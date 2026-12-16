package legacyconnector.v1_20_1.net.minecraftforge.registries;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * The registry behind {@link ForgeRegistries#DISPLAY_CONTEXTS}. Forge 1.20.1 registered every {@code ItemDisplayContext}, including the ones
 * mods created ({@code ItemDisplayContext.create}), and mods look theirs up by id (Mantle's model transforms in block entity item data). NeoForge
 * 1.21.1 has an extensible enum instead, so the registry is built over the enum's constants when first read; a context a mod creates later (its
 * class initialised after that) is added when it is created ({@link #created}). The registry stays open: nothing syncs or snapshots it.
 */
public final class DisplayContextRegistry1201 {
    static final ResourceKey<Registry<ItemDisplayContext>> KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("forge", "display_contexts"));

    static final java.util.function.Supplier<IForgeRegistry<ItemDisplayContext>> SUPPLIER = () -> Holder.REGISTRY;

    private DisplayContextRegistry1201() {
    }

    /** Holder of the registry (built when first read). */
    private static final class Holder {
        static final MappedRegistry<ItemDisplayContext> MAPPED = build();
        static final IForgeRegistry<ItemDisplayContext> REGISTRY = new ForgeRegistryWrapper<>(MAPPED);
    }

    /** A display context a mod created: listed under its id from now on. */
    public static void created(ItemDisplayContext context) {
        add(Holder.MAPPED, context);
    }

    static MappedRegistry<ItemDisplayContext> build() {
        MappedRegistry<ItemDisplayContext> registry = new MappedRegistry<>(KEY, Lifecycle.stable());
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            add(registry, context);
        }
        return registry;
    }

    static void add(MappedRegistry<ItemDisplayContext> registry, ItemDisplayContext context) {
        if (context == null) return;
        // modded constants (NeoForge's extensible enum) already carry a namespace in their serialized name ("sophisticatedbackpacks:worn")
        String name = context.getSerializedName();
        if (name == null) return;
        ResourceLocation id = name.indexOf(':') >= 0 ? ResourceLocation.tryParse(name) : null;
        if (id == null) {
            id = ResourceLocation.tryBuild("minecraft", name);
        }
        synchronized (registry) {
            // a declared constant listed earlier under its placeholder name ("mod:constant") gets its final id too
            if (id == null || registry.containsKey(id)) {
                return;
            }
            registry.register(ResourceKey.create(KEY, id), context, RegistrationInfo.BUILT_IN);
        }
    }
}
