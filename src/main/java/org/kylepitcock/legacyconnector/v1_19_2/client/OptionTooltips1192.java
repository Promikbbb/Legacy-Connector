package org.kylepitcock.legacyconnector.v1_19_2.client;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * 1.19.2 options took a {@code TooltipSupplierFactory} (a {@code Function<Minecraft, TooltipSupplier>}, renamed to {@code Function} by stage C's
 * mc-classes.tsv); 1.19.3 takes the {@code TooltipSupplier} itself, which answers a {@link Tooltip}. {@code noTooltip()} and
 * {@code cachedConstantTooltip(...)} answer a {@link Factory} carrying the 1.21.1 supplier; the option constructors and {@code createBoolean} unwrap it. A
 * factory of the mod's own is asked on each tooltip, and the lines it answers become the tooltip's text.
 */
public final class OptionTooltips1192 {
    private OptionTooltips1192() {}

    /** A 1.19.2 tooltip factory made by Minecraft's own helpers: the 1.21.1 supplier it stands for. */
    public record Factory<T>(OptionInstance.TooltipSupplier<T> supplier) implements Function<Minecraft, Object> {
        @Override
        public Object apply(Minecraft minecraft) {
            return supplier;
        }
    }

    /** {@code OptionInstance.noTooltip()}. */
    public static Function<?, ?> noTooltip() {
        return new Factory<>(OptionInstance.noTooltip());
    }

    /** {@code OptionInstance.cachedConstantTooltip(text)}. */
    public static Function<?, ?> cachedConstantTooltip(Component text) {
        return new Factory<>(OptionInstance.cachedConstantTooltip(text));
    }

    /** The 1.21.1 supplier for a 1.19.2 factory. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> OptionInstance.TooltipSupplier<T> supplier(Function factory) {
        if (factory == null) return OptionInstance.noTooltip();
        if (factory instanceof Factory f) return f.supplier();
        return value -> {
            Object made = factory.apply(Minecraft.getInstance());
            if (made instanceof OptionInstance.TooltipSupplier s) return s.apply(value);
            if (made instanceof Function lines && lines.apply(value) instanceof List<?> list && !list.isEmpty()) return Tooltip.create(text(list));
            return null;
        };
    }

    /** 1.19.2 tooltip lines (formatted sequences) as one component, a line break between them. */
    static Component text(List<?> lines) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (Object line : lines) {
            if (!first) out.append("\n");
            first = false;
            if (line instanceof Component c) {
                out.append(c);
            } else if (line instanceof FormattedCharSequence seq) {
                seq.accept((index, style, codePoint) -> {
                    out.append(Component.literal(Character.toString(codePoint)).withStyle(style));
                    return true;
                });
            }
        }
        return out;
    }

    /** {@code new OptionInstance(caption, factory, toString, values, initial, onChange)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OptionInstance create(String caption, Function factory, OptionInstance.CaptionBasedToString toString, OptionInstance.ValueSet values,
            Object initial, Consumer onChange) {
        return new OptionInstance(caption, supplier(factory), toString, values, initial, onChange);
    }

    /** {@code new OptionInstance(caption, factory, toString, values, codec, initial, onChange)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OptionInstance create(String caption, Function factory, OptionInstance.CaptionBasedToString toString, OptionInstance.ValueSet values,
            Codec codec, Object initial, Consumer onChange) {
        return new OptionInstance(caption, supplier(factory), toString, values, codec, initial, onChange);
    }

    /** {@code OptionInstance.createBoolean(caption, factory, initial)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OptionInstance<Boolean> createBoolean(String caption, Function factory, boolean initial) {
        return OptionInstance.createBoolean(caption, supplier(factory), initial);
    }

    /** {@code OptionInstance.createBoolean(caption, factory, initial, onChange)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OptionInstance<Boolean> createBoolean(String caption, Function factory, boolean initial, Consumer<Boolean> onChange) {
        return OptionInstance.createBoolean(caption, supplier(factory), initial, onChange);
    }

    /** {@code OptionInstance.createBoolean(caption, factory, toString, initial, onChange)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OptionInstance<Boolean> createBoolean(String caption, Function factory, OptionInstance.CaptionBasedToString<Boolean> toString, boolean initial,
            Consumer<Boolean> onChange) {
        return OptionInstance.createBoolean(caption, supplier(factory), toString, initial, onChange);
    }
}
