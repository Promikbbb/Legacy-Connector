package org.kylepitcock.legacyconnector.mixin;

import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import legacyconnector.v1_20_1.CapsSave1201;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 1.20.1's {@code ForgeCaps} of block entities (see {@link CapsSave1201}). */
@Mixin(BlockEntity.class)
public abstract class BlockEntityForgeCapsMixin implements Caps1201.Holder1201, ICapabilityProvider {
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

    @Inject(method = "saveWithoutMetadata", at = @At("RETURN"))
    private void legacyconnector$saveCaps(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> cir) {
        CapsSave1201.save(this, cir.getReturnValue());
    }

    @Inject(method = "loadWithComponents", at = @At("HEAD"))
    private void legacyconnector$loadCaps(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        CapsSave1201.load(this, tag);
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
