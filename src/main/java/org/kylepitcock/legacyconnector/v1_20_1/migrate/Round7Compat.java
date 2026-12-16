package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.List;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1.20.1 members that 1.21.1 dropped or reshaped, ATM 9 gap round 7 (common side; the client side is {@link Round7ClientCompat}). Rows in {@code mc-calls.tsv}.
 */
public final class Round7Compat {
    private Round7Compat() {
    }

    /** {@code ObfuscationReflectionHelper.remapName(domain, name)}: names are Mojang names at run time, nothing to remap. */
    public static String remapName(Object domain, String name) {
        return name;
    }

    /**
     * {@code ObfuscationReflectionHelper.findField(clazz, name)}: a field of NeoForge's event bus that Forge's bus had and NeoForge's lacks ({@code busID},
     * read by Registrate to release one-time listeners) fails as an inaccessible member, the failure such bus internals' lookups guard against (the
     * mod's own fallback runs: "leaks will occur, not a big deal"), instead of an unchecked UnableToFindFieldException that escaped the guard and
     * failed the class initializer, and every mod built on it at construction.
     */
    public static java.lang.reflect.Field findField(Class<?> clazz, String name) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(clazz, name);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // Item.maxDamage / maxStackSize became default data components: a stand-in field the rewritten Field.get/set turn into the component
            java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(clazz, name);
            if (component != null) return component;
            // Forge's ForgeConfigSpec.childConfig: the stand-in the rewritten Field.get answers with the loaded config
            if (ForgeConfigInternals1201.isChildConfig(clazz, name)) return ForgeConfigInternals1201.childConfigField();
            java.lang.reflect.Field standIn = org.kylepitcock.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(clazz, name);
            if (standIn != null) return standIn;
            if (clazz != null && clazz.getName().startsWith("net.neoforged.bus.")) {
                throw Round7Compat.<RuntimeException>sneaky(new IllegalAccessException("Legacy Connector: NeoForge's event bus has no field '" + name
                        + "' (a Forge event bus internal)"));
            }
            throw e;
        }
    }

    /**
     * {@code ObfuscationReflectionHelper.setPrivateValue(cls, instance, value, name)}. Forge 1.20.1's {@code StairBlock} kept its base as a
     * {@code Supplier<BlockState> stateSupplier} that mods set after building the block on a placeholder (Create's copper stairs: AIR); 1.21.1 keeps the base
     * block and state as fields, which are set from the supplier instead (stone while the base is not registered yet, as for the supplier constructor).
     * Everything else goes to NeoForge's helper.
     */
    @SuppressWarnings("unchecked")
    public static void setPrivateValue(Class<?> clazz, Object instance, Object value, String name) {
        if ("stateSupplier".equals(name) && instance instanceof net.minecraft.world.level.block.StairBlock stairs && value instanceof java.util.function.Supplier<?> supplier
                && clazz != null && clazz.isAssignableFrom(net.minecraft.world.level.block.StairBlock.class)) {
            BlockState base = EntityCompat.stairBase((java.util.function.Supplier<BlockState>) supplier);
            try {
                java.lang.reflect.Field block = net.minecraft.world.level.block.StairBlock.class.getDeclaredField("base");
                java.lang.reflect.Field state = net.minecraft.world.level.block.StairBlock.class.getDeclaredField("baseState");
                block.setAccessible(true);
                state.setAccessible(true);
                block.set(stairs, base.getBlock());
                state.set(stairs, base);
                return;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Legacy Connector: could not set the stair base", e);
            }
        }
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue((Class<Object>) clazz, instance, value, name);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /**
     * {@code ObfuscationReflectionHelper.findMethod(clazz, name, params...)}: the static {@code PotionBrewing.addMix(Potion, Item, Potion)} (a mod's way
     * past the protected 1.20.1 method; Blueprint) is answered with the brewing facade's method, which registers the mix on the 1.21.1 builder.
     * The legacy {@code StructurePiece.createChest} overload resolves to the modern overload that accepts a loot table key.
     */
    public static java.lang.reflect.Method findMethod(Class<?> clazz, String name, Class<?>... params) {
        java.lang.reflect.Method adapter = ReflectiveAdapters1201.find(clazz, name, params == null ? new Class<?>[0] : params);
        if (adapter != null) return adapter;
        if (clazz == JigsawPlacement.class && "addPieces".equals(name) && params != null && params.length == 11
                && params[0] == RandomState.class && params[1] == int.class && params[2] == boolean.class
                && params[3] == ChunkGenerator.class && params[4] == StructureTemplateManager.class
                && params[5] == LevelHeightAccessor.class && params[6] == RandomSource.class && params[7] == Registry.class
                && params[8] == PoolElementStructurePiece.class && params[9] == List.class && params[10] == VoxelShape.class) {
            try {
                // MiscCompat also declares client-only methods, which reflection would resolve on a dedicated server.
                return Round7Compat.class.getMethod("jigsawAddPieces", params);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        if (clazz == StructurePiece.class && "createChest".equals(name) && params != null && params.length == 6
                && params[0] == ServerLevelAccessor.class && params[1] == BoundingBox.class && params[2] == RandomSource.class
                && params[3] == BlockPos.class && params[4] == ResourceLocation.class && params[5] == BlockState.class) {
            try {
                java.lang.reflect.Method method = StructurePiece.class.getDeclaredMethod("createChest", ServerLevelAccessor.class, BoundingBox.class,
                        RandomSource.class, BlockPos.class, ResourceKey.class, BlockState.class);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        if (clazz == net.minecraft.world.item.alchemy.PotionBrewing.class && params.length == 3
                && params[0] == net.minecraft.world.item.alchemy.Potion.class && params[1] == net.minecraft.world.item.Item.class
                && params[2] == net.minecraft.world.item.alchemy.Potion.class) {
            try {
                return LegacyBrewing.class.getMethod("addPotionMix", net.minecraft.world.item.alchemy.Potion.class,
                        net.minecraft.world.item.Item.class, net.minecraft.world.item.alchemy.Potion.class);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(clazz, name, params);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindMethodException e) {
            // a game member the mod's version had: found, failing when called (a mod's own class still fails the lookup, as on Forge)
            String owner = clazz.getName();
            if (owner.startsWith("net.minecraft.") || owner.startsWith("net.neoforged.") || owner.startsWith("com.mojang.")) {
                return ReflectiveAdapters1201.missing(clazz, name, params);
            }
            throw e;
        }
    }

    public static void jigsawAddPieces(RandomState randomState, int maxDepth, boolean useExpansionHack,
            ChunkGenerator generator, StructureTemplateManager templates, LevelHeightAccessor heightAccessor,
            RandomSource random, Registry<StructureTemplatePool> pools, PoolElementStructurePiece piece,
            List<PoolElementStructurePiece> pieces, VoxelShape shape) {
        MiscCompat.jigsawAddPieces(randomState, maxDepth, useExpansionHack, generator, templates, heightAccessor,
                random, pools, piece, pieces, shape);
    }

    /** {@code DisplayInfo.getFrame()}: the frame type is the advancement type now. */
    public static AdvancementType displayFrame(DisplayInfo info) {
        return info.getType();
    }

    /** {@code DisplayInfo.getBackground()}: the background is an optional texture in a record accessor now (null when absent, as before). */
    public static net.minecraft.resources.ResourceLocation displayBackground(DisplayInfo info) {
        return info.getBackground().orElse(null);
    }

    /** {@code ShieldItem.getColor(stack)}: the base colour is a data component now (null without a banner pattern, as before). */
    public static DyeColor shieldColor(ItemStack stack) {
        return stack.get(DataComponents.BASE_COLOR);
    }
}
