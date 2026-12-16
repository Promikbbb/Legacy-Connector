package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The Forge 1.20.1 facade rewrites, rename tables and metadata conversion. */
class Forge1201ApiTest {
    private static final String CAP = "Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;";
    private static final String LAZY = "Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;";

    private static ClassNode with(MethodInsnNode call) {
        ClassNode node = new ClassNode();
        node.name = "my/Mod";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        return node;
    }

    private static MethodInsnNode firstCall(ClassNode node) {
        return (MethodInsnNode) node.methods.get(0).instructions.getFirst();
    }

    @Test
    void mapsKubeJs6ConsoleClassAndNestedTypesToKubeJs7() {
        Forge1201Transformer transformer = new Forge1201Transformer(ShimIndex.empty());

        assertEquals(
                "dev/latvian/mods/kubejs/script/ConsoleJS",
                transformer.mapClass("dev/latvian/mods/kubejs/util/ConsoleJS"));
        assertEquals(
                "dev/latvian/mods/kubejs/script/ConsoleJS$VarFunc",
                transformer.mapClass("dev/latvian/mods/kubejs/util/ConsoleJS$VarFunc"));

        // Only ConsoleJS moved; KubeJS 7 already keeps these types in script.
        assertEquals(
                "dev/latvian/mods/kubejs/script/ScriptType",
                transformer.mapClass("dev/latvian/mods/kubejs/script/ScriptType"));
        assertEquals(
                "dev/latvian/mods/kubejs/script/ConsoleLine",
                transformer.mapClass("dev/latvian/mods/kubejs/script/ConsoleLine"));
        assertEquals(
                "dev/latvian/mods/kubejs/util/LogType",
                transformer.mapClass("dev/latvian/mods/kubejs/util/LogType"));
    }

    @Test
    void nonClientEventsMovedByPackageOrNameAreMapped() {
        Forge1201Transformer transformer = new Forge1201Transformer(ShimIndex.empty());
        assertEquals("net/neoforged/neoforge/event/level/block/CropGrowEvent$Pre", transformer.mapClass("net/minecraftforge/event/level/BlockEvent$CropGrowEvent$Pre"));
        assertEquals("net/neoforged/neoforge/event/level/block/CropGrowEvent$Post", transformer.mapClass("net/minecraftforge/event/level/BlockEvent$CropGrowEvent$Post"));
        assertEquals("net/neoforged/neoforge/event/level/block/CreateFluidSourceEvent", transformer.mapClass("net/minecraftforge/event/level/BlockEvent$CreateFluidSourceEvent"));
        assertEquals("net/neoforged/neoforge/event/entity/living/SpawnClusterSizeEvent", transformer.mapClass("net/minecraftforge/event/entity/living/LivingPackSizeEvent"));
    }

    @Test
    void mapsLegacyKotlinForForgeContextToNeoForgeContext() {
        Forge1201Transformer transformer = new Forge1201Transformer(ShimIndex.empty());

        assertEquals("thedarkcolour/kotlinforforge/neoforge/KotlinModLoadingContext",
                transformer.mapClass("thedarkcolour/kotlinforforge/KotlinModLoadingContext"));
        assertEquals("thedarkcolour/kotlinforforge/neoforge/KotlinModLoadingContext$Companion",
                transformer.mapClass("thedarkcolour/kotlinforforge/KotlinModLoadingContext$Companion"));
    }

    @Test
    void modLauncherNamingServiceGoesToTheStandIn() {
        // modlauncher 11 has neither class; a mixin that names INameMappingService.Domain.FIELD must link to the layer's copy
        Forge1201Transformer transformer = new Forge1201Transformer(ShimIndex.empty());
        assertEquals("legacyconnector/v1_20_1/cpw/mods/modlauncher/api/INameMappingService",
                transformer.mapClass("cpw/mods/modlauncher/api/INameMappingService"));
        assertEquals("legacyconnector/v1_20_1/cpw/mods/modlauncher/api/INameMappingService$Domain",
                transformer.mapClass("cpw/mods/modlauncher/api/INameMappingService$Domain"));
    }

