package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The run-time half of the loader's enum extension pass ({@code EnumExtensions1201}): Forge 1.20.1's {@code create} of an extensible enum made the
 * constant with the mod's arguments; on NeoForge 1.21.1 the constant was declared ahead with placeholder arguments (the jar's enum extension file).
 * When the mod's call runs, the helper looks the declared constant up by its field name (the loader rewrote the call's constant name to it) and
 * writes the mod's arguments into the fields the 1.20.1 constructor filled, so the constant behaves as the mod's own.
 */
public final class EnumBind {
    private EnumBind() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enums");
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The constant the jar declared under that field name, or null (no declaration: a computed name, or a jar translated before the pass existed). */
    public static <E extends Enum<E>> E declared(Class<E> type, String field) {
        for (E e : type.getEnumConstants()) if (e.name().equals(field)) return e;
        // a name the mod computed through its own wrapper ("make(name)" calling create(prefix(name).toString(), ...)): the loader declared the constant
        // from the wrapper's caller, under MODID_name (EnumExtensions1201.fieldName); the namespaced name the helper is handed here maps onto it
        String namespaced = namespacedField(field);
        if (namespaced != null) for (E e : type.getEnumConstants()) if (e.name().equals(namespaced)) return e;
        // a wrapper that changes the case on the way ("MODID_" + name.toUpperCase()): the loader declared MODID_name from the caller's constant
        if (field != null) {
            E found = null;
            for (E e : type.getEnumConstants()) {
                // only a declared MODID_name (it keeps the caller's lower case); a game constant (all upper case) is never picked this way
                if (!e.name().equalsIgnoreCase(field) || e.name().equals(e.name().toUpperCase(java.util.Locale.ROOT))) continue;
                if (found != null) return null; // two constants differ only by case: no guess
                found = e;
            }
            return found;
        }
        return null;
    }

    /** {@code "modid:name"} as the loader names its declared constant ({@code MODID_name}, other characters as {@code _}), or null for another name. */
    static String namespacedField(String name) {
        int colon = name == null ? -1 : name.indexOf(':');
        if (colon <= 0 || colon == name.length() - 1) return null;
        String raw = name.substring(0, colon).toUpperCase(java.util.Locale.ROOT) + "_" + name.substring(colon + 1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            out.append(i == 0 ? (Character.isJavaIdentifierStart(c) ? c : '_') : (Character.isJavaIdentifierPart(c) ? c : '_'));
        }
        return out.toString();
    }

    /** Writes a field the enum's constructor fills (final: set reflectively, once, before the game reads it). */
    public static void set(Enum<?> constant, String field, Object value) {
        Class<?> owner = constant.getDeclaringClass();
        Field f = FIELDS.computeIfAbsent(owner.getName() + "#" + field, k -> {
            try {
                Field found = owner.getDeclaredField(field);
                found.setAccessible(true);
                return found;
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new IllegalStateException("Legacy Connector: " + owner.getName() + " has no field " + field, e);
            }
        });
        try {
            f.set(constant, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Legacy Connector: cannot set " + owner.getName() + "." + field, e);
        }
    }

    /**
     * A {@code create} call without a declared constant: the enum cannot grow at run time on NeoForge, so the nearest existing constant stands in. This
     * is an approximation and is reported as an error once per name, so it is never silent.
     */
    public static <E extends Enum<E>> E undeclared(Class<E> type, String name, E standIn) {
        if (REPORTED.add(type.getName() + "." + name)) LOG.error(
                "Legacy Connector: {}.create(\"{}\") was not declared to NeoForge's enum extender (its name is not a constant in the mod's code); "
                        + "{} stands in and the mod's own values are not used", type.getSimpleName(), name, standIn);
        return standIn;
    }
}
