package org.kylepitcock.legacyconnector.mixin;

import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The providers mods attach to this object live in it, and are freed with it (see {@link Caps1201.Holder1201}). */
@Mixin(LevelChunk.class)
public abstract class LevelChunkForgeCapsMixin implements Caps1201.Holder1201, ICapabilityProvider {
    @Unique
    private Object legacyconnector$caps;

    @Override
    public Object legacyconnector$caps() {
        return legacyconnector$caps;
    }

    @Override
    public void legacyconnector$caps(Object caps) {
        legacyconnector$caps = caps;
    }

    /** Forge 1.20.1's game objects were capability providers: this one is one again, answering through the layer (see {@link Caps1201#objectGetCapability}). */
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return Caps1201.objectGetCapability(this, cap, side);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap) {
        return Caps1201.objectGetCapability(this, cap, null);
    }
}
