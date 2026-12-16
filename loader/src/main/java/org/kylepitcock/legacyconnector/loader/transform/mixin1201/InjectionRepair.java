package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Proves every injector of a mixin class against the 1.21.1 classes and repairs or removes the ones that cannot apply.
 *
 * <p>For each {@code method} selector (and each {@code @At(target)}) of an {@code @Inject}, {@code @Redirect}, {@code @ModifyArg(s)}, {@code @ModifyVariable},
 * {@code @ModifyConstant} or MixinExtras injector, the target is looked up in the {@link HostIndex}:
 * <ul>
 *   <li><b>exact</b>: the method exists as written, or (name only) the handler's captured parameters are a prefix of one overload: untouched;</li>
 *   <li><b>signature changed</b>: the name exists but not with that signature. When the old parameters reappear in order among the new ones, in one way only
 *       and with the return type unchanged (parameters were added), the selector gets the new descriptor and the {@code @Inject} handler gets the added
 *       parameters (ignored), see {@link HandlerResigner}. Anything else (removed, reordered or retyped parameters) cannot be repaired;</li>
 *   <li><b>gone</b>: the member (or its class) does not exist in 1.21.1, proven by a complete chain of indexed classes.</li>
 * </ul>
 * A gone or unrepairable selector is removed from its annotation, an annotation without selectors is removed from its handler and a handler without
 * injectors is removed from the class, each with one line in the report; the rest of the mixin and of the mod stays.
 *
 * <p>Portions adapted from Retromod (https://github.com/Bownlux/Retromod), MIT License, Copyright (c) 2026 Bownlux
 * ({@code AutomaticMixinTranslator}: unique same-name target, ordered-subsequence parameter addition, handler layout checks, coupled selector and handler repair).
 */
public final class InjectionRepair {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String MODIFY_RETURN = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    /** Injectors whose handler does not mirror the parameters of the call an {@code @At(target)} names: the target descriptor can change alone. */
    private static final Set<String> AT_SELECTOR_ONLY = Set.of(INJECT, "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", MODIFY_VARIABLE);
    private static final Set<String> INJECTORS = Set.of(INJECT, REDIRECT, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            MODIFY_VARIABLE, "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;", "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
            "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
    private static final Pattern SELECTOR = Pattern.compile("^(L[^;]+;)?([A-Za-z0-9_$<>]+)(\\(.*)?$");
    private static final Pattern AT_TARGET = Pattern.compile("^L([^;]+);([A-Za-z0-9_$<>]+)(\\(.*|:.*)?$");

    /** What the proof found, summed over the mod. */
    public static final class Counts {
        public int exact;
        public int repaired;
        public int dropped;
        public int unproven;
        public int atExact;
        public int atRepaired;
        public int atDropped;
        /** Handlers that got parameters inserted (their class needs its frames recomputed). */
        public int handlersChanged;
        /** One line per repaired or dropped injection, for the compatibility report. */
        public final List<String> notes = new ArrayList<>();
        /** One entry per dropped injection or injection point: {@code kind TAB owner.name+descriptor TAB reason} (kind: method, at), for the census tool. */
        public final List<String> droppedTargets = new ArrayList<>();

        public String summary() {
            return exact + " injection selector(s) exact in 1.21.1, " + repaired + " re-signed for added parameters, " + dropped + " dropped (target gone or not repairable), "
                    + unproven + " not provable (kept); @At targets: " + atExact + " exact, " + atRepaired + " repaired, " + atDropped + " dropped";
        }
    }

    private enum Kind { EXACT, REPAIR, DEAD, KEEP, REMAP }

    private record Outcome(Kind kind, String selector, List<ParamAlignment.Insert> inserts, String reason, TargetRemap.Entry entry, String target) {
        Outcome(Kind kind, String selector, List<ParamAlignment.Insert> inserts, String reason) {
            this(kind, selector, inserts, reason, null, null);
        }

        /** The same outcome, remembering the 1.20.1 member ({@code owner.name+descriptor}) it concerns (census of dropped targets). */
        Outcome at(String member) {
            return new Outcome(kind, selector, inserts, reason, entry, member);
        }

        static Outcome remap(String selector, TargetRemap.Entry entry) {
            return new Outcome(Kind.REMAP, selector, List.of(), null, entry, null);
        }

        static final Outcome EXACT = new Outcome(Kind.EXACT, null, List.of(), null);
        static final Outcome KEEP = new Outcome(Kind.KEEP, null, List.of(), null);

        static Outcome dead(String why) {
            return new Outcome(Kind.DEAD, null, List.of(), why);
        }

        static Outcome repair(String selector, List<ParamAlignment.Insert> inserts) {
            return new Outcome(Kind.REPAIR, selector, inserts, null);
        }
    }

    private InjectionRepair() {}

    public static boolean isInjector(String desc) {
        return INJECTORS.contains(desc);
    }

    /**
     * The 1.20.1 descriptors the refmap gives for the {@code method} selectors of this class, by annotation (read before the annotation strings are rewritten).
     *
     * @param refmap annotation string to old descriptor (from {@link Refmaps}); may be null
     * @param mapDesc moves class names of a descriptor to their 1.21.1 names
     */
    public static Map<AnnotationNode, List<String>> refmapHints(ClassNode node, Map<String, String> refmap, java.util.function.UnaryOperator<String> mapDesc) {
        Map<AnnotationNode, List<String>> out = new IdentityHashMap<>();
        if (refmap == null || refmap.isEmpty()) return out;
        for (MethodNode m : node.methods) {
            for (AnnotationNode a : injectorAnnotations(m)) {
                List<Object> methods = stringList(a, "method");
                if (methods == null) continue;
                List<String> hints = new ArrayList<>();
                for (Object o : methods) {
                    String h = o instanceof String s ? refmap.get(s) : null;
                    hints.add(h == null ? null : mapDesc.apply(h));
                }
                out.put(a, hints);
            }
        }
        return out;
    }

    /**
     * Proves and repairs the injectors of {@code node}. {@code targets} are the (already renamed) mixin target classes. Returns true when something changed.
     */
    public static boolean run(ClassNode node, List<String> targets, HostIndex idx, Map<AnnotationNode, List<String>> hints, Counts counts) {
        List<String> hosts = new ArrayList<>();
        for (String t : targets) if (idx.hasClass(t)) hosts.add(t);
        if (hosts.isEmpty()) return false;
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            List<AnnotationNode> injectors = injectorAnnotations(handler);
            if (injectors.isEmpty()) continue;
            changed |= repairHandler(node, handler, injectors, hosts, idx, hints, counts);
        }
        return changed;
    }

    private static boolean repairHandler(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        String id = node.name + "." + handler.name + simple(handler.desc);
        // pass 1: judge every selector and @At; the handler is re-signed once, so all repairs of it must agree on the inserted parameters
        record Item(AnnotationNode a, List<Object> methods, List<Outcome> outcomes) {}
        List<Item> items = new ArrayList<>();
        List<ParamAlignment.Insert> handlerInserts = null;
        boolean conflict = false;
        for (AnnotationNode a : injectors) {
            List<Object> methods = stringList(a, "method");
            if (methods == null) continue;
            List<String> hs = hints.getOrDefault(a, List.of());
            List<Outcome> outs = new ArrayList<>();
            for (int i = 0; i < methods.size(); i++) {
                Outcome o = methods.get(i) instanceof String s ? selectorOutcome(a, handler, s, i < hs.size() ? hs.get(i) : null, hosts, idx) : Outcome.KEEP;
                outs.add(o);
                if (o.kind == Kind.REPAIR && !o.inserts.isEmpty()) {
                    if (handlerInserts == null) handlerInserts = o.inserts;
                    else if (!handlerInserts.equals(o.inserts)) conflict = true;
                }
            }
            items.add(new Item(a, methods, outs));
        }
        if (handlerInserts != null) {
            // a handler that also serves a selector that stays as it is cannot take the new parameters
            for (Item it : items) for (Outcome o : it.outcomes) if (o.kind == Kind.EXACT || o.kind == Kind.KEEP || o.kind == Kind.REPAIR && o.inserts.isEmpty()) conflict = true;
        }
        boolean resign = handlerInserts != null && !conflict;
        if (resign && !HandlerResigner.canResign(handler, handlerInserts)) {
            resign = false;
            conflict = true;
        }
        boolean changed = false;
        List<AnnotationNode> dead = new ArrayList<>();
        Map<AnnotationNode, TargetRemap.Entry> remaps = new IdentityHashMap<>();
        for (Item it : items) {
            List<Object> kept = new ArrayList<>();
            for (int i = 0; i < it.methods.size(); i++) {
                Outcome o = it.outcomes.get(i);
                Object sel = it.methods.get(i);
                Outcome eff = o.kind == Kind.REPAIR && !o.inserts.isEmpty() && conflict
                        ? (hasLocalsCapture(it.a) ? Outcome.KEEP : Outcome.dead("signature changed and the handler " + handler.name + " cannot be re-signed (position-bound parameter annotations or conflicting repairs)")) : o;
                switch (eff.kind) {
                    case EXACT -> {
                        counts.exact++;
                        kept.add(sel);
                    }
                    case KEEP -> {
                        counts.unproven++;
                        kept.add(sel);
                    }
                    case REPAIR -> {
                        counts.repaired++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " re-signed for 1.21.1: " + (eff.inserts.isEmpty() ? "" : "parameter(s) " + describe(eff.inserts) + " inserted into the handler, ")
                                + "target is now " + eff.selector);
                        kept.add(eff.selector);
                        changed = true;
                    }
                    case REMAP -> {
                        counts.repaired++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " moved to " + eff.selector + " through a wrapper handler (parameters of 1.21.1 rebuilt for the old handler)");
                        kept.add(eff.selector);
                        remaps.put(it.a, eff.entry);
                        changed = true;
                    }
                    case DEAD -> {
                        counts.dropped++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " dropped: " + eff.reason);
                        counts.droppedTargets.add("method	" + (eff.target != null ? eff.target : String.valueOf(sel)) + "	" + eff.reason + "	" + it.a.desc.substring(it.a.desc.lastIndexOf('/') + 1));
                        changed = true;
                    }
                }
            }
            if (kept.isEmpty() && !it.methods.isEmpty()) {
                dead.add(it.a);
                continue;
            }
            if (kept.size() != it.methods.size() || changed) setList(it.a, "method", kept);
            // the injection points
            if (atProof(it.a, handler, id, idx, counts, hosts)) changed = true;
            if (isDeadByAt(it.a)) dead.add(it.a);
            TargetRemap.Entry re = remaps.get(it.a);
            if (re != null && !dead.contains(it.a) && (it.methods.size() != 1 || !TargetRemap.wrap(node, handler, it.a, re))) dead.add(it.a);
        }
        if (resign && changed && HandlerResigner.resign(handler, handlerInserts)) counts.handlersChanged++;
        for (AnnotationNode d : dead) {
            if (handler.invisibleAnnotations != null) handler.invisibleAnnotations.remove(d);
            if (handler.visibleAnnotations != null) handler.visibleAnnotations.remove(d);
            changed = true;
        }
        if (!dead.isEmpty() && !hasMixinAnnotation(handler) && !referenced(node, handler)) node.methods.remove(handler);
        return changed;
    }

    // ---- method selectors ---------------------------------------------------------------------------------------------------

    private static Outcome selectorOutcome(AnnotationNode a, MethodNode handler, String text, String hint, List<String> hosts, HostIndex idx) {
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches()) return Outcome.KEEP;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String desc = m.group(3);
        if (desc != null && desc.indexOf(')') < 0) return Outcome.KEEP;
        if (unmappedOrSynthetic(name)) return Outcome.KEEP;
        List<String> owners = ownerPart != null ? List.of(ownerPart.substring(1, ownerPart.length() - 1)) : hosts;
        List<Outcome> outs = new ArrayList<>();
        for (String owner : owners) {
            HostIndex.Lookup lk = idx.hasClass(owner) ? idx.methods(owner, TargetRemap.renamed(owner, name, idx.allSupers(owner))) : null;
            if (lk == null) {
                // an owner the index lacks is a class 1.21.1 no longer has only when it is a Minecraft class
                outs.add(ownerPart != null && owner.startsWith("net/minecraft/") ? Outcome.dead("class " + owner.replace('/', '.') + " does not exist in 1.21.1").at(owner + "." + name) : Outcome.KEEP);
            } else {
                outs.add(one(idx, a.desc, handler, owner, ownerPart, name, desc, hint, lk, a));
            }
        }
        return combine(outs);
    }

    private static final Pattern UNMAPPED = Pattern.compile("^(m|f)_\\d+_$|^(method|field)_\\d+$|^func_\\d+_\\w+$");

    /** Names the proof does not judge: synthetic members of vanilla, and SRG or intermediary names that no table moved (a name that is not Mojang's proves nothing). */
    private static boolean unmappedOrSynthetic(String name) {
        return name.startsWith("lambda$") || name.startsWith("access$") || UNMAPPED.matcher(name).matches();
    }

    private static Outcome combine(List<Outcome> outs) {
        List<Outcome> alive = new ArrayList<>();
        for (Outcome o : outs) if (o.kind != Kind.DEAD) alive.add(o);
        if (alive.isEmpty()) return outs.get(0);
        if (alive.size() == 1) return alive.get(0);
        Outcome first = alive.get(0);
        for (Outcome o : alive) if (o.kind != first.kind || o.kind == Kind.REPAIR && !(o.selector.equals(first.selector) && o.inserts.equals(first.inserts))) return Outcome.KEEP;
        return first;
    }


    private static Outcome one(HostIndex idx, String injector, MethodNode handler, String owner, String ownerPart, String name, String desc, String hint, HostIndex.Lookup lk, AnnotationNode a) {
        // a constructor 1.21.1 no longer has, whose work point the layer puts back as a method with the same descriptor (K rows of mixin-targets.tsv)
        if ("<init>".equals(name) && INJECT.equals(injector)) {
            String old = desc != null ? desc : hint != null ? hint : capturedVoidDesc(handler);
            String moved = TargetRemap.movedConstructor(owner, old);
            if (moved != null && (lk.gone() || !lk.declared().contains(old))) return Outcome.repair((ownerPart == null ? "" : ownerPart) + moved + old, List.of());
        }
        Outcome o = oneInner(idx, injector, handler, owner, ownerPart, name, desc, hint, lk, a);
        // a renamed target is reachable only through its table remap (any other repair would keep the old name)
        String renamed = TargetRemap.renamed(owner, name, idx.allSupers(owner));
        if (!renamed.equals(name) && o.kind != Kind.DEAD && o.kind != Kind.REMAP) {
            // a pure rename (same descriptor, the proof found the method under its new name): the selector takes the new name; anything else needs an M row
            String prefix = ownerPart == null ? "" : ownerPart;
            if (o.kind == Kind.EXACT || o.kind == Kind.KEEP) o = Outcome.repair(prefix + renamed + (desc == null ? "" : desc), List.of());
            else if (o.kind == Kind.REPAIR && o.selector.startsWith(prefix + name)) o = Outcome.repair(prefix + renamed + o.selector.substring((prefix + name).length()), o.inserts);
            else o = Outcome.dead("method " + name + " was renamed to " + renamed + " in 1.21.1 and no table row rebuilds its old parameters");
        }
        return o.kind == Kind.DEAD ? o.at(owner + "." + name + (desc != null ? desc : hint != null ? hint : "")) : o;
    }

    /** The descriptor of a void method taking the parameters an @Inject handler captures (those before its callback), or null without a callback. */
    private static String capturedVoidDesc(MethodNode handler) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return null;
        return Type.getMethodDescriptor(Type.VOID_TYPE, Arrays.copyOfRange(ha, 0, cb));
    }

    private static Outcome oneInner(HostIndex idx, String injector, MethodNode handler, String owner, String ownerPart, String name, String desc, String hint, HostIndex.Lookup lk, AnnotationNode a) {
        String prefix = ownerPart == null ? "" : ownerPart;
        String original = prefix + name + (desc == null ? "" : desc);
        if (lk.gone()) return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        if (lk.declared().isEmpty()) return Outcome.KEEP; // only inherited (Mixin does not inject there) or the chain is unknown: nothing provable
        // a static target needs a static handler; an instance target takes either
        List<String> decl = new ArrayList<>();
        for (String d : lk.declared()) if (!Boolean.TRUE.equals(idx.isStatic(owner, name, d)) || (handler.access & Opcodes.ACC_STATIC) != 0) decl.add(d);
        if (desc != null && lk.declared().contains(desc)) return Outcome.EXACT;
        boolean inject = INJECT.equals(injector);
        if (MODIFY_RETURN.equals(injector)) {
            // a target whose return type changed (double -> Vec3): the table's value adapter wraps the handler
            String o = desc != null ? desc : hint != null ? hint : TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
            TargetRemap.Entry re = o == null ? null : TargetRemap.method(owner, name, o, idx.allSupers(owner));
            if (re != null && re.valueAdapted() && lk.declared().contains(re.newDesc()))
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
        }
        if (!inject) {
            if (desc == null) return Outcome.EXACT;
            List<String> c = additions(desc, decl);
            if (c.size() != 1) return Outcome.dead("signature of " + name + desc + " changed in 1.21.1 and no overload is the old one with parameters added");
            List<ParamAlignment.Insert> ins = ParamAlignment.pureInsertions(desc, c.get(0));
            if (MODIFY_VARIABLE.equals(injector) && (has(a, "index") || mirrorsType(handler, ins))) return Outcome.dead("signature of " + name + desc + " changed (added parameter) and the local variable selection would move");
            if (!HandlerResigner.localsSurvive(handler, ins)) return Outcome.dead("signature of " + name + desc + " changed (added parameter) and a @Local capture would select another variable");
            return Outcome.repair(prefix + name + c.get(0), List.of());
        }
        // @Inject: the handler is (captured target parameters..., CallbackInfo[Returnable], captured locals / sugar...)
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return Outcome.KEEP;
        boolean localsCapture = hasLocalsCapture(a);
        List<Type> captured = new ArrayList<>(Arrays.asList(ha).subList(0, cb));
        boolean voidCb = ha[cb].getInternalName().endsWith("CallbackInfo");
        String old = desc != null ? desc : hint;
        // a name-only selector without a refmap: the table may know the one old signature the handler's parameters belong to
        if (old == null && !captured.isEmpty() && !lk.declared().isEmpty() && !localsCapture && lk.declared().stream().noneMatch(d -> captured.equals(Arrays.asList(Type.getArgumentTypes(d))))) old = TargetRemap.uniqueOldDescriptor(owner, name, captured, idx.allSupers(owner));
        if (old != null && !localsCapture) {
            // a vanilla method whose parameters 1.21.1 reordered or removed: the table gives the new descriptor and the sources of the old arguments
            TargetRemap.Entry re = TargetRemap.method(owner, name, old, idx.allSupers(owner));
            if (re != null && lk.declared().contains(re.newDesc()) && isPrefix(captured, Arrays.asList(Type.getArgumentTypes(old)))
                    && (re.returnConverted() ? !voidCb && Type.getReturnType(re.newDesc()).getSort() == Type.VOID : callbackFits(voidCb, re.newDesc()))
                    && captured.size() <= re.argMap().size()) {
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
            }
        }
        if (old == null && !voidCb && !localsCapture) {
            // a name-only selector: the handler's CallbackInfoReturnable<T> still names the 1.20.1 return type; a 1.21.1 target that returns an unrelated
            // type (Forge's PathPackResources, now a Pack.ResourcesSupplier) would make the handler's cast of getReturnValue() fail inside the target
            String oldRet = callbackReturnType(handler, cb);
            List<String> fitting = new ArrayList<>();
            for (String d : decl) if (callbackFits(voidCb, d) && !returnConflicts(idx, oldRet, Type.getReturnType(d))) fitting.add(d);
            if (oldRet != null && !decl.isEmpty() && fitting.isEmpty())
                return Outcome.dead("return type of " + name + " changed in 1.21.1 (the handler reads " + oldRet.replace('/', '.') + ", the method now returns "
                        + Type.getReturnType(decl.get(0)).getClassName() + ")");
        }
        if (old == null) {
            if (captured.isEmpty()) return Outcome.EXACT;
            for (String d : decl) if (callbackFits(voidCb, d) && captured.equals(Arrays.asList(Type.getArgumentTypes(d)))) {
                // Mixin takes all target parameters or none: a prefix is no valid handler. A name-only selector that 1.21.1 made ambiguous (a new overload,
                // ClientLevel.playLocalSound(Entity, SoundEvent, ...) next to the old (double, double, double, ...)) would hit the overload the handler does not
                // fit and fail the whole class: pin the one overload the handler captures.
                List<String> fitting = new ArrayList<>();
                for (String e : decl) if (callbackFits(voidCb, e) && captured.equals(Arrays.asList(Type.getArgumentTypes(e)))) fitting.add(e);
                return decl.size() > 1 && fitting.size() == 1 ? finish(original, prefix + name + d, List.of()) : Outcome.EXACT;
            }
            List<String> cands = new ArrayList<>();
            List<ParamAlignment.Insert> ins = null;
            for (String d : decl) {
                if (!callbackFits(voidCb, d)) continue;
                List<Type> na = Arrays.asList(Type.getArgumentTypes(d));
                if (na.size() <= captured.size()) continue;
                List<ParamAlignment.Insert> i = ParamAlignment.insertions(captured, na);
                if (i == null || i.isEmpty() || i.size() > ParamAlignment.MAX_INSERTED) continue;
                cands.add(d);
                ins = i;
            }
            if (cands.size() != 1) return localsCapture ? Outcome.KEEP : Outcome.dead("no overload of " + name + " takes the handler's parameters " + paramText(captured) + " (the 1.21.1 signature differs and the change is not an added parameter)");
            return finish(original, decl.size() > 1 ? prefix + name + cands.get(0) : original, leading(ins, captured.size()));
        }
        // the old signature is known (descriptor in the annotation, or from the refmap)
        Type[] oldArgs = Type.getArgumentTypes(old);
        if (desc == null && lk.declared().contains(old)) return Outcome.EXACT;
        if (!isPrefix(captured, Arrays.asList(oldArgs))) return Outcome.KEEP;
        Type oldReturn = Type.getReturnType(old);
        if (captured.isEmpty()) {
            if (desc == null) return Outcome.EXACT;
            // a handler that captures nothing follows the one overload with the same return type (it never sees the parameters), e.g. a wider refactor
            List<String> only = new ArrayList<>();
            for (String d : decl) if (Type.getReturnType(d).equals(oldReturn) && callbackFits(voidCb, d)) only.add(d);
            if (only.size() != 1) return localsCapture ? Outcome.KEEP : Outcome.dead("signature of " + name + desc + " changed in 1.21.1 and no single overload keeps its return type");
            return finish(original, prefix + name + only.get(0), List.of());
        }
        List<String> c = new ArrayList<>();
        for (String d : additions(old, decl)) if (callbackFits(voidCb, d)) c.add(d);
        if (c.size() != 1) {
            if (localsCapture) return Outcome.KEEP;
            // the same parameters, some of them now a subclass of the old type (FriendlyByteBuf -> RegistryFriendlyByteBuf): the old handler takes the new arguments
            String narrowed = narrowedOverload(idx, old, decl, voidCb);
            if (narrowed != null) {
                List<String> identity = new ArrayList<>();
                for (int i = 0; i < oldArgs.length; i++) identity.add(Integer.toString(i));
                return Outcome.remap(prefix + name + narrowed, new TargetRemap.Entry(narrowed, identity, "", List.of("narrowed")));
            }
            return Outcome.dead("signature of " + name + old + " changed in 1.21.1 and is not the old one with parameters added");
        }
        List<ParamAlignment.Insert> needed = leading(ParamAlignment.pureInsertions(old, c.get(0)), captured.size());
        return finish(original, desc != null || decl.size() > 1 ? prefix + name + c.get(0) : original, needed);
    }

    /** A repair that changes neither the selector nor the handler is not a repair: the handler already fits (it captures a prefix of the new parameters). */
    private static Outcome finish(String original, String selector, List<ParamAlignment.Insert> needed) {
        return needed.isEmpty() && selector.equals(original) ? Outcome.EXACT : Outcome.repair(selector, needed);
    }

    /** The insertions that lie before the last captured parameter; a parameter added after it needs no handler change (the handler captures a prefix). */
    private static List<ParamAlignment.Insert> leading(List<ParamAlignment.Insert> ins, int capturedCount) {
        List<ParamAlignment.Insert> out = new ArrayList<>();
        for (ParamAlignment.Insert i : ins) if (i.index() <= capturedCount) out.add(i);
        return out;
    }

    /**
     * The one overload with the old parameter count and return type whose every parameter is the old type or a subclass of it (an object the old handler can
     * take as it is), at least one of them changed; else null.
     */
    static String narrowedOverload(HostIndex idx, String oldDesc, List<String> candidates, boolean voidCb) {
        Type[] o = Type.getArgumentTypes(oldDesc);
        String found = null;
        for (String d : candidates) {
            if (!callbackFits(voidCb, d) || !Type.getReturnType(d).equals(Type.getReturnType(oldDesc))) continue;
            Type[] n = Type.getArgumentTypes(d);
            if (n.length != o.length) continue;
            boolean ok = true, changed = false;
            for (int i = 0; i < n.length && ok; i++) {
                if (n[i].equals(o[i])) continue;
                changed = true;
                ok = n[i].getSort() == Type.OBJECT && o[i].getSort() == Type.OBJECT && idx.allSupers(n[i].getInternalName()).contains(o[i].getInternalName());
            }
            if (!ok || !changed) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    private static List<String> additions(String oldDesc, List<String> candidates) {
        List<String> out = new ArrayList<>();
        for (String d : candidates) if (ParamAlignment.pureInsertions(oldDesc, d) != null) out.add(d);
        return out;
    }

    private static boolean mirrorsType(MethodNode handler, List<ParamAlignment.Insert> ins) {
        Type[] a = Type.getArgumentTypes(handler.desc);
        if (a.length == 0) return false;
        for (ParamAlignment.Insert i : ins) if (i.desc().equals(a[0].getDescriptor())) return true;
        return false;
    }

    /** The {@code T} of the handler's {@code CallbackInfoReturnable<T>} parameter (internal name), from its generic signature; null when not a class type. */
    static String callbackReturnType(MethodNode handler, int cb) {
        if (handler.signature == null) return null;
        try {
            int[] param = {-1};
            String[] found = {null};
            new org.objectweb.asm.signature.SignatureReader(handler.signature).accept(new org.objectweb.asm.signature.SignatureVisitor(Opcodes.ASM9) {
                int depth;

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitParameterType() {
                    param[0]++;
                    return this;
                }

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitReturnType() {
                    param[0] = Integer.MIN_VALUE;
                    return this;
                }

                @Override
                public void visitClassType(String name) {
                    depth++;
                    if (depth == 2 && param[0] == cb && found[0] == null) found[0] = name;
                }

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitTypeArgument(char wildcard) {
                    return this;
                }

                @Override
                public void visitEnd() {
                    depth--;
                }
            });
            return found[0];
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Whether a handler that reads the return value as {@code oldRet} cannot take what the 1.21.1 target returns: both class types, the new one in the index,
     * neither the same nor a subtype of the old one, and not a supertype of it either. Nothing is claimed for primitives or classes outside the index.
     */
    static boolean returnConflicts(HostIndex idx, String oldRet, Type newRet) {
        if (oldRet == null || newRet.getSort() != Type.OBJECT) return false;
        String now = newRet.getInternalName();
        if (now.equals(oldRet) || oldRet.equals("java/lang/Object") || !idx.hasClass(now)) return false;
        if (idx.allSupers(now).contains(oldRet)) return false;
        return !idx.allSupers(oldRet).contains(now);
    }

    private static boolean callbackFits(boolean voidCallback, String targetDesc) {
        return voidCallback == (Type.getReturnType(targetDesc).getSort() == Type.VOID);
    }

    private static boolean isPrefix(List<Type> captured, List<Type> args) {
        if (captured.size() > args.size()) return false;
        for (int i = 0; i < captured.size(); i++) if (!captured.get(i).equals(args.get(i))) return false;
        return true;
    }

    private static boolean hasLocalsCapture(AnnotationNode a) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2 && !"NO_CAPTURE".equals(e[1])) return true;
        }
        return false;
    }

    // ---- @At targets --------------------------------------------------------------------------------------------------------

    /** Repairs and prunes the {@code @At(target)} of an injector; returns true when something changed. */
    static boolean atProof(AnnotationNode injector, MethodNode handler, String id, HostIndex idx, Counts counts, List<String> hosts) {
        if (injector.values == null) return false;
        boolean changed = false;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            if (v instanceof AnnotationNode single && AT.equals(single.desc)) {
                // @Redirect, @ModifyArg, @ModifyVariable... take one @At, not an array: repaired and pinned the same way; an injector keeps its only point
                changed |= singleAtProof(injector, handler, single, id, idx, counts, hosts);
                continue;
            }
            List<Object> ats = v instanceof List<?> l ? castList(l) : null;
            if (ats == null) continue;
            for (Iterator<Object> it = ats.iterator(); it.hasNext(); ) {
                if (!(it.next() instanceof AnnotationNode at) || !AT.equals(at.desc)) continue;
                if (objectHolderSync(at)) {
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": ObjectHolderRegistry.applyObjectHolders injection point moved to the end of each RegisterEvent dispatch");
                    changed = true;
                    continue;
                }
                if (pinOrdinal(injector, at, hosts)) {
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": @At " + string(at, "target") + " pinned to the call 1.20.1 had (1.21.1 added more of it)");
                    changed = true;
                }
                Outcome o = atOutcome(injector.desc, handler, at, idx);
                switch (o.kind) {
                    case EXACT -> counts.atExact++;
                    case REPAIR -> {
                        counts.atRepaired++;
                        counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + o.selector);
                        setString(at, "target", o.selector);
                        changed = true;
                    }
                    case DEAD -> {
                        counts.atDropped++;
                        counts.notes.add("Mixin " + id + ": injection point dropped: " + o.reason);
                        counts.droppedTargets.add("at	" + (o.target != null ? o.target : string(at, "target")) + "	" + o.reason + "	" + injector.desc.substring(injector.desc.lastIndexOf('/') + 1));
                        it.remove();
                        changed = true;
                    }
                    default -> { }
                }
            }
            if (ats.isEmpty()) setList(injector, "at", ats);
        }
        return changed;
    }

    private static boolean singleAtProof(AnnotationNode injector, MethodNode handler, AnnotationNode at, String id, HostIndex idx, Counts counts, List<String> hosts) {
        boolean changed = false;
        if (objectHolderSync(at)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": ObjectHolderRegistry.applyObjectHolders injection point moved to the end of each RegisterEvent dispatch");
            return true;
        }
        if (pinOrdinal(injector, at, hosts)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At " + string(at, "target") + " pinned to the call 1.20.1 had (1.21.1 added more of it)");
            changed = true;
        }
        Outcome o = atOutcome(injector.desc, handler, at, idx);
        if (o.kind == Kind.EXACT) counts.atExact++;
        else if (o.kind == Kind.REPAIR) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + o.selector);
            setString(at, "target", o.selector);
            changed = true;
        }
        return changed;
    }

    /**
     * Forge's {@code GameData.postRegisterEvents} refills the {@code @ObjectHolder} fields after each registry's RegisterEvent
     * ({@code ObjectHolderRegistry.applyObjectHolders}); mods hook that call to fill their own holders (SuperMartijn642 core library's
     * {@code @RegistryEntryAcceptor}). NeoForge has no object holders: the same point is right after the event was dispatched to the mods.
     */
    private static boolean objectHolderSync(AnnotationNode at) {
        if (!"INVOKE".equals(string(at, "value"))) return false;
        String target = string(at, "target");
        if (target == null || !target.endsWith("/ObjectHolderRegistry;applyObjectHolders(Ljava/util/function/Predicate;)V")) return false;
        setString(at, "target", "Lnet/neoforged/fml/ModLoader;postEventWrapContainerInModOrder(Lnet/neoforged/bus/api/Event;)V");
        boolean shifted = false;
        for (int i = 0; i + 1 < at.values.size(); i += 2) {
            if ("shift".equals(at.values.get(i))) {
                at.values.set(i + 1, new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"});
                shifted = true;
            }
        }
        if (!shifted) at.visitEnum("shift", "Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER");
        return true;
    }

    /** O rows of mixin-targets.tsv: an {@code @At} without an ordinal, in a method where 1.21.1 added calls of its target, gets the 1.20.1 call's ordinal. */
    static boolean pinOrdinal(AnnotationNode injector, AnnotationNode at, List<String> hosts) {
        if (has(at, "ordinal") || hosts == null || hosts.isEmpty()) return false;
        String target = string(at, "target");
        if (target == null) return false;
        List<Object> methods = stringList(injector, "method");
        if (methods == null) return false;
        Integer pinned = null;
        for (Object m : methods) {
            if (!(m instanceof String sel)) continue;
            String name = sel;
            int semi = name.indexOf(';');
            if (name.startsWith("L") && semi > 0) name = name.substring(semi + 1);   // Lowner;name(desc)
            int paren = name.indexOf('(');
            if (paren >= 0) name = name.substring(0, paren);
            for (String host : hosts) {
                Integer o = TargetRemap.pinnedOrdinal(host, name, target);
                if (o == null) continue;
                if (pinned != null && !pinned.equals(o)) return false;   // two methods, two answers: leave it
                pinned = o;
            }
        }
        if (pinned == null) return false;
        at.visit("ordinal", pinned);
        return true;
    }

    private static boolean isDeadByAt(AnnotationNode injector) {
        if (injector.values == null) return false;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if ("at".equals(injector.values.get(i)) && injector.values.get(i + 1) instanceof List<?> l && l.isEmpty()) return true;
        }
        return false;
    }

    private static Outcome atOutcome(String injector, MethodNode handler, AnnotationNode at, HostIndex idx) {
        Outcome o = atOutcomeInner(injector, handler, at, idx);
        if (o.kind != Kind.DEAD) return o;
        String t = string(at, "target");
        Matcher m = t == null ? null : AT_TARGET.matcher(t);
        return m != null && m.matches() ? o.at(m.group(1) + "." + m.group(2) + (m.group(3) == null ? "" : m.group(3))) : o;
    }

    private static Outcome atOutcomeInner(String injector, MethodNode handler, AnnotationNode at, HostIndex idx) {
        String kind = string(at, "value");
        String target = string(at, "target");
        if (kind == null || target == null) return Outcome.KEEP;
        boolean call = kind.equals("INVOKE") || kind.equals("INVOKE_ASSIGN");
        boolean field = kind.equals("FIELD");
        if (!call && !field) return Outcome.KEEP;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches()) return Outcome.KEEP;
        String owner = m.group(1);
        String name = m.group(2);
        String rest = m.group(3);
        if (unmappedOrSynthetic(name)) return Outcome.KEEP;
        boolean mc = owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/blaze3d/") || owner.startsWith("net/neoforged/neoforge/");
        if (!mc) return Outcome.KEEP;
        if (!idx.hasClass(owner)) return Outcome.dead("class " + owner.replace('/', '.') + " does not exist in 1.21.1 (@At target " + name + ")");
        if (field) {
            Boolean has = idx.hasField(owner, name);
            return Boolean.FALSE.equals(has) ? Outcome.dead("field " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)") : Outcome.EXACT;
        }
        if (rest == null || !rest.startsWith("(")) return Outcome.KEEP;
        String moved = TargetRemap.at(owner, name, rest);
        if (moved != null && AT_SELECTOR_ONLY.contains(injector)) return Outcome.repair("L" + owner + ";" + moved, List.of());
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null) return Outcome.KEEP;
        if (lk.gone()) return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        if (lk.chain().contains(rest)) return Outcome.EXACT;
        if (!lk.chainComplete()) return Outcome.KEEP;
        List<String> c = additions(rest, lk.chain());
        if (c.size() != 1) return Outcome.dead("call " + name + rest + " has another signature in 1.21.1 and no overload is the old one with parameters added");
        String newTarget = "L" + owner + ";" + name + c.get(0);
        if (AT_SELECTOR_ONLY.contains(injector)) return Outcome.repair(newTarget, List.of());
        return Outcome.dead("call " + name + rest + " gained parameters in 1.21.1 and the handler of this injector mirrors the call");
    }

    // ---- helpers ------------------------------------------------------------------------------------------------------------

    /** The injector annotations of a handler (visible and invisible). */
    static List<AnnotationNode> injectorAnnotations(MethodNode m) {
        List<AnnotationNode> out = new ArrayList<>();
        for (List<AnnotationNode> l : Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (INJECTORS.contains(a.desc)) out.add(a);
        }
        return out;
    }

    private static boolean hasMixinAnnotation(MethodNode m) {
        for (List<AnnotationNode> l : Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/")) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")) return true;
            }
        }
        return false;
    }

    private static boolean referenced(ClassNode node, MethodNode target) {
        for (MethodNode m : node.methods) {
            if (m == target) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(target.name) && mi.desc.equals(target.desc)) return true;
                if (in instanceof InvokeDynamicInsnNode d) {
                    for (Object arg : d.bsmArgs) {
                        if (arg instanceof Handle h && h.getOwner().equals(node.name) && h.getName().equals(target.name) && h.getDesc().equals(target.desc)) return true;
                    }
                }
            }
        }
        return false;
    }

    private static String describe(List<ParamAlignment.Insert> ins) {
        StringBuilder sb = new StringBuilder();
        for (ParamAlignment.Insert i : ins) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(Type.getType(i.desc()).getClassName()).append(" at ").append(i.index());
        }
        return sb.toString();
    }

    private static String paramText(List<Type> types) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < types.size(); i++) sb.append(i > 0 ? ", " : "").append(types.get(i).getClassName());
        return sb.append(')').toString();
    }

    private static String simple(String desc) {
        return desc;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> castList(List<?> l) {
        return (List<Object>) l;
    }

    /** The mutable list value of an annotation key, or null (a single string is turned into a list). */
    private static List<Object> stringList(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!key.equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof List<?> l) return castList(l);
            if (v instanceof String s) {
                List<Object> l = new ArrayList<>(List.of(s));
                a.values.set(i + 1, l);
                return l;
            }
        }
        return null;
    }

    private static void setList(AnnotationNode a, String key, List<Object> value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) a.values.set(i + 1, value);
    }

    private static boolean has(AnnotationNode a, String key) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return true;
        return false;
    }

    private static String string(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!key.equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof String s) return s;
            if (v instanceof String[] e && e.length == 2) return e[1];
        }
        return null;
    }

    private static void setString(AnnotationNode a, String key, String value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) a.values.set(i + 1, value);
    }
}
