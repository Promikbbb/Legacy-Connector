package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonObject;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's network form of a custom ingredient: {@code CraftingHelper.write} sends {@code -1}, the serializer's key and the serializer's own data;
 * {@code Ingredient.fromNetwork} and {@code CraftingHelper.getIngredient(type, buffer)} read it back. A mod that reads the marker and key itself and then
 * calls {@code getIngredient(type, buffer)} (a material sync packet in ATM9 client run 81) found no such method, and the client was disconnected on join.
 */
class CraftingHelperNetwork1201Test {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("lctest", "counted");
    /** What the serializer parses; made after the bootstrap (Ingredient needs the registries). */
    private static Ingredient READ;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        READ = new Ingredient(new AbstractIngredient.Bridge(Ingredient.EMPTY, null));
        CraftingHelper.register(ID, SERIALIZER);
    }

    /** Writes one number and reads it back, so the test sees that exactly its own data went over the wire. */
    private static final class Serializer implements IIngredientSerializer<Ingredient> {
        int lastRead = -1;

        @Override
        public Ingredient parse(FriendlyByteBuf buffer) {
            lastRead = buffer.readVarInt();
            return READ;
        }

        @Override
        public Ingredient parse(JsonObject json) {
            return Ingredient.EMPTY;
        }

        @Override
        public void write(FriendlyByteBuf buffer, Ingredient ingredient) {
            buffer.writeVarInt(42);
        }
    }

    private static final Serializer SERIALIZER = new Serializer();

    @Test
    void aCustomIngredientIsWrittenAsMarkerKeyAndItsSerializersData() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        CraftingHelper.write(buf, new Ingredient(new AbstractIngredient.Bridge(Ingredient.EMPTY, SERIALIZER)));

        assertEquals(-1, buf.readVarInt());
        assertEquals(ID, buf.readResourceLocation());
        assertEquals(42, buf.readVarInt());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void getIngredientByTypeAndFromNetworkReadItBack() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        CraftingHelper.write(buf, new Ingredient(new AbstractIngredient.Bridge(Ingredient.EMPTY, SERIALIZER)));
        CraftingHelper.write(buf, new Ingredient(new AbstractIngredient.Bridge(Ingredient.EMPTY, SERIALIZER)));

        // as the mod does it: marker and key by hand, then the serializer by type
        buf.readVarInt();
        SERIALIZER.lastRead = -1;
        assertSame(READ, CraftingHelper.getIngredient(buf.readResourceLocation(), buf));
        assertEquals(42, SERIALIZER.lastRead);
        // Ingredient.fromNetwork's stand-in takes the whole form
        SERIALIZER.lastRead = -1;
        assertSame(READ, MiscCompat.ingredientFromNetwork(buf));
        assertEquals(42, SERIALIZER.lastRead);
        assertEquals(0, buf.readableBytes());
    }

    /** Extends Ingredient directly and names its serializer the 1.20.1 way (PneumaticCraft's FluidIngredient), never adopted by the layer. */
    static final class OwnSerializer extends Ingredient {
        OwnSerializer() {
            super(java.util.stream.Stream.empty());
        }

        public IIngredientSerializer<?> getSerializer() {
            return SERIALIZER;
        }
    }

    @Test
    void toNetworkOfAnIngredientWithItsOwnSerializerUsesThatSerializer() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        MiscCompat.ingredientToNetwork(new OwnSerializer(), buf);

        // Forge 1.20.1's Ingredient.toNetwork of a non-vanilla ingredient: marker, key, the serializer's data; read back as the serializer parses it
        SERIALIZER.lastRead = -1;
        assertSame(READ, MiscCompat.ingredientFromNetwork(buf));
        assertEquals(42, SERIALIZER.lastRead);
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void anUnknownTypeIsRefused() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        assertThrows(IllegalArgumentException.class, () -> CraftingHelper.getIngredient(ResourceLocation.fromNamespaceAndPath("lctest", "absent"), buf));
    }
}
