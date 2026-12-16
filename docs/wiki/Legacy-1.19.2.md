# Legacy 1.19.2 (alpha, started)

Forge 1.19.2 mods (Forge 41 to 43) run through the Forge 1.20.1 pipeline: a 1.19.2 jar is translated in place with the 1.19.2 to 1.20.1 tables
(**forward stage C**) and then exactly like a 1.20.1 jar (forward stage D, 1.20.1 to NeoForge 1.21.1). There is no shim of its own. The plan, the
measurements behind it and the stage list are in [Legacy-1.19.2-Estimate](Legacy-1.19.2-Estimate.md) (section 6); this page says what is built.

Status: stage 0 (plumbing) and stage 1 (tables) are done. Stages 2 (stand-ins: creative tabs, `Material`, `com.mojang.math`, damage sources, entities, loot),
3 (client) and 4 (data and worldgen) are worked on separately. **Nothing has been played in a game client.**

## How a jar is recognised

`loader/.../Mc1192Jars` (called from `LegacyJarInspector.inspectForge1201`). A `mods.toml` jar is a 1.19.2 jar
(`LegacyJar.version` = `V1_20_1`, `LegacyJar.sourceVersion` = `V1_19_2`) when

- its `minecraft` range contains 1.19.2 and not 1.20.1 (`[1.19.2]`, `[1.19,1.20)`; 1.19.0 and 1.19.1 jars come along, their API is 1.19.2's but for a few members);
- it has no `minecraft` range (or `*`) and needs Forge (or `loaderVersion`) 41 to 43;
- the range names both versions (`[1.19,)`, often a template left-over, also in real 1.20.1 jars), or nothing settles it: only when the classes use a class 1.19.3
  removed (`com.mojang.math.Vector3f`, `BuiltinRegistries`, ...) or at least two SRG ids that 1.19.2's table has and 1.20.1's does not (a 1.20.1 jar cannot
  reference those);
- nothing is declared and the file sits in `mods/1.19.2/`.

Forge 44 and later (1.19.3+) stays a 1.20.1 jar. A nested jar inherits 1.19.2 from its outer jar unless its own `mods.toml` names a Minecraft version.
The evidence is printed in the report (`Minecraft 1.19.2, ... (hosted through the 1.20.1 chain after forward stage C)`).

Switch: `versions.minecraft1192` (default `true`; [Configuration](Configuration.md)), system property `-Dlegacyconnector.mc1192=true/false` wins.
`false` translates such jars as 1.20.1 jars, as before. The translation cache key carries `source=V1_19_2`, so switching re-translates.

## The pipeline

- `ForwardStage.C_1192` (tables in `loader/src/main/resources/legacyconnector/forward/1.19.2/`, helpers in
  `org.kylepitcock.legacyconnector.v1_19_2.migrate`) runs before `D_1201`; `ForwardStage.chainFrom("1.19.2")` is C then D.
- SRG names: `SrgMojangTable.loadChain("1.19.2")` overlays the 1.19.2 SRG to Mojang table under the 1.20.1 one (an id 1.20.1 still has gets its
  1.20.1 name; ids only 1.19.2 has keep their 1.19.2 name, which the stage C rows then carry). The 1.19.2 table is generated at build time
  (`:loader:genSrgMojang1192`, from MCPConfig and the Mojang mappings), shipped in the loader jar like the 1.20.1 one, and never committed.
- An SRG id does not always stay with its member. Of the 52,905 ids both tables have, 1,061 have a different name in 1.20.1, and only 40 of
  those are renames of the same member (same owner and descriptor: `Direction.fromNormal` -> `fromDelta`). MCPConfig handed the other ids to
  other members: `ArmorMaterial.getDurabilityForSlot` -> `getDefenseForType`, `renderHeader` and `renderDecorations` swapped, `OverworldBiomes.jungle()`
  -> `darkForest(...)`, and 982 renumbered lambdas. Those ids keep their 1.19.2 name: `:loader:genSrgIdentityChanges1192` (`SrgIdentityChanges`,
  from both versions' MCPConfig and Mojang mappings) writes them to `srg-identity-changes.tsv` next to the 1.19.2 table, and `loadChain` puts the
  1.19.2 name back for each. Before this, a 1.19.2 armor material's durability method was read as a defence method and the stage C bridges, written
  against 1.19.2 names, never matched (Ars Nouveau failed on `getDurabilityForType`). Stage rows are written against 1.19.2 names, except for the
  40 renamed members, which arrive under their 1.20.1 name.
- `Forge1201Transformer` reads the jar's source version (`sourceOf`) and uses `Mc1201Tables.forSource("1.19.2")` (C and D composed: calls, fields
  and lambdas of C win over D's for the same key; class and member renames are composed a -> b -> c), `ForgeApiRewrites1201.table("1.19.2")` and
  `forgeMembers("1.19.2")` (Forge 43 to 47 renames, then 47 to NeoForge). The engine is the 1.20.1 one (`Mc1201Migration`); rows are keyed by the
  final names after the one-pass remap.
- `StageInterfaces` (`mc-interfaces.txt`): 1.19.3 made `Registry`, `WritableRegistry` and `DefaultedRegistry` interfaces; calls and method handles
  on them become interface calls.
- `mc-fields.tsv` rows may name a new owner (`net/minecraft/core/registries/BuiltInRegistries.ITEM`): the field moved class.

## Stage 1 rows (forward/1.19.2, "stage 1" sections)

- Registry statics: 145 rows from `Registry.X` / `Registry.X_REGISTRY` to `BuiltInRegistries.X` / `Registries.X` (several keys renamed), generated
  from the 1.19.2 Mojang mappings against the 1.21.1 jar; the few whose 1.20.1 field changed again in 1.21 reuse stage D's post-processing.
  `BuiltinRegistries.*` (worldgen, data-driven since 1.19.3) is left to stage 4.
- Constructors that became factories: `BlockPos(double...)`, `BlockPos(Vec3)`, `BlockPos(Position)` -> `BlockPos.containing`; `Vec3i(double...)`;
  `SoundEvent(ResourceLocation[, float])` -> `createVariableRangeEvent` / `createFixedRangeEvent`; `BlockPos.offset(double...)`.
- Level and entities: `Entity.level` and `Entity.onGround` (public fields in 1.19.2, private since 1.20) read through their accessors, and
  `onGround` written through `setOnGround`; `ServerPlayer.getLevel()` / `setLevel(ServerLevel)`; the three `Level.explode(..., BlockInteraction)`
  overloads (NONE keeps blocks, BREAK drops like TNT, DESTROY decays like other block explosions) and the `Explosion.BlockInteraction` constants;
  `Explosion.getSourceMob`; Forge's `Player.getReachDistance` / `canHit`.
- Registries: `getHolderOrThrow` (answers a `Holder.Reference` now), `getOrCreateHolderOrThrow`.
- Item stacks: `sameItem`, `sameItemStackIgnoreDurability`, `isSame`, `isSameIgnoreDurability`, `tagMatches`.
- Blocks: a 1.19.2 sign is the front side of the two-sided sign (`setMessage`, `getMessage`, `setColor`, `getColor`, `hasGlowingText`,
  `setHasGlowingText`); jukebox `getRecord` / `setRecordWithoutPlaying`.
- Commands, network, chat: `CommandSourceStack.sendSuccess(Component, boolean)`; `ServerGamePacketListenerImpl.getConnection()` and the
  `connection` field.
- Class moves: the hand rows of `mc-classes.tsv` (texture atlas, `IoSupplier`, `LootParams`, `RegistrySetBuilder`, `FullChunkStatus`, ...);
  `CapabilityItemHandler`, `CapabilityFluidHandler`, `CapabilityEnergy` -> `ForgeCapabilities`.
- Forge 43 to 47 (`forge-members.tsv`): `ForgeMod.REACH_DISTANCE` / `ATTACK_RANGE` -> `BLOCK_REACH` / `ENTITY_REACH`; the capability constants
  (`ITEM_HANDLER_CAPABILITY` -> `ITEM_HANDLER`, ...); `RegisterParticleProvidersEvent.register` overloads -> `registerSpriteSet` / `registerSpecial`.

Not covered by stage 1: writes to `Entity.level` (no public setter in 1.21.1), the `Level` constructor, `ItemEntity` owner/thrower, the 1.19.2
`ServerPlayer`/`Player` constructors with `ProfilePublicKey`, `LocalPlayer.commandSigned`.

## Known limits from the ATM 8 pack runs (2026-12-14)

- A legacy mod sees the running game as its own version where it reads the data version (`LegacyDataVersion`, rows in both stages' `mc-calls.tsv`):
  `WorldVersion.getDataVersion()` of the running game answers 3120 (1.20.1 mods: 3465), and `DataFixers.getDataFixer()` is a view whose newest
  schema is that version and whose upgrades "to the current version" go on to 1.21.1's. Structurize starts (it refused a game newer than its version
  list) and its blueprints are upgraded to 1.21.1's block and item formats. The game's own DataFixer and the worlds' upgrade are unchanged.
- Forge's run-time enum constants (`GrassColorModifier.create`, `Rarity.create`, `MobCategory.create`, `Raid.RaiderType.create`,
  `ItemDisplayContext.create`, `HumanoidModel.ArmPose.create`) are declared to NeoForge's enum extension (wiki
  [Legacy 1.20.1 Estimate](Legacy-1.20.1-Estimate.md), "Run-time enum constants"): the mod gets its own constant with its own grass color, style,
  mob cap, raid waves or arm pose. `BlockPathTypes.create` cannot be: NeoForge 1.21.1 does not let `PathType` be extended, so the vanilla
  "other block" type with the same default malus stands in (a warning names it). Only a `create` whose constant name is computed at run time cannot be declared; it gets the nearest
  vanilla constant and an error in the log.
