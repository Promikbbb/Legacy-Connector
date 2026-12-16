package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Forge 1.20.1's {@code FluidStack.CODEC} as a translated mod reads it ({@code mc-fields.tsv}). Forge's codec named its fields {@code FluidName},
 * {@code Amount} and an optional {@code Tag}; NeoForge 1.21.1's names them {@code id}, {@code amount} and {@code components}. A mod that builds its recipe
 * codec on it (a fluid result {@code {"FluidName": .., "Amount": ..}}) could not read its own recipe files, nor fluids it saved in a 1.20.1 world.
 * <p>
 * Reading takes both forms (the 1.20.1 one when the map has {@code FluidName}); the tag is the stack's custom data, as {@code FluidStack.getTag()} is
 * elsewhere in the layer. Writing uses NeoForge's form, like {@code FluidStack.writeToNBT} does in this layer, so what a mod saves stays readable by
 * native code too. An empty stack is allowed both ways, as Forge's codec allowed it.
 */
public final class LegacyFluidStackCodec {
    private LegacyFluidStackCodec() {}

    /** The 1.20.1 record: {@code {FluidName, Amount, Tag?}}. */
    static final Codec<FluidStack> FORGE_1201 = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("FluidName").forGetter(FluidStack::getFluid),
            Codec.INT.fieldOf("Amount").forGetter(FluidStack::getAmount),
            CompoundTag.CODEC.optionalFieldOf("Tag").forGetter(s -> Optional.ofNullable(s.get(DataComponents.CUSTOM_DATA)).map(CustomData::copyTag))
    ).apply(i, LegacyFluidStackCodec::stack));

    static final Codec<FluidStack> CODEC = Codec.of(FluidStack.OPTIONAL_CODEC, new com.mojang.serialization.Decoder<>() {
        @Override
        public <T> DataResult<Pair<FluidStack, T>> decode(DynamicOps<T> ops, T input) {
            boolean forge = ops.getMap(input).result().map(m -> m.get("FluidName") != null).orElse(false);
            return forge ? FORGE_1201.decode(ops, input) : FluidStack.OPTIONAL_CODEC.decode(ops, input);
        }
    });

    /** {@code FluidStack.CODEC} of Forge 1.20.1. */
    public static Codec<FluidStack> legacyCodec() {
        return CODEC;
    }

    private static FluidStack stack(net.minecraft.world.level.material.Fluid fluid, int amount, Optional<CompoundTag> tag) {
        if (fluid == Fluids.EMPTY || amount <= 0) return FluidStack.EMPTY;
        FluidStack s = new FluidStack(fluid, amount);
        tag.filter(t -> !t.isEmpty()).ifPresent(t -> s.set(DataComponents.CUSTOM_DATA, CustomData.of(t)));
        return s;
    }
}
