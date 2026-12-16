package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamDecoder;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code FriendlyByteBuf.Reader} extended {@code Function<FriendlyByteBuf, T>}: CC: Tweaked makes its message decoders as Reader lambdas and hands
 * them to {@code messageBuilder(..).decoder(Function)} with no conversion in its code. Translated, the lambda is a 1.21.1 StreamDecoder, which is no
 * Function; calling it as one failed every message of the channel and closed the connection on join.
 */
class ReaderDecoder1201Test {
    @Test
    void aStreamDecoderGivenAsTheDecoderDecodes() {
        // the translated mod's bytecode hands the StreamDecoder to the Function parameter with no cast (Java code cannot: it would cast), and the
        // handler decodes through this helper
        StreamDecoder<FriendlyByteBuf, String> reader = buf -> "read " + buf.readInt();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeInt(7);

        assertEquals("read 7", IndexedMessageCodec.MessageHandler.<String>decode(reader, buf));
    }

    @Test
    void aFunctionDecoderStillDecodes() {
        Function<FriendlyByteBuf, String> decoder = buf -> "fn " + buf.readInt();
        var handler = new IndexedMessageCodec.MessageHandler<>(0, String.class, (m, b) -> { }, decoder, (m, c) -> { });
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeInt(3);

        assertEquals("fn 3", handler.decode(buf));
    }
}
