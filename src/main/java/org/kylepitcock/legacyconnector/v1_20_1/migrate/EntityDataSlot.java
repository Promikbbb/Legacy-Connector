package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.network.syncher.SynchedEntityData;

/** {@code Entity.entityData} read and written by the layer (implemented by {@code EntityEarlyDataMixin}, which makes the field mutable). */
public interface EntityDataSlot {
    SynchedEntityData legacyconnector$entityData();

    void legacyconnector$setEntityData(SynchedEntityData data);
}
