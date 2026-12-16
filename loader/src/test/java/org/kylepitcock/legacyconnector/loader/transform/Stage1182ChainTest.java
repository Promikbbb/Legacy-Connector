package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Forward stage B (1.18.2 to 1.19.2): chain selection and the Forge 40 class and member renames. */
class Stage1182ChainTest {
    private static Forge1201Transformer transformer(LegacyVersion source) {
        Forge1201Transformer t = new Forge1201Transformer(new ShimIndex(new java.util.HashMap<>()));
        LegacyJar j = new LegacyJar(Path.of("x.jar"));
        j.version = LegacyVersion.V1_20_1;
        j.sourceVersion = source;
        t.useSourceOf(j);
        return t;
    }

    @Test
    void jarSourceSelectsTheLongerChain() {
        LegacyJar j = new LegacyJar(Path.of("x.jar"));
        j.version = LegacyVersion.V1_20_1;
        j.sourceVersion = LegacyVersion.V1_18_2;
        assertEquals("1.18.2", Forge1201Transformer.sourceOf(j));
        assertEquals(List.of(ForwardStage.B_1182, ForwardStage.C_1192, ForwardStage.D_1201), ForwardStage.chainFrom("1.18.2"));
    }

    @Test
    void forgeClassesOnlyApplyToOlderJars() {
        assertTrue(Forge1201Transformer.forgeClasses("1.20.1").isEmpty());
        Map<String, String> b = Forge1201Transformer.forgeClasses("1.18.2");
        assertEquals("net/minecraftforge/event/level/BlockEvent", b.get("net/minecraftforge/event/world/BlockEvent"));
        assertEquals("net/minecraftforge/event/TickEvent$LevelTickEvent", b.get("net/minecraftforge/event/TickEvent$WorldTickEvent"));
        // every row names a Forge class on the left, and no row maps a class onto itself (composeRenames drops those)
        for (var e : b.entrySet()) {
            assertTrue(e.getKey().startsWith("net/minecraftforge/"), e.getKey());
            // or the erased entry interface, or an event the layer posts in place of one Forge 41 removed (v1_18_2/client), or the game class a
            // Forge wrapper became (stage C: DataSerializerEntry is the EntityDataSerializer it wrapped)
            assertTrue(e.getValue().startsWith("net/minecraftforge/") || e.getValue().equals("java/lang/Object")
                    || e.getValue().startsWith("org/kylepitcock/legacyconnector/v1_18_2/") || e.getValue().startsWith("net/minecraft/"), e.getValue());
            assertTrue(!e.getKey().equals(e.getValue()), e.getKey());
        }
    }

    @Test
    void forgeWorldPresetBecomesTheLayersStandIn() {
        // Forge 40's world type entry class (dropped in Forge 41): libraries compare the last registry event's type with it
        Forge1201Transformer older = transformer(LegacyVersion.V1_18_2);
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/world/ForgeWorldPreset1182", older.mapClass("net/minecraftforge/common/world/ForgeWorldPreset"));
    }

    @Test
    void aForge40ClassMapsAsItsForge47NameDoes() {
        Forge1201Transformer older = transformer(LegacyVersion.V1_18_2);
        Forge1201Transformer current = transformer(null);
        // nested classes follow their renamed outer class
        assertEquals(current.mapClass("net/minecraftforge/event/level/BlockEvent$BreakEvent"),
                older.mapClass("net/minecraftforge/event/world/BlockEvent$BreakEvent"));
        assertEquals(current.mapClass("net/minecraftforge/event/entity/EntityJoinLevelEvent"),
                older.mapClass("net/minecraftforge/event/entity/EntityJoinWorldEvent"));
        // a 1.20.1 jar keeps its own reading of the same name
        assertEquals(current.mapClass("net/minecraftforge/event/world/BlockEvent"), current.mapClass("net/minecraftforge/event/world/BlockEvent"));
        assertEquals("net/minecraftforge/event/world/BlockEvent", current.olderForgeClass("net/minecraftforge/event/world/BlockEvent"));
    }

    /** ATM7 run 99: 1.18.2's ServerLevel.getStructureManager() (templates) keeps its name; 1.19's structureManager() is the structure start manager. */
    @Test
    void theTemplateManagerGetterKeepsItsName() {
        String key = "net/minecraft/server/level/ServerLevel.getStructureManager()Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureManager;";
        for (String source : List.of("1.18.2", "1.17.1", "1.16.5")) {
            String renamed = Mc1201Tables.forSource(source).members.get(key);
            assertTrue(renamed == null || renamed.equals("getStructureManager"), source + ": " + renamed);
        }
    }

