package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TieredItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A tier with no uses (a mod that keeps its tools' durability elsewhere, in the stack's data): 1.21.1's {@code TieredItem} stores it as
 * {@code max_damage} 0, which no codec encodes and which makes every such tool damageable with nothing to lose (it breaks at the first damage).
 * Forge 1.20.1 passed it through {@code defaultDurability}, where 0 left the item undamageable with a stack of one; that is kept. A tier with uses is
 * unchanged.
 */
@Mixin(TieredItem.class)
public abstract class TieredItemZeroUsesMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/Item$Properties;durability(I)Lnet/minecraft/world/item/Item$Properties;"), require = 0)
    private static Item.Properties legacyconnector$noUses(Item.Properties properties, int uses, Operation<Item.Properties> original) {
        if (uses > 0) return original.call(properties, uses);
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.durability(properties, 0);
    }
}