- A client-only mod whose config loads client classes on the server (as on Forge) fails on a dedicated server; that is not a translation defect.
- Chunk generators held their structure sets until 1.19.3 (`ChunkGenerators1192`): `commonCodec` is a codec part that reads and writes nothing
  and gives the stand-in of the structure set registry; the super constructor's structure set overrides are kept, and such a generator places only
  those sets through `createState` (the flat generator's way, `ChunkGeneratorStructures1192Mixin`); `Optional.empty()` keeps every set.
- World generation objects registered in code before a world exists (`BuiltinRegistries.register`, the vanilla biome builders) are written as data
  with their references by id, as 1.19.2's data named them; an entry for a frozen built-in registry waits for that registry's `RegisterEvent`.
  The world generation `RegisterEvent`s Forge 1.19.2 posted (NeoForge posts none) go to translated handlers after the block and item events, one
  registry at a time to every handler, features before biomes before structures (`BuiltinRegistries1192` order), so a registrar that builds
  structures finds the biomes another handler registered. An entry of a deferred register on such a registry is made on its first read, also when a
  mod asks the `BuiltinRegistries` stand-in for it by key (`getHolderOrThrow` while building a biome).
- `@OnlyIn(CLIENT)` that 1.19.2 vanilla put on server-safe methods (`ArmorMaterial.getName`) and mods copied is dropped in classes that implement a
  layer stand-in, as long as the method touches no client class: the layer reads those methods on the server.

## Link numbers (ATM 8, 379 jars with code)

Offline link check: `./gradlew gap1201 -PtargetJars=@<list> -PgapJars=<ATM 8 jars> -Pgap.translate=true` (the real transformer, with the detection),
then `tools/compat/link_rate_1192.py <report>.detail.tsv`. "Link" = no unresolved Minecraft/Forge symbol after translation; "but for other mods" =
only symbols of other mods or libraries are missing.

| Run | Detected as 1.19.2 | Link fully | Link but for other mods | Total | Unresolved MC methods / fields (occurrences) |
|---|---|---|---|---|---|
| Before (the 1.20.1 layer as it was) | - | 37 | 6 | **43** (11.3%) | 6,784 / 2,150 |
| Stage 0 (detection, chain, SRG overlay) | 251 | 38 | 6 | **44** (11.6%) | 5,195 / 2,138 |
| Stage 1 (tables, SRG-id detection) | 324 | 45 | 11 | **56** (14.8%) | 4,215 / 879 |
| Stages 1 to 4 merged (stand-ins, client, data and worldgen; 2026-12-14) | 324 | 77 | 56 | **133** (35.1%) | |
| Later 1.19.2 work merged (2026-12-16, before ATM 8 batch 1) | - | 102 | 90 | **192** (50.7%) | |

The most frequent symbols still unresolved after the merge (jars): `ItemRenderer.renderStatic` (55), `TextureAtlasStitchEvent.Pre` (55),
`CraftingContainer(menu, w, h)` (44), `SoundEvents.UI_BUTTON_CLICK` (41), `BuiltinRegistries` (39), `NbtUtils.readBlockState(CompoundTag)` (31),
`EntityPredicate.Composite` (31), `MenuType(supplier)` (30, since added), `Font.drawInBatch` (30), the door, fence gate and trapdoor constructors (since
added), `RegisterShadersEvent.getResourceManager`, `DataResult.error(String)`, `UnbakedModel.bake/resolveParents`, `RenderLevelLastEvent`,
`LivingSpawnEvent.CheckSpawn`. The estimate's sample (the most downloaded 1.19.2 mods, not ATM 8) is in
[Legacy-1.19.2-Estimate](Legacy-1.19.2-Estimate.md).

On 2026-12-16 (192 jars) the most frequent were `TextureAtlasStitchedEvent$Pre` (55, now the 1.18.2 layer's stand-in), `ItemRenderer.renderStatic`
(55), the geometry `bake`/`resolveParents` bridge (32, fixed: the helper took a typed context the bridge passes as `Object`), `Font.drawInBatch`
(30/23/19), `RegisterShadersEvent.getResourceManager` (21), `Level(...)` (12) and `RenderSystem.setProjectionMatrix` (10). The class audit
(`tools/dev/LinkAudit.java`) lists the abstract methods 1.21.1 adds that legacy subclasses leave out: `GuiEventListener.isFocused/setFocused` (97
classes), `BonemealableBlock.isValidBonemealTarget(LevelReader...)` (79), `FlowingFluid.canConvertToSource(Level)` (29), `CraftingRecipe.category` (22).

## Testing

- Unit tests: `Mc1192JarsTest` (recognition), `Stage1192ChainTest` (chain tables, composition, interfaces, Forge members).
- Jars in `mods/1.19.2/` (or anywhere in `mods/`, recognised by their `mods.toml`). Test jars are user-supplied and gitignored; never commit them.
- Server run (2026-12-14, `runServerSubTest -PsubTestDir=<dir>` with the jars in `<dir>/mods/1.19.2/`): AttributeFix, Ding, FastLeafDecay, Fuel Goes Here,
  Jump Boat, More Dragon Eggs, PigPen, Saturn and Clumps (from ATM 8) start, the server reaches "Done", the self tests run and it stops by itself, no crash.
  Six are recognised as 1.19.2 (Forge 41/43, `[1.19,1.20)`, pack format 9/10); Clumps (`[1.19,)`, nothing 1.19.2-only in its classes) runs as a 1.20.1
  jar; FastLeafDecay and Clumps are left out as engine patches. None of them adds blocks or items, so this shows loading, mixin registration and the
  lifecycle, not content. SuperMartijn642's Core Lib stops the launch in its constructor (`CreativeModeTab(String)`, stage 2) and takes Additional
  Lanterns with it.
- Whole-pack server run (2026-12-16, `tools/dev/corpus_run_1201.py <ATM 8 jars> --pack --originals --pack-files <pack config, defaultconfigs and
  scripts>`, plus native ModernFix, FerriteCore, C2ME and Clumps): 376 jars, 293 measured; the second start reached "Done" with 280 loading, 8
  failing only because the script mod failed to start (its script-defined blocks came from a constructor 1.21.1 lacks, since fixed) and 5 skipped
  (written for a language loader that has no NeoForge 1.21.1 build). Problems the run showed and their fixes: `IForgeRegistry.containsKey` answered
  true for every unknown item or block id (a defaulted registry answers its default), so a mod that registers a block item only for ids the item
  registry lacks registered none; `com.mojang.bridge.game.Language` (removed in 1.19.3) stopped a mod's deferred setup, and its triggers and addons
  went with it; custom advancement triggers that read `EntityPredicate.Composite.fromJson` threw. Recipes that name a missing mod's items are the run
  leaving a library out after its dependents failed, not a translation defect.
- After those fixes and three more (a mod subclass of block `Properties` calling the 1.19.2 constructor as its super constructor, features
  registered in code given as direct holders so the biomes built from them could not be written as data, legacy painting sizes in pixels), the
  fourth run (2026-12-16) starts all 293 measured mods in one launch: 289 load, none fails, 4 skipped (language loader); no recipe, advancement,
  tag or biome errors are left. What remains in the log: the pack's scripts asking for a registry 1.21.1 no longer has as a static one
  (enchantments), and a mod reading vanilla enchantments by id at config time.
- Nothing has been played in a game client.
