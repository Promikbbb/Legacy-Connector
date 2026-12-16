package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.Unbreakable;

/**
 * The tag {@code getOrCreateTag} (and a live {@code getTag}) hands a 1.20.1 mod: the stack's live custom data, plus the four number keys 1.20.1 kept
 * in the same tag that are components now ({@code Damage}, {@code RepairCost}, {@code Unbreakable}, {@code CustomModelData}). Reading or writing one
 * of those goes to its component, so {@code stack.getOrCreateTag().putInt("Damage", n)} still damages the item and {@code putInt("CustomModelData", n)}
 * still picks the model, as they did in 1.20.1; every other key is the custom data itself (the map is shared, writes land in the stack).
 *
 * <p>{@code Damage} is a component only for items built with durability; on other items it stays plain custom data, as 1.20.1 kept it. A tag
 * {@code getTag} hands out for a stack that also has the compound or list keys that are components now ({@code display}, {@code Enchantments},
 * {@code StoredEnchantments}, {@code BlockEntityTag}) shows them: reading them works, putting or removing one writes its component, a write into the
 * nested tag cannot be seen. A number key a mod wrote before this view existed (in custom data) reads as itself and moves to its component on the next
 * write or merge.</p>
 */
final class LiveItemTag extends CompoundTag {
    private static final String DAMAGE = "Damage";
    private static final String REPAIR_COST = "RepairCost";
    private static final String UNBREAKABLE = "Unbreakable";
    private static final String CUSTOM_MODEL_DATA = "CustomModelData";

    private static final Set<String> SHOWN_KEYS = Set.of("display", "Enchantments", "StoredEnchantments", "BlockEntityTag");

    private final ItemStack stack;
    /** The compound keys that are components now, as the 1.20.1 tag held them; null for a tag that does not show them ({@code getOrCreateTag}). */
    private final CompoundTag shown;

    LiveItemTag(ItemStack stack, CompoundTag live) {
        this(stack, live, null);
    }

    LiveItemTag(ItemStack stack, CompoundTag live, CompoundTag shown) {
        super(live.tags);
        this.stack = stack;
        this.shown = shown;
    }

    /**
     * A view of a stack that has no custom data yet (a damageable item, whose 1.20.1 tag always held at least {@code Damage}): it reads like the
     * 1.20.1 tag, and the stack gets custom data only once the mod writes a key of its own into it, sharing this view's map. A read adds nothing, so
     * the stack still stacks and compares with a fresh one, as it did before the mod looked.
     */
    static LiveItemTag pending(ItemStack stack, CompoundTag shown) {
        LiveItemTag tag = new LiveItemTag(stack, new CompoundTag(), shown);
        tag.pendingAttach = true;
        return tag;
    }

    private boolean pendingAttach;

    /** A plain tag over the same map as {@code tag} (the custom data a pending view attaches to its stack). */
    static CompoundTag sharing(CompoundTag tag) {
        return new Shared(tag);
    }

    private static final class Shared extends CompoundTag {
        Shared(CompoundTag tag) {
            super(tag.tags);
        }
    }

    /** After a write into the map: a pending view whose map now holds something becomes the stack's custom data. */
    private void settle() {
        if (!pendingAttach || super.isEmpty()) return;
        pendingAttach = false;
        ItemStackNbt.attachShared(stack, this);
    }

    private boolean shows(String key) {
        return shown != null && SHOWN_KEYS.contains(key);
    }

    /** The number keys that are components on 1.21.1 (true also when the stack lacks the value). */
    static boolean isRoutedKey(String key) {
        return DAMAGE.equals(key) || REPAIR_COST.equals(key) || UNBREAKABLE.equals(key) || CUSTOM_MODEL_DATA.equals(key);
    }

    private boolean routes(String key) {
        if (!isRoutedKey(key)) return false;
        return !DAMAGE.equals(key) || stack.has(DataComponents.MAX_DAMAGE);
    }

    /** The component's value as the 1.20.1 tag held it; null when 1.20.1 would have had no such key. */
    private Integer read(String key) {
        Integer component = readComponent(key);
        // a number key still sitting in the shared custom data (written before this view existed) reads as itself: a read changes nothing
        if ((component == null || (DAMAGE.equals(key) && component == 0)) && super.get(key) instanceof NumericTag n) return n.getAsInt();
        return component;
    }

