package legacyconnector.v1_20_1.net.minecraftforge.event;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge 1.20.1's event for attaching capability providers to block entities, entities, stacks and levels. The runtime fires it once per object
 * ({@code Caps1201.attach}); the providers it collects answer the object's {@code getCapability} calls. A {@code GenericEvent}, as on Forge: a mod's
 * generic listener whose handler takes {@code GenericEvent} (a method reference the bus cannot read the type of) gets it cast to that. Its generic type
 * is the object's own class, so the bus filters it by {@code isInstance} of the listener's type, not by the type ({@code ForgeApi1201}).
 */
public class AttachCapabilitiesEvent<T> extends legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.GenericEvent<T> {
    private final T object;
    private final Map<ResourceLocation, ICapabilityProvider> caps = new LinkedHashMap<>();

    public AttachCapabilitiesEvent(T object) {
        this.object = object;
    }

    private Class<?> type;

    /** Forge's constructor: the generic type (what the event is for) and the object; mods fire the event themselves for their own objects. */
    public AttachCapabilitiesEvent(Class<?> type, T object) {
        this(object);
        this.type = type;
    }

    public Class<?> getGenericType() {
        return type != null ? type : object == null ? Object.class : object.getClass();
    }

    public T getObject() {
        return object;
    }

    public void addCapability(ResourceLocation key, ICapabilityProvider cap) {
        if (caps.containsKey(key)) throw new IllegalStateException("Duplicate Capability Key: " + key + " " + cap);
        caps.put(key, legacyconnector.v1_20_1.Caps1201.asProvider(cap));
    }

    public Map<ResourceLocation, ICapabilityProvider> getCapabilities() {
        return Collections.unmodifiableMap(caps);
    }

    private final java.util.List<Runnable> listeners = new java.util.ArrayList<>();

    /** Forge 1.20.1: an invalidation listener; a mod building its own CapabilityDispatcher passes {@link #getListeners()} on. */
    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public java.util.List<Runnable> getListeners() {
        return Collections.unmodifiableList(listeners);
    }
}