    /** ATM7 run 100: an accessor for 1.18.2's WorldGenRegion.structureFeatureManager (1.19: structureManager) named no field. */
    @Test
    void theWorldGenRegionStructureFieldFollowsItsRename() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        assertEquals("structureManager", t.renamedMember("net/minecraft/server/level/WorldGenRegion", "structureFeatureManager", ":Lnet/minecraft/world/level/StructureFeatureManager;"));
        assertEquals("structureManager", t.renamedMember("net/minecraft/server/level/WorldGenRegion", "structureFeatureManager", ":Lnet/minecraft/world/level/StructureManager;"));
        // run 101: the accessor gives the name only (@Accessor("structureFeatureManager"))
        assertEquals("structureManager", t.renamedMember("net/minecraft/server/level/WorldGenRegion", "structureFeatureManager", "*"));
    }

    /** ATM7 run 105: Structure Gel's placement implemented 1.18.2's interface StructurePlacement, an abstract class since 1.19. */
    @Test
    void aClassImplementingAnInterfaceThatBecameAClassExtendsItsAdapter() {
        String sp = "net/minecraft/world/level/levelgen/structure/placement/StructurePlacement";
        String adapter = "org/kylepitcock/legacyconnector/v1_18_2/world/structure/LegacyStructurePlacement1182";
        assertEquals(adapter, StageInterfaces.adaptersOf("1.18.2").get(sp));
        assertTrue(StageInterfaces.classesOf("1.18.2").contains(sp), "the first column alone is the class");
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/GelPlacement";
        node.superName = "java/lang/Object";
        node.interfaces = new java.util.ArrayList<>(List.of(sp));
        org.objectweb.asm.tree.MethodNode init = new org.objectweb.asm.tree.MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, "java/lang/Object"));
        init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.DUP));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
        init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        StageInterfaces.apply(node, "1.18.2");
        assertEquals(adapter, node.superName);
        assertFalse(node.interfaces.contains(sp), "no longer an interface of it");
        assertEquals(adapter, ((MethodInsnNode) init.instructions.get(1)).owner, "super() goes to the adapter");
        assertEquals("java/lang/Object", ((MethodInsnNode) init.instructions.get(4)).owner, "new Object() stays");
    }

    /** ATM7 run 103: an access transformer line opening a field 1.19 renamed opens the renamed field (the mod reads it directly). */
    @Test
    void anAccessTransformerLineFollowsTheRenames() {
        Forge1201Transformer older = transformer(LegacyVersion.V1_18_2);
        assertEquals("public net.minecraft.server.level.WorldGenRegion structureManager # structureFeatureManager",
                older.renamedAtMember("public net.minecraft.server.level.WorldGenRegion structureFeatureManager # structureFeatureManager"));
        // a class line and an unrenamed member stay as they are
        assertEquals("public net.minecraft.server.level.WorldGenRegion", older.renamedAtMember("public net.minecraft.server.level.WorldGenRegion"));
        assertEquals("public net.minecraft.server.level.WorldGenRegion level", older.renamedAtMember("public net.minecraft.server.level.WorldGenRegion level"));
        assertTrue(older.accessTransformer("public net.minecraft.server.level.WorldGenRegion structureFeatureManager\n").contains("WorldGenRegion structureManager"));
    }

    /** ATM7 run 101: 1.18.2's ServerLevel.structureFeatureManager() is structureManager() since 1.19 (Structure Gel's lake hook). */
    @Test
    void theStructureFeatureManagerGetterIsStructureManager() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        assertEquals("structureManager", t.renamedMember("net/minecraft/server/level/ServerLevel", "structureFeatureManager", "()Lnet/minecraft/world/level/StructureFeatureManager;"));
        assertEquals("structureManager", t.renamedMember("net/minecraft/server/level/ServerLevel", "structureFeatureManager", "()Lnet/minecraft/world/level/StructureManager;"));
    }

    @Test
    void forgeMemberRowsTakeProvenanceAndCompose() {
        Map<String, String> chain = Forge1201Transformer.forgeMembers("1.18.2");
        assertEquals("getLevel", chain.get("net/minecraftforge/event/entity/EntityJoinWorldEvent.getWorld()Lnet/minecraft/world/level/Level;"));
        // stage D's rows stay in the chain
        for (var e : Forge1201Transformer.forgeMembers("1.20.1").entrySet()) assertTrue(chain.containsKey(e.getKey()), e.getKey());
    }

    private static ClassNode classWith(MethodInsnNode... calls) {
        ClassNode node = new ClassNode();
        node.name = "x/Y";
        node.superName = "java/lang/Object";
        node.version = Opcodes.V17;
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()V", null, null);
        for (MethodInsnNode c : calls) m.instructions.add(c);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        return node;
    }

    @Test
    void resourceCallsBecomeVirtualCallsAndTheOldMethodsMap() {
        // 1.16 IResource / 1.18.2 Resource were interfaces, 1.19's Resource is a class: open() was an interface call (IncompatibleClassChangeError)
        for (String source : new String[] {"1.16.5", "1.17.1", "1.18.2"})
            assertTrue(StageInterfaces.classesOf(source).contains("net/minecraft/server/packs/resources/Resource"), source);
        MethodInsnNode open = new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/server/packs/resources/Resource", "open", "()Ljava/io/InputStream;", true);
        assertEquals(1, StageInterfaces.apply(classWith(open), "1.16.5"));
        assertEquals(Opcodes.INVOKEVIRTUAL, open.getOpcode());
        assertFalse(open.itf);
        Mc1201Tables t = Mc1201Tables.forSource("1.16.5");
        assertEquals("open", t.members.get("net/minecraft/server/packs/resources/Resource.getInputStream()Ljava/io/InputStream;"));
        assertEquals("sourcePackId", t.members.get("net/minecraft/server/packs/resources/Resource.getSourceName()Ljava/lang/String;"));
        // 1.16/1.17 BlockStateParser.getTag() gave the id; 1.18 a TagKey (the stand-in has both)
        assertEquals("getTagId", t.members.get("net/minecraft/commands/arguments/blocks/BlockStateParser.getTag()Lnet/minecraft/resources/ResourceLocation;"));
        // 1.16 ITagCollectionSupplier was an interface, 1.17 TagContainer (and its stand-in) a class; 1.17.1 jars already call it virtually
        assertTrue(StageInterfaces.classesOf("1.16.5").contains("org/kylepitcock/legacyconnector/v1_17_1/migrate/TagContainer1171"));
        assertFalse(StageInterfaces.classesOf("1.17.1").contains("org/kylepitcock/legacyconnector/v1_17_1/migrate/TagContainer1171"));
    }

    @Test
    void mutableComponentCallsBecomeVirtualCalls() {
        assertTrue(StageInterfaces.classesOf("1.18.2").contains("net/minecraft/network/chat/MutableComponent"));
        assertTrue(StageInterfaces.classesOf("1.19.2").isEmpty());
        MethodInsnNode append = new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/network/chat/MutableComponent", "append",
                "(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;", true);
        MethodInsnNode onComponent = new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/network/chat/Component", "getString", "()Ljava/lang/String;", true);
        ClassNode node = classWith(append, onComponent);
        Handle ref = new Handle(Opcodes.H_INVOKEINTERFACE, "net/minecraft/network/chat/MutableComponent", "withStyle",
                "(Lnet/minecraft/ChatFormatting;)Lnet/minecraft/network/chat/MutableComponent;", true);
        node.methods.get(0).instructions.insert(new InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false),
                Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;")));
        assertEquals(2, StageInterfaces.apply(node, "1.18.2"));
        assertEquals(Opcodes.INVOKEVIRTUAL, append.getOpcode());
        assertFalse(append.itf);
        assertEquals(Opcodes.INVOKEINTERFACE, onComponent.getOpcode());   // Component is still an interface
        Handle fixed = (Handle) ((InvokeDynamicInsnNode) node.methods.get(0).instructions.getFirst()).bsmArgs[1];
        assertEquals(Opcodes.H_INVOKEVIRTUAL, fixed.getTag());
        assertFalse(fixed.isInterface());
        assertEquals(0, StageInterfaces.apply(node, "1.18.2"));   // idempotent
    }

    @Test
    void registryNameCallsReachTheHelperOnAnyReceiver() {
        String helper = "org/kylepitcock/legacyconnector/v1_18_2/migrate/RegistryNames1182";
        MethodInsnNode onItem = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/item/Item", "getRegistryName",
                "()Lnet/minecraft/resources/ResourceLocation;", false);
        MethodInsnNode set = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/level/block/Block", "setRegistryName",
                "(Ljava/lang/String;)Ljava/lang/Object;", false);
        MethodInsnNode onKey = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/resources/ResourceKey", "getRegistryName",
                "()Lnet/minecraft/resources/ResourceLocation;", false);
        ClassNode node = classWith(onItem, set, onKey);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        java.util.List<MethodInsnNode> calls = new java.util.ArrayList<>();
        for (var insn : node.methods.get(0).instructions) if (insn instanceof MethodInsnNode c) calls.add(c);
        assertEquals(helper + ".getRegistryName(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;",
                calls.get(0).owner + "." + calls.get(0).name + calls.get(0).desc);
        assertEquals(Opcodes.INVOKESTATIC, calls.get(0).getOpcode());
        assertEquals(helper + ".setRegistryName(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;",
                calls.get(1).owner + "." + calls.get(1).name + calls.get(1).desc);
        // the old result was Object (the erased entry interface): no cast is added, the mod's own cast to Block follows
        assertFalse(calls.get(1).getNext() instanceof org.objectweb.asm.tree.TypeInsnNode);
        assertEquals(helper + ".keyRegistryName", calls.get(2).owner + "." + calls.get(2).name);
    }

    @Test
    void commandArgumentFactoriesTakeTheRegistrationsBuildContext() {
        // ATM7 run 69: Curios's command called ItemArgument.item(), which 1.19 gave a CommandBuildContext
        String helper = "org/kylepitcock/legacyconnector/v1_19_2/migrate/ContextArguments1182";
        String[][] calls = {
            {"net/minecraft/commands/arguments/item/ItemArgument", "item"},
            {"net/minecraft/commands/arguments/item/ItemPredicateArgument", "itemPredicate"},
            {"net/minecraft/commands/arguments/blocks/BlockStateArgument", "block"},
            {"net/minecraft/commands/arguments/blocks/BlockPredicateArgument", "blockPredicate"}};
        MethodInsnNode[] insns = new MethodInsnNode[calls.length];
        for (int i = 0; i < calls.length; i++) insns[i] = new MethodInsnNode(Opcodes.INVOKESTATIC, calls[i][0], calls[i][1], "()L" + calls[i][0] + ";", false);
        ClassNode node = classWith(insns);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        java.util.List<MethodInsnNode> after = new java.util.ArrayList<>();
        for (var insn : node.methods.get(0).instructions) if (insn instanceof MethodInsnNode c) after.add(c);
        for (int i = 0; i < calls.length; i++) {
            assertEquals(helper + "." + calls[i][1] + "()L" + calls[i][0] + ";", after.get(i).owner + "." + after.get(i).name + after.get(i).desc);
        }
    }

    @Test
    void aModClassDropsAnInterfaceThatBecameAClass() {
        // ATM7 run 74: a 1.18.2 class implementing Tag.Entry (TagEntry, a class from 1.19 on) failed to load, and with it the mixin naming it
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/CustomEntry";
        node.superName = "java/lang/Object";
        node.interfaces = new java.util.ArrayList<>(java.util.List.of("net/minecraft/tags/TagEntry", "java/lang/Runnable"));
        node.signature = "Ljava/lang/Object;Lnet/minecraft/tags/TagEntry;Ljava/lang/Runnable;";
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/tags/TagEntry", "getId", "()Lnet/minecraft/resources/ResourceLocation;", true);
        node.methods.add(classWith(call).methods.get(0));
        assertTrue(StageInterfaces.classesOf("1.18.2").contains("net/minecraft/tags/TagEntry"));
        // ATM7 run 75: dpanvil (ElementalCraft) called Resource.open() with invokeinterface ("Found class Resource, but interface was expected")
        assertTrue(StageInterfaces.classesOf("1.18.2").contains("net/minecraft/server/packs/resources/Resource"));
        assertEquals(2, StageInterfaces.applyClasses(node, StageInterfaces.classesOf("1.18.2")));
        assertEquals(java.util.List.of("java/lang/Runnable"), node.interfaces);
        assertEquals(null, node.signature);
        assertEquals(Opcodes.INVOKEVIRTUAL, call.getOpcode());
    }

    @Test
    void aModsOwnTagEntryKindExtendsTheLayersTagEntry() {
        // ATM7: a library's own Tag.Entry kind (a "namespace" entry other mods' tag files use) must reach the 1.21.1 tag loader as a TagEntry
        String standIn = "org/kylepitcock/legacyconnector/v1_18_2/migrate/LegacyTagEntry1182";
        assertEquals(standIn, StageInterfaces.adaptersOf("1.18.2").get("net/minecraft/tags/TagEntry"));
        assertEquals(standIn, StageInterfaces.adaptersOf("1.17.1").get("net/minecraft/tags/TagEntry"));
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/NamespaceEntry";
        node.superName = "java/lang/Object";
        node.interfaces = new java.util.ArrayList<>(java.util.List.of("net/minecraft/tags/TagEntry"));
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        // super(); this.lock = new Object();
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        MethodInsnNode superCall = new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.instructions.add(superCall);
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, "java/lang/Object"));
        init.instructions.add(new InsnNode(Opcodes.DUP));
        MethodInsnNode newObject = new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.instructions.add(newObject);
        init.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.PUTFIELD, "mod/NamespaceEntry", "lock", "Ljava/lang/Object;"));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        assertTrue(StageInterfaces.apply(node, "1.18.2") >= 2); // adopt (1) + the dropped interface (1)
        assertEquals(standIn, node.superName);
        assertTrue(node.interfaces.isEmpty());
        assertEquals(standIn, superCall.owner, "super() goes to the stand-in");
        assertEquals("java/lang/Object", newObject.owner, "a new Object() stays");

        // an interface extending Tag.Entry, or a class with a super class of its own, only drops it (as before)
        ClassNode itf = new ClassNode();
        itf.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        itf.name = "mod/EntryKind";
        itf.superName = "java/lang/Object";
        itf.interfaces = new java.util.ArrayList<>(java.util.List.of("net/minecraft/tags/TagEntry"));
        StageInterfaces.apply(itf, "1.18.2");
        assertEquals("java/lang/Object", itf.superName);
        assertTrue(itf.interfaces.isEmpty());
        ClassNode sub = new ClassNode();
        sub.access = Opcodes.ACC_PUBLIC;
        sub.name = "mod/SubEntry";
        sub.superName = "mod/Base";
        sub.interfaces = new java.util.ArrayList<>(java.util.List.of("net/minecraft/tags/TagEntry"));
        StageInterfaces.apply(sub, "1.18.2");
        assertEquals("mod/Base", sub.superName);

        // the entry's tag lookup hands out 1.18.2 Tags: the stand-in of stage A2's row
        assertEquals("org/kylepitcock/legacyconnector/v1_17_1/migrate/Tag1171", Mc1201Tables.forSource("1.18.2").classes.get("net/minecraft/tags/Tag"));
        assertEquals("org/kylepitcock/legacyconnector/v1_17_1/migrate/Tag1171", Mc1201Tables.forSource("1.17.1").classes.get("net/minecraft/tags/Tag"));
    }

    @Test
    void tagBuilderIsTheLoadersEntryList() {
        // ATM7 run 73: 1.18.2's Tag.Builder is the loader's List<EntryWithSource> (TagBuilder1182), its BuilderEntry is EntryWithSource
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/migrate/TagBuilder1182", t.classes.get("net/minecraft/tags/Tag$Builder"));
        assertEquals("net/minecraft/tags/TagLoader$EntryWithSource", t.classes.get("net/minecraft/tags/Tag$BuilderEntry"));
    }

    @Test
    void foldedCommandArgumentsReachTheResourceArgumentHelpers() throws Exception {
        // ATM7 run 72: Supplementaries called EntitySummonArgument.id(); 1.19.3 folded it into ResourceArgument (stage C, shared with 1.19.2 jars).
        // The class row renames it before the call rows run, so the synthetic call already names ResourceArgument.
        try (var in = ForwardStage.C_1192.open("mc-classes.tsv")) {
            String t = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(t.contains("net/minecraft/commands/arguments/EntitySummonArgument\tnet/minecraft/commands/arguments/ResourceArgument"));
        }
        MethodInsnNode id = new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/commands/arguments/ResourceArgument", "id",
                "()Lnet/minecraft/commands/arguments/ResourceArgument;", false);
        ClassNode node = classWith(id);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodInsnNode after = null;
        for (var insn : node.methods.get(0).instructions) if (insn instanceof MethodInsnNode c) after = c;
        assertEquals("org/kylepitcock/legacyconnector/v1_19_2/migrate/Commands1192.summonableEntity", after.owner + "." + after.name);
    }

    @Test
    void forgeRegistriesFieldsFollowForge41() {
        Map<String, String> chain = Forge1201Transformer.forgeMembers("1.18.2");
        assertEquals("BLOCK_ENTITY_TYPES", chain.get("net/minecraftforge/registries/ForgeRegistries.BLOCK_ENTITIES"));
        assertEquals("MENU_TYPES", chain.get("net/minecraftforge/registries/ForgeRegistries$Keys.CONTAINER_TYPES"));
        assertEquals("java/lang/Object", Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/registries/IForgeRegistryEntry"));
        assertEquals("java/lang/Object", Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/registries/ForgeRegistryEntry"));
    }

    @Test
    void forgeMembersChainIntoDescriptorQualifiedRenames() {
        // 1.17.1 renames EntityViewRenderEvent$CameraSetup.getRenderPartialTicks -> getPartialTicks (no descriptor),
        // then 1.18.2 renames getPartialTicks()D -> getPartialTick (descriptor-qualified): 1.16.5/1.17.1 must compose to getPartialTick
        Map<String, String> chain1165 = Forge1201Transformer.forgeMembers("1.16.5");
        assertEquals("getPartialTick", chain1165.get("net/minecraftforge/client/event/EntityViewRenderEvent$CameraSetup.getRenderPartialTicks()D"));
        assertEquals("getPartialTick", chain1165.get("net/minecraftforge/client/event/GuiScreenEvent$DrawScreenEvent$Pre.getRenderPartialTicks()F"));
    }

    @Test
    void aSubclassOfTheOldNbtIngredientBuildsOnACustomIngredient() {
        // ATM7 run 79: Placebo's NBTIngredient extends Forge 40's NBTIngredient and calls super(stack); Ingredient has no (ItemStack) constructor
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Nbt";
        node.superName = "net/minecraftforge/common/crafting/NBTIngredient";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/world/item/ItemStack;)V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraftforge/common/crafting/NBTIngredient", "<init>", "(Lnet/minecraft/world/item/ItemStack;)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        // the Forge class steps first (1.18.2 -> 1.20.1 Forge names, then the net/minecraftforge -> net/neoforged/neoforge package move), then the migration
        ClassNode mid = new ClassNode();
        node.accept(new org.objectweb.asm.commons.ClassRemapper(mid, new org.objectweb.asm.commons.SimpleRemapper(Forge1201Transformer.forgeClasses("1.18.2"))));
        ClassNode out = new ClassNode();
        mid.accept(new org.objectweb.asm.commons.ClassRemapper(out, new org.objectweb.asm.commons.SimpleRemapper(Map.of("net/minecraftforge/common/crafting/StrictNBTIngredient", "net/neoforged/neoforge/common/crafting/StrictNBTIngredient"))));
        assertEquals("net/neoforged/neoforge/common/crafting/StrictNBTIngredient", out.superName);
        // then mc-classes, in the same remapper as the transformer
        ClassNode mapped = new ClassNode();
        out.accept(new org.objectweb.asm.commons.ClassRemapper(mapped, new org.objectweb.asm.commons.SimpleRemapper(Mc1201Tables.forSource("1.18.2").classes)));
        out = mapped;
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(out);
        Mc1201Migration.apply(out, h, Mc1201Tables.forSource("1.18.2"));
        assertEquals("net/minecraft/world/item/crafting/Ingredient", out.superName);
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : out.methods.get(0).instructions) if (insn instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        assertTrue(calls.contains("net/minecraft/world/item/crafting/Ingredient.<init>(Lnet/neoforged/neoforge/common/crafting/ICustomIngredient;)V"), calls.toString());
        assertTrue(calls.stream().anyMatch(c -> c.contains("RoundCompat.strictCustom")), calls.toString());
    }

    @Test
    void anOldTreeConfigurationSuperCallGetsAnEmptyRootPlacer() {
        // ATM7: a mod's TreeConfiguration subclass calls Mojang 1.18.2's 9-argument super constructor; 1.19 put an Optional<RootPlacer> after the foliage placer
        String s = "Lnet/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProvider;";
        String tp = "Lnet/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacer;";
        String fp = "Lnet/minecraft/world/level/levelgen/feature/foliageplacers/FoliagePlacer;";
        String size = "Lnet/minecraft/world/level/levelgen/feature/featuresize/FeatureSize;";
        String oldDesc = "(" + s + tp + s + fp + s + size + "Ljava/util/List;ZZ)V";
        String tc = "net/minecraft/world/level/levelgen/feature/configurations/TreeConfiguration";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Tree";
        node.superName = tc;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", oldDesc, null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 1; i <= 7; i++) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ILOAD, 8));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ILOAD, 9));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, tc, "<init>", oldDesc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxLocals = 10;
        m.maxStack = 10;
        node.methods.add(m);
        // the class steps first (Forge class renames, then mc-classes), as the transformer runs them, then the migration
        ClassNode mid = new ClassNode();
        node.accept(new org.objectweb.asm.commons.ClassRemapper(mid, new org.objectweb.asm.commons.SimpleRemapper(Forge1201Transformer.forgeClasses("1.18.2"))));
        ClassNode out = new ClassNode();
        mid.accept(new org.objectweb.asm.commons.ClassRemapper(out, new org.objectweb.asm.commons.SimpleRemapper(Mc1201Tables.forSource("1.18.2").classes)));
        assertEquals(tc, out.superName);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(out);
        Mc1201Migration.apply(out, h, Mc1201Tables.forSource("1.18.2"));
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : out.methods.get(0).instructions) if (insn instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        assertTrue(calls.contains("java/util/Optional.empty()Ljava/util/Optional;"), calls.toString());
        assertTrue(calls.contains(tc + ".<init>(" + s + tp + s + fp + "Ljava/util/Optional;" + s + size + "Ljava/util/List;ZZ)V"), calls.toString());
        assertFalse(calls.contains(tc + ".<init>" + oldDesc), calls.toString());
    }

    @Test
    void aSubclassOfTheOldVillagerProfessionCallsTheRecordConstructor() {
        // ATM7 run 83: PneumaticCraft's profession extends VillagerProfession (a record since 1.19, not final here: access transformer) and calls the
        // 1.18.2 super(name, PoiType, items, secondaryPoi, sound); it overrides getWorkSound, the record's workSound() now
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        String prof = "net/minecraft/world/entity/npc/VillagerProfession";
        String old = "(Ljava/lang/String;Lnet/minecraft/world/entity/ai/village/poi/PoiType;Lcom/google/common/collect/ImmutableSet;"
                + "Lcom/google/common/collect/ImmutableSet;Lnet/minecraft/sounds/SoundEvent;)V";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Profession";
        node.superName = prof;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", old, null, null);
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 1; i <= 5; i++) init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, i));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, prof, "<init>", old, false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxLocals = 6;
        init.maxStack = 6;
        node.methods.add(init);
        MethodNode sound = new MethodNode(Opcodes.ACC_PUBLIC, "getWorkSound", "()Lnet/minecraft/sounds/SoundEvent;", null, null);
        sound.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        sound.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(sound);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : init.instructions) if (insn instanceof MethodInsnNode c) calls.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        assertTrue(calls.contains("VillagerProfession.<init>(Ljava/lang/String;Ljava/util/function/Predicate;Ljava/util/function/Predicate;"
                + "Lcom/google/common/collect/ImmutableSet;Lcom/google/common/collect/ImmutableSet;Lnet/minecraft/sounds/SoundEvent;)V"), calls.toString());
        assertEquals(2, calls.stream().filter(c -> c.startsWith("Villagers1182.jobSite")).count(), calls.toString());
        assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("workSound") && x.desc.equals("()Lnet/minecraft/sounds/SoundEvent;")),
                "the override answers the record's accessor (bridge)");
    }

    @Test
    void anOldRecipeConditionGetsTheContextTest() {
        // ATM7 run 78: Aquaculture's condition only had Forge 40's test(); NeoForge calls test(IContext) (AbstractMethodError, data pack load failed)
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Condition";
        node.superName = "java/lang/Object";
        node.interfaces.add("net/neoforged/neoforge/common/conditions/ICondition");
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "test", "()Z", null, null);
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodNode bridge = node.methods.stream().filter(x -> x.name.equals("test")
                && x.desc.equals("(Lnet/neoforged/neoforge/common/conditions/ICondition$IContext;)Z")).findFirst().orElse(null);
        org.junit.jupiter.api.Assertions.assertNotNull(bridge, "test(IContext)");
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : bridge.instructions) if (insn instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        assertTrue(calls.contains("x/Condition.test()Z"), calls.toString());
    }

    @Test
    void oldModelDataGetQuadsGetsTheLayeredOverride() {
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        String md = "Lnet/neoforged/neoforge/client/model/data/ModelData;";
        String old = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Ljava/util/Random;" + md + ")Ljava/util/List;";
        String now = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/util/RandomSource;" + md
                + "Lnet/minecraft/client/renderer/RenderType;)Ljava/util/List;";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Model";
        node.superName = "java/lang/Object";
        node.interfaces.add("net/minecraft/client/resources/model/BakedModel");
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getQuads", old, null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodNode bridge = node.methods.stream().filter(x -> x.name.equals("getQuads") && x.desc.equals(now)).findFirst().orElse(null);
        org.junit.jupiter.api.Assertions.assertNotNull(bridge, "the 1.21.1-shaped getQuads");
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : bridge.instructions) if (insn instanceof MethodInsnNode c) calls.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        assertTrue(calls.contains("Random1182.random"), calls.toString());
        assertTrue(calls.contains("Render1182.layer"), calls.toString());
        assertTrue(calls.contains("Model.getQuads"), calls.toString());
    }

    @Test
    void craftingContainerIsAnInterfaceAndNewIsTheFactory() {
        String cc = "net/minecraft/world/inventory/CraftingContainer";
        MethodInsnNode width = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, cc, "getWidth", "()I", false);
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Crafting";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(Lnet/minecraft/world/inventory/AbstractContainerMenu;)I", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, cc));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ICONST_3));
        m.instructions.add(new InsnNode(Opcodes.ICONST_3));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, cc, "<init>", "(Lnet/minecraft/world/inventory/AbstractContainerMenu;II)V", false));
        m.instructions.add(width);
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(m);
        StageInterfaces.apply(node, "1.18.2");
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        assertEquals(Opcodes.INVOKEINTERFACE, width.getOpcode());
        assertTrue(width.itf);
        for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode c && c.name.equals("<init>")) org.junit.jupiter.api.Assertions.fail("constructor call left: " + c.owner);
            assertFalse(insn instanceof org.objectweb.asm.tree.TypeInsnNode t && t.getOpcode() == Opcodes.NEW, "NEW left");
        }
    }
    @Test
    void forge40FluidAttributesBecomeAFluidType() {
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        String f = "org/kylepitcock/legacyconnector/v1_18_2/fluids/";
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        assertEquals(f + "FluidAttributes1182", Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/fluids/FluidAttributes"));
        assertEquals(f + "FluidAttributes1182$Builder", Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/fluids/FluidAttributes$Builder"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/neoforged/neoforge/fluids/BaseFlowingFluid$Properties.<init>(Ljava/util/function/Supplier;Ljava/util/function/Supplier;L"
                + f + "FluidAttributes1182$Builder;)V"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/world/level/material/Fluid.getAttributes()L" + f + "FluidAttributes1182;"));
        // a fluid class overriding createAttributes() reports a type built from them
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/OilFluid";
        node.superName = "net/minecraft/world/level/material/Fluid";
        MethodNode m = new MethodNode(Opcodes.ACC_PROTECTED, "createAttributes", "()L" + f + "FluidAttributes1182;", null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, t);
        assertTrue(node.interfaces.contains(f + "AttributesFluid1182"), node.interfaces.toString());
        assertTrue((m.access & Opcodes.ACC_PUBLIC) != 0, "the old method is public for the interface");
        MethodNode type = node.methods.stream().filter(x -> x.name.equals("getFluidType")).findFirst().orElse(null);
        org.junit.jupiter.api.Assertions.assertNotNull(type, "getFluidType");
        assertEquals("()Lnet/neoforged/neoforge/fluids/FluidType;", type.desc);
        boolean helper = false;
        for (var insn : type.instructions) {
            if (insn instanceof MethodInsnNode c && c.owner.equals(f + "Fluids1182") && c.name.equals("fluidType")) helper = true;
        }
        assertTrue(helper, "getFluidType asks Fluids1182.fluidType");
    }
    @Test
    void forge40BiomeHooksReachTheLayer() {
        String w = "org/kylepitcock/legacyconnector/v1_18_2/world/";
        Map<String, String> forge = Forge1201Transformer.forgeClasses("1.18.2");
        assertEquals(w + "BiomeLoading1182", forge.get("net/minecraftforge/event/world/BiomeLoadingEvent"));
        assertEquals(w + "BiomeDictionary1182$Type", forge.get("net/minecraftforge/common/BiomeDictionary$Type"));
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        assertEquals(w + "BiomeCategory1182", t.classes.get("net/minecraft/world/level/biome/Biome$BiomeCategory"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/world/level/biome/Biome.getBiomeCategory()L" + w + "BiomeCategory1182;"));
        // a 1.19.2 jar never sees them
        assertTrue(Forge1201Transformer.forgeClasses("1.19.2").get("net/minecraftforge/event/world/BiomeLoadingEvent") == null);
    }
    @Test
    void entryDelegateFieldAndIngameGuiCastReachTheLayer() {
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        String delegate = "Lorg/kylepitcock/legacyconnector/v1_18_2/migrate/RegistryDelegate1182;";
        String gui = "org/kylepitcock/legacyconnector/v1_18_2/client/gui/ForgeIngameGui1182";
        assertEquals(gui, Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/client/gui/ForgeIngameGui"));
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Hud";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/client/Minecraft;)Ljava/lang/Object;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "net/minecraft/world/level/block/Block", "delegate", delegate));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "net/minecraft/client/Minecraft", "gui", "Lnet/minecraft/client/gui/Gui;"));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, gui));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        List<String> calls = new java.util.ArrayList<>();
        for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode c) calls.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
            assertFalse(insn instanceof org.objectweb.asm.tree.FieldInsnNode, "a field read is left");
        }
        assertTrue(calls.contains("RegistryNames1182.delegate"), calls.toString());
        assertTrue(calls.contains("ForgeIngameGui1182.instance"), calls.toString());
    }
    @Test
    void forge40ModelLoaderAndBakeryCallsReachTheLayer() {
        Assumptions.assumeTrue(McMembers1201.get("net/minecraft/util/Mth") != null, "mc-members.index.gz not on the test classpath");
        String mp = "org/kylepitcock/legacyconnector/v1_18_2/client/model/";
        Map<String, String> forge = Forge1201Transformer.forgeClasses("1.18.2");
        assertEquals(mp + "ModelLoaderRegistry1182", forge.get("net/minecraftforge/client/model/ModelLoaderRegistry"));
        assertEquals(mp + "IModelGeometry1182", forge.get("net/minecraftforge/client/model/geometry/IModelGeometry"));
        // the ModelBakery -> ModelBaker rows are stage C (1.19.2 jars need them too), with helpers in v1_19_2/client/model
        String shared = "org/kylepitcock/legacyconnector/v1_19_2/client/model/";
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String bakery = "Lnet/minecraft/client/resources/model/ModelBakery;";
        String oldBake = "(" + bakery + "Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;)"
                + "Lnet/minecraft/client/resources/model/BakedModel;";
        // a mod's own model keeps its Forge 40 bake and getMaterials and gains the 1.21.1 bake and resolveParents
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/PipeModel";
        node.superName = "java/lang/Object";
        node.interfaces.add("net/minecraft/client/resources/model/UnbakedModel");
        MethodNode bake = new MethodNode(Opcodes.ACC_PUBLIC, "bake", oldBake, null, null);
        bake.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        bake.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(bake);
        MethodNode materials = new MethodNode(Opcodes.ACC_PUBLIC, "getMaterials", "(Ljava/util/function/Function;Ljava/util/Set;)Ljava/util/Collection;", null, null);
        materials.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        materials.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        materials.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, "net/minecraft/client/resources/model/ModelBakery"));
        materials.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("x"));
        materials.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/resources/ResourceLocation", "parse",
                "(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;", false));
        materials.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/client/resources/model/ModelBakery", "getModel",
                "(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/UnbakedModel;", false));
        materials.instructions.add(new InsnNode(Opcodes.POP));
        materials.instructions.add(new InsnNode(Opcodes.POP));
        materials.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        materials.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(materials);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, t);
        assertTrue(node.interfaces.contains(shared + "UnbakedModels1192$Bake"), node.interfaces.toString());
        assertTrue(node.interfaces.contains(shared + "UnbakedModels1192$Materials"), node.interfaces.toString());
        assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("bake") && x.desc.startsWith("(Lnet/minecraft/client/resources/model/ModelBaker;")),
                "1.21.1 bake");
        assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("resolveParents") && x.desc.equals("(Ljava/util/function/Function;)V")), "resolveParents");
        boolean getModel = false;
        for (var insn : materials.instructions) {
            if (insn instanceof MethodInsnNode c && c.owner.equals(shared + "Bakery1192") && c.name.equals("getModel")) getModel = true;
        }
        assertTrue(getModel, "bakery.getModel asks the baker of the bake in progress");
    }

    /** Run 4 of the ATM7 server: frames merging two component stand-ins said Object, and Forge 40's class-keyed registry calls had no rows. */
    @Test
    void componentStandInsChainAndClassKeyedRegistriesLink() {
        String mig = "org/kylepitcock/legacyconnector/v1_18_2/migrate/";
        Map<String, String> supers = Mc1201Hierarchy.standInSupers();
        assertEquals(mig + "LegacyBaseComponent1182", supers.get(mig + "LegacyTextComponent1182"));
        assertEquals("net/minecraft/network/chat/MutableComponent", supers.get(mig + "LegacyBaseComponent1182"));
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String dr = "net/neoforged/neoforge/registries/DeferredRegister";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(dr + ".create(Ljava/lang/Class;Ljava/lang/String;)L" + dr + ";"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(dr + ".makeRegistry(Ljava/lang/Class;Ljava/util/function/Supplier;)Ljava/util/function/Supplier;"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("com/mojang/serialization/DataResult.error(Ljava/lang/String;)Lcom/mojang/serialization/DataResult;"));
    }

    /** A Forge 43 geometry (1.19.2 and, through the chain, 1.18.2 jars) keeps its ModelBakery-shaped bake and gains the 1.21.1 one. */
    @Test
    void forge43GeometryBakeGainsTheModelBakerForm() {
        String shared = "org/kylepitcock/legacyconnector/v1_19_2/client/model/";
        String ctx = "Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;";
        String oldBake = "(" + ctx + "Lnet/minecraft/client/resources/model/ModelBakery;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;"
                + "Lnet/minecraft/client/renderer/block/model/ItemOverrides;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;";
        for (String source : new String[] {"1.19.2", "1.18.2"}) {
            ClassNode node = new ClassNode();
            node.version = Opcodes.V17;
            node.access = Opcodes.ACC_PUBLIC;
            node.name = "x/CableGeometry";
            node.superName = "java/lang/Object";
            node.interfaces.add("net/neoforged/neoforge/client/model/geometry/IUnbakedGeometry");
            MethodNode bake = new MethodNode(Opcodes.ACC_PUBLIC, "bake", oldBake, null, null);
            bake.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            bake.instructions.add(new InsnNode(Opcodes.ARETURN));
            node.methods.add(bake);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            assertTrue(node.interfaces.contains(shared + "Geometries1192$Bake"), source + ": " + node.interfaces);
            assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("bake") && x.desc.equals("(" + ctx
                    + "Lnet/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;"
                    + "Lnet/minecraft/client/renderer/block/model/ItemOverrides;)Lnet/minecraft/client/resources/model/BakedModel;")), source + ": 1.21.1 bake");
        }
    }

    /** Run 5 of the ATM7 server: config method references, RegistryObject.of by entry class, new EventBus(builder). */
    @Test
    void configValuesRegistryObjectsAndEventBusLink() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String cfg = "net/neoforged/neoforge/common/ModConfigSpec$";
        for (String v : new String[] {"ConfigValue", "BooleanValue", "IntValue", "LongValue", "DoubleValue", "EnumValue"}) {
            org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(cfg + v + ".get()Ljava/lang/Object;@virtual"), v + ": a method reference captures the typed value");
        }
        String dh = "net/neoforged/neoforge/registries/DeferredHolder";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(dh + ".create(Lnet/minecraft/resources/ResourceLocation;Ljava/lang/Class;Ljava/lang/String;)L" + dh + ";"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/neoforged/bus/EventBus.<init>(Lnet/neoforged/bus/api/BusBuilder;)V"));
    }

    /** {@code value::get} on a BooleanValue: javac names ConfigValue.get, the lambda captures a BooleanValue; the static helper needs the factory widened. */
    @Test
    void boundMethodReferenceToAStaticHelperWidensTheCapturedType() {
        String cfg = "net/neoforged/neoforge/common/ModConfigSpec$";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/Config";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "supplier", "(L" + cfg + "BooleanValue;)Ljava/util/function/Supplier;", null, null);
        org.objectweb.asm.Handle bsm = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.Handle impl = new org.objectweb.asm.Handle(Opcodes.H_INVOKEVIRTUAL, cfg + "ConfigValue", "get", "()Ljava/lang/Object;", false);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("get",
                "(L" + cfg + "BooleanValue;)Ljava/util/function/Supplier;", bsm,
                org.objectweb.asm.Type.getType("()Ljava/lang/Object;"), impl, org.objectweb.asm.Type.getType("()Ljava/lang/Object;"));
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        org.objectweb.asm.Handle now = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(Opcodes.H_INVOKESTATIC, now.getTag(), now.toString());
        assertEquals(org.objectweb.asm.Type.getArgumentTypes(now.getDesc())[0], org.objectweb.asm.Type.getArgumentTypes(indy.desc)[0], indy.desc + " vs " + now.getDesc());
    }

    /** Command argument types (ArgumentTypes and its serializers, gone in 1.19) and FriendlyByteBuf.writeRegistryId(entry) link to the layer. */
    @Test
    void argumentTypesAndRegistryIdWritesLink() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String m = "org/kylepitcock/legacyconnector/v1_18_2/migrate/";
        assertEquals(m + "ArgumentSerializer1182", t.classes.get("net/minecraft/commands/synchronization/ArgumentSerializer"));
        assertEquals(m + "EmptyArgumentSerializer1182", t.classes.get("net/minecraft/commands/synchronization/EmptyArgumentSerializer"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/commands/synchronization/ArgumentTypes.register(Ljava/lang/String;Ljava/lang/Class;L"
                + m + "ArgumentSerializer1182;)V"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/network/FriendlyByteBuf.writeRegistryId(Ljava/lang/Object;)V"));
    }

    /** Run 9 causes: resource packs (Forge 40 and the 1.19.3 PackResources change), registries by class, the registerSimple invoker, buffer extension. */
    @Test
    void packsRegistriesAndBufferExtensionLink() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/neoforged/neoforge/resource/ResourcePackLoader.getPackFor(Ljava/lang/String;)Ljava/util/Optional;"));
        String id = "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/server/packs/PackResources.hasResource" + id + "Z"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/server/packs/PackResources.getResource" + id + "Ljava/io/InputStream;"));
        String reg = "legacyconnector/v1_20_1/net/minecraftforge/registries/";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(reg + "RegistryManager.getRegistry(Ljava/lang/Class;)L" + reg + "IForgeRegistry;"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/core/Registry.registerSimple(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Lifecycle;"
                + "Lorg/kylepitcock/legacyconnector/v1_19_2/migrate/RegistryBootstrap1192;)Lnet/minecraft/core/Registry;"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/neoforged/neoforge/common/extensions/IFriendlyByteBufExtension.writeRegistryId(Ljava/lang/Object;)V"));
        assertEquals("net/minecraftforge/resource/PathPackResources", Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/resource/PathResourcePack"));
        // a vanilla worldgen Holder constant of 1.18.2/1.19.2 is read as its 1.21.1 key and made a reference (was left null)
        org.junit.jupiter.api.Assertions.assertNotNull(t.fields.get("net/minecraft/data/worldgen/Carvers.CAVE:Lnet/minecraft/core/Holder;"));
        assertEquals("org/kylepitcock/legacyconnector/v1_19_2/migrate/DataRegisters1192.register", ForgeApiRewrites1201.table("1.18.2").get(
                "net/neoforged/neoforge/registries/DeferredRegister.register(Ljava/lang/String;Ljava/util/function/Supplier;)Lnet/neoforged/neoforge/registries/DeferredHolder;"));
    }

    @Test
    void poolsCarversAndSpawnEventLink() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String rl = "Lnet/minecraft/resources/ResourceLocation;";
        String pool = "net/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(pool + ".<init>(" + rl + rl + "Ljava/util/List;L" + pool + "$Projection;)V"));
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get("net/minecraft/data/worldgen/Pools.register(L" + pool + ";)Lnet/minecraft/core/Holder;"));
        String c = "net/minecraft/world/level/levelgen/carver/";
        org.junit.jupiter.api.Assertions.assertNotNull(t.calls.get(c + "CaveCarverConfiguration.<init>(FLnet/minecraft/world/level/levelgen/heightproviders/HeightProvider;"
                + "Lnet/minecraft/util/valueproviders/FloatProvider;Lnet/minecraft/world/level/levelgen/VerticalAnchor;L" + c + "CarverDebugSettings;"
                + "Lnet/minecraft/util/valueproviders/FloatProvider;Lnet/minecraft/util/valueproviders/FloatProvider;Lnet/minecraft/util/valueproviders/FloatProvider;)V"));
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/world/structure/StructureSpawnListGatherEvent1182",
                Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/event/world/StructureSpawnListGatherEvent"));
    }
}
