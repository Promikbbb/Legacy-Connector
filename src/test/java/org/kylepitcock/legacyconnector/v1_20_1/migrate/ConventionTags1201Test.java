package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's forge: tags are NeoForge's c: tags: code-built keys and tags written under forge: at run time meet the data the loader moved. */
class ConventionTags1201Test {
    private static ResourceLocation rl(String s) {
        return ResourceLocation.parse(s);
    }

    @Test
    void forgeTagsMapThroughTheLoadersTable() {
        assertEquals(rl("c:ingots/steel"), ConventionTags1201.map(rl("forge:ingots/steel")));
        assertEquals(rl("c:bricks/normal"), ConventionTags1201.map(rl("forge:ingots/brick")), "the loader's own spelling table");
        assertEquals(rl("c:stones"), ConventionTags1201.map(rl("forge:stone")));
    }

    @Test
    void otherNamespacesStay() {
        ResourceLocation own = rl("mymod:ingots/steel");
        assertSame(own, ConventionTags1201.map(own));
        ResourceLocation c = rl("c:ingots/steel");
        assertSame(c, ConventionTags1201.map(c));
    }

    @Test
    void builtConventionTagsAlsoAnswerUnderTheirForgeName() {
        Map<ResourceLocation, java.util.Collection<String>> built = new HashMap<>();
        built.put(rl("c:ingots/steel"), List.of("a", "b"));
        built.put(rl("c:tools/shield"), List.of("shield"));      // Forge's name was tools/shields, which maps to c:tools/shield, not back
        built.put(rl("forge:plates/steel"), List.of("p"));      // a run-time forge: tag
        built.put(rl("c:plates/steel"), List.of("q"));
        built.put(rl("mymod:things"), List.of("x"));

        assertEquals(3, ConventionTags1201.aliasForgeTags(built));

        assertEquals(List.of("a", "b"), List.copyOf(built.get(rl("forge:ingots/steel"))));
        assertTrue(built.containsKey(rl("forge:tools/shield")), "the same path still names it: harmless extra name");
        assertEquals(List.of("p", "q"), List.copyOf(built.get(rl("forge:plates/steel"))), "both kept");
        assertFalse(built.containsKey(rl("forge:things")));
    }

    @Test
    void runtimeForgeTagEntriesAreFoldedIntoTheTwin() {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags = new HashMap<>();
        List<TagLoader.EntryWithSource> forge = new ArrayList<>();
        forge.add(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:steel_ingot")), "generated"));
        forge.add(new TagLoader.EntryWithSource(TagEntry.tag(rl("c:ingots/steel")), "generated"));   // a reference to the twin itself: left out
        forge.add(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:old")), "generated", true)); // a removal: left out
        tags.put(rl("forge:ingots/steel"), forge);
        List<TagLoader.EntryWithSource> c = new ArrayList<>();
        c.add(new TagLoader.EntryWithSource(TagEntry.element(rl("othermod:steel_ingot")), "jar"));
        tags.put(rl("c:ingots/steel"), c);
        tags.put(rl("forge:plates/steel"), new ArrayList<>(List.of(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:steel_plate")), "generated"))));

        assertEquals(2, ConventionTags1201.foldForgeTags(tags));

        List<TagLoader.EntryWithSource> folded = tags.get(rl("c:ingots/steel"));
        assertEquals(2, folded.size());
        assertEquals(rl("mymod:steel_ingot"), folded.get(1).entry().getId());
        assertFalse(folded.get(1).entry().isRequired(), "optional: a missing item must not fail the twin");
        assertTrue(tags.containsKey(rl("c:plates/steel")), "a twin that did not exist is made");
        assertEquals(3, tags.get(rl("forge:ingots/steel")).size(), "the forge: tag stays as it is");
    }
}
