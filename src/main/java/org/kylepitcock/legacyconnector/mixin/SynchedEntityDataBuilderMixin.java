package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Defines the entity data ids a legacy mod reserved on a vanilla class but never defined through the builder (see {@link LegacyEntityData}). */
@Mixin(SynchedEntityData.Builder.class)
public abstract class SynchedEntityDataBuilderMixin implements org.kylepitcock.legacyconnector.v1_20_1.migrate.OverridableBuilder {
    @Shadow
    @Final
    private SyncedDataHolder entity;

    @Shadow
    @Final
    @org.spongepowered.asm.mixin.Mutable
    private SynchedEntityData.DataItem<?>[] itemsById;

    /** The entity class's own id count, once a legacy id past it grew the array (-1: not grown). */
    @org.spongepowered.asm.mixin.Unique
    private int legacyconnector$ownCount = -1;

    /**
     * An id past the entity class's count: 1.20.1 and older kept entity data in a map, so a mod could define an id it reserved on another class (Ars Nouveau
     * 1.19.2 reserves its owner id on TamableAnimal and uses it on its Skeleton). 1.21.1's builder is an array of the class's count; it grows to take it.
     */
    @Inject(method = "define", at = @At("HEAD"), require = 0)
    private void legacyconnector$grow(net.minecraft.network.syncher.EntityDataAccessor<?> accessor, Object value,
            CallbackInfoReturnable<SynchedEntityData.Builder> cir) {
        int id = accessor.id();
        if (id < itemsById.length || id > 254) return;
        if (legacyconnector$ownCount < 0) legacyconnector$ownCount = itemsById.length;
        itemsById = java.util.Arrays.copyOf(itemsById, id + 1);
    }

    @Inject(method = "build", at = @At("HEAD"), require = 0)
    private void legacyconnector$fillHoles(CallbackInfoReturnable<SynchedEntityData> cir) {
        LegacyEntityData.fillHoles(entity, itemsById, (SynchedEntityData.Builder) (Object) this);
        // ids between the class's own count and a grown legacy id that nobody defined: a placeholder that never changes (the client builds the same layout)
        if (legacyconnector$ownCount >= 0) {
            for (int i = legacyconnector$ownCount; i < itemsById.length; i++) {
                if (itemsById[i] == null) itemsById[i] = new SynchedEntityData.DataItem<>(
                        new net.minecraft.network.syncher.EntityDataAccessor<>(i, net.minecraft.network.syncher.EntityDataSerializers.BYTE), (byte) 0);
            }
        }
    }

    @Override
    public SynchedEntityData legacyconnector$view() {
        return new SynchedEntityData(entity, itemsById);
    }

    /** Replaces the default of an id that is already defined (a 1.20.1 mod setting a vanilla value inside its defineSynchedData). */
    @Override
    public <T> void legacyconnector$overrideDefault(net.minecraft.network.syncher.EntityDataAccessor<T> accessor, T value) {
        int id = accessor.id();
        if (id >= 0 && id < itemsById.length && itemsById[id] != null) itemsById[id] = new SynchedEntityData.DataItem<>(accessor, value);
    }
}
