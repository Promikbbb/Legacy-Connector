package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 1.16 to 1.19.2's {@code BlockStateParser}: a parser object over a reader ({@code new BlockStateParser(reader, forTesting).parse(nbt)}, then the
 * getters). 1.19.3 made it static ({@code parseForBlock}/{@code parseForTesting}), which this runs over the built-in block registry. A tag result
 * ({@code #tag[...]}, only when {@code forTesting}) leaves the state null and is read here, as 1.16 to 1.18.2 did: the tag's id and its "vague"
 * properties, without asking whether the tag exists. 1.19's parser looks the tag up in the registry, and block tags are bound only when the first data
 * pack loads: a mod that parsed {@code #mod:tag} in its setup (a guide book's multiblock) failed with "Unknown block tag".
 */
public class BlockStateParser1192 {
    private final StringReader reader;
    private final boolean forTesting;
    private BlockState state;
    private Map<Property<?>, Comparable<?>> properties = Map.of();
    private CompoundTag nbt;
    private TagKey<Block> tag;
    private Map<String, String> vagueProperties = Map.of();

    public BlockStateParser1192(StringReader reader, boolean forTesting) {
        this.reader = reader;
        this.forTesting = forTesting;
    }

    public BlockStateParser1192 parse(boolean allowNbt) throws CommandSyntaxException {
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        if (forTesting && reader.canRead() && reader.peek() == '#') {
            reader.skip();
            tag = TagKey.create(Registries.BLOCK, ResourceLocation.read(reader));
            if (reader.canRead() && reader.peek() == '[') readVagueProperties();
            if (allowNbt && reader.canRead() && reader.peek() == '{') nbt = new TagParser(reader).readStruct();
        } else if (forTesting) {
            var either = BlockStateParser.parseForTesting(lookup, reader, allowNbt);
            either.ifLeft(this::take);
            either.ifRight(tag -> nbt = tag.nbt());
        } else {
            take(BlockStateParser.parseForBlock(lookup, reader, allowNbt));
        }
        return this;
    }

    private void take(BlockStateParser.BlockResult result) {
        state = result.blockState();
        properties = result.properties();
        nbt = result.nbt();
    }

    public BlockState getState() {
        return state;
    }

    public Map<Property<?>, Comparable<?>> getProperties() {
        return properties;
    }

    public CompoundTag getNbt() {
        return nbt;
    }

    /** 1.18.2's {@code getTag()}: the tag of a {@code #tag} input, or null. */
    public TagKey<Block> getTag() {
        return tag;
    }

    /** 1.16/1.17's {@code getTag()} (stage A2 renames it here: its type became {@code TagKey} in 1.18): the tag's id, or null. */
    public ResourceLocation getTagId() {
        return tag == null ? null : tag.location();
    }

    /** The properties written after a tag, unchecked ({@code #mod:tag[facing=north]}). */
    public Map<String, String> getVagueProperties() {
        return vagueProperties;
    }

    /** 1.18.2's {@code readVagueProperties}: {@code [key=value,...]} with no check against a block. */
    private void readVagueProperties() throws CommandSyntaxException {
        Map<String, String> out = new LinkedHashMap<>();
        reader.skip();
        reader.skipWhitespace();
        while (reader.canRead() && reader.peek() != ']') {
            reader.skipWhitespace();
            String key = reader.readString();
            reader.skipWhitespace();
            reader.expect('=');
            reader.skipWhitespace();
            out.put(key, reader.readString());
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                reader.skip();
                continue;
            }
            break;
        }
        reader.expect(']');
        vagueProperties = out;
    }

    /** 1.16's static {@code BlockStateParser.serialize(state)}. */
    public static String serialize(BlockState state) {
        return BlockStateParser.serialize(state);
    }

    // 1.19's static entry points: this class stands in for every BlockStateParser reference of the 1.19.2 stage (mc-classes.tsv), so a 1.19.2 mod's
    // static call lands here before the stage's call rows could send it to Common1192 (Quark's block state configs)

    public static BlockStateParser.BlockResult parseForBlock(net.minecraft.core.Registry<Block> blocks, StringReader reader, boolean allowNbt)
            throws CommandSyntaxException {
        return Common1192.parseForBlock(blocks, reader, allowNbt);
    }

    public static BlockStateParser.BlockResult parseForBlock(net.minecraft.core.Registry<Block> blocks, String input, boolean allowNbt) throws CommandSyntaxException {
        return Common1192.parseForBlock(blocks, input, allowNbt);
    }

    public static com.mojang.datafixers.util.Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parseForTesting(net.minecraft.core.Registry<Block> blocks,
            StringReader reader, boolean allowNbt) throws CommandSyntaxException {
        return Common1192.parseForTesting(blocks, reader, allowNbt);
    }

    public static com.mojang.datafixers.util.Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parseForTesting(net.minecraft.core.Registry<Block> blocks,
            String input, boolean allowNbt) throws CommandSyntaxException {
        return Common1192.parseForTesting(blocks, input, allowNbt);
    }
}