    private Integer readComponent(String key) {
        switch (key) {
            case DAMAGE -> {
                return stack.getOrDefault(DataComponents.DAMAGE, 0);
            }
            case REPAIR_COST -> {
                int cost = stack.getOrDefault(DataComponents.REPAIR_COST, 0);
                return cost > 0 ? cost : null;
            }
            case UNBREAKABLE -> {
                return stack.has(DataComponents.UNBREAKABLE) ? 1 : null;
            }
            default -> {
                CustomModelData cmd = stack.get(DataComponents.CUSTOM_MODEL_DATA);
                return cmd == null ? null : cmd.value();
            }
        }
    }

    /** Sets the component directly (never through {@code setDamageValue}: mods hook it and write back through this tag). */
    private void write(String key, int value) {
        super.remove(key);
        switch (key) {
            case DAMAGE -> stack.set(DataComponents.DAMAGE, Math.max(0, value));
            case REPAIR_COST -> {
                if (value > 0) stack.set(DataComponents.REPAIR_COST, value);
                else stack.remove(DataComponents.REPAIR_COST);
            }
            case UNBREAKABLE -> {
                if (value != 0) stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
                else stack.remove(DataComponents.UNBREAKABLE);
            }
            default -> stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(value));
        }
    }

    private void clear(String key) {
        super.remove(key);
        switch (key) {
            case DAMAGE -> stack.set(DataComponents.DAMAGE, 0);
            case REPAIR_COST -> stack.remove(DataComponents.REPAIR_COST);
            case UNBREAKABLE -> stack.remove(DataComponents.UNBREAKABLE);
            default -> stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        }
    }

    /** Moves number keys that sit in the shared map (written before, or merged in) to their components. */
    void absorb() {
        for (String key : new String[] {DAMAGE, REPAIR_COST, UNBREAKABLE, CUSTOM_MODEL_DATA}) {
            if (routes(key) && super.get(key) instanceof NumericTag n) write(key, n.getAsInt());
        }
    }

    private static Tag tagOf(String key, int value) {
        return UNBREAKABLE.equals(key) ? ByteTag.valueOf(value != 0) : IntTag.valueOf(value);
    }

    // ------------------------------------------------------------------ writes

    @Override
    public Tag put(String key, Tag value) {
        if (shows(key)) {
            Tag old = shown.put(key, value);
            ItemStackNbt.writeCompoundKeys(stack, shown);
            return old;
        }
        if (routes(key) && value instanceof NumericTag n) {
            Integer old = read(key);
            write(key, n.getAsInt());
            return old == null ? null : tagOf(key, old);
        }
        Tag old = super.put(key, value);
        settle();
        return old;
    }

    @Override
    public void putByte(String key, byte value) {
        if (routes(key)) write(key, value);
        else {
            super.putByte(key, value);
            settle();
        }
    }

    @Override
    public void putShort(String key, short value) {
        if (routes(key)) write(key, value);
        else {
            super.putShort(key, value);
            settle();
        }
    }

    @Override
    public void putInt(String key, int value) {
        if (routes(key)) write(key, value);
        else {
            super.putInt(key, value);
            settle();
        }
    }

    @Override
    public void putLong(String key, long value) {
        if (routes(key)) write(key, (int) value);
        else {
            super.putLong(key, value);
            settle();
        }
    }

    @Override
    public void putFloat(String key, float value) {
        if (routes(key)) write(key, (int) value);
        else {
            super.putFloat(key, value);
            settle();
        }
    }

    @Override
    public void putDouble(String key, double value) {
        if (routes(key)) write(key, (int) value);
        else {
            super.putDouble(key, value);
            settle();
        }
    }

    @Override
    public void putBoolean(String key, boolean value) {
        if (routes(key)) write(key, value ? 1 : 0);
        else {
            super.putBoolean(key, value);
            settle();
        }
    }

    @Override
    public void remove(String key) {
        if (shows(key)) {
            shown.remove(key);
            ItemStackNbt.writeCompoundKeys(stack, shown);
        } else if (routes(key)) clear(key);
        else super.remove(key);
    }

    @Override
    public CompoundTag merge(CompoundTag other) {
        super.merge(other);
        absorb();
        settle();
        if (shown != null) {
            for (String key : SHOWN_KEYS) {
                if (other.contains(key)) {  // merged into the shown copy (getCompound hands it out): write it back
                    ItemStackNbt.writeCompoundKeys(stack, shown);
                    break;
                }
            }
        }
        return this;
    }

    @Override
    public void putString(String key, String value) {
        super.putString(key, value);
        settle();
    }

    @Override
    public void putUUID(String key, java.util.UUID value) {
        super.putUUID(key, value);
        settle();
    }

    @Override
    public void putIntArray(String key, int[] value) {
        super.putIntArray(key, value);
        settle();
    }

    @Override
    public void putIntArray(String key, java.util.List<Integer> value) {
        super.putIntArray(key, value);
        settle();
    }

    @Override
    public void putByteArray(String key, byte[] value) {
        super.putByteArray(key, value);
        settle();
    }

    @Override
    public void putByteArray(String key, java.util.List<Byte> value) {
        super.putByteArray(key, value);
        settle();
    }

    @Override
    public void putLongArray(String key, long[] value) {
        super.putLongArray(key, value);
        settle();
    }

    @Override
    public void putLongArray(String key, java.util.List<Long> value) {
        super.putLongArray(key, value);
        settle();
    }

    // ------------------------------------------------------------------ reads

    @Override
    public Tag get(String key) {
        if (shows(key)) return shown.get(key);
        if (!routes(key)) return super.get(key);
        Integer v = read(key);
        return v == null ? null : tagOf(key, v);
    }

    @Override
    public byte getTagType(String key) {
        if (shows(key)) return shown.getTagType(key);
        if (!routes(key)) return super.getTagType(key);
        return read(key) == null ? 0 : UNBREAKABLE.equals(key) ? Tag.TAG_BYTE : Tag.TAG_INT;
    }

    @Override
    public boolean contains(String key) {
        if (shows(key)) return shown.contains(key);
        return routes(key) ? read(key) != null : super.contains(key);
    }

    @Override
    public CompoundTag getCompound(String key) {
        return shows(key) ? shown.getCompound(key) : super.getCompound(key);
    }

    @Override
    public net.minecraft.nbt.ListTag getList(String key, int type) {
        return shows(key) ? shown.getList(key, type) : super.getList(key, type);
    }

    @Override
    public byte getByte(String key) {
        return routes(key) ? (byte) value(key) : super.getByte(key);
    }

    @Override
    public short getShort(String key) {
        return routes(key) ? (short) value(key) : super.getShort(key);
    }

    @Override
    public int getInt(String key) {
        return routes(key) ? value(key) : super.getInt(key);
    }

    @Override
    public long getLong(String key) {
        return routes(key) ? value(key) : super.getLong(key);
    }

    @Override
    public float getFloat(String key) {
        return routes(key) ? value(key) : super.getFloat(key);
    }

    @Override
    public double getDouble(String key) {
        return routes(key) ? value(key) : super.getDouble(key);
    }

    @Override
    public boolean getBoolean(String key) {
        return routes(key) ? value(key) != 0 : super.getBoolean(key);
    }

    private int value(String key) {
        Integer v = read(key);
        return v == null ? 0 : v;
    }

    @Override
    public Set<String> getAllKeys() {
        Set<String> keys = null;
        if (shown != null && !shown.isEmpty()) {
            keys = new HashSet<>(super.getAllKeys());
            keys.addAll(shown.getAllKeys());
        }
        for (String key : new String[] {DAMAGE, REPAIR_COST, UNBREAKABLE, CUSTOM_MODEL_DATA}) {
            if (routes(key) && read(key) != null) {
                if (keys == null) keys = new HashSet<>(super.getAllKeys());
                keys.add(key);
            }
        }
        return keys == null ? super.getAllKeys() : keys;
    }

    @Override
    public int size() {
        return getAllKeys().size();
    }

    @Override
    public boolean isEmpty() {
        return getAllKeys().isEmpty();
    }

    /** Written (a packet, a file) and printed with the keys it shows, as the 1.20.1 tag was. */
    @Override
    public void write(java.io.DataOutput output) throws java.io.IOException {
        if (shown == null) super.write(output);
        else copy().write(output);
    }

    @Override
    public void accept(net.minecraft.nbt.TagVisitor visitor) {
        if (shown == null) super.accept(visitor);
        else copy().accept(visitor);
    }

    /** A plain copy with the number keys in it, as a copy of the 1.20.1 tag had them. */
    @Override
    public CompoundTag copy() {
        CompoundTag out = super.copy();
        if (shown != null) for (String key : shown.getAllKeys()) out.put(key, shown.get(key).copy());
        for (String key : new String[] {DAMAGE, REPAIR_COST, UNBREAKABLE, CUSTOM_MODEL_DATA}) {
            if (!routes(key)) continue;
            Integer v = read(key);
            if (v != null) out.put(key, tagOf(key, v));
        }
        return out;
    }
}
