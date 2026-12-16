# Legacy 1.18.2 (alpha, started)

Forge 1.18.2 mods (Forge 38 to 40) run through the Forge 1.20.1 pipeline: a 1.18.2 jar is translated in place with the 1.18.2 to 1.19.2 tables
(**forward stage B**), then with the 1.19.2 to 1.20.1 tables (stage C, [Legacy-1.19.2](Legacy-1.19.2.md)), then exactly like a 1.20.1 jar (stage D,
1.20.1 to NeoForge 1.21.1). There is no shim of its own: what Forge 40 had and Forge 41 to 43 removed is a set of layer classes and helpers in
`org.kylepitcock.legacyconnector.v1_18_2`. The plan and the measurements behind it are in [Legacy-1.18.2-Estimate](Legacy-1.18.2-Estimate.md).

Status: plumbing, stage B tables and the adapters are built and unit tested. A dedicated server with the whole ATM 7 pack (its original 1.18.2
jars) gets through mod loading and into data pack loading, but does not start yet (2026-12-15). **Nothing has been played in a game client.**

## How a jar is recognised

`loader/.../Mc1182Jars` (asked by `LegacyJarInspector` before `Mc1192Jars`: a wide-range 1.18.2 jar also matches 1.19.2's class markers). A
`mods.toml` jar is a 1.18.2 jar (`LegacyJar.version` = `V1_20_1`, `LegacyJar.sourceVersion` = `V1_18_2`) when

- its `minecraft` range contains a 1.18 version and no 1.19 or 1.20 one (`[1.18.2,1.19)`, `[1.18,1.19)`, `1.18.2`; 1.18 and 1.18.1 jars come along);
- it needs Forge 38 to 40 and has no range or one over several versions (`[1.18.2,)`), unless its classes use API added in 1.19 or later;
- nothing settles it, but the classes use API 1.19 removed or SRG ids only 1.18.2 has, or the file sits in `mods/1.18.2/`.

Forge 41 and later is never 1.18.2. Switch: `versions.minecraft1182` (default `true`; [Configuration](Configuration.md)), system property
`-Dlegacyconnector.mc1182=true/false` wins. The translation cache key carries the source version, so switching re-translates.

## The pipeline

- `ForwardStage.B_1182` (tables in `loader/src/main/resources/legacyconnector/forward/1.18.2/`) runs before `C_1192` and `D_1201`;
  `Mc1201Tables.forSource("1.18.2")` composes B, C and D. Class and member renames are composed; for calls, fields and lambdas the earlier stage's
  row wins on the same key; bridges and overrides of every stage apply. Rows are keyed by the final (host) names.
- SRG names: the 1.18.2 SRG to Mojang table (built at build time, never committed) sits under the 1.19.2 and 1.20.1 ones, with its identity changes
  (an SRG id that names another member in a later version keeps its 1.18.2 name).
- `forge-classes.tsv` renames Forge 40 classes to their Forge 43 names, or to a layer class (`hand` rows), or to `java/lang/Object`
  (`IForgeRegistryEntry`: its erasure in every descriptor). `Forge1201Transformer.mapClass` asks it first.
- `mc-uninterfaces.txt` / `mc-interfaces.txt`: classes that were interfaces and are classes now, and the reverse (`CraftingContainer` became an interface in 1.20).
- `Random1182Pass`: `java.util.Random` parameters of Minecraft methods became `RandomSource`; calls, overrides and lambdas are converted where the host
  method takes a `RandomSource` (also when only a stage's call table knows the `RandomSource` form).
- `ModelData1182Pass`: mods' own model data classes (see below).
- `mc-bridges.tsv` `self:`/`mark:` rows may name a full class (`org/.../v1_18_2/...`), so the stage keeps its helpers in its own package.

## What the adapters cover

| Forge 40 API | On NeoForge 1.21.1 |
|---|---|
| Text components (`TextComponent`, `TranslatableComponent`, ...), `sendMessage(Component, UUID)` | stand-ins over `Component`; chat types |
| `ForgeRegistryEntry`, `getRegistryName`/`setRegistryName`, `RegistryEvent.Register<T>`, `IRegistryDelegate` | names kept per object, the registry answers otherwise; the event is posted per hosted mod during NeoForge's `RegisterEvent`; one delegate per entry |
| `ClientRegistry` (key mappings, block entity renderers) | drained in the matching NeoForge events |
| `IModelData`, `ModelDataMap`, `EmptyModelData` | `ModelData` (a mutable `setData` writes the instance's own map) |
| `getQuads(state, side, Random, data)` overrides | the 1.21.1 `getQuads` bridge records the render layer; `MinecraftForgeClient.getRenderType()` answers it |
| `TextureStitchEvent.Pre` | posted while the client resources load; the sprites become `single` sources of the atlas definitions |
| `ModelRegistryEvent`, `ForgeModelBakery.addSpecialModel` | posted in `ModelEvent.RegisterAdditional`; special models are standalone models |
| `RenderLevelLastEvent` | posted at `RenderLevelStageEvent` `AFTER_LEVEL` |
| `MinecraftForgeClient.registerTooltipComponentFactory` | queued until NeoForge's tooltip factory event, afterwards added to its table |
| `FluidAttributes` (+ `Builder`, `Water`) | a NeoForge `FluidType` made from the attributes, registered under the fluid's id; `createAttributes()` overrides get a `getFluidType()`; client extensions ask the attributes; fluid textures go into the block atlas |
| `BiomeLoadingEvent`, `Biome.BiomeCategory`, `BiomeDictionary` | the event is posted from a biome modifier of the layer (add phase); categories and dictionary types are read from `minecraft:is_*` and `c:is_*` biome tags |
| `GlobalLootModifierSerializer`, `LootModifier.doApply(List)` | a registered serializer becomes a map codec of the loot modifier registry; the list result is bridged |
| `OverlayRegistry`, `IIngameOverlay`, `ForgeIngameGui`, `RenderGameOverlayEvent` | slot layers next to NeoForge's vanilla GUI layers draw the overlays; the events are posted from NeoForge's GUI events |
| `ModelLoaderRegistry`, `IModelLoader`, `IModelGeometry`, `IModelConfiguration` | NeoForge geometry loaders (registered at every model reload; one registered late is added to the reload in progress); a geometry bakes through `IUnbakedGeometry` with a configuration view over the baking context |
| `ModelBakery` passed to `bake`/`getMaterials`, `BlockModel.bake(ModelBakery, ...)`, `new ItemOverrides(ModelBakery, ...)` | 1.19.3 bakes through a `ModelBaker`: the layer keeps the baker of the bake in progress per thread and the bakery calls reach it; a mod's own `UnbakedModel` keeps its old methods and gains `bake(ModelBaker, ...)`/`resolveParents` |
| A mod's own `IModelData` class | `IModelData` is the final `ModelData` class since Forge 41: the class implements `LegacyModelData1182` instead and travels inside a `ModelData` (`ModelData1182Pass` of the loader boxes it at returns, last call arguments and field writes, unboxes it before casts and `instanceof`) |
| A mod's own `Tag.Entry` kind (an entry type other mods' tag files use, `"type": "<mod>:<kind>"`) | `Tag.Entry` is the class `TagEntry` since 1.19: a mod class that implemented it (and extended nothing else) extends `LegacyTagEntry1182` (`mc-uninterfaces.txt`, second column), a `TagEntry` whose 1.21.1 `build` calls the mod's 1.18.2 `build` (tags handed over as 1.18.2 `Tag`s); its dependency and `verifyIfPresent` overrides keep their names. A tag file 1.21.1 cannot read is read value by value through `Tag.Builder.parseEntry` (`TagBuilder1182.parseEntry`, where such mods inject); an entry whose `build` throws adds nothing and is logged once. Not covered: such entries in a NeoForge `remove` list (copied as plain entries), writing them with `TagEntry.CODEC` |
| 1.19.2-shaped calls (`renderStatic`, `drawInBatch`, `readBlockState`, `isValidBonemealTarget`, sound event holders, ...) | rows in the 1.18.2 tables (also reported to the 1.19.2 work) |

## Link numbers (ATM 7: 338 jars, offline survey `gap1182`)

"Links" = every Minecraft/Forge reference resolves (or only other mods' or libraries' references are missing).

| Run | Links | Unresolved rows |
|---|---|---|
| tables only | 22 (6.5%) | 24,406 |
| batch 1 (components, registry entries, `RandomSource`) | 92 (27.2%) | 19,059 |
| batch 2 (client model API, events, 1.19.2-shaped calls) | 107 (31.7%) | 18,740 |
| batch 3 (fluid attributes, biome hooks, loot modifiers) | 115 (34.0%) | 18,507 |

The most frequent symbols still unresolved (jars): the Forge 40 model loader API (`ModelLoaderRegistry`, `IModelLoader`, `IModelGeometry`,
`IModelConfiguration`; 35 to 38), 1.18.2 structures (`StructureFeature`, `ConfiguredStructureFeature`, `CONFIGURED_STRUCTURE_FEATURE_REGISTRY`; 20 to 28),
`LootTable.getRandomItems(LootContext)` (22), `RenderProperties` (19), `BlockRenderDispatcher.renderSingleBlock` (18), `BakedQuadBuilder` (16),
`ArgumentTypes` (16), `UnbakedModel.bake(ModelBakery, ...)` (15), `MissingMappingsEvent$Mapping.key` (15), `AbstractTickableSoundInstance(SoundEvent, SoundSource)` (13).
Batches 4 (HUD overlays, registry delegates) and 5 (model loader API, model bakery calls) are not in these numbers yet. `CraftingContainer.<init>` (19) is over-reported: the translated jars no longer
reference it.

## Known limits

- Structures: 1.18.2's `StructureFeature` (a codec and a piece generator, configured and registered in code) became the data-driven `Structure`
  and `StructureType` in 1.19. Not adapted: mods that add structures (28 ATM 7 jars reference the API) fail to link where they use it.
  Their data stays loadable: a structure tag of such a mod keeps only the structures that exist (its entries are made optional), and what it
  names but cannot get (in ATM 7: BYG's four rock arches) is a counted loss on the mod.
- A feature a mod configures in code is written into the world generation data. When it cannot be written (its trunk placer or another part has
  no registered type, or the encoder fails), it places nothing: a no-op feature keeps its id so that what names it still loads, and the loss is
  counted on the mod that registered it (`dropped_data`; found from the stack, so a feature a mod puts under `minecraft:` is still its loss). In ATM 7: Integrated Dynamics' menril tree. Files the layer writes for such code-registered objects are contained like a mod's own data: one that names a left-out entry (a structure set of a structure that could not be written) is left out with it. An optional tag entry of a legacy pack that names nothing is counted on the tag's mod.
- `RegistryManager.getRegistry(name)` answers null for a vanilla registry Forge 40 had no Forge registry for (trunk placer types, ...), as Forge did: Architectury then registers such entries into the vanilla registry during the block event, instead of waiting for a `RegistryEvent.Register` of that type that 1.18.2 never posted (ATM 7: a rubber-tree mod's trunk placer, so its tree could not be written as data).
- Textures a Forge 1.18.2 model listed in `getMaterials` no longer decide what is stitched: 1.19.3+ atlases list their own sources (all of
  `textures/block` and `textures/item` are in the block atlas).
- Mixins aimed at members 1.19 removed (`RegistryAccess$Writable`, `DimensionType.registerBuiltin`) fail to apply; the mod loads without them.
- Mods written for the `kotlinforforge` or `kotori_scala` language loaders load only when a NeoForge 1.21.1 build of that language provider is installed.
- Engine and performance mods (Embeddium, Oculus, ModernFix, FerriteCore, Observable, ...) are left out, as for every version
  (`engine-mods.tsv`); install their NeoForge builds.

## Testing

- Unit tests: `Stage1182ChainTest` (chain tables, Forge classes, bridges, fields, interfaces), `Random1182PassTest`, `Mc1182JarsTest`, `LegacyTagEntry1182Test` (mods' own tag entry kinds).
- Offline survey: `./gradlew gap1182 -PtargetJars=@<list> -PgapJars=<dir> -PgapReport=<abs path> -Pgap.translate=true`, then
  `tools/compat/link_rate_1192.py <report>.detail.tsv`.
- Jars in `mods/1.18.2/` (or anywhere in `mods/`, recognised by their `mods.toml`). Test jars are user-supplied and gitignored; never commit them.
- Server self test with the whole ATM 7 pack (2026-12-14 to 12-15). Since run 48 only the pack's original 1.18.2 jars are used (338 in
  `mods/1.18.2/`), no NeoForge 1.21.1 builds of its libraries. Each run stopped on one problem, fixed generically before the next:
  - run 1: FML's dependency check (a `[0,)` range rejected a library at `0.0.0-beta`; ranges are now `*`);
  - run 2: mixin apply (a profiler's `Level` mixin; profilers are engine mods);
  - run 3: a mod's own `IModelData` class (`ModelData1182Pass`);
  - runs 4 to 47: failed mod constructions, from 72 down; registry entries, `DeferredRegister`, `Random` lambdas, network channels, pack
    constructors and many table rows;
  - runs 48 to 51: reflective lookups of removed members, biome presets, `TheEndBiomeSource`, a biome source handing its biomes to
    `BiomeSource`'s old constructor (`BiomeSourceSuper1192Pass`), and a library's own posted mod bus event, where one failing listener is now
    contained per mod;
  - runs 52 to 54: a library's runtime data pack: `PackResources.getName()` became `packId()`, `Tag.Builder.serializeToJson()`
    (`TagBuilders1182`), and the old `getResource` / `getResources` / `getRootResource` forms (`PackResources1192Pass`).
- A mod whose original code loads a client class on a dedicated server (Legendary Tooltips) is left out of the server test, as it would fail on
  a Forge 1.18.2 server too; it must still load in a client.
- Nothing has been played in a game client.
