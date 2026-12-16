package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Regression coverage for nested Forge 1.20.1 libraries and host-provided duplicate removal. */
class Forge1201NestedJarTest {

    @Test
    void onlyHostProvidedMixinExtrasLibrariesAreDropped() {
        assertTrue(Forge1201Transformer.providedByHost("META-INF/jars/mixinextras-forge-0.2.0.jar"));
        assertTrue(Forge1201Transformer.providedByHost("META-INF/jarjar/MixinExtras-Forge-0.5.0.jar"));
        assertFalse(Forge1201Transformer.providedByHost("META-INF/jars/player-animation-lib-forge-1.0.2-rc1+1.20.jar"));
        assertFalse(Forge1201Transformer.providedByHost("META-INF/jars/palladiumcore-forge-1.0.1.jar"));
    }

    @Test
    void jarJarMetadataDropsOnlyHostProvidedLibraries() {
        String source = """
                {"jars":[
                  {"identifier":{"group":"io.github.llamalad7","artifact":"mixinextras-forge","version":"0.2.0"},"path":"META-INF/jars/mixinextras-forge-0.2.0.jar"},
                  {"identifier":{"group":"net.threetag","artifact":"palladiumcore-forge"},"version":{"range":"[1.0.1+1.20.1,)","artifactVersion":"1.0.1+1.20.1"},"path":"META-INF/jars/palladiumcore-forge-1.0.1+1.20.1-forge.jar"},
                  {"identifier":{"group":"dev.kosmx.player-anim","artifact":"player-animation-lib-forge"},"version":{"range":"[1.0.2-rc1+1.20,)","artifactVersion":"1.0.2-rc1+1.20"},"path":"META-INF/jars/player-animation-lib-forge-1.0.2-rc1+1.20.jar"}
                ]}
                """;

        JsonObject migrated = JsonParser.parseString(Forge1201Transformer.jarJarMetadata(source)).getAsJsonObject();
        JsonArray jars = migrated.getAsJsonArray("jars");

        assertEquals(2, jars.size());
        assertTrue(jars.toString().contains("palladiumcore-forge-1.0.1+1.20.1-forge.jar"));
        assertTrue(jars.toString().contains("player-animation-lib-forge-1.0.2-rc1+1.20.jar"));
        JsonObject playerAnimator = jars.get(1).getAsJsonObject();
        assertEquals("[1.0.2-rc1+1.20,)",
                playerAnimator.getAsJsonObject("version").get("range").getAsString());
        assertFalse(jars.toString().contains("mixinextras-forge-0.2.0.jar"));
    }

    @Test
    void aForgeLanguageProviderIsFoundAlsoInsideABundle() throws Exception {
        byte[] lang = jar("META-INF/services/net.minecraftforge.forgespi.language.IModLanguageProvider", "lang.KotlinLanguageProvider", "lang/A.class", "x");
        assertTrue(Forge1201Transformer.forgeLanguageProvider(lang, 0));
        byte[] bundle = nested("META-INF/jarjar/lang-4.11.0.jar", lang);
        assertTrue(Forge1201Transformer.forgeLanguageProvider(bundle, 0), "a library bundle nesting the provider");
        assertFalse(Forge1201Transformer.forgeLanguageProvider(jar("META-INF/mods.toml", "modLoader", "lib/Mod.class", "x"), 0));
        assertFalse(Forge1201Transformer.forgeLanguageProvider(jar("META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader", "x"), 0),
                "a NeoForge language loader can run");
        assertFalse(Forge1201Transformer.forgeLanguageProvider(new byte[] {1, 2, 3}, 0), "an unreadable jar");
    }

    @Test
    void jarJarMetadataDropsTheEntriesOfDroppedJars() {
        String source = """
                {"jars":[
                  {"identifier":{"group":"a","artifact":"lang-all"},"version":{"range":"[4.11.0,)","artifactVersion":"4.11.0"},"path":"META-INF/jarjar/lang-all-4.11.0.jar"},
                  {"identifier":{"group":"b","artifact":"config"},"version":{"range":"[3.6,)","artifactVersion":"3.6"},"path":"META-INF/jarjar/config-3.6.jar"}
                ]}
                """;
        JsonArray jars = JsonParser.parseString(Forge1201Transformer.jarJarMetadata(source, java.util.Set.of("META-INF/jarjar/lang-all-4.11.0.jar")))
                .getAsJsonObject().getAsJsonArray("jars");
        assertEquals(1, jars.size());
        assertTrue(jars.toString().contains("config-3.6.jar"));
    }

