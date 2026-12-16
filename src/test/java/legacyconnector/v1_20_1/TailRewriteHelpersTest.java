package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Every {@code Tail.} row of {@code forge-call-rewrites.tsv} (the long tail of Forge 1.20.1 event and hook members 1.21.1 changed) must have a helper in
 * {@link ForgeApiTail1201} with exactly the descriptor the loader generates:
 * the receiver typed as the owner of the rewritten call first (none for a static method), then the original arguments, the original return type. A missing overload is a
 * {@code NoSuchMethodError} in the game, which no offline link check of the helper class would show.
 */
class TailRewriteHelpersTest {
    private static final Path TABLE = Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/forge-call-rewrites.tsv");

    @Test
    void everyTailRowHasAHelperWithTheGeneratedDescriptor() throws Exception {
        Set<String> available = new HashSet<>();
        for (Method m : ForgeApiTail1201.class.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())) {
                available.add(m.getName() + java.lang.invoke.MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString());
            }
        }
        int rows = 0;
        for (String line : Files.readAllLines(TABLE, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] a = line.strip().split("\t");
            if (a.length != 2 || !a[1].startsWith("Tail.")) continue;
            rows++;
            String key = a[0];
            int paren = key.indexOf('(');
            int dot = key.lastIndexOf('.', paren);
            String owner = key.substring(0, dot);
            String desc = key.substring(paren);
            String helper = a[1].substring("Tail.".length());
            int close = desc.indexOf(')');
            // "@event." and "*." rows take any receiver: the helper's receiver is an Object
            String receiver = owner.equals("@event") || owner.equals("*") ? "java/lang/Object" : owner;
            String expected = helper + "(L" + receiver + ";" + desc.substring(1);
            // a static Forge method keeps its arguments (no receiver): either form is a helper the loader can call
            assertTrue(available.contains(expected) || available.contains(helper + desc), "no helper " + expected + " in ForgeApiTail1201 for the row " + key);
            assertFalse(owner.contains("minecraftforge"), "the owner is the NeoForge name after the renames: " + key);
            assertEquals('(', desc.charAt(0));
            assertTrue(close > 0);
        }
        assertTrue(rows >= 30, "the rows are there: " + rows);
    }
}
