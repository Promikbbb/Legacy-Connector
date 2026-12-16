package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonArray;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * A mod's own tag entry kind of 1.18.2. There {@code Tag.Entry} was an interface with one implementation per kind (element, tag, optional ...), and a
 * mod could add kinds of its own (a library's "every block of this namespace" entry, which other mods' tag files then use). 1.19 made it the class
 * {@code TagEntry} of exactly those built-in kinds. Forward stage B makes a mod class that implemented {@code Tag.Entry} (and extended nothing else)
 * extend this class ({@code mc-uninterfaces.txt}, {@code StageInterfaces.applyClasses}), so the 1.21.1 tag loader can hold it and resolves it through
 * the mod's own methods:
 * <ul>
 *   <li>{@link #build(TagEntry.Lookup, Consumer)} (1.21.1's) calls the mod's 1.18.2 {@link #build(Function, Function, Consumer)} with the loader's
 *   lookups: tags as 1.18.2 {@code Tag}s ({@link Tag1171}), elements by id;</li>
 *   <li>{@code visitRequiredDependencies}, {@code visitOptionalDependencies} and {@code verifyIfPresent} have the same names and descriptors in both
 *   versions, so the mod's overrides are 1.21.1's; where it has none, 1.18.2's defaults apply (no dependencies, always present), not those of the
 *   placeholder id this class hands its super class.</li>
 * </ul>
 * A mod's {@code build} that throws (a library that set its registry from a mixin that did not apply) contributes nothing to the tag and is logged
 * once per class: one broken entry kind must not stop every tag of its registry from loading. Not covered: a custom entry in a tag file's NeoForge
 * {@code remove} list (vanilla copies it as an optional plain entry, {@code withRequired}, which ignores the kind), and writing it with
 * {@code TagEntry.CODEC} (data generation; the mod's {@link #serializeTo(JsonArray)} is the 1.18.2 way and still works).
 */
public abstract class LegacyTagEntry1182 extends TagEntry {
    /** The id this class hands {@code TagEntry}: an optional element no registry has, so vanilla code that reads the fields sees a harmless entry. */
    public static final ResourceLocation PLACEHOLDER = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_tag_entry");

    private static final Set<Class<?>> REPORTED = ConcurrentHashMap.newKeySet();

    protected LegacyTagEntry1182() {
        super(PLACEHOLDER, false, false);
    }

    /** 1.18.2's {@code Tag.Entry.build(tagLookup, elementLookup, consumer)}: false when a required reference is missing. */
    public abstract <T> boolean build(Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements, Consumer<T> out);

    @Override
    public <T> boolean build(TagEntry.Lookup<T> lookup, Consumer<T> out) {
        try {
            return build(id -> asTag(lookup.tag(id)), lookup::element, out);
        } catch (RuntimeException | LinkageError e) {
            if (REPORTED.add(getClass())) {
                com.mojang.logging.LogUtils.getLogger().warn("Legacy tag entry kind {} failed to resolve; it adds nothing to its tags", getClass().getName(), e);
            }
            return true;
        }
    }

    /** A tag of the 1.21.1 loader as 1.18.2's {@code Tag}; null (an unknown tag) stays null, as 1.18.2's lookup answered. */
    static <T> Tag1171<T> asTag(Collection<T> values) {
        if (values == null) return null;
        List<T> list = List.copyOf(values);
        return new Tag1171<>() {
            @Override
            public boolean contains(T value) {
                return values.contains(value);
            }

            @Override
            public List<T> getValues() {
                return list;
            }
        };
    }

    /** 1.18.2's default: no dependencies. */
    @Override
    public void visitRequiredDependencies(Consumer<ResourceLocation> visitor) {
    }

    /** 1.18.2's default: no dependencies. */
    @Override
    public void visitOptionalDependencies(Consumer<ResourceLocation> visitor) {
    }

    /** 1.18.2's default: present. */
    @Override
    public boolean verifyIfPresent(Predicate<ResourceLocation> elements, Predicate<ResourceLocation> tags) {
        return true;
    }

    /** 1.18.2's {@code Tag.Entry.serializeTo(JsonArray)} (abstract there; a mod implements it). */
    public void serializeTo(JsonArray json) {
    }

    @Override
    public String toString() {
        return getClass().getName();
    }
}
