package legacyconnector.v1_20_1.net.minecraftforge.items.wrapper;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Forge 1.20.1's {@code RecipeWrapper}: a modifiable handler seen as a recipe input and as a {@code Container} (mods cast it to one) (NeoForge's wrapper takes a plain {@code IItemHandler}). */
public class RecipeWrapper extends net.neoforged.neoforge.items.wrapper.RecipeWrapper implements net.minecraft.world.Container {
    protected final IItemHandlerModifiable handler;
    /**
     * Forge's own field: {@code inv}, typed as the modifiable handler (NeoForge's wrapper has an {@code inv} typed {@code IItemHandler}, which this one
     * hides). Subclasses read {@code this.inv} with Forge's type, which resolves here.
     */
    protected final IItemHandlerModifiable inv;

    public RecipeWrapper(IItemHandlerModifiable inv) {
        super(inv);
        this.handler = inv;
        this.inv = inv;
    }

    public int getContainerSize() {
        return handler.getSlots();
    }

    public boolean isEmpty() {
        for (int i = 0; i < handler.getSlots(); i++) if (!handler.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    public void setItem(int slot, ItemStack stack) {
        handler.setStackInSlot(slot, stack);
    }

    public void clearContent() {
        for (int i = 0; i < handler.getSlots(); i++) handler.setStackInSlot(i, ItemStack.EMPTY);
    }

    public void setChanged() {
    }

    public ItemStack removeItem(int slot, int count) {
        return handler.extractItem(slot, count, false);
    }

    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack held = handler.getStackInSlot(slot);
        if (held.isEmpty()) return ItemStack.EMPTY;
        return handler.extractItem(slot, held.getCount(), false);
    }

    public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return true;
    }
}
