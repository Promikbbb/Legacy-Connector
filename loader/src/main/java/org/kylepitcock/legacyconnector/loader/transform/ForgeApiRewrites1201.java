package org.kylepitcock.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.20.1 methods that NeoForge 1.21.1's classes lack, redirected to static helpers in {@code legacyconnector/v1_20_1/ForgeApi1201}
 * (table: {@code forward/1.20.1/forge-call-rewrites.tsv}, lines {@code owner.name(desc)ret<TAB>helper}, names as they are after the class renames).
 * An instance call gets its receiver as the first helper argument. Minecraft signature changes are {@link CallRewrites1201}'s.
 */
public final class ForgeApiRewrites1201 {
    public static final String HELPERS = "legacyconnector/v1_20_1/ForgeApi1201";
    static final String RESOURCE = ForwardStage.D_1201.resource("forge-call-rewrites.tsv");

    private static volatile Map<String, String> table;

    private ForgeApiRewrites1201() {}

    static synchronized Map<String, String> table() {
        if (table != null) return table;
        return table = rowsOf(ForwardStage.D_1201);
    }

    private static final Map<String, Map<String, String>> CHAINS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The rules for a jar of {@code source}: the {@code forge-call-rewrites.tsv} rows of every stage of its chain. A row of an earlier stage wins over a
     * later stage's row for the same call (it rewrites the call before the later stage would see it). The keys are names after all class renames.
     * A helper value with a slash ({@code org/x/Helpers.name}) names its class; without one the class is {@link #HELPERS} as for stage D.
     */
    static Map<String, String> table(String source) {
        List<ForwardStage> chain = ForwardStage.chainFrom(source);
        if (chain.size() <= 1) return table();
        return CHAINS.computeIfAbsent(source, v -> {
            Map<String, String> map = new HashMap<>();
            for (ForwardStage stage : chain) {
                for (Map.Entry<String, String> e : (stage == ForwardStage.D_1201 ? table() : rowsOf(stage)).entrySet()) map.putIfAbsent(e.getKey(), e.getValue());
            }
            return Map.copyOf(map);
        });
    }

    private static Map<String, String> rowsOf(ForwardStage stage) {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = stage.open("forge-call-rewrites.tsv")) {
            if (in != null) {
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    String[] a = l.strip().split("\t");
                    if (a.length == 2) map.put(a[0], a[1]);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return map;
    }

    /** Rewrites the calls of one class; returns how many. */
    static int apply(ClassNode node) {
        return apply(node, table(), null);
    }

    /** {@code modEvents}: classes (of the jar) that extend NeoForge's Event: calls on them reach the cancel/result rules like calls on NeoForge's own events. */
    static int apply(ClassNode node, java.util.function.Predicate<String> modEvents) {
        return apply(node, table(), modEvents);
    }

    static int apply(ClassNode node, Map<String, String> rules) {
        return apply(node, rules, null);
    }

    static int apply(ClassNode node, Map<String, String> rules, java.util.function.Predicate<String> modEvents) {
        return apply(node, rules, modEvents, null);
    }

    /**
     * {@code baseIsMinecraft}: (owner, descriptor) is true when the owner is a class of the jar whose ancestors up to Minecraft's declare no method of that
     * descriptor, so a {@code super.getCapability(...)} naming it reaches Minecraft's (capability-less) parent and becomes the helper's base behaviour.
     */
    static int apply(ClassNode node, java.util.function.Predicate<String> modEvents, java.util.function.BiPredicate<String, String> baseIsMinecraft) {
        return apply(node, table(), modEvents, baseIsMinecraft, null);
    }

    /** {@code hierarchy}: lets a call through a class of the jar (or of another jar of the set) reach the rule of the Minecraft/NeoForge class it inherits the method from. */
    static int apply(ClassNode node, java.util.function.Predicate<String> modEvents, java.util.function.BiPredicate<String, String> baseIsMinecraft, Mc1201Hierarchy hierarchy) {
        return apply(node, table(), modEvents, baseIsMinecraft, hierarchy);
    }

    static int apply(ClassNode node, Map<String, String> rules, java.util.function.Predicate<String> modEvents, java.util.function.BiPredicate<String, String> baseIsMinecraft) {
        return apply(node, rules, modEvents, baseIsMinecraft, null);
    }

    static int apply(ClassNode node, Map<String, String> rules, java.util.function.Predicate<String> modEvents, java.util.function.BiPredicate<String, String> baseIsMinecraft,
            Mc1201Hierarchy hierarchy) {
        if (rules.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            AbstractInsnNode next;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = next) {
                next = in.getNext();
                if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy && indy.bsmArgs != null) {
                    // IEventBus.addListener(Consumer) erases the event type from its descriptor. NeoForge
                    // tries to infer that type from the Consumer's lambda metadata; generic Forge lambdas
                    // often expose Object there even though the implementation method has a concrete event
                    // parameter. Preserve that parameter explicitly at the immediately following call.
                    if ("accept".equals(indy.name) && indy.desc.endsWith("Ljava/util/function/Consumer;")) {
                        Type eventType = listenerEventType(indy);
                        MethodInsnNode addListener = nextRealMethodCall(indy);
                        if (addListener == null || !isInferredAddListener(addListener)) {
                            addListener = listenerCallUsingStoredLambda(indy);
                        }
                        if (eventType != null && addListener != null && isInferredAddListener(addListener)) {
                            String helperDescriptor = typedListenerDescriptor(addListener.desc);
                            if (helperDescriptor == null) continue;
                            addListener.setOpcode(Opcodes.INVOKESTATIC);
                            addListener.owner = HELPERS;
                            addListener.name = "addListenerSafeTyped";
                            addListener.desc = helperDescriptor;
                            addListener.itf = false;
                            m.instructions.insertBefore(addListener, new org.objectweb.asm.tree.LdcInsnNode(eventType));
                            n++;
                        }
                    }
                    // a method reference (FluidStack::getTag) is a handle, not a call: an exact rule redirects it to the same helper (receiver first, as for an unbound reference)
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (!(indy.bsmArgs[i] instanceof org.objectweb.asm.Handle hd)) continue;
                        if (hd.getTag() != Opcodes.H_INVOKEVIRTUAL && hd.getTag() != Opcodes.H_INVOKEINTERFACE && hd.getTag() != Opcodes.H_INVOKESTATIC) continue;
                        String hr = rules.get(hd.getOwner() + "." + hd.getName() + hd.getDesc());
                        boolean anyHandleReceiver = false;
                        // an any-receiver rule (FriendlyByteBuf::readRegistryId) applies to references to game, NeoForge and facade methods; a mod's
                        // own method of that name is left alone
                        if (hr == null && hd.getTag() != Opcodes.H_INVOKESTATIC && (hd.getOwner().startsWith("net/minecraft/")
                                || hd.getOwner().startsWith("net/neoforged/") || hd.getOwner().startsWith("legacyconnector/"))) {
                            hr = rules.get("*." + hd.getName() + hd.getDesc());
                            anyHandleReceiver = hr != null;
                        }
                        if (hr == null || hr.startsWith("TailClient.") || hr.startsWith("@")) continue;
                        String hOwner = hr.startsWith("Tail.") ? TAIL : hr.startsWith("Early.") ? EARLY : helperClass(hr);
                        if (hr.startsWith("Tail.")) hr = hr.substring(5);
                        else if (hr.startsWith("Early.")) hr = hr.substring(6);
                        if (hr.indexOf('/') >= 0) hr = hr.substring(hr.lastIndexOf('.') + 1);
                        String hDesc = hd.getTag() == Opcodes.H_INVOKESTATIC ? hd.getDesc()
                                : "(L" + (anyHandleReceiver ? "java/lang/Object" : hd.getOwner()) + ";" + hd.getDesc().substring(1);
                        indy.bsmArgs[i] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, hOwner, hr, hDesc, false);
                        n++;
                    }
                    continue;
                }
                if (!(in instanceof MethodInsnNode call)) continue;
                // Forge's Lazy is an interface, NeoForge's a class: the call must name a Methodref, not an InterfaceMethodref
                if (call.itf && call.owner.equals("net/neoforged/neoforge/common/util/Lazy")) {
                    call.itf = false;
                    if (call.getOpcode() == Opcodes.INVOKEINTERFACE) call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    n++;
                }
                String helper = rules.get(call.owner + "." + call.name + call.desc);
                boolean anyReceiver = false;
                if (helper == null) {
                    helper = rules.get("*." + call.name + call.desc);
                    anyReceiver = helper != null;
                }
                // a mod class with a getCapability(cap) of its own that is not a provider (Thermal Dynamics' Grid answers its energy and fluid capability
                // there): the wildcard rule would send the call to NeoForge's capability lookup, which knows nothing of it, so the duct had no capability
                if (anyReceiver && call.name.equals("getCapability") && call.desc.equals(ONE_ARG_GET_CAPABILITY_DESC) && hierarchy != null
                        && !call.owner.startsWith("[") && hierarchy.declaredIn(call.owner, call.name, call.desc) == Mc1201Hierarchy.Origin.MOD) continue;
                // a super call (a mod event's own setResult that calls super.setResult) reaches the rule as a virtual call does: Event has no such method
                boolean superCall = call.getOpcode() == Opcodes.INVOKESPECIAL && !call.name.equals("<init>");
                String eventRule = helper == null && (call.getOpcode() == Opcodes.INVOKEVIRTUAL || superCall) ? rules.get("@event." + call.name + call.desc) : null;
                if (eventRule != null && !call.owner.equals("net/neoforged/bus/api/ICancellableEvent")
                        && (call.owner.startsWith("net/neoforged/") || call.owner.startsWith(FACADE_EVENTS) && call.owner.contains("Event")
                                || modEvents != null && modEvents.test(call.owner))
                        // a mod event class that declares the method itself (an override that also records the result): its own method is called
                        && !(hierarchy != null && !call.owner.startsWith("net/neoforged/")
                                && hierarchy.declaredIn(call.owner, call.name, call.desc) == Mc1201Hierarchy.Origin.MOD)) {
                    // NeoForge's events are only cancellable when they say so (ICancellableEvent): Forge's Event had the methods itself
                    helper = eventRule;
                    anyReceiver = true;
                    if (superCall) call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    // Forge's Event.getPhase(): the priority of the listener being run. In a @SubscribeEvent method that is the annotation's priority,
                    // known here; elsewhere the helper answers NORMAL (a listener added in code at another priority is not known to it)
                    String phase = "eventGetPhase".equals(helper) && call.desc.equals(GET_PHASE_DESC) ? subscribedPriority(m) : null;
                    if (phase != null) {
                        m.instructions.insertBefore(call, new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
                        m.instructions.set(call, new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, EVENT_PRIORITY, phase, "L" + EVENT_PRIORITY + ";"));
                        n++;
                        continue;
                    }
                }
                // a call through a class of the jar that inherits the method (ItemStackHandlerNA.serializeNBT() where ItemStackHandlerNA extends ItemStackHandler): the
                // rule of the declaring Minecraft/NeoForge class applies when no class of the mod declares the method on the way up; the helper takes that ancestor
                // A static method is inherited the same way: javac names the class the call was written through, so
                // MyShapedRecipe.itemStackFromJson(json) in a ShapedRecipe subclass is 1.20.1's ShapedRecipe.itemStackFromJson (an interface's static is not inherited)
                String ruleOwner = null;
                boolean inheritedStatic = call.getOpcode() == Opcodes.INVOKESTATIC && !call.itf;
                if (helper == null && hierarchy != null && (call.getOpcode() == Opcodes.INVOKEVIRTUAL || call.getOpcode() == Opcodes.INVOKEINTERFACE || inheritedStatic
                        || call.getOpcode() == Opcodes.INVOKESPECIAL && !call.name.equals("<init>"))
                        && !call.owner.startsWith("[") && !hierarchy.isMinecraft(call.owner) && hierarchy.knows(call.owner)
                        && hierarchy.declaredIn(call.owner, call.name, call.desc) == Mc1201Hierarchy.Origin.MINECRAFT) {
                    for (String ancestor : hierarchy.minecraftAncestors(call.owner)) {
                        if (ancestor.equals(call.owner)) continue;
                        String viaAncestor = rules.get(ancestor + "." + call.name + call.desc);
                        if (viaAncestor == null) continue;
                        helper = viaAncestor;
                        ruleOwner = ancestor;
                        break;
                    }
                }
                if (helper == null) continue;
                String helperOwner = null;
                if (helper.startsWith("TailClient.")) {   // the client-only part of the tail (client event classes must not be loaded by a dedicated server)
                    helperOwner = TAIL_CLIENT;
                    helper = helper.substring(11);
                } else if (helper.startsWith("Early.")) {   // "Early.name": Early1201, which loads no game class (mixin config plugins call these before mixins apply)
                    helperOwner = EARLY;
                    helper = helper.substring(6);
                } else if (helper.startsWith("Tail.")) {   // forge-call-rewrites.tsv value "Tail.name": the helper is in ForgeApiTail1201 (the long tail of small event/hook adapters)
                    helperOwner = TAIL;
                    helper = helper.substring(5);
                } else if (helper.indexOf('/') >= 0) {   // "org/x/Helpers.name": a helper of another stage's package
                    helperOwner = helper.substring(0, helper.lastIndexOf('.'));
                    helper = helper.substring(helper.lastIndexOf('.') + 1);
                }
                if (call.getOpcode() == Opcodes.INVOKESPECIAL) {
                    // super.getCapability(...) of a legacy class whose parent is a Minecraft class has no method to call any more: the base behaviour is the helper's
                    boolean minecraftOwner = call.owner.startsWith("net/minecraft/") || call.owner.startsWith("net/neoforged/");
                    // a super call naming a class of the jar that inherits the method from the rule's class (no class of the mod declares it on the way up, see
                    // above: Titanium's SidedFluidTankComponent calling super.readFromNBT(tag) of its FluidTankComponent) is that class's base behaviour too
                    if (call.name.equals("<init>") || !(minecraftOwner || ruleOwner != null || baseIsMinecraft != null && baseIsMinecraft.test(call.owner, call.desc))) continue;
                    helper = "super" + Character.toUpperCase(helper.charAt(0)) + helper.substring(1);
                }
                String desc = call.desc;
                if (call.getOpcode() != Opcodes.INVOKESTATIC) {
                    Type[] args = Type.getArgumentTypes(call.desc);
                    Type[] withReceiver = new Type[args.length + 1];
                    withReceiver[0] = anyReceiver ? Type.getObjectType("java/lang/Object") : Type.getObjectType(ruleOwner != null ? ruleOwner : call.owner);   // a "*" rule's helper takes any receiver
                    System.arraycopy(args, 0, withReceiver, 1, args.length);
                    desc = Type.getMethodDescriptor(Type.getReturnType(call.desc), withReceiver);
                }
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, helperOwner != null ? helperOwner : helperClass(helper), helper, desc, false));
                n++;
            }
        }
        return n;
    }

    private static Type listenerEventType(org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
        if (!"java/lang/invoke/LambdaMetafactory".equals(indy.bsm.getOwner()) || indy.bsmArgs.length < 3
                || !(indy.bsmArgs[1] instanceof org.objectweb.asm.Handle implementation)
                || !(indy.bsmArgs[2] instanceof Type instantiated) || instantiated.getSort() != Type.METHOD) return null;
        Type[] args = instantiated.getArgumentTypes();
        if (args.length != 1) return null;
        if (args[0].getSort() != Type.OBJECT || args[0].getInternalName().equals("java/lang/Object")) {
            Type[] implementationArgs = Type.getArgumentTypes(implementation.getDesc());
            if (implementationArgs.length == 0) return null;
            // LambdaMetafactory passes captured arguments before the Consumer's argument, even for a static implementation.
            Type candidate = implementationArgs[implementationArgs.length - 1];
            return candidate.getSort() == Type.OBJECT ? candidate : null;
        }
        return args[0];
    }

    private static MethodInsnNode nextRealMethodCall(AbstractInsnNode instruction) {
        for (AbstractInsnNode cursor = instruction.getNext(); cursor != null; cursor = cursor.getNext()) {
            if (cursor.getOpcode() < 0) continue;
            return cursor instanceof MethodInsnNode call ? call : null;
        }
        return null;
    }

    /** Finds the registration when javac stores a non-capturing listener in a local before loading the event bus. */
    private static MethodInsnNode listenerCallUsingStoredLambda(org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
        AbstractInsnNode cursor = indy.getNext();
        while (cursor != null && cursor.getOpcode() < 0) cursor = cursor.getNext();
        if (!(cursor instanceof org.objectweb.asm.tree.VarInsnNode store) || store.getOpcode() != Opcodes.ASTORE) return null;
        for (cursor = cursor.getNext(); cursor != null; cursor = cursor.getNext()) {
            if (cursor instanceof org.objectweb.asm.tree.VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == store.var) {
                MethodInsnNode call = nextRealMethodCall(load);
                if (call != null && isInferredAddListener(call)) return call;
            }
            if (cursor instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode) return null;
        }
        return null;
    }

    private static boolean isInferredAddListener(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKEINTERFACE
                && call.owner.equals("net/neoforged/bus/api/IEventBus")
                && call.name.equals("addListener")
                && typedListenerDescriptor(call.desc) != null;
    }

    private static String typedListenerDescriptor(String oldDescriptor) {
        return switch (oldDescriptor) {
            case "(Ljava/util/function/Consumer;)V" ->
                    "(Lnet/neoforged/bus/api/IEventBus;Ljava/util/function/Consumer;Ljava/lang/Class;)V";
            case "(Lnet/neoforged/bus/api/EventPriority;Ljava/util/function/Consumer;)V" ->
                    "(Lnet/neoforged/bus/api/IEventBus;Lnet/neoforged/bus/api/EventPriority;Ljava/util/function/Consumer;Ljava/lang/Class;)V";
            case "(Lnet/neoforged/bus/api/EventPriority;ZLjava/util/function/Consumer;)V" ->
                    "(Lnet/neoforged/bus/api/IEventBus;Lnet/neoforged/bus/api/EventPriority;ZLjava/util/function/Consumer;Ljava/lang/Class;)V";
            default -> null;
        };
    }

    static final String FACADE_EVENTS = "legacyconnector/v1_20_1/net/minecraftforge/";
    static final String CANCELABLE = "Lnet/minecraftforge/eventbus/api/Cancelable;";
    static final String CANCELLABLE_EVENT = "net/neoforged/bus/api/ICancellableEvent";

    /**
     * A mod event annotated {@code @Cancelable} (Forge) gets NeoForge's {@code ICancellableEvent}: the bus then honours {@code setCanceled}, which Forge's Event
     * had itself. Subclasses inherit the interface.
     */
    static boolean markCancelable(ClassNode node) {
        if (node.invisibleAnnotations == null && node.visibleAnnotations == null) return false;
        boolean annotated = false;
        for (var list : java.util.List.of(node.visibleAnnotations == null ? java.util.List.<org.objectweb.asm.tree.AnnotationNode>of() : node.visibleAnnotations,
                node.invisibleAnnotations == null ? java.util.List.<org.objectweb.asm.tree.AnnotationNode>of() : node.invisibleAnnotations)) {
            for (var a : list) if (CANCELABLE.equals(a.desc)) annotated = true;
        }
        if (!annotated || node.interfaces.contains(CANCELLABLE_EVENT)) return false;
        node.interfaces.add(CANCELLABLE_EVENT);
        return true;
    }

    /** Forge Event methods a mod interface can ask its event classes for: name, descriptor, helper of ForgeApi1201 (receiver as Object). */
    private static final String[][] EVENT_CONTRACT = {
            {"isCanceled", "()Z", "legacyEventIsCanceled"},
            {"setCanceled", "(Z)V", "legacyEventSetCanceled"},
            {"isCancelable", "()Z", "legacyEventIsCancelable"}};

    /**
     * A mod event class whose own interface declares Forge's {@code isCanceled()}, {@code setCanceled(boolean)} or {@code isCancelable()} (an event contract
     * a library shares between its loaders) relied on Forge's Event to implement them; NeoForge's Event has none, so calls through the interface hit
     * AbstractMethodError. The class gets them, answered by ForgeApi1201 with Forge's semantics. Not when the class or an ancestor below the Event already
     * implements one (its own method, or ICancellableEvent's default on a class marked {@code @Cancelable}).
     */
    static int addEventContract(ClassNode node, Mc1201Hierarchy h) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        int added = 0;
        for (String[] c : EVENT_CONTRACT) {
            String key = c[0] + c[1];
            boolean declared = false;
            for (MethodNode m : node.methods) if (m.name.equals(c[0]) && m.desc.equals(c[1])) declared = true;
            if (declared || !h.modSuperDeclaresAbstract(node.name, key) || h.implementedBelow(node.name, "net/neoforged/bus/api/Event", key)) continue;
            MethodNode out = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, c[0], c[1], null, null);
            out.visitVarInsn(Opcodes.ALOAD, 0);
            boolean setter = c[1].startsWith("(Z");
            if (setter) out.visitVarInsn(Opcodes.ILOAD, 1);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, c[2], "(Ljava/lang/Object;" + c[1].substring(1), false);
            out.visitInsn(setter ? Opcodes.RETURN : Opcodes.IRETURN);
            out.maxStack = 2;
            out.maxLocals = setter ? 2 : 1;
            node.methods.add(out);
            added++;
        }
        return added;
    }

    /** Capability helpers live in their own class. */
    private static String helperClass(String helper) {
        if (helper.indexOf('/') >= 0) return helper.substring(0, helper.lastIndexOf('.'));
        return helper.toLowerCase().contains("getcapability") ? CAPS : HELPERS;
    }

    static final String TAIL = "legacyconnector/v1_20_1/ForgeApiTail1201";
    static final String EARLY = "legacyconnector/v1_20_1/Early1201";
    static final String TAIL_CLIENT = "legacyconnector/v1_20_1/ForgeApiTailClient1201";
    static final String CAPS = "legacyconnector/v1_20_1/Caps1201";
    static final String PROVIDER = "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/ICapabilityProvider";
    static final String ONE_ARG_GET_CAPABILITY_DESC = "(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;)"
            + "Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;";
    static final String GET_CAPABILITY_DESC ="(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/Direction;)"
            + "Llegacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional;";

    /**
     * A class that declares Forge's {@code getCapability(cap, side)} is a capability provider: it gets the facade interface so calls can reach it
     * (the method no longer overrides anything in NeoForge's block entity / entity / item classes).
     */
    static boolean markProviders(ClassNode node) {
        boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
        boolean marked = false;
        for (MethodNode m : node.methods) {
            // Item.initCapabilities(stack, nbt) no longer overrides anything: the facade interface lets Caps1201 call it. An interface of the mod that
            // gives items a default initCapabilities (an item class implementing it declares none of its own) gets the facade too, so its items have it
            if (m.name.equals("initCapabilities") && m.desc.equals(INIT_CAPABILITIES_DESC) && (m.access & Opcodes.ACC_STATIC) == 0
                    && (!isInterface || (m.access & Opcodes.ACC_ABSTRACT) == 0)
                    && !node.interfaces.contains(INIT_CAPABILITIES)) {
                node.interfaces.add(INIT_CAPABILITIES);
                marked = true;
            }
        }
        if (isInterface) return marked;
        if (node.interfaces.contains(PROVIDER)) return marked;
        for (MethodNode m : node.methods) {
            if (m.name.equals("getCapability") && m.desc.equals(GET_CAPABILITY_DESC) && (m.access & Opcodes.ACC_STATIC) == 0) {
                node.interfaces.add(PROVIDER);
                return true;
            }
        }
        return marked;
    }

    static final String BURN_DESC = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;)I";

    /**
     * A mod item's {@code getBurnTime(stack, type)} override answered -1 for "not decided here, use the vanilla value"; NeoForge 1.21.1 throws on a negative
     * result (JEI's fuel list crashed on it). Every return goes through {@code ApiCompat.burnResult}.
     */
    static boolean fixBurnTime(ClassNode node) {
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getBurnTime") || !m.desc.equals(BURN_DESC) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (in.getOpcode() != Opcodes.IRETURN) continue;
                org.objectweb.asm.tree.InsnList add = new org.objectweb.asm.tree.InsnList();
                add.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
                add.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 2));
                add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylepitcock/legacyconnector/v1_20_1/migrate/ApiCompat", "burnResult",
                        "(I" + BURN_DESC.substring(1), false));
                m.instructions.insertBefore(in, add);
                changed = true;
            }
            if (changed) m.maxStack = Math.max(m.maxStack, 3);
        }
        return changed;
    }

    /**
     * Forge 1.20.1 made the game objects capability providers (entities, block entities, stacks, levels, chunks), so mods cast them to
     * {@code ICapabilityProvider} or test them with {@code instanceof}; 1.21.1's objects do not implement the facade, so the cast threw (an
     * AttachCapabilitiesEvent handler casting the entity, for every entity made). A cast becomes {@code Caps1201.asProvider} (the object itself when
     * it is a provider, else a provider answering through the layer's lookup) and a type test {@code Caps1201.isProvider}.
     */
    static int providerCasts(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.TypeInsnNode t) || !t.desc.equals(PROVIDER)) continue;
                if (t.getOpcode() == Opcodes.CHECKCAST) {
                    m.instructions.set(t, new MethodInsnNode(Opcodes.INVOKESTATIC, CAPS, "asProvider", "(Ljava/lang/Object;)L" + PROVIDER + ";", false));
                    n++;
                } else if (t.getOpcode() == Opcodes.INSTANCEOF) {
                    m.instructions.set(t, new MethodInsnNode(Opcodes.INVOKESTATIC, CAPS, "isProvider", "(Ljava/lang/Object;)Z", false));
                    n++;
                }
            }
        }
        return n;
    }

    static final String INIT_CAPABILITIES = "legacyconnector/v1_20_1/Caps1201$InitCapabilities1201";
    static final String INIT_CAPABILITIES_DESC = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)L" + PROVIDER + ";";
    private static final String EVENT_PRIORITY = "net/neoforged/bus/api/EventPriority";
    private static final String GET_PHASE_DESC = "()L" + EVENT_PRIORITY + ";";

    /** The priority of a {@code @SubscribeEvent} method (its constant name; NORMAL when the annotation names none), or null when the method has no such annotation. */
    static String subscribedPriority(MethodNode m) {
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list == null) continue;
            for (org.objectweb.asm.tree.AnnotationNode a : list) {
                if (!a.desc.equals("Lnet/neoforged/bus/api/SubscribeEvent;") && !a.desc.equals("Lnet/minecraftforge/eventbus/api/SubscribeEvent;")) continue;
                if (a.values != null) for (int k = 0; k + 1 < a.values.size(); k += 2) {
                    if ("priority".equals(a.values.get(k)) && a.values.get(k + 1) instanceof String[] e && e.length == 2) return e[1];
                }
                return "NORMAL";
            }
        }
        return null;
    }
}