    @Test
    void preservesDynamicConstantsInInvokeDynamicBootstrapArguments(@TempDir Path temp) throws Exception {
        String owner = getClass().getPackageName().replace('.', '/') + "/DynamicConstantFixture";
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        var method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "message", "()Ljava/lang/String;", null, null);
        var constant = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/ConstantBootstraps", "explicitCast",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;Ljava/lang/Object;)Ljava/lang/Object;", false);
        var concat = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/StringConcatFactory", "makeConcatWithConstants",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;", false);
        method.visitCode();
        method.visitLdcInsn("Legacy");
        method.visitInvokeDynamicInsn("makeConcatWithConstants", "(Ljava/lang/String;)Ljava/lang/String;", concat,
                new ConstantDynamic("recipe", "Ljava/lang/String;", constant, "\u0001 Connector"));
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();

        Path input = temp.resolve("fixture.jar");
        Path output = temp.resolve("translated.jar");
        String entryName = owner + ".class";
        try (var jar = new JarOutputStream(Files.newOutputStream(input))) {
            jar.putNextEntry(new JarEntry(entryName));
            jar.write(writer.toByteArray());
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        var result = new Forge1201Transformer(ShimIndex.empty()).transform(legacy, output);
        try (var jar = new JarFile(output.toFile())) {
            var entry = jar.getJarEntry(entryName);
            assertTrue(entry != null, result.notes.toString());
            try (var stream = jar.getInputStream(entry)) {
                Class<?> translated = MethodHandles.lookup().defineClass(stream.readAllBytes());
                assertEquals("Legacy Connector", translated.getMethod("message").invoke(null));
            }
        }
    }

    @Test
    void tableLoadsAndLinesAreClean() {
        Map<String, String> table = ForgeApiRewrites1201.table();
        assertFalse(table.isEmpty());
        for (var e : table.entrySet()) {
            assertFalse(e.getKey().contains("\r") || e.getValue().contains("\r"), "carriage return in " + e.getKey());
            assertTrue(e.getKey().indexOf('(') > 0, e.getKey());
        }
    }

    @Test
    void instanceCallGetsItsReceiverFirst() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/neoforged/neoforge/registries/DeferredHolder", "isPresent", "()Z", false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode call = firstCall(node);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", call.owner);
        assertEquals("holderIsPresent", call.name);
        assertEquals("(Lnet/neoforged/neoforge/registries/DeferredHolder;)Z", call.desc);
    }

    @Test
    void legacySpriteSourceRegistrationUsesTheClientAdapter() {
        String descriptor = "(Ljava/lang/String;Lcom/mojang/serialization/Codec;)Lnet/minecraft/client/renderer/texture/atlas/SpriteSourceType;";
        ClassNode fixture = new ClassNode();
        fixture.name = "my/SpriteSource";
        fixture.superName = "java/lang/Object";
        MethodNode init = new MethodNode(Opcodes.ACC_STATIC, "register", "()V", null, null);
        init.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("example:custom_sprite"));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/resources/ResourceLocation", "parse",
                "(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;", false));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/resources/ResourceLocation", "toString",
                "()Ljava/lang/String;", false));
        init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ACONST_NULL));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/client/renderer/texture/atlas/SpriteSources",
                "register", descriptor, false));
        init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxStack = 2;
        fixture.methods.add(init);
        Mc1201Tables tables = Mc1201Tables.load();
        var counts = Mc1201Migration.apply(fixture, new Mc1201Hierarchy(), tables);
        assertTrue(counts.calls > 0);
        MethodInsnNode rewritten = null;
        for (var instruction : init.instructions) if (instruction instanceof MethodInsnNode call
                && call.name.equals("registerSpriteSource")) rewritten = call;
        assertTrue(rewritten != null, "the SpriteSources call must route through the namespace-aware adapter");
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ClientCompat", rewritten.owner);
        assertEquals(descriptor, rewritten.desc);
    }

    @Test
    void listenerLambdaStoredBeforeRegistrationKeepsItsEventType() {
        ClassNode node = new ClassNode();
        node.name = "my/Events";
        node.superName = "java/lang/Object";
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "register", "()V", null, null);
        String event = "net/neoforged/neoforge/client/event/RecipesUpdatedEvent";
        Handle metafactory = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Handle implementation = new Handle(Opcodes.H_INVOKESTATIC, "my/Events", "onReload", "(L" + event + ";)V", false);
        method.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "()Ljava/util/function/Consumer;", metafactory,
                Type.getMethodType("(Ljava/lang/Object;)V"), implementation, Type.getMethodType("(L" + event + ";)V")));
        method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, 0));
        method.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, "my/Events", "BUS", "Lnet/neoforged/bus/api/IEventBus;"));
        method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/neoforged/bus/api/IEventBus", "addListener",
                "(Ljava/util/function/Consumer;)V", true));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxStack = 2;
        method.maxLocals = 1;
        node.methods.add(method);

        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode rewritten = null;
        org.objectweb.asm.tree.LdcInsnNode eventClass = null;
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.name.equals("addListenerSafeTyped")) rewritten = call;
            if (instruction instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst.equals(Type.getObjectType(event))) eventClass = ldc;
        }
        assertTrue(rewritten != null);
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", rewritten.owner);
        assertEquals("(Lnet/neoforged/bus/api/IEventBus;Ljava/util/function/Consumer;Ljava/lang/Class;)V", rewritten.desc);
        assertTrue(eventClass != null);
    }

    @Test
    void erasedStaticListenerUsesEventParameterAfterCapturedEvent() {
        ClassNode node = new ClassNode();
        node.name = "my/Events";
        node.superName = "java/lang/Object";
        String bus = "net/neoforged/bus/api/IEventBus";
        String captured = "Lmy/CapturedEvent;";
        String event = "Lmy/ListenerEvent;";
        MethodNode method = new MethodNode(Opcodes.ACC_STATIC, "register", "(L" + bus + ";" + captured + ")V", null, null);
        Handle metafactory = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Handle implementation = new Handle(Opcodes.H_INVOKESTATIC, node.name, "onEvent", "(" + captured + event + ")V", false);
        method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        Type erased = Type.getMethodType("(Ljava/lang/Object;)V");
        method.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "(" + captured + ")Ljava/util/function/Consumer;",
                metafactory, erased, implementation, erased));
        MethodInsnNode registration = new MethodInsnNode(Opcodes.INVOKEINTERFACE, bus, "addListener", "(Ljava/util/function/Consumer;)V", true);
        method.instructions.add(registration);
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(method);

        assertEquals(1, ForgeApiRewrites1201.apply(node));
        assertEquals("addListenerSafeTyped", registration.name);
        assertEquals(Type.getType(event), ((org.objectweb.asm.tree.LdcInsnNode) registration.getPrevious()).cst);
    }

    @Test
    void methodReferenceToAnAnyReceiverRuleGoesToItsHelper() {
        // FriendlyByteBuf::readRegistryId as a FriendlyByteBuf.Reader: the handle, like a call, goes to the helper taking any receiver
        String buf = "net/minecraft/network/FriendlyByteBuf";
        Handle metafactory = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Handle reference = new Handle(Opcodes.H_INVOKEINTERFACE, "net/neoforged/neoforge/common/extensions/IFriendlyByteBufExtension", "readRegistryId", "()Ljava/lang/Object;", true);
        ClassNode node = new ClassNode();
        node.name = "my/Mod";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "()L" + buf + "$Reader;", metafactory,
                Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), reference, Type.getType("(L" + buf + ";)Ljava/lang/Object;")));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        Handle redirected = (Handle) ((org.objectweb.asm.tree.InvokeDynamicInsnNode) m.instructions.getFirst()).bsmArgs[1];
        assertEquals(Opcodes.H_INVOKESTATIC, redirected.getTag());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", redirected.getOwner());
        assertEquals("readRegistryIdAny", redirected.getName());
        assertEquals("(Ljava/lang/Object;)Ljava/lang/Object;", redirected.getDesc());
    }

    @Test
    void guardedForgeFieldLookupIsToldWhatItsGuardCatches() {
        // a static block's ObfuscationReflectionHelper.findField(EventBus.class, "busID") guarded by catch (IllegalAccessException)
        ClassNode node = new ClassNode();
        node.name = "my/Mod";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        var start = new org.objectweb.asm.tree.LabelNode();
        var end = new org.objectweb.asm.tree.LabelNode();
        var handler = new org.objectweb.asm.tree.LabelNode();
        var done = new org.objectweb.asm.tree.LabelNode();
        m.instructions.add(start);
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getObjectType("net/neoforged/bus/EventBus")));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("busID"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/neoforged/fml/util/ObfuscationReflectionHelper", "findField",
                "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(end);
        m.instructions.add(new org.objectweb.asm.tree.JumpInsnNode(Opcodes.GOTO, done));
        m.instructions.add(handler);
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(done);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/IllegalAccessException"));
        node.methods.add(m);
        assertEquals(1, GuardedLookups1201.apply(node));
        MethodInsnNode call = null;
        for (var i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode c) call = c;
        assertEquals(GuardedLookups1201.HELPER, call.owner);
        assertEquals("(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/reflect/Field;", call.desc);
        assertEquals("java/lang/IllegalAccessException", ((org.objectweb.asm.tree.LdcInsnNode) call.getPrevious()).cst);
        // an unguarded lookup stays NeoForge's
        assertEquals(0, GuardedLookups1201.apply(with(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/neoforged/fml/util/ObfuscationReflectionHelper", "findField",
                "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;", false))));
    }

    @Test
    void getCapabilityOnAnyReceiverGoesToTheCapabilityHelper() {
        String desc = "(" + CAP + "Lnet/minecraft/core/Direction;)" + LAZY;
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/level/block/entity/BlockEntity", "getCapability", desc, false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode call = firstCall(node);
        assertEquals("legacyconnector/v1_20_1/Caps1201", call.owner);
        assertEquals("getCapability", call.name);
        assertEquals("(Ljava/lang/Object;" + CAP + "Lnet/minecraft/core/Direction;)" + LAZY, call.desc);
    }

    @Test
    void staticCallThroughAModSubclassReachesTheRuleOfTheMinecraftClass() {
        // a ShapedRecipe subclass calls the inherited 1.20.1 static itemStackFromJson(json) unqualified: javac names the subclass as the owner
        String desc = "(Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/ItemStack;";
        ClassNode strict = new ClassNode();
        strict.name = "my/StrictShapedRecipe";
        strict.superName = "net/minecraft/world/item/crafting/ShapedRecipe";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC, "my/StrictShapedRecipe", "itemStackFromJson", desc, false));
        assertEquals(1, ForgeApiRewrites1201.apply(node, java.util.Set.<String>of()::contains, (o, d) -> false, new Mc1201Hierarchy().add(strict).add(node)));
        MethodInsnNode call = firstCall(node);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", call.owner);
        assertEquals("itemStackFromJson", call.name);
        assertEquals(desc, call.desc);
    }

    @Test
    void staticMethodTheModSubclassDeclaresItselfIsLeftAlone() {
        String desc = "(Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/ItemStack;";
        ClassNode own = new ClassNode();
        own.name = "my/OwnShapedRecipe";
        own.superName = "net/minecraft/world/item/crafting/ShapedRecipe";
        own.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "itemStackFromJson", desc, null, null));
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC, "my/OwnShapedRecipe", "itemStackFromJson", desc, false));
        assertEquals(0, ForgeApiRewrites1201.apply(node, java.util.Set.<String>of()::contains, (o, d) -> false, new Mc1201Hierarchy().add(own).add(node)));
        assertEquals("my/OwnShapedRecipe", firstCall(node).owner);
    }

    @Test
    void getCapabilityOfAModClassThatDeclaresItWithOneArgumentIsLeftAlone() {
        // Thermal Dynamics' Grid answers getCapability(cap) itself and is no provider: NeoForge's lookup knows nothing of it (the duct had no energy capability)
        String desc = "(" + CAP + ")" + LAZY;
        ClassNode grid = new ClassNode();
        grid.name = "my/Grid";
        grid.superName = "java/lang/Object";
        grid.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "getCapability", desc, null, null));
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "my/Grid", "getCapability", desc, false));
        assertEquals(0, ForgeApiRewrites1201.apply(node, java.util.Set.<String>of()::contains, (o, d) -> false, new Mc1201Hierarchy().add(grid).add(node)));
        assertEquals("my/Grid", firstCall(node).owner);
    }

    @Test
    void superCallOfAMinecraftParentUsesTheSuperHelper() {
        String desc = "(" + CAP + "Lnet/minecraft/core/Direction;)" + LAZY;
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/world/level/block/entity/BlockEntity", "getCapability", desc, false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        assertEquals("superGetCapability", firstCall(node).name);
    }

    @Test
    void superCallOfAModParentIsLeftAlone() {
        String desc = "(" + CAP + "Lnet/minecraft/core/Direction;)" + LAZY;
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, "my/BaseBlockEntity", "getCapability", desc, false));
        assertEquals(0, ForgeApiRewrites1201.apply(node));
    }

    @Test
    void aClassThatDeclaresGetCapabilityBecomesAProvider() {
        ClassNode node = new ClassNode();
        node.name = "my/Be";
        node.superName = "net/minecraft/world/level/block/entity/BlockEntity";
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "getCapability", ForgeApiRewrites1201.GET_CAPABILITY_DESC, null, null));
        assertTrue(ForgeApiRewrites1201.markProviders(node));
        assertTrue(node.interfaces.contains(ForgeApiRewrites1201.PROVIDER));
        assertFalse(ForgeApiRewrites1201.markProviders(node), "only once");
    }

    @Test
    void cancellationCallsOnNeoForgeEventsGoThroughTheHelper() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/neoforged/neoforge/event/entity/player/PlayerInteractEvent$EntityInteract", "setCanceled", "(Z)V", false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode call = firstCall(node);
        assertEquals("eventSetCanceled", call.name);
        assertEquals("(Ljava/lang/Object;Z)V", call.desc);
        // a mod's own event keeps the call: its class implements ICancellableEvent
        ClassNode own = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "my/MyEvent", "setCanceled", "(Z)V", false));
        assertEquals(0, ForgeApiRewrites1201.apply(own));
    }

    /**
     * A library's event contract interface declares isCanceled/setCanceled, which Forge's Event implemented for every event class: the class gets them
     * (answered by the helper); a class marked cancelable keeps ICancellableEvent's, and a class without such an interface gets nothing.
     */
    @Test
    void anEventContractInterfaceGetsForgesCancelMethods() {
        ClassNode contract = new ClassNode();
        contract.name = "lib/EventContract";
        contract.superName = "java/lang/Object";
        contract.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        contract.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "isCanceled", "()Z", null, null));
        contract.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "setCanceled", "(Z)V", null, null));
        ClassNode event = new ClassNode();
        event.name = "lib/LibEvent";
        event.superName = "net/neoforged/bus/api/Event";
        event.interfaces.add("lib/EventContract");
        ClassNode child = new ClassNode();
        child.name = "lib/CancelableLibEvent";
        child.superName = "lib/LibEvent";
        ClassNode plain = new ClassNode();
        plain.name = "lib/PlainEvent";
        plain.superName = "net/neoforged/bus/api/Event";
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(contract).add(event).add(child).add(plain);

        assertEquals(2, ForgeApiRewrites1201.addEventContract(event, h));
        for (MethodNode m : event.methods) {
            MethodInsnNode call = null;
            for (var insn : m.instructions) if (insn instanceof MethodInsnNode c) call = c;
            assertEquals(ForgeApiRewrites1201.HELPERS, call.owner);
            assertEquals(m.name.equals("isCanceled") ? "legacyEventIsCanceled" : "legacyEventSetCanceled", call.name);
            assertEquals("(Ljava/lang/Object;" + m.desc.substring(1), call.desc);
        }
        assertEquals(0, ForgeApiRewrites1201.addEventContract(child, h), "the parent's methods answer");
        assertEquals(0, ForgeApiRewrites1201.addEventContract(plain, h), "no contract");
        assertEquals(0, ForgeApiRewrites1201.addEventContract(contract, h), "never on the interface");
    }

    private static final String RESULT_DESC ="(Llegacyconnector/v1_20_1/net/minecraftforge/eventbus/api/Event$Result;)V";

    /** A mod event's own {@code setResult} that calls {@code super.setResult(result)}: NeoForge's Event has no such method, the super call goes to the helper. */
    @Test
    void aSuperCallToEventSetResultGoesThroughTheHelper() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/neoforged/bus/api/Event", "setResult", RESULT_DESC, false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode call = firstCall(node);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("eventSetResult", call.name);
        assertEquals("(Ljava/lang/Object;" + RESULT_DESC.substring(1), call.desc);
    }

    /**
     * Events of another jar of the set (a library's screen events that this jar's listeners cancel) reach the rules like the jar's own; an event class that
     * declares the method itself keeps its own method.
     */
    @Test
    void eventsOfOtherJarsReachTheRulesUnlessTheyDeclareTheMethod() {
        ClassNode plain = new ClassNode();
        plain.name = "lib/ClickEvent";
        plain.superName = "net/neoforged/bus/api/Event";
        ClassNode own = new ClassNode();
        own.name = "lib/ResultEvent";
        own.superName = "net/neoforged/bus/api/Event";
        own.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "setResult", RESULT_DESC, null, null));
        java.util.function.Predicate<String> events = java.util.Set.of("lib/ClickEvent", "lib/ResultEvent")::contains;

        ClassNode cancel = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "lib/ClickEvent", "setCanceled", "(Z)V", false));
        assertEquals(1, ForgeApiRewrites1201.apply(cancel, events, (o, d) -> false, new Mc1201Hierarchy().add(plain).add(cancel)));
        assertEquals("eventSetCanceled", firstCall(cancel).name);

        ClassNode result = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "lib/ResultEvent", "setResult", RESULT_DESC, false));
        assertEquals(0, ForgeApiRewrites1201.apply(result, events, (o, d) -> false, new Mc1201Hierarchy().add(own).add(result)));
        assertEquals("lib/ResultEvent", firstCall(result).owner);
    }

    private static final String TANK = "net/neoforged/neoforge/fluids/capability/templates/FluidTank";
    private static final String TANK_READ = "(Lnet/minecraft/nbt/CompoundTag;)L" + TANK + ";";

    /**
     * A mod tank that inherits FluidTank's 1.20.1 {@code readFromNBT(tag)} and calls it on itself, and a subclass of that tank whose override calls
     * {@code super.readFromNBT(tag)}: both reach the FluidTank rule, the super call its non-virtual base helper (the override must not be re-entered).
     */
    @Test
    void anInheritedTankReadThroughModClassesReachesTheRule() {
        ClassNode comp = new ClassNode();
        comp.name = "my/TankComponent";
        comp.superName = TANK;
        ClassNode sided = new ClassNode();
        sided.name = "my/SidedTank";
        sided.superName = "my/TankComponent";
        sided.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "readFromNBT", TANK_READ, null, null));
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(comp).add(sided);

        ClassNode virtual = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "my/TankComponent", "readFromNBT", TANK_READ, false));
        assertEquals(1, ForgeApiRewrites1201.apply(virtual, java.util.Set.<String>of()::contains, (o, d) -> false, h.add(virtual)));
        assertEquals("tankRead", firstCall(virtual).name);

        ClassNode superCall = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, "my/TankComponent", "readFromNBT", TANK_READ, false));
        assertEquals(1, ForgeApiRewrites1201.apply(superCall, java.util.Set.<String>of()::contains, (o, d) -> o.equals("my/TankComponent"), h.add(superCall)));
        assertEquals("superTankRead", firstCall(superCall).name);
        assertEquals(Opcodes.INVOKESTATIC, firstCall(superCall).getOpcode());
    }

    /**
     * A tank component that also implements the layer's facade {@code INBTSerializable}: the facade class is the host side, so a call of Forge's
     * {@code writeToNBT(CompoundTag)} through the component still reaches the tank rule (the facade left the answer UNKNOWN: NoSuchMethodError on save).
     */
    @Test
    void anInheritedTankWriteThroughAClassWithAFacadeInterfaceReachesTheRule() {
        String facade = "legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTSerializable";
        ClassNode comp = new ClassNode();
        comp.name = "my/FacadeTank";
        comp.superName = TANK;
        comp.interfaces = new java.util.ArrayList<>(java.util.List.of(facade));
        var shim = new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(new java.util.HashMap<>(java.util.Map.of(facade,
                new org.kylepitcock.legacyconnector.loader.shim.ClassInfo(facade, "java/lang/Object", java.util.List.of(), Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT))));
        Mc1201Hierarchy h = new Mc1201Hierarchy().shim(shim).add(comp);
        String write = "(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;";
        ClassNode virtual = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "my/FacadeTank", "writeToNBT", write, false));
        assertEquals(1, ForgeApiRewrites1201.apply(virtual, java.util.Set.<String>of()::contains, (o, d) -> false, h.add(virtual)));
        assertEquals("tankWrite", firstCall(virtual).name);
    }

    /** JourneyMap compares {@code event.getPhase()} with HIGHEST in a listener subscribed at HIGHEST: there the phase is the annotation's priority. */
    @Test
    void getPhaseInASubscribedMethodIsItsOwnPriority() {
        String post = "net/neoforged/neoforge/client/event/RenderGuiLayerEvent$Post";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, post, "getPhase", "()Lnet/neoforged/bus/api/EventPriority;", false));
        MethodNode m = node.methods.get(0);
        org.objectweb.asm.tree.AnnotationNode sub = new org.objectweb.asm.tree.AnnotationNode("Lnet/neoforged/bus/api/SubscribeEvent;");
        sub.values = new java.util.ArrayList<>(List.of("priority", new String[] {"Lnet/neoforged/bus/api/EventPriority;", "HIGHEST"}));
        m.visibleAnnotations = new java.util.ArrayList<>(List.of(sub));

        assertEquals(1, ForgeApiRewrites1201.apply(node));

        assertEquals(Opcodes.POP, m.instructions.getFirst().getOpcode(), "the event is dropped");
        var read = (org.objectweb.asm.tree.FieldInsnNode) m.instructions.getFirst().getNext();
        assertEquals("net/neoforged/bus/api/EventPriority", read.owner);
        assertEquals("HIGHEST", read.name);
        // no priority in the annotation: NORMAL; no annotation at all: the helper
        sub.values = null;
        ClassNode plain = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, post, "getPhase", "()Lnet/neoforged/bus/api/EventPriority;", false));
        plain.methods.get(0).visibleAnnotations = new java.util.ArrayList<>(List.of(sub));
        ForgeApiRewrites1201.apply(plain);
        assertEquals("NORMAL", ((org.objectweb.asm.tree.FieldInsnNode) plain.methods.get(0).instructions.getFirst().getNext()).name);
        ClassNode helper = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, post, "getPhase", "()Lnet/neoforged/bus/api/EventPriority;", false));
        assertEquals(1, ForgeApiRewrites1201.apply(helper));
        assertEquals("eventGetPhase", firstCall(helper).name);
        assertEquals("(Ljava/lang/Object;)Lnet/neoforged/bus/api/EventPriority;", firstCall(helper).desc);
    }

    /** Modonomicon splits its book data with Forge's VanillaPacketSplitter; NeoForge splits on the connection, so the call goes to the stand-in. */
    @Test
    void vanillaPacketSplitterAppendGoesToTheTail() {
        String desc = "(Lnet/minecraft/network/ConnectionProtocol;Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/network/protocol/Packet;Ljava/util/List;)V";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/neoforged/neoforge/network/filters/VanillaPacketSplitter", "appendPackets", desc, false));
        assertEquals(1, ForgeApiRewrites1201.apply(node));
        assertEquals("legacyconnector/v1_20_1/ForgeApiTail1201", firstCall(node).owner);
        assertEquals("vanillaPacketSplitterAppend", firstCall(node).name);
        assertEquals(desc, firstCall(node).desc);
    }

    @Test
    void anItemThatDeclaresInitCapabilitiesGetsTheInitInterface() {
        ClassNode node = new ClassNode();
        node.name = "my/Item";
        node.superName = "net/minecraft/world/item/Item";
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "initCapabilities", ForgeApiRewrites1201.INIT_CAPABILITIES_DESC, null, null));
        assertTrue(ForgeApiRewrites1201.markProviders(node));
        assertTrue(node.interfaces.contains(ForgeApiRewrites1201.INIT_CAPABILITIES));
        assertFalse(node.interfaces.contains(ForgeApiRewrites1201.PROVIDER));
    }

    /** GTCEu's IComponentItem: the items take initCapabilities as the interface's default method and declare none, so the interface is marked. */
    @Test
    void anInterfaceWithADefaultInitCapabilitiesGetsTheInitInterface() {
        ClassNode node = new ClassNode();
        node.name = "my/ComponentItemLike";
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        node.superName = "java/lang/Object";
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "initCapabilities", ForgeApiRewrites1201.INIT_CAPABILITIES_DESC, null, null));
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "getCapability", ForgeApiRewrites1201.GET_CAPABILITY_DESC, null, null));
        assertTrue(ForgeApiRewrites1201.markProviders(node));
        assertTrue(node.interfaces.contains(ForgeApiRewrites1201.INIT_CAPABILITIES));
        assertFalse(node.interfaces.contains(ForgeApiRewrites1201.PROVIDER), "providers stay classes");
    }

    @Test
    void attachCapabilitiesHandlerWithATypeArgumentGetsAGuard() {
        ClassNode node = new ClassNode();
        node.name = "my/Events";
        node.superName = "java/lang/Object";
        String event = AttachGuards1201.EVENT;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "attach", "(L" + event + ";)V", "(L" + event + "<Lnet/minecraft/world/entity/Entity;>;)V", null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        MethodNode plain = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "other", "(L" + event + ";)V", null, null);
        plain.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(plain);
        MethodNode ctor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(L" + event + ";)V", "(L" + event + "<Lnet/minecraft/world/entity/Entity;>;)V", null);
        ctor.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(ctor);
        assertEquals(1, AttachGuards1201.apply(node, java.util.Set.of()), "a constructor takes no guard (it cannot return before super)");
        assertEquals(1, ctor.instructions.size());
        assertEquals(7, m.instructions.size(), "aload, getObject, instanceof, ifne, return, label, then the original return");
        assertEquals(1, plain.instructions.size());
        assertEquals("net/minecraft/world/entity/Entity", AttachGuards1201.typeArgument("(L" + event + "<Lnet/minecraft/world/entity/Entity;>;)V", 0));
        assertEquals(null, AttachGuards1201.typeArgument("(Ljava/lang/String;L" + event + "<Lnet/minecraft/world/entity/Entity;>;)V", 0));
        assertEquals("net/minecraft/world/item/ItemStack", AttachGuards1201.typeArgument("(Ljava/lang/String;L" + event + "<Lnet/minecraft/world/item/ItemStack;>;)V", 1));
    }

    @Test
    void modsTomlGetsTheMixinConfigsOfTheManifest() {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("MixinConfigs", "a.mixins.json, b.mixins.json");
        assertEquals(List.of("a.mixins.json", "b.mixins.json"), Forge1201Transformer.mixinConfigs(manifest));
        String toml = Forge1201Transformer.modsToml("modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"x\"\n", List.of("a.mixins.json"));
        assertTrue(toml.contains("loaderVersion=\"[1,)\""), toml);
        assertTrue(toml.contains("[[mixins]]\nconfig=\"a.mixins.json\""), toml);
    }

    @Test
    void stripRefmapKeepsTheJsonValidWhateverTheKeyOrder() {
        assertEquals("{\"package\":\"p\"}", Forge1201Transformer.stripRefmap("{\"package\":\"p\",\"refmap\":\"r.json\"}"));
        assertEquals("{\"package\":\"p\"}", Forge1201Transformer.stripRefmap("{\"refmap\":\"r.json\",\"package\":\"p\"}"));
    }

    @Test
    void nestedMixinExtrasIsDroppedFromTheJarJarMetadata() {
        String json = "{\"jars\":[{\"identifier\":{\"group\":\"g\",\"artifact\":\"mixinextras-forge\"},\"path\":\"META-INF/jarjar/mixinextras-forge-0.3.6.jar\"},"
                + "{\"identifier\":{\"group\":\"g\",\"artifact\":\"spectrelib-forge\"},\"path\":\"META-INF/jarjar/spectrelib-forge-1.jar\"}]}";
        String out = Forge1201Transformer.jarJarMetadata(json);
        assertFalse(out.contains("mixinextras"), out);
        assertTrue(out.contains("spectrelib"), out);
    }

    @Test
    void renameTablesHaveNoCarriageReturnsAndSensibleTargets() throws IOException {
        for (String f : List.of("forge-event-renames.tsv", "forge-fml-renames.tsv", "forge-curated-renames.tsv", "forge-call-rewrites.tsv", "forge-members.tsv")) {
            try (InputStream in = Forge1201ApiTest.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.20.1/" + f)) {
                assertTrue(in != null, f);
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    String[] a = l.split("\t");
                    assertEquals(f.equals("forge-members.tsv") ? 3 : 2, a.length, f + ": " + l);
                    if (!f.equals("forge-call-rewrites.tsv") && !f.equals("forge-members.tsv")) {
                        if (!f.equals("forge-curated-renames.tsv") || a[0].startsWith("net/minecraftforge/")) {
                            assertTrue(a[1].startsWith("net/neoforged/"), f + ": " + l);
                        }
                    }
                }
            }
        }
    }

    @Test
    void forgeModResourcePackFactoryCallUsesTheConcreteLegacyFacade() {
        String descriptor = "(Lnet/neoforged/neoforgespi/language/IModFileInfo;)"
                + "Llegacyconnector/v1_20_1/net/minecraftforge/resource/PathPackResources;";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC,
                "net/neoforged/neoforge/resource/ResourcePackLoader", "createPackForMod", descriptor, false));

        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode rewritten = firstCall(node);
        assertEquals(Opcodes.INVOKESTATIC, rewritten.getOpcode());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", rewritten.owner);
        assertEquals("createPackForMod", rewritten.name);
        assertEquals(descriptor, rewritten.desc);
    }

    @Test
    void mavenArtifactVersionStringUsesTheForgeCompatibilityHelper() {
        String descriptor = "(Lorg/apache/maven/artifact/versioning/ArtifactVersion;)Ljava/lang/String;";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC,
                "net/neoforged/neoforge/common/util/MavenVersionStringHelper", "artifactVersionToString", descriptor, false));

        assertEquals(1, ForgeApiRewrites1201.apply(node));
        MethodInsnNode rewritten = firstCall(node);
        assertEquals(Opcodes.INVOKESTATIC, rewritten.getOpcode());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201", rewritten.owner);
        assertEquals("artifactVersionToString", rewritten.name);
        assertEquals(descriptor, rewritten.desc);
    }

}
