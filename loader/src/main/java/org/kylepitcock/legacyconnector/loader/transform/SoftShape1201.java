package org.kylepitcock.legacyconnector.loader.transform;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Type;

/**
 * The graded policy of the soft link ({@link SoftLink1201}) for a call of a member 1.21.1 lacks, decided from the member's SHAPE (name, descriptor,
 * receiver) and where it is called from, never from the mod. Documented in docs/wiki/Legacy-1.20.1-Estimate.md ("Soft link policy").
 *
 * <ul>
 *   <li>{@link Treatment#FLUENT}: a builder-style method (non-static, answers the receiver's class): the receiver is returned, one note.</li>
 *   <li>{@link Treatment#NOOP}: a void method (notification, listener registration, setter), unless its name says it moves or destroys data.</li>
 *   <li>{@link Treatment#DEFAULT}: a pure query (getter-like name, at most three simple arguments) returning boolean, a number, a String, a
 *       collection, map, Optional, stream, iterator or a nullable reference: the empty/zero/null answer.</li>
 *   <li>{@link Treatment#THROW}: everything else (constructors, factories, state-changing calls that return a value, calls of a class that does
 *       not exist): a {@code SoftLinkException} naming the mod and the member, caught at the load boundary.</li>
 * </ul>
 */
public final class SoftShape1201 {
    public enum Treatment { FLUENT, NOOP, DEFAULT, THROW }

    /** What a DEFAULT answer is made of (the instructions are emitted by the soft link). */
    public enum Answer { ZERO, NULL, EMPTY_STRING, LIST, SET, MAP, OPTIONAL, STREAM, ITERATOR, VOID }

    public record Decision(Treatment treatment, Answer answer) {}

    /** Name prefixes of a query (the call reads, it changes nothing). */
    private static final List<String> QUERY = List.of("get", "is", "has", "can", "should", "contains", "find", "count", "size", "test", "matches",
            "query", "list", "peek", "lookup", "supports", "allows", "will", "was", "needs", "uses", "values",
            "keys", "entries", "iterator", "stream", "to", "as", "name", "id", "type", "state", "level", "world", "pos", "position", "size", "length");
    /** Name prefixes of a call whose omission loses or duplicates data: it is not given a quiet answer. */
    private static final List<String> DATA = List.of("write", "save", "store", "insert", "extract", "transfer", "shrink", "consume", "split",
            "grow", "give", "take", "drain", "fill", "commit", "flush", "serialize", "encode", "dump");
    /** Name prefixes of a factory: its non-null result is used by the caller. */
    private static final List<String> FACTORY = List.of("create", "new", "make", "build", "of", "from", "copy", "parse", "register", "wrap",
            "instance", "builder", "with", "decode", "load", "open", "supply", "generate", "produce", "spawn");
    /** Name prefixes of a fluent builder setter (Relics' {@code StatDataBuilder.initialValue}/{@code formatValue}, a mod's own builders): the method
     *  answers an object, but the name says it configures the receiver and the chain continues with it; returning the receiver keeps such a chain alive. */
    private static final List<String> SETTER = List.of("set", "with", "put", "add", "init", "format");
    private static final Set<String> SIMPLE_ARG = Set.of("java/lang/String", "net/minecraft/resources/ResourceLocation", "net/minecraft/core/BlockPos",
            "java/lang/Integer", "java/lang/Boolean", "java/lang/Long", "java/lang/Float", "java/lang/Double", "net/minecraft/core/Direction");

    private SoftShape1201() {}

    /**
     * @param name method name, {@code desc} its descriptor
     * @param fluent the call is non-static, the class exists and the result is a supertype of the receiver (the caller worked that out)
     * @param construction the caller is a constructor, static initializer or their lambdas
     * @param classExists the owner class exists (a call on a class 1.21.1 lacks always throws)
     * @param receiverKnown whether the runtime receiver type is known at the site (a non-null {@code owner} in {@link SoftLink1201}): only then may a
     *        setter-shaped call be answered with the receiver; otherwise there is nothing to return and it must not pretend to work
     */
    public static Decision decide(String name, String desc, boolean fluent, boolean construction, boolean classExists) {
        return decide(name, desc, fluent, construction, classExists, true);
    }

    public static Decision decide(String name, String desc, boolean fluent, boolean construction, boolean classExists, boolean receiverKnown) {
        Type r = Type.getReturnType(desc);
        if (fluent) return new Decision(Treatment.FLUENT, Answer.VOID);
        if (!classExists || name.equals("<init>") || name.equals("<clinit>")) return new Decision(Treatment.THROW, Answer.VOID);
        boolean data = startsWithAny(name, DATA);
        if (r.getSort() == Type.VOID) return data ? new Decision(Treatment.THROW, Answer.VOID) : new Decision(Treatment.NOOP, Answer.VOID);
        // a builder-style setter whose result is another object than the receiver (Relics' StatDataBuilder.initialValue/formatValue answer the
        // builder itself, which the hierarchy check cannot prove for a nested/renamed class): the chain continues with the receiver, so return it
        if (receiverKnown && !data && !name.equals("build") && !name.equals("create") && !startsWithAny(name, QUERY)
                && startsWithAny(name, SETTER)) return new Decision(Treatment.FLUENT, Answer.VOID);
        if (data || startsWithAny(name, FACTORY)) return new Decision(Treatment.THROW, Answer.VOID);
        boolean query = startsWithAny(name, QUERY) && simpleArgs(desc);
        boolean primitive = r.getSort() != Type.OBJECT && r.getSort() != Type.ARRAY;
        // the one quiet case that does not depend on the name: a primitive answer while the mod constructs itself (as before)
        if (primitive) return query || construction ? new Decision(Treatment.DEFAULT, Answer.ZERO) : new Decision(Treatment.THROW, Answer.VOID);
        if (!query) return new Decision(Treatment.THROW, Answer.VOID);
        if (r.getSort() == Type.ARRAY) return new Decision(Treatment.DEFAULT, Answer.NULL);
        return new Decision(Treatment.DEFAULT, answerOf(r.getInternalName()));
    }

    static Answer answerOf(String internalName) {
        return switch (internalName) {
            case "java/lang/String", "java/lang/CharSequence" -> Answer.EMPTY_STRING;
            case "java/util/Collection", "java/util/List", "java/lang/Iterable", "java/util/SequencedCollection" -> Answer.LIST;
            case "java/util/Set" -> Answer.SET;
            case "java/util/Map" -> Answer.MAP;
            case "java/util/Optional" -> Answer.OPTIONAL;
            case "java/util/stream/Stream" -> Answer.STREAM;
            case "java/util/Iterator" -> Answer.ITERATOR;
            default -> Answer.NULL;
        };
    }

    static boolean startsWithAny(String name, List<String> prefixes) {
        for (String p : prefixes) {
            if (name.startsWith(p) && (name.length() == p.length() || !Character.isLowerCase(name.charAt(p.length())))) return true;
        }
        return false;
    }

    /** At most three arguments, each primitive or a simple value type. */
    static boolean simpleArgs(String desc) {
        Type[] args = Type.getArgumentTypes(desc);
        if (args.length > 3) return false;
        for (Type a : args) {
            if (a.getSort() == Type.OBJECT && !SIMPLE_ARG.contains(a.getInternalName())) return false;
            if (a.getSort() == Type.ARRAY) return false;
        }
        return true;
    }
}
