package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Every mc-calls.tsv row that names {@link Members1201Compat} has a public static helper with the row's helper descriptor (a missing one is a NoSuchMethodError in the game). */
class Members1201CompatRowsTest {
    private static final Path TABLE = Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mc-calls.tsv");

    @Test
    void everyRowHasItsHelper() throws Exception {
        Set<String> available = new HashSet<>();
        for (Method m : Members1201Compat.class.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())) {
                available.add(m.getName() + java.lang.invoke.MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString());
            }
        }
        int rows = 0;
        for (String line : Files.readAllLines(TABLE, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] a = line.strip().split("\t");
            if (a.length < 6 || !a[3].equals("Members1201Compat")) continue;
            rows++;
            String expected = a[4] + a[5];
            assertTrue(available.contains(expected), "no helper " + expected + " for the row " + line.strip());
        }
        assertTrue(rows >= 11, "the rows are there: " + rows);
    }
}