    @Test
    void malformedJarJarMetadataIsPreservedForDiagnostics() {
        String malformed = "{not-json";
        assertEquals(malformed, Forge1201Transformer.jarJarMetadata(malformed));
    }
    @Test
    void aMetadataFreeLibraryThatNamesForgeClassesIsAForgeLibrary() throws Exception {
        assertTrue(Forge1201Transformer.forgeLibrary(jar("lib/Syncer.class", "net/minecraftforge/common/util/INBTSerializable")));
        assertTrue(Forge1201Transformer.forgeLibrary(jar("lib/Helper.class", "net/minecraft/world/entity/Entity")));
        assertFalse(Forge1201Transformer.forgeLibrary(jar("lib/Json.class", "java/util/List")), "a plain Java library");
        assertFalse(Forge1201Transformer.forgeLibrary(jar("META-INF/mods.toml", "modLoader", "lib/Mod.class", "net/minecraftforge/fml/common/Mod")),
                "a mod of its own is inspected as one");
    }

    @Test
    void theClassesOfNestedJarsAreSeenAsPeers() throws Exception {
        // a mod class extends a class of its own nested library, which extends a Minecraft class: the hierarchy has to see the library class
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(0);
        cw.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, "lib/effect/TEffect", null, "net/minecraft/world/effect/MobEffect", null);
        cw.visitEnd();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            out.putNextEntry(new java.util.zip.ZipEntry("lib/effect/TEffect.class"));
            out.write(cw.toByteArray());
            out.closeEntry();
        }
        java.util.Map<String, byte[]> other = new java.util.LinkedHashMap<>();
        other.put("META-INF/jars/lib-1.0.jar", bytes.toByteArray());
        other.put("assets/lib/other.jar", bytes.toByteArray()); // not a nested jar location
        Forge1201Transformer transformer = new Forge1201Transformer(new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(new java.util.HashMap<>()));
        var peers = transformer.nestedPeers(other);
        assertEquals(1, peers.size());
        assertEquals("net/minecraft/world/effect/MobEffect", peers.get("lib/effect/TEffect").superName);
        assertTrue(transformer.nestedPeers(java.util.Map.of("META-INF/jars/broken.jar", new byte[] {1, 2, 3})).isEmpty(), "an unreadable jar is skipped");
    }

    /**
     * Thermal Foundation carries Thermal Core (META-INF/jarjar), and Thermal Locomotion's minecart extends Thermal Core's: the scan another jar is translated
     * against has the nested jar's classes too, or that hierarchy ends in "unknown" and the subclass's {@code super.defineSynchedData()} kept its 1.20.1 form.
     */
    @Test
    void theScanForOtherJarsHasTheNestedJarsClasses(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        org.objectweb.asm.ClassWriter cart = new org.objectweb.asm.ClassWriter(0);
        cart.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "core/entity/AugmentedCart", null,
                "net/minecraft/world/entity/vehicle/AbstractMinecart", null);
        cart.visitEnd();
        org.objectweb.asm.ClassWriter own = new org.objectweb.asm.ClassWriter(0);
        own.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, "foundation/Mod", null, "java/lang/Object", null);
        own.visitEnd();
        byte[] core = jarOf(java.util.Map.of("core/entity/AugmentedCart.class", cart.toByteArray()));
        java.nio.file.Path path = dir.resolve("foundation.jar");
        java.nio.file.Files.write(path, jarOf(java.util.Map.of("foundation/Mod.class", own.toByteArray(), "META-INF/jarjar/core-1.0.jar", core)));
        Forge1201Transformer transformer = new Forge1201Transformer(new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(new java.util.HashMap<>()));
        org.kylepitcock.legacyconnector.loader.LegacyJar jar = new org.kylepitcock.legacyconnector.loader.LegacyJar(path);

        var scanned = transformer.scan(jar);

        var nested = scanned.stream().filter(i -> i.name.equals("core/entity/AugmentedCart")).findFirst().orElseThrow();
        assertEquals("net/minecraft/world/entity/vehicle/AbstractMinecart", nested.superName);
        assertTrue(scanned.stream().anyMatch(i -> i.name.equals("foundation/Mod")), "the jar's own classes stay");
        var names = transformer.peerNames(jar);
        assertTrue(names.contains("core/entity/AugmentedCart") && names.contains("foundation/Mod"),
                "the names the translation cache records match the scan: " + names);
    }

    private static byte[] jarOf(java.util.Map<String, byte[]> entries) throws java.io.IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            for (var e : new java.util.TreeMap<>(entries).entrySet()) {
                out.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void callsOfANestedLibrarysStoodInInvokerGoToTheHelper() throws Exception {
        // the nested library's mixin interface invokes PotionBrewing.addMix, which 1.21.1 lacks (the call table sends it to LegacyBrewing): its own
        // translation stands the invoker in and drops the interface from its config, so the enclosing mod's call of it must go to the helper as well
        String potion = "Lnet/minecraft/world/item/alchemy/Potion;";
        String desc = "(" + potion + "Lnet/minecraft/world/item/Item;" + potion + ")V";
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(0);
        cw.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT,
                "lib/mixin/BrewingInvoker", null, "java/lang/Object", null);
        var mixin = cw.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        var values = mixin.visitArray("value");
        values.visit(null, org.objectweb.asm.Type.getObjectType("net/minecraft/world/item/alchemy/PotionBrewing"));
        values.visitEnd();
        mixin.visitEnd();
        var mv = cw.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "callAddMix", desc, null, null);
        mv.visitAnnotation("Lorg/spongepowered/asm/mixin/gen/Invoker;", true).visitEnd();
        mv.visitCode();
        mv.visitTypeInsn(org.objectweb.asm.Opcodes.NEW, "java/lang/AssertionError");
        mv.visitInsn(org.objectweb.asm.Opcodes.DUP);
        mv.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
        mv.visitInsn(org.objectweb.asm.Opcodes.ATHROW);
        mv.visitMaxs(2, 3);
        mv.visitEnd();
        cw.visitEnd();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            out.putNextEntry(new java.util.zip.ZipEntry("lib/mixin/BrewingInvoker.class"));
            out.write(cw.toByteArray());
            out.closeEntry();
        }
        Mixin1201.Stats st = new Mixin1201.Stats();
        new Forge1201Transformer(new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(new java.util.HashMap<>()))
                .nestedStandIns(java.util.Map.of("META-INF/jarjar/lib-1.0.jar", bytes.toByteArray()), st);

        org.objectweb.asm.tree.ClassNode caller = new org.objectweb.asm.tree.ClassNode();
        caller.name = "mod/Potions";
        org.objectweb.asm.tree.MethodNode m = new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_STATIC, "init", "()V", null, null);
        for (int i = 0; i < 3; i++) m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
        org.objectweb.asm.tree.MethodInsnNode call = new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "lib/mixin/BrewingInvoker", "callAddMix", desc, true);
        m.instructions.add(call);
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
        caller.methods.add(m);
        Mixin1201.redirectStandIns(java.util.List.of(caller), st);

        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyBrewing", call.owner);
        assertEquals("addPotionMix", call.name);
        assertFalse(call.itf);
    }

    private static byte[] nested(String path, byte[] inner) throws java.io.IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            out.putNextEntry(new java.util.zip.ZipEntry("META-INF/MANIFEST.MF"));
            out.write("Manifest-Version: 1.0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new java.util.zip.ZipEntry(path));
            out.write(inner);
            out.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static byte[] jar(String... entries) throws java.io.IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(bytes)) {
            for (int i = 0; i < entries.length; i += 2) {
                out.putNextEntry(new java.util.zip.ZipEntry(entries[i]));
                out.write(entries[i + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
