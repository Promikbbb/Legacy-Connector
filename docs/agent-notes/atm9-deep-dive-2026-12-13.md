# All the Mods 9 (Forge 1.20.1) deep dive, 2026-12-13

Pack: 433 jars of the ATM 9 Prism instance (read-only copy). Mods with an official NeoForge 1.21.1 build run as that build (downloaded from Modrinth,
listed in the jar ledger outside the repo); the rest is translated by the 1.20.1 layer. Performance mods in client tests: Sodium, Sodium Extra, Iris,
ImmediatelyFast, FerriteCore, ModernFix, EntityCulling, MoreCulling, BadOptimizations, Clumps, Cloth Config (native 1.21.1 builds; C2ME left out).

## 1. Offline probe

`GAP1201_LIBS=<native builds folder> python tools/compat/atm9_run.py <pack> --out build/atm9 --no-native` (about 25 minutes on the shared machine).
Without `GAP1201_LIBS` every reference into a library the pack gets as a native 1.21.1 build (JEI, Architectury, FTB Library, ...) counts as missing:
the first run (no libs) showed 140 links and 36 false "regressions"; that run is not a measurement.

| | jars |
|---|---|
| link (no unresolved reference) | 214 |
| unresolved | 190 |
| native library (`libraries.tsv`) | 29 |
| official NeoForge 1.21.1 build by jar sha1 (runs as that build) | 216 (297 native jars with their dependencies) |
| no 1.21.1 build (name search): link / unresolved | 91 / 58 |

Ranked blockers (jars):
- 20 `Enum.getIncorrectBlocksForDrops`, 14 `Record.codec`, 7 `Record.matches`, 6 `Record.assemble/getResultItem`: not real. The marked-super branch of
  `Mc1201Migration` bridges called the superclass even when it is `Enum`/`Record`; the branch never runs, but it showed as unresolved. Fixed (transformer 284).
- Native library API generation gaps (C4 class): JourneyMap client API v1 (7 jars; the 1.21.1 JourneyMap has the v2 API), Bookshelf 1.20 API (5),
  Resourceful Lib/Config (6), Farmer's Delight `KnifeItem(Tier, float, float, Properties)` (4), Create `SmartFluidTankBehaviour.getCapability` (4), Game Stages (7, not in the pack).
- The layer's own helpers/facades referenced but absent (11 jars): `ForgeApi1201.superTankRead/Write` (TConstruct), `LegacyPotionUtils.getAllEffects(Potion, Collection)`
  (Blood Magic, Draconic), `addPotionTooltip(List, List, float)` (Gateways), `ForgeGui.screenWidth/screenHeight` (Sophisticated Storage), `AbstractWidget.renderTexture`
  (Ars Nouveau through `ForgeSlider`), `LegacyFactorData.CODEC` (Tombstone), `LegacyEnchantment.getDamageBonus(int, MobType, ItemStack)` (MythicBotany), helper descriptor
  mismatches of `ArmorItem.getArmorTexture` (Voidscape) and Catnip `PlacementOffset.placeInWorld` (Steam 'n' Rails, Create New Age). All added or fixed (batch 2).

## 2. Headless server

Whole-pack mode of `tools/dev/corpus_run_1201.py` (`--pack`): every start carries all native 1.21.1 builds of the set (official builds, matched by jar
sha1 on Modrinth), the translated rest, and the pack's own 1.20.1 copies of the `libraries.tsv` libraries (the layer skips each for its native build or
runs it side by side). Natives whose own dependencies have no native build fall back to translated (resolved before the first start):
AE Additions (ae2things), Applied Mekanistics, Mekanism, Generators, Tools, XNet Gases, SFM (laserio/appmek chain), Ender IO (ftbultimine), Applied
Botanics (botania), Create New Age (esl), JourneyMap Integration (ftbchunks). 209 native jars, 167 translated seeds, 173 pack mods run as native.

Start history (each fixed generically, then rerun):

1. `ResolutionException: modules scala.library and kotori_scala export package scala.compat`: dev class path carried Scala 2.11; the runner now
   launches with `-PembeddedLibs` (as the release jar).
2. 13 FML dependency errors between natives (native mods needing other native mods, nested jar-in-jar mods' deps, `incompatible` ranges): runner
   resolves native deps (incl. nested jars' tomls and incompatible declarations) before the first start.
3. `Mod create requires ponder 1.0.82, Currently ponder is 1.0.81`: see root cause R1.
4. `VerifyError` in `WrittenBookItem.getName` (Items.<clinit>, every start dies): root cause R2.
5. `MixinTargetAlreadyLoadedException: kubejs HolderMixin ... Holder was loaded too early`: root cause R3.
6. With R1-R3 fixed the start reaches mod construction; 35 constructor failures, most of them translated mods calling 1.20.1 API of libraries that
   ran native only (Balm, Farmer's Delight, Architectury, GeckoLib, Registrate...): the runner did not ship the 1.20.1 library copies the layer's
   side-by-side fallback needs (fixed in the runner; next start pending).

**Pass 26 (2026-12-13, transformer 301): the whole pack runs.** 214 jars at the first start (209 native builds of which 173 pack mods,
167 translated seeds); after the runner left out the 33 seeds that fail to construct (section 5) and the native-race Runelic, the 7th start
(174 jars) reached "Done (12.4s)", ran the self test and its planned autostop after 60 ticks with no exception (841 chunks, heap 3.9 of 10 GB;
ModernFix: 334 s server load). Passes 18-25 each reached Done and stopped on the next fault (R13-R22). Result counts: native 173, loads 134,
fails 33. Not yet tested in a game client.

## 3. Client

Hidden, muted dev client (`runScreenshotTest`, `-PshotDir` = a game folder built from the last server start's mod set, 6 blocks + 6 items per mod,
flat world, render distance 4). The client set differs from the server pass as follows; each entry says why:

- Renderer: the pack's own Embeddium. The perf-mod Sodium 0.8.14 and Iris 1.8.14 nest Fabric API modules that require NeoForge 21.1.262, this build
  is on 21.1.258, so Sodium, Sodium Extra, Iris and the jars that require Iris (Colorwheel native and its 1.20.1 copy, Iris Flywheel Compat) are out.
  Badoptimizations, Clumps, ImmediatelyFast and MoreCulling from `run-perfmods/` are in. Standalone YACL 3.8.2 (Modrinth, ledger row) for s_lib.
- Crash Assistant is out: on a crash it opens its own desktop window, which a hidden test must never do; it adds no game content.
- Aether (native, with Accessories nested), Aeroblender and Lost Aether Content are out: a dev-environment artifact. The dev game is recompiled
  Minecraft, whose lambdas are numbered differently from the release jar; Accessories aims a mixin at the release
  `EntityRenderers.lambda$createEntityRenderers$26` (here `$2`), which fails to apply. A real client has the release names. No Mixin option is changed.
- Left out with an open cause: DefaultSettings (needs JCPlugin, a ModLauncher transformation-service jar that 1.21.1 does not load from the mods
  folder), Polymorph Engineering (1.20.1 Polymorph client API: library bridge), More Red (its `@Invoker` on `ElementsModel.addQuads` finds no 1.21.1
  candidate, so model baking fails: mixin-target area), PonderJS (its `@Accessor` on native Ponder's `PonderIndex` finds no candidate; it also needs
  the 1.20.1 KubeJS API).
- Item Filters, Better P2P and FindMe are out (every jar that uses Architectury's deprecated `NetworkChannel`). Native Architectury 13's
  `NetworkChannel.register` registers each message once per side under one payload id; on a client NeoForge 21.1 refuses the second
  ("Cannot register payload ... already registered") and the network registry lock fails the load. Needs the Architectury library bridge (waiting).
- Memory Settings is out: its mixin sets a boolean return value on `ClientModLoader.completeModLoading` (boolean in Forge 1.20.1, `Runnable` in
  NeoForge 1.21.1), so NeoForge casts a `Boolean` to `Runnable` after the first reload. Mixin-target area, deferred.
- The FTB family (Library, Teams, Chunks, Quests, Essentials, Ultimine, and Ranks and XMod Compat, which require them) is out: their
  messages extend Architectury's `simple.BaseS2CMessage` and implement 1.20.1's `write(FriendlyByteBuf)`; native Architectury 13 calls
  `write(RegistryFriendlyByteBuf)`, an `AbstractMethodError` that crashes the integrated server on joining. Architectury library bridge (waiting).
- Dev-client-only noise, not counted: Jade asserts a translation for every config key in a dev environment (the layer's 1.12.2 Waila keys were
  missing and are now in `en_us.json`; Pipez's own key still trips it, so the first reload rolls back once); native Moonlight's `exportInDev`
  config-language export races during parallel mod construction (one launch failed with a `ConcurrentModificationException`, the next passed).

Client-only root causes fixed (each one broke loading; a failed first resource reload makes Minecraft roll back and reload, which runs every mod's
setup a second time, so one fault shows up as dozens of "already registered / initialised more than once" errors):

- **R29 `UnsafeHacks`** (Voidscape's shader wrapper): Forge 1.20.1's `net.minecraftforge.fml.unsafe.UnsafeHacks` is gone in NeoForge; facade with
  `newInstance` (allocate without a constructor), field get/set (statics through their base), `copyFields`, `cleanDirectBuffer`. No enum-cache code.
  Test `UnsafeHacks1201Test`.
- **R30 `ResourceLocation.decompose(String, char)`** (Tinkers' `ResourceId`, a subclass): removed in 1.21.1; mc-calls row to
  `MiscCompat.resourceDecompose` with 1.20.1's split rule. Its `NoSuchMethodError` in Tinkers' icon reload listener caused the double setup.
- **R31 deferred setup of side-by-side copies**: a copy beside its native build registers none of its content, so its `enqueueWork` tasks (screens,
  item properties) meet unbound holders (Refined Storage copy: `refinedstorage:filter` menu). `ParallelDispatchEvent.enqueueWork` of 1.20.1 code goes
  through `ForgeApiTail1201.enqueueWork`: a copy's failing task is logged ("Deferred setup task of ... skipped") and skipped; other mods unchanged.
  The rewrite key matches every NeoForge-side `enqueueWork`, so receivers that are not lifecycle events (the 1.20.1 `NetworkEvent.Context`
  facade, `IPayloadContext`) go to their own method unchanged; the first version cast them and broke Tinkers' packets on joining
  (test `EnqueueWork1201Test`).
- **R32 renderers of 1.20.1 code**: Minecraft builds all entity renderers in one reload listener, so one renderer that throws fails the whole reload
  (Corail Tombstone's grave guardian needs 1.20.1's `StrayClothingLayer`). `RegisterRenderers.registerEntityRenderer`/`registerBlockEntityRenderer`
  of 1.20.1 code go through `ForgeApiTailClient1201`: a provider that throws is logged once ("Renderer of legacy entity ... could not be built") and
  that entity draws nothing (`NoopRenderer`, or an empty block entity renderer). Plus an mc-calls row: `new StrayClothingLayer(parent, models)` ->
  1.21.1 `SkeletonClothingLayer` with the stray's outer layer and overlay texture (`Round8ClientCompat.strayClothingLayer`).
- **R33 joining** (both stopped the player from entering the world; the first runs had no way to see them, the server pass never joins):
  - `Player.awardRecipes`/`resetRecipes(Collection)` of 1.20.1 code (Simply Light's login recipe unlock) pass `Recipe`s, 1.21.1 takes `RecipeHolder`s under the
    same erased descriptor, so the recipe book's cast failed and the player was not placed. mc-calls rows (Player, ServerPlayer) to
    `RecipeCompat.awardRecipes`/`resetRecipes`: recipes become their holders through the server's recipe manager, holders pass unchanged.
  - Forge's `Ingredient.markValid()` (Tinkers' `BlockTagIngredient`, called from `getItems` while the recipe packet is encoded): the call's owner is
    the mod's own subclass of the `AbstractIngredient` facade, so an mc-calls row on `Ingredient` does not reach it. The facade now declares Forge's
    `checkInvalidation()`/`markValid()` pair (true until marked once: the subclass builds its stack list on first use and keeps it); the
    `markValid` row is kept for direct `Ingredient` calls.
  - Recipe packet layout (Corail Tombstone: its shaped serializer writes 1.20.1's shaped layout by hand and reads by delegating to vanilla
    `SHAPED_RECIPE.fromNetwork`, which was 1.21.1's stream codec; the client read past the recipe and failed with "Empty ItemStack not allowed").
    `RecipeCompat.fromNetwork`/`toNetwork` (1.20.1 code calling a serializer without legacy methods) now use 1.20.1's vanilla network layout
    for the shaped, shapeless and four cooking serializers (`RecipeCompat.VanillaWire`), so hand-written and delegated sides agree and fully
    delegating mods stay symmetric; other vanilla serializers keep the stream codec.
  - `EquipmentSlot.values()` of 1.20.1 code returns 1.20.1's six slots (no `BODY`): Tinkers' equipment watcher sizes its per-slot arrays 6 at
    compile time and overran on the seventh (`Round6Compat.legacySlots`). Compiler-made enum switch maps (`new int[E.values().length]`) are
    left on the full set, so a 1.20.1 switch handed `BODY` still falls to its default (`Mc1201Migration.switchMapSize`, test
    `SwitchMapValues1201Test`).
- **R34 receiver-less `byType`** (Botania's Patchouli processors crashed the client right after joining): `Mixin1201.standInInstanceInvokerOfStatic`
  is written for invokers of STATIC methods, but also catches an instance `@Invoker` whose instance target 1.21.1 lacks and the call table
  redirects (Botania's `RecipeManagerAccessor.botania_getAll` -> private `RecipeManager.byType`). Its bridge drops the receiver and calls the helper
  with the invoker's own descriptor, `RoundCompat.byType(RecipeType)`, which did not exist. Added that overload (the running side's recipe manager:
  the server's, else the client level's). Not changed (mixin handling, left to its owner): the stand-in should only take invokers whose 1.20.1
  target was static; any other instance invoker of a removed, redirected instance method gets the same receiver-less call and needs either a
  receiver-less helper overload or that check.
- **R35 side-by-side copy assets**: a copy beside its native build kept no `assets/<id>/` file, so an addon's model whose parent is a 1.20.1 model of
  that mod (RS Requestify's emitter: `refinedstorage:block/detector`) drew as a missing-model cube. The copy now keeps the asset paths the native jar
  lacks (native wins on overlap); translation dependency `native-assets` (digest of the native jar's asset list for that id). TRANSFORMER_VERSION 306.
- **R36 `INBTSerializable` old methods inherited** (the integrated server crashed saving a chunk with a Tinkers cast chest): a mod class that extends
  NeoForge's `ItemStackHandler` and implements a mod interface extending Forge's `INBTSerializable<CompoundTag>` gets only the new
  `serializeNBT(Provider)` from NeoForge, so the interface's old `serializeNBT()` was abstract (AbstractMethodError). The facade's old methods now
  default to the new ones with the running side's registries (test `InbtSerializable1201Test`).
- **R37 `Properties.copy` is `ofLegacyCopy`** (chunk meshing crashed on a snowy slab that copies snow): the layer mapped 1.20.1's `copy` to
  1.21.1's `ofFullCopy`, which also copies the source's state predicates (view blocking, suffocating, spawn, redstone conductor), jump factor and
  loot table. Snow's view-blocking test reads `layers`, which the slab does not have. `ofLegacyCopy` copies the same fields as 1.20.1's `copy`
  (checked in the 1.21.1 bytecode). Side effect, also a fix: with `ofFullCopy` such a block took the source block's loot table (`drops`), so
  it dropped the source's loot instead of its own; it now uses its own table again, as on 1.20.1. Not yet checked in game by breaking blocks.
- **R38 helper rows whose descriptor did not exist** (the server crashed building an RFTools Control block entity: mcjtylib's fluid serializer
  called `Round4Compat.readFluidStack(IFriendlyByteBufExtension)`): a row with no helper descriptor calls the helper with the call's own receiver
  type first. Rows whose owner is an interface (`IFriendlyByteBufExtension`, `IItemStackExtension`) or a subclass (`ServerPlayer`) named helpers
  that only took the class or the superclass, and the JVM resolves the exact descriptor. Added the interface overloads and explicit descriptors.
  New audit `Mc1201TablesAuditTest.helperRowsPointAtHelperMethodsWithTheirDescriptor` reads the compiled helpers and checks every helper row's
  exact descriptor (the old check matched the name only); it found these four rows. My own `ServerPlayer.awardRecipes/resetRecipes` rows (R33)
  were among them: they would have failed on the first call through a `ServerPlayer`-typed receiver.
- **R39 recipe inputs by recipe type** (Blue Skies' forge crashed the server through FastSuite: a vanilla smelting recipe got the layer's
  `ContainerInput` and cast it to `SingleRecipeInput`; Caupona's cooking recipes failed the same way in the data load): calls that pass a 1.20.1
  `Container` now build the input class the 1.21.1 recipe type takes: `SingleRecipeInput` (slot 0) for smelting, blasting, smoking, campfire and
  stonecutting, `SmithingRecipeInput` (slots 0-2) for smithing, as before for the rest (`BridgeHelpers.input(type|recipe, container)`; a cached
  check's type is read from the check object).
- **R40 mod subclasses of NeoForge storage classes implement Forge's `INBTSerializable`** (Mining Gadgets' modification table crashed the server:
  its anonymous `ItemStackHandler` was cast to Forge's `INBTSerializable`): on Forge the superclass implemented that interface. A mod class
  whose superclass is a Minecraft/NeoForge class implementing NeoForge's `INBTSerializable` now also implements the facade (loader,
  `Forge1201Transformer.addLegacySerializable`, test `LegacySerializable1201Test`); its old methods default to the inherited new ones (R36).
  TRANSFORMER_VERSION 307.
- **R41 client factories of side-by-side copies** (the client crashed on an Ars Elemental turret: a native Ars Nouveau projectile's particle went
  to the provider the copy `ars_nouveau_l1201` had registered, which cast the native options to the copy's relocated class): a copy's registry
  holders resolve to the native entries, so every client factory it registers replaced the native build's for the same type. Particle
  providers (`registerSpriteSet/registerSprite/registerSpecial`), entity and block entity renderers and menu screens registered by a copy beside
  its native build are now left out (`ForgeApiTailClient1201.copyFactory`, logged once per copy and kind). The copy registered its particles
  through `ParticleEngine.register` directly, so those three overloads go through `ClientCompat.registerParticle` too.
- **R42 capabilities attached at construction** (the server crashed placing a Create: New Age energiser: `this.mut` was null in its
  constructor): Forge 1.20.1's `BlockEntity` constructor ended with `gatherCapabilities()`, so `AttachCapabilitiesEvent` ran before the
  subclass constructor body; Botarium's handler asked the block entity for its energy storage, which created the field the constructor then
  used. The layer attached lazily, on the first query. A mod block entity class whose superclass is not a class of its jar now calls
  `Caps1201.attach(this)` right after the superclass constructor (loader, `Forge1201Transformer.attachCapabilitiesAtConstruction`, test
  `AttachAtConstruction1201Test`). TRANSFORMER_VERSION 308.
- **R43 no state check in 1.20.1 block entity constructors** (the client disconnected on SFM's test barrel tank): 1.21 validates the state in
  the `BlockEntity` constructor and asks the block entity's own `isValidBlockState`. SFM's override names another type (a bug 1.20.1 never
  reached: it did not check there). `BlockEntityNullStateMixin` already accepted a 1.20.1 block that the type did not list; it now skips the
  check for every block of an in-place 1.20.1 mod, override included.
- **R44 side-by-side copies registering ids directly** (every run logged "Adding duplicate key" for the Ars Nouveau and Refined Storage copies;
  their RegisterEvent handler stopped there, and the next launch quarantined both copies, taking their addons with them): a copy beside its
  native build that registers an id the native build already holds, directly (`Registry.register`, the Forge registry handle) and not through a
  deferred register, now keeps the native entry (`ForgeApi1201.copyDuplicate`, used by `ForgeRegistryWrapper.register` and
  `MiscCompat.registerLate`, logged once per copy).
- **R45 Jade providers for blocks and entities** (the client crashed on a Mekanism block: Jade passed a block accessor and the bridge cast it to
  an entity accessor): `JadeProviderCompat1201` bridged only one overload; a class that is both providers now dispatches by accessor type.
  TRANSFORMER_VERSION 309.
- **R46 enchantment object holders** (the client crashed drawing an Exchangers item: its `@ObjectHolder("cofh_core:holding")` enchantment
  was null): enchantments are data on 1.21.1, so the holder found no built-in registry. Enchantment holders are filled from the legacy
  enchantment registry (mods' enchantments), vanilla ids get the id stand-in, and a null enchantment's level is 0, as in Forge.
- **Capped run complete (run 40, 2026-12-14)**: 6 blocks and 6 items per hosted 1.20.1 mod, whole pack, hidden client: finished without a
  crash, 144 shots. Every block showcase and item page was reviewed. Item pages: all icons textured, no missing-texture squares. The RS
  Requestify emitter now draws with Refined Storage's detector parent model (R35 checked in the client). Open from the capped set: the
  Delightful pie slices (need a Farmer's Delight bridge; no 1.20.1 FD copy exists for R35 to keep assets from), the SFM facade (missing
  model by design), and the showcase artifacts skipped with `-PshotSkip` (Mahou Tsukai, the Mining Gadgets render block).
- **Worldgen tour (run 41, 2026-12-14)**: normal world, 12 stops, render distance 8, hidden client: finished without a crash, 84 shots
  (overview, four headings, down, debug per stop). Biomes O' Plenty biomes and trees (redwood, Mystic Grove magic leaves, Forested
  Highlands), AllTheOres zinc ore in a cave (a hosted 1.20.1 mod's placed feature, named by the Jade tooltip), rivers, oceans and mobs all
  draw; no missing textures or chunk holes. Not covered: other dimensions (the Mining Dimension, the Other, Blue Skies) and structures up
  close.
- **False "requires placebo" warning**: native Placebo's `neoforge.mods.toml` writes `[[mods]] #mandatory`; the toml reader of the
  dependency check did not accept a comment after a table header and found no mod id in the jar, so PackMenu reported Placebo missing.
  Header lines now drop a trailing comment (`StandIns`, and `Forge1201Transformer.soleDeclaredModId` for 1.20.1 tomls). TRANSFORMER_VERSION
  310.


### Client shots (capped: 6 blocks + 6 items per 1.20.1 mod, flat world)

The screenshot test listed only 1.7.10-style content (adapter blocks, bridged items), so a 1.20.1 pack produced just the HUD shot. It now also
shows the blocks and items of the Forge 1.20.1 mods (`Forge1201Runtime.modIds()`), spread evenly over each mod's registry; `shotSkip` leaves
out namespaces or ids that cannot be shown outside their normal placement. Of 135 hosted 1.20.1 mods, 65 have blocks and 80 have items.

First pass (run 25, 28 block showcases before a disconnect): every showcase draws with its textures and models, except
- Delightful: two pie blocks are missing-model cubes. Their models parent Farmer's Delight 1.20.1's `farmersdelight:block/pie_slice1..3`,
  which native Farmer's Delight 1.21.1 no longer ships (with its missing `WildCropBlock`/`KnifeItem` constructors: Farmer's Delight bridge).
- RS Requestify: `crafting_emitter` is a missing-model cube; its model parents `refinedstorage:block/detector` from Refined Storage 1.20.1.
  The side-by-side copy `refinedstorage_l1201` has that file, but a copy's `assets/<id>/` is dropped while the native build is installed
  (`Forge1201Transformer.dropNativeOwnedData`, so 1.20.1 files never shadow native ones). Fixed generically: a copy now keeps the asset
  files of paths the native jar does not have (native wins on overlap; data files still all go), recorded as a `native-assets` translation
  dependency on the native jar's asset list. A mod nested in another jar's `jarjar/` has no known jar, so its copy drops every asset as before.
  This does not cover the Delightful pies: Farmer's Delight runs only as its native build, with no 1.20.1 copy beside it.
- Mahou Tsukai's magic circle block entity reads `caster_uuid` without a check; a showcase places it without a caster, the client's
  block entity data packet throws and the client disconnects. Not a layer fault (1.20.1 threw the same way; the block only exists after a
  cast); the run passes `-PshotSkip=mahoutsukai`.
- Mining Gadgets' `renderblock` (the block its laser leaves while mining) saves a null upgrade list when placed on its own; the integrated
  server crashed saving it. Showcase artifact, skipped with `shotSkip`.
- SFM's `cable_facade` and `fancy_cable_facade` draw the missing model on purpose when no block to mimic is set (its model wrapper returns
  `ModelManager.getMissingModel()`); facades only exist with a mimic. Not a fault.
- Runs 26-28 also found three generic faults that crashed the client during the showcases (R36, R37 below) and checked R35.
- Review note: the client does not clear `run-screenshots-atm9/shots/` between runs; only shots newer than the launch belong to a run.

## 4. Root causes and fixes

- **R1 nested 1.20.1 library shadows the native one** (Forge1201Transformer, transformer 285). A translated jar's jar-in-jar 1.20.1 mod (PonderJS
  carries Ponder 1.0.81) went into FML's JarJar selection next to the native copy a native mod nests (Create 6: Ponder 1.0.82) and could win. A nested
  1.20.1 mod whose ids an installed native mod declares (top level or nested) is now dropped, and its `metadata.json` entry with it. Generic.
- **R2 JS coremods that load locals by slot number** (JsCoremods1201 + `coremod-guard.js`, transformer 286). Twilight Forest's `book.js` inserts
  `ALOAD 2` + a hook taking `CompoundTag`; in 1.21.1 slot 2 of `WrittenBookItem.getName` is `WrittenBookContent`, the class fails verification in
  `Items.<clinit>` and no world loads. Converted scripts that insert `VarInsnNode`s get a guard: after each METHOD/CLASS transformer it infers the
  type of every newly loaded slot from the original method (parameters, or the single type all stores put there) and the parameter the inserted
  call expects; when the slot holds a vanilla type that is not a subtype of that parameter (subtype sets from `mc-hierarchy.tsv.gz`, embedded per
  script, only for types with at most 400 subtypes), the method is restored and a WARN names the patch. Checked with Nashorn on the real script
  (WrittenBookContent local: undone; CompoundTag local: applied) and in the server start (log: "coremod patch book not applied"). Generic.
- **R3 mixin config plugins loading game classes** (Early1201, transformer 287). AllTheLeaks' plugin calls `Method.invoke`/`Field.get` and
  `LoadingModList.getModFileById`, rewritten to helpers in `ForgeApi1201`/`ForgeApiTail1201`; loading those facades loaded `Holder`,
  `BlockGetter`, `LevelHeightAccessor`... while mixin configs were still being prepared, so every later mixin on them failed ("loaded too early";
  KubeJS's `HolderMixin` first). Found with `-Xlog:class+load`. The reflection and FML-loading helpers (fieldGet/fieldSet/methodInvoke/
  classGetConstructor/loadingFileById/modFileVersionString/launchHandler/loadingErrors) moved to `legacyconnector/v1_20_1/Early1201`, which names no
  game class (rows prefixed `Early.` in `forge-call-rewrites.tsv`); the old ForgeApi1201 entry points delegate. Generic.
- **R4 side-by-side library copies collide with their native build** (ForgeApi1201, ForgeApiTail1201, MiscCompat, LegacyModConfig,
  FMLJavaModLoadingContext). A 1.20.1 copy that runs isolated next to the native build (`<id>_l1201`) still:
  - created its registries (`RegistryBuilder`/`NewRegistryEvent`) first, so the native Aether's `aether:moa_type` failed. An isolated copy now gets
    the native registry by name (a lazy wrapper).
  - registered config files of the same name (Ars Nouveau `glyph_projectile.toml`): every path (`registerConfig(type, spec, file)`,
    `ModContainer.addConfig`) inserts `_l1201` before the extension.
  - registered its advancement triggers (`CriteriaTriggers.register` → `registerTrigger`) before the native deferred register:
    "duplicate key trigger_type ars_nouveau:poof_mob". An isolated copy keeps its trigger objects unregistered.
  - put entity attributes for the same entity types (its entity types are the native ones): "Duplicate DefaultAttributes entry". The copy's
    `EntityAttributeCreationEvent.put` is skipped (new `forge-call-rewrites.tsv` row). Generic.
- **R5 CraftTweaker `@NativeMethod` parameters** (`compat/CraftTweakerNativeMethods1201`, transformer 288). 1.20.1's element is a `Class[]`,
  1.21.1's a `@MethodParameter[]`; the native CraftTweaker failed with AnnotationTypeMismatchException while gathering integration data from
  translated Mekanism, stopping the whole pack. Converted to `@MethodParameter(type, name="argN")`. CraftTweaker's API bridge (an API, not one
  mod's behaviour). Next failure there is open (section 5).
- **R6 datagen pass emptied a runtime class nested in a provider** (Datagen1201, transformer 289). Sophisticated Backpacks keeps its loot
  modifier class inside its loot modifier provider; the whole nest became a shell (no super class) and registering its codec failed with
  IllegalAccessError. A nested class that extends a run-time game/loader class (not data generation) is kept. Generic, unit test added.
- **R7 parallel mod constructors registering into one registry** (MiscCompat.registerLate). Potion-Blender and others register triggers from
  their constructors; NeoForge constructs mods in parallel and `MappedRegistry` is not thread safe (ConcurrentModificationException).
  Registrations through `registerLate` are serialized per registry. Generic.
- **R8 side-by-side copies: load order, addon entries, leftovers** (ModMetadataGenerator, ForgeApi1201, ForgeApiTail1201, new
  `MappedRegistryUnregisteredReportMixin`, transformer 291). A copy's mods.toml now orders it AFTER its native build. Its deferred registers
  register only entries another mod put into them through the library's API (found from the call stack at `register` time: an addon's attribute in
  Ars Nouveau's perk register) and only when the native build lacks the id; the copy's own entries stay the native build's (the copy would otherwise
  add 86 blocks and 102 items the native build renamed or removed). The copy's duplicate `EntityAttributeCreationEvent.put` is ignored (the event
  dispatch does not set the active container; the relocated caller tells the copy). Objects a copy built and never registered (a glyph item) are
  dropped before the freeze with a WARN; any other unregistered object is now named in the log before vanilla's anonymous failure. Generic.
- **R9 instance invokers of a removed static method** (Mixin1201, `LegacyBrewing.newBrewing`, transformer 292). Ars Elemental calls
  `((PotionBrewingMixin) new PotionBrewing()).callAddMix(...)`: an instance `@Invoker` of the static 1.20.1 `addMix`. The invoker loses its annotation, its
  call sites call the `mc-calls.tsv` helper (`LegacyBrewing.addPotionMix`) through a static bridge that drops the receiver, and `new PotionBrewing()`
  gives the empty 1.21.1 instance. Generic.
- **R10 WTHIT plugin manifests of translated jars** (`compat/WthitPlugins1201`, transformer 293). Native WTHIT 12 runs every `waila_plugins.json` /
  `wthit_plugins.json` initializer at load-complete; a 1.20.1 plugin (Mekanism's needs `IData$Serializer`) stops the game. With native WTHIT installed
  the manifests of translated jars are left out (Balm, Mekanism, Waystones, SecurityCraft lose their WTHIT tooltips). An API bridge decision, in compat.
- **R11 a mod's own `CommandBuildContext`** (mc-bridges.tsv `self:` rows, `LegacyCommandBuildContext`, transformer 294). 1.20.1's interface had one method
  (`holderLookup`); 1.21.1's is a `HolderLookup.Provider` with `lookup` and `listRegistries` abstract. Sophisticated Backpacks' item argument wraps the
  context; the first datapack load failed with AbstractMethodError and the server stopped. Both methods are bridged (lookup from the mod's method,
  listRegistries from the wrapped provider). Generic.
- **R12 server-stripped `ArmorMaterial.getName()`** (`ArmorCompat`). 1.20.1's `ArmorMaterial.getName()` was `@OnlyIn(Dist.CLIENT)` and mods copy the
  annotation onto their override (AllTheModium, Ars Elemental), so NeoForge's dist cleaner removes the method on a dedicated server. 1.20.1 never called
  it there; the layer builds the 1.21.1 record on both sides and got AbstractMethodError, so every armor piece of those mods became a plain stand-in.
  The server now uses the lower-cased enum constant name (it never draws the layer; the client keeps the real name). Generic.
- **R13 run-time classes in a `datagen` package** (Datagen1201, transformer 296). The name rule shelled every class under `/datagen/` with a super class;
  LaserIO keeps its card-clear recipe and serializer there (`extends ShapelessRecipe`, `ShapelessRecipe$Serializer`), the serializer lost its
  interface and the first datapack load failed with ClassCastException. A class whose super class is a run-time game or loader class is kept. Generic.
- **R14 data of side-by-side copies** (Forge1201Transformer `dropNativeOwnedData`, transformer 297). The 1.20.1 Ars Nouveau copy shipped its
  `data/ars_nouveau/recipe/tomes/*.json` under the same paths as the native 5.14 build and won; the 1.20.1 tomes name glyphs 5.x renamed
  (`ars_nouveau:burst`), the native decoder threw NPE and the datapack load failed. A copy's `data/<id>/` and `assets/<id>/` are left out when the
  native build of `<id>` is installed (the copy is there for its classes). Generic.
- **R15 `Ingredient.itemStacks` of an ingredient subclass** (`ApiCompat.ingredientStacks`). 1.20.1 code reads the cache field after `getItems()`; a
  subclass that answers `getItems()` itself never fills it, and Thermal's furnace recipe refresh (tags updated, CoFH `IngredientWithCount`) failed the
  datapack load with NPE. Any subclass of `Ingredient` now answers through its `getItems()`, and a plain ingredient whose `getItems()` leaves the field
  empty gets null once (the mod's fill-then-write branch runs) and the filled array on the next read. The trigger here was the translated
  **All The Leaks** 1.20.1 (mixins into `Ingredient`, CoFH's `IngredientWithCount`, recipe categories): a memory patch for the 1.20.1 engine and its
  mods, now in `engine-mods.tsv` (never hosted; the native 1.21.1 build is the replacement). Generic.
- **First full start (pass 18, 2026-12-13 13:16)**: the whole pack (174 jars + natives) reached "Done (16.4s)", generated the spawn area and stopped 13 s
  later on the first neighbour update (below, R16). 134 translated seeds load, 33 fail, 173 run as their native build.
- **R16 mixins of side-by-side copies** (Forge1201Transformer `muteMixinsBesideNative`, transformer 298). The copy's own mixins applied next to the
  native build's: the Ars Nouveau copy's redstone mixin cast the native saved data to the copy's class on every signal query and stopped the server.
  When the native build of a copied id is installed, the copy's mixin configs keep their names with empty lists. Generic.
- **R17 capability names** (`CapabilityManager`). Forge 1.20.1 named a capability by the internal name of its type (`a/b/IFoo$Bar`); the layer used
  `Class.getName()`. Voidscape keys its sub-capability table on `Type.getInternalName(type)` and looks it up by `getName()`, so every entity
  attach failed with NPE (9 times in the first ticks, through Botania's Loonium mixin). Names are now internal names. Generic.
- **R18 game-bus listeners of side-by-side copies** (`ForgeApi1201.copyOnGameBus`). Pass 20 reached Done again and stopped at ServerStarted: the Ars
  copy's listener rebuilt its tome registry from the recipe manager, whose recipe type (the copy's registry holder) resolves to the native entry, and
  cast the native recipes to the copy's class. A copy's game logic runs a second time against the native build's objects, so the listeners a copy puts
  on the game bus (addListener, register, static subscribers, generic listeners) are left out when the native build of its id is loaded; its mod-bus
  work stays. Copies of libraries without a native build keep everything. Generic.
- **R19 reflected Forge-only fields** (`Early1201.classGetDeclaredField`, forge-call-rewrites.tsv, transformer 299). Pass 21 ran 17 s past Done; the first server tick initialised Sophisticated
  Core's `ItemStackKey`, which reflects Forge 1.20.1's `ItemStack.capNBT` (capability data; 1.21.1 has components instead) in a static initializer, and
  the server stopped. A lookup of that field now gets a static stand-in that holds null (a stack without capability data). Generic.
- **R20 mod interfaces with a default old method** (`Mc1201Migration.addInterfaceBridges`, transformer 300). Pass 23 ran 18 s past Done; Zeta's
  recipe crawler called `getResultItem(HolderLookup.Provider)` on a Tinkers melting recipe and got AbstractMethodError: Mantle's
  `ICustomOutputRecipe` gives the 1.20.1 `getResultItem(RegistryAccess)` a default body, its classes only inherit it, and the bridge pass skipped
  interfaces. An interface that extends a vanilla type and has a default old method now gets the 1.21.1-shaped default too (INVOKEINTERFACE call
  of the old one; plain rows only). Test `aModInterfaceWithADefaultOldMethodGetsThe1211ShapedDefault`. Generic. Verified in pass 24 (gone).
- **R21 saved data of side-by-side copies** (`ForgeApi1201.isolatedSavedDataName`, used by the `computeIfAbsent`/`get` helpers). Pass 24: the Ars
  Nouveau copy put its own `RedstoneSavedData` into the level storage under the native build's name and the native level-tick listener cast it to its
  class (ClassCastException, server stopped 19 s after Done). A copy whose native build is installed keeps its saved data under `<name>_l1201`
  (decided by the module of the loader lambda). Generic.
- **R22 annotated game-bus subscribers of side-by-side copies** (`Forge1201Transformer.dropGameSubscribersBesideNative`, transformer 301). Pass 25
  (R21 verified: no saved-data cast) stopped 16 s after Done: the Ars copy's `EventQueue.serverTick` cast the native build's tome data to the copy's
  class. That handler sits in an `@EventBusSubscriber` class, which NeoForge's automatic subscriber registers, so R18's run-time check never saw it.
  A copy whose native build is installed loses its game-bus subscriber annotations at translation (mod-bus ones stay). Generic.
- **R23 worldgen key helpers** (mc-calls rows to `MiscCompat.placedFeatureKey/configuredFeatureKey/templatePoolKey`). 1.20.1's
  `PlacementUtils/FeatureUtils/Pools.createKey(String)` built `new ResourceLocation(name)` (a `mod:` prefix kept its namespace); 1.21.1's use
  `withDefaultNamespace` and throw on `:` (Caupona: `minecraft:caupona:trees_walnut`, mod construction failed). Found by scanning the 1.21.1
  `data/worldgen` classes for public static `(String)` key helpers with `withDefaultNamespace` (Carvers/ProcessorLists are private). Generic.
- **R24 a DeferredRegister attached twice** (`ForgeApi1201.registerOnce`, all translated jars). Forge 1.20.1 let a mod attach one register twice
  (it warned about the doubled entries); NeoForge throws "Cannot register DeferredRegister to more than one event bus" (Maiden's Merrymaking
  registers one local twice). The second attach is skipped and logged. Test `RegisterOnce1201Test`. Generic.
- **R25 enchantment listing before the first datapack load** (`HolderCompat.lazyEnchantmentRegistry`). 1.21.1 has no enchantment registry
  during mod construction (it is a datapack registry); a 1.20.1 config that lists the enchantments there (JER) failed to construct. The facade's
  iterator/stream/keySet/size answer empty until the registry exists; other calls still throw. Generic.
- **R26 1.20.1 jars the layer did not recognise** (`LegacyJarInspector`). Scala mods (`modLoader="kotori_scala"`: Advanced Generators, BdLib) and
  a malformed bare Minecraft range (`"1.19,1.20.1,"`, Chimes; Forge accepted any bracketless spec) were left to FML, which skipped them, so they
  never loaded. The Scala language provider has a native NeoForge build (Scalable Cats Force) that keeps the loader name; a bracketless list
  naming 1.20/1.20.1 counts as 1.20.1. Test `bareCommaListNaming1201IsA1201Jar`. The runner reported such seeds as "loads"; it now records
  `skipped` when FML skipped the jar. Generic.
- **R27 1.20.1 Scala mods and the legacy Scala libraries** (`BundledLibraries`). Once recognised, the Scala mods were skipped again: the usage scan
  counted their `scala/` references as a need for the 1.7.10/1.12.2 Scala 2.11 group, which clashes with Scalable Cats Force's Scala 2.13. A 1.20.1
  jar takes its Scala from the pack's language provider, so it no longer asks for that group. The runner also records the layer's own
  "Legacy Connector skipped <jar>: <reason>" lines as `skipped` with that reason. Generic.
- **R28 a language provider that clears the loading context** (`FMLJavaModLoadingContext.getModEventBus`, forge-call rewrites of
  `ModLoadingContext.getActiveContainer/getActiveNamespace` to `ForgeApiTail1201`). Scalable Cats Force clears the active container before it reads the
  Scala object's `MODULE$` (which runs the mod's initializer), so `getModEventBus()` was null (BdLib's `RegistryManager.init` NPE) and
  `getActiveContainer()` answered `minecraft` (BdLib keyed its registries to it: Advanced Generators registered 0 blocks). With no container, or the
  `minecraft` fallback, the answer is now the outermost mod on the call stack (the layer, `minecraft` and `neoforge` excluded): the mod being
  constructed, also when a library it runs asks. Pass 30: Advanced Generators 26 blocks / 46 items / 26 block entity types; its 5 loot table errors
  are the IC2 EU output blocks it registers only with IC2 present. Generic.
- **Runner**: a failed datapack load ("can't proceed", the server idles afterwards) now ends the start at once and is blamed on the mod named in its
  own exception (not on the mixin warnings earlier in the log); pack starts copy the previous start's `config/` (a pack's later launches find the
  configs its first launch wrote: native Runelic/Bookshelf/Prickle race to create `runelic.json` on parallel datapack workers when the folder is empty,
  a native bug that a fresh folder exposes on every start).
- Earlier batch (not yet gated, see section 1): ArmorItem.getArmorTexture helper descriptor, AbstractWidget.renderTexture, Catnip
  PlacementOffset.placeInWorld descriptor, FluidTank super read/write, ForgeGui screenWidth/Height, PotionUtils getAllEffects/addPotionTooltip,
  Enchantment.getDamageBonus(int, MobType, ItemStack), FactorData CODEC; Mc1201Migration skips the super-forward on JDK superclasses (committed).

Regression suites before the commit batch (this machine's jar folders: `JAR_ROOT` = main checkout, `ATM9_MODS` = the read-only ATM 9 copy,
`ATM10_MODS` = the natives folder): cofh1201, thermal1201, ldlib1201, terralith1201, villages1201 PASS. fam164ic2 reported 2 block problems
against a baseline of 0, not a regression: the picker took a different IC2 jar here (an `ex112` 1.12.2 build from an issue folder; 86 blocks / 509
items against the baseline's 78 / 295) and the two lines are that build's `ic2:te`. The only change outside 1.20.1 is a log-only mixin.
botania1122, tc4 and the other ATM 9 part suites have no jars on this machine.

- **R47 method references of in-place rows that change the descriptor** (Mc1201Migration). `FriendlyByteBuf::writeNbt` (1.21.1 takes a `Tag`)
  stayed a handle to the old descriptor (`=` rows only followed renames); L2 Serial's handler table failed with NoSuchMethodError. Such a handle now goes
  through a generated static method whose call the row rewrites (as `=args` rows already did). Generic, unit test.
- **R48 Balm 7 API on Balm 21** (`BalmCompat`, lib tables): `BalmItems.registerCreativeModeTab(id, icon)`, `SyncConfigMessage.register(id, ...)` and its
  `(data)` constructor (payload type from the data class), Balm 7's Forge-side `ForgeBalmProviders.register(Class, CapabilityToken)` (block and entity
  capabilities on Balm 21's NeoForge providers); and Forge's `DeferredRegister.createOptional(ResourceLocation, String)`. Server: Cooking for Blockheads,
  Farming for Blockheads, Crafting Tweaks, Waystones load (were 4 of the 33). Not tested in a client: config sync, kitchen providers, creative tabs.
  Client-side Balm gaps left: `BalmModels.loadDynamicModel/retexture(ResourceLocation, ...)` (Balm 21 wants the full model set up front),
  Crafting Tweaks' use of Balm's `ImageButtonAccessor.getResourceLocation`.
- **R49 event listeners with methods typed with classes of the other side** (ForgeApi1201.busRegister, SubscriberScan1201). Listing a listener's
  methods resolves every signature; a 1.20.1 config object with a client-only return type (`ParticleEngine$SpriteParticleRegistration`) failed its
  registration on a dedicated server, which took out Cyclops Core and its 6 dependents. Its `@SubscribeEvent` methods are now read from the class
  file and bound with method handles. Server: Integrated Dynamics, Tunnels, Terminals, Crafting load. Generic, unit test.
- Tried and reverted: Forge 1.20.1's register event order for translated handlers (EvilCraft's Cyclops config queues every registry at the block event
  and refuses mob effects, whose NeoForge event comes first). Integrated Dynamics needs the opposite (its fluid blocks need the fluid at construction now),
  so a reordering breaks one or the other. EvilCraft stays open.

## 5. Open

Native 1.21.1 mods that fail in the pack, all left out by the runner from then on:
- **GregTech CEu (native)**: `CommonInit.init` loads a class whose frames are recomputed by some transformer, and the common-super-class lookup
  loads `ClientLevel` on the dedicated server ("invalid dist"). No translated mixin targets GregTech; the transforming party is not yet found.
- **CraftTweaker (native)** after R5: "No method found matching: ()" for `mods.mekanism.api.gear.ModuleData`: translated Mekanism 1.20.1 registers
  native expansions of its API classes whose 1.20.1 method signatures CraftTweaker cannot find. Mekanism's own CraftTweaker integration
  against the native CraftTweaker; not fixed.
- **Advanced AE (native)**: mixes into AppliedFlux classes, but the pack's AppliedFlux is the translated 1.20.1 build (other class names);
  AppliedFlux itself needs AE2 1.20.1's `AENetworkBlockEntity`.
- **Ad Astra Giselle addon (native)**: needs native Mekanism (`ModuleRegistryObject`); the pack's Mekanism is translated.
- **Productive Trees (native)**: needs ProductiveLib 1.21.1 classes, the pack's ProductiveLib is the 1.20.1 one.
- **CC: Tweaked (native)**: its More Red integration runs when `morered` is loaded and reads `MoreRedAPI.CHANNELED_POWER_CAPABILITY`; the pack's
  More Red is the translated 1.20.1 build, which has no such field (NoSuchFieldError in RegisterCapabilitiesEvent). The same mixed-set problem seen
  from the native side: a native mod's optional integration meets the 1.20.1 build of the other mod. For the pack, leaving out More Red (small) beats
  losing CC: Tweaked; the runner leaves out the mod that throws. Same for **Trash Cans (native)** with translated Mekanism
  (`Capabilities.CHEMICAL`). Candidate generic fix, a design decision for the maintainer: when a native 1.21.1 mod asks `ModList.isLoaded(id)` and
  `id` is a translated 1.20.1 mod, answer false (native integrations are compiled against the 1.21.1 API of the other mod). It would also switch off
  integrations that work because the API did not change, so it is not done here.
- **Dark Mode Everywhere, Euphoria Patcher (native)**: client-only mods that load client classes on a dedicated server (server-test artefact).
- **Amendments (native)**: ConcurrentModificationException in Moonlight's `ConfigLangExporter.exportInDev`, which only runs because the test server
  is a development environment (not a production launch).

- **AE Additions (translated)**: Kotlin for Forge 5 (native) still ships the old `thedarkcolour.kotlinforforge.forge` package, but its
  `registerObject(DeferredRegister, String, Function0)` takes Forge's `DeferredRegister` and returns an `ObjectHolderDelegate` holding a Forge
  `RegistryObject` (neither exists on NeoForge); the translated call (NeoForge `DeferredRegister`) finds no such method. Only this mod of the pack uses
  it; a bridge needs a Kotlin-typed delegate class (`ReadOnlyProperty`, `Function0`) over a NeoForge holder. Not done.

Translated mods needing 1.20.1 APIs of native non-library mods (the native build changed them; a side-by-side copy only exists for library
table entries): KubeJS addons (KubeJSPlugin), AE2 addons (AENetworkBlockEntity, ICellGuiHandler: appmek, ae2additions, ae2things), Create
(SimplePacketBase), CC: Tweaked (TurtleUpgradeSerialiser), Botany Pots, ProductiveLib, Nitrogen (INBTSynchable, for aether_l1201), Iron's
Spellbooks, Apotheosis (LootCategory), Registrate (EnchantmentBuilder), Farmer's Delight (ForgeTags; the 1.20.1 `KnifeItem(Tier, float, float,
Properties)` and `MushroomColonyBlock`/`WildCropBlock` constructors: 71 Delightful knives, 2 Nether's Delight blocks and 1 Delightful crop become plain
stand-ins), Chipped (`ModRecipeTypes` fields: 14 Sophisticated Storage/Backpacks items become stand-ins), Moonlight (`ConfigBuilder.setSynced`, for
amendments_l1201), Balm (SyncConfigMessage). This is a mixed-set problem, not a missing bridge: a native content mod (AE2, Create, KubeJS...) next to translated
addons written against its 1.20.1 API. A side-by-side copy fits code libraries only: a copy of a content mod would hand the addons blocks and
block entities of its relocated classes while the world holds the native ones. Options: run the addon's own native build where one exists,
or run the whole group (mod + addons) translated. Both are pack-composition choices for the player. A layer-side follow-up would be one report line
per such pair ("<addon> needs the 1.20.1 API of <mod>; install <addon>'s 1.21.1 build or the 1.20.1 <mod>").

### The 33 failing seeds of pass 26 (all open; the runner leaves each out after its first failing start)

Start 1 fails 35 seeds every pass, not a baseline: they are open failures (two side-by-side units fold into their base ids, giving 33).
First error per mod, grouped:

| Cause | Mods (first error) |
|---|---|
| Translated addon needs the 1.20.1 API of a native content mod (mixed set, see above) | AE2 addons: Advanced AE, AppliedFlux, Extended AE, Applied Botanics, AE2 Things, AE Additions (+ Kotlin for Forge `registerObject`), Applied Mekanistics; Create: Steam 'n' Rails (`SimplePacketBase`); Advanced Peripherals (CC `TurtleUpgradeSerialiser`); All the Wizard Gear (Iron's Spellbooks `SimpleAttributeSpellBook`); Eidolon (Apotheosis `LootCategory`); Ender IO (Registrate `EnchantmentBuilder$EnchantmentFactory`); Dyenamics and Friends (Botany Pots `BlockBotanyPot`); Twilight Delight (Farmer's Delight `ForgeTags`); Lost Aether Content (Aether `AetherMoaTypes`) |
| Translated mod needs the 1.20.1 API of a native library (Balm, LibX, L2, Polymorph) | Cooking for Blockheads (`ForgeBalmProviders`), Farming for Blockheads (`BalmItems.registerCreativeModeTab`), Crafting Tweaks and Waystones (`SyncConfigMessage.register`), Mythic Botany (LibX `RegistrationBuilder.disableRegistryTracking`), Refined Polymorph (`PolymorphApi.common`); L2 Serial (`FriendlyByteBuf.writeNbt` from the native L2 build) |
| Native mod's integration meets a translated mod | CC: Tweaked (More Red), Trash Cans (Mekanism `Capabilities.CHEMICAL`), Ad Astra Giselle addon (Mekanism), CraftTweaker (Mekanism `ModuleData`) |
| Client classes on the dedicated server (native) | Dark Mode Everywhere, Euphoria Patcher, GregTech CEu (common-super-class lookup loads `ClientLevel`), Cyclops Core (`ParticleEngine$SpriteParticleRegistration`, which knocks out EvilCraft and the Integrated Dynamics family) |
| Translated-code faults, layer side, to investigate | Create 1.20.1 copy: VerifyError in a Steam 'n' Rails mixin handler merged into `Train` (`Bad local variable type`); Caupona: `minecraft:caupona:trees_walnut` (a namespaced name used where 1.21.1 expects a bare path, likely a `TreeGrower` name); Maiden's Merrymaking: "Cannot register DeferredRegister to more than one event bus"; Structurize (and MineColonies, Multi-Piston): "old mod on much newer vanilla, missing newest data versions" (`DataVersion` enum check); JER: "Missing registry minecraft:enchantment" at construction (enchantments are a datapack registry in 1.21.1) |
| Other | SFM (native) `childConfig` reflection into the config library; Patchouli native rejects RebornStorage's 1.20.1 book (`use_resource_pack=false`); Twilight Forest (native) `GrassColorModifier.create` enum extension; Amendments copy (Moonlight `ConfigBuilder.setSynced`); Aether copy (`INBTSynchable`); MythicBotany |

### Status after 2026-12-14 (commits 199b0102a, merges a85987eb8 and 28d32e57c of local master)

- Of the 33: the four Balm dependents and the four Integrated mods load on the server now (R48, R49); Twilight Delight gets past L2 Serial (R47).
- Still open, and why:
  - EvilCraft: register event order (see the reverted attempt above).
  - Structurize/MineColonies/Multi-Piston: Structurize's own guard compares the data fixer's newest schema with its enum of known data versions. Answering
    with 1.20.1's schema would upgrade blueprints only to 1.20.1 data (no item components); dropping the guard patches the mod's behaviour.
  - MythicBotany: LibX 1.20 to 1.21 annotation-processor and network API, plus Botania classes.
  - Refined Polymorph: needs Refined Storage 1.20.1 (mixed set).
  - The other rows of the table: mixed sets or other-side classes, unchanged.
- `docs/data/mods.json` NOT updated: `tools/compat/from_client.py` cannot rate 1.20.1 runs yet. The 1.20.1 report has no "Legacy content" table and the 1.20.1
  path prints no block/item self tests, so every mod (the failing ones included) came out "loads". Teaching it the 1.20.1 report (or rating from the
  corpus runner's results.json) is a tooling task of its own.

### Status after the second round (2026-12-14, commits 93cf9b441..3c2225cb6)

Whole-pack server run (`--pack`, 7 starts): 173 native, **145 load** (was 137), **21 fail** (was 30), Dark Mode Everywhere now classed client-only.
Newly loading: EvilCraft, Integrated Dynamics/Tunnels/Terminals/Crafting, Cooking for Blockheads, Farming for Blockheads, Crafting Tweaks, Waystones.

- **R50 Forge's mob effect register order** (RegisterOrder1201): translated handlers get the mob effect RegisterEvent after every handler had the block
  event. Only mob effects move (fluids must stay before blocks: translated fluid blocks take the fluid at construction). An early version reordered
  per listener and right after its own block event; Cyclops Core's config handler then saw mob effects before its ModBase queued them.
- **R51 translated mod ids known before construction** (Forge1201Runtime.modIds reads the loader flag on first use): mods construct in parallel and a
  ConfigHandler registered before this mod's init took the unguarded path (the EvilCraft failure only showed when run alone: a timing race).
- **R52 item fluid handlers in common setup**: FluidUtil.getFluidHandler(stack) asks the item's initCapabilities provider first; a legacy subclass of
  the fluid stack templates answers FLUID_HANDLER_ITEM with itself through super.getCapability (Forge's templates were their own providers).
- **R53 enchanted stacks before a world**: a mod's data-driven enchantment has no holder before a world loads; it is left off such stacks (creative
  tab entries built in setup) instead of throwing and stopping the mod's setup (EvilCraft's structure type was never registered: data pack load failed).
- **R54 newest-schema probe** (`DataFixer.getSchema` beyond the running version answers 1.20.1's schema). Structurize passes its production guard; the
  corpus runner is a development environment where Structurize has a second, dev-only check (`FMLEnvironment.production` false), so Structurize,
  MineColonies and Multi-Piston could not be confirmed here.
- **R55 Balm client models and image buttons** (BalmClientCompat): links offline; client only, untested in a client.
- `tools/compat/from_client.py` rates 1.20.1 runs; `docs/data/mods.json` now has the whole-pack server run (151 new 1.20.1 entries: content
  registered = partial, no self test).

Still failing, with the reason:
- Create 1.20.1 (and Colorwheel): VerifyError in Steam 'n' Rails' mixin handler into Create's Train (local capture). Mixin handling was left alone on
  purpose (coordinator rule); needs whoever owns mixin repair.
- **Hyperbox regression** (loaded in the 2026-12-13 run): its nested Infiniverse 1.20.1 is dropped because native Ars Nouveau nests Infiniverse 2.x
  (drop rule of 8a2a5d103), whose API lacks `UnregisterDimensionEvent`. A "keep the nested copy when the native build lacks what the mod uses" check was
  tried and reverted: it misjudged table-bridged libraries (GeckoLib) and JarJar would still pick the 2.x copy. Real fix: side-by-side for nested
  libraries (SideBySidePlanner only plans top-level jars).
- AE2 addons (AE2 Things, Applied Mekanistics, Applied Botanics, AppliedFlux, ExtendedAE, AE Additions), Advanced Peripherals, Steam 'n' Rails, All The
  Wizard Gear, Dyenamics and Friends, Eidolon: native-library API gaps (mixed sets), unchanged.
- Twilight Delight: now past L2; needs the Farmer's Delight 1.20.1 bridge (`ForgeTags`), queued.
- MythicBotany (LibX 1.21 rework), Refined Polymorph (Refined Storage 1.20.1 API), Lost Aether Content (a field of the Aether 1.20.1 classes), Runelic.

## 6. Next (queued 2026-12-13)

ATM 8 (Minecraft 1.19.2) deep dive after this one. The jars are already copied to `_compat_jars/atm8-1.19.2/` (379). The README lists 1.19.2 as "Planned"
(plan: `docs/wiki/Legacy-1.16-1.19-Plan.md`), so the 1.19.2 pipeline comes first, built as renames and diffs over the 1.20.1 pipeline.

## 7. Recipes (2026-12-15)

Source: run 89 of the pack (headless, original jars), `logs/kubejs/server.log`. Only the "Error parsing recipe" lines are real failures; KubeJS's own
"Failed to parse recipe ... Falling back to vanilla" pre-parse warnings (35,929) and "Duplicate original recipe for id legacyconnector:unknown" (44,377)
are noise (see Open below). Nothing here was tested in a game client; the counts after the fixes are expected from the unit tests and the cause of each
group, not from a new run.

**Serializer super calls (brief item 3).** Run 41 had 417 StackOverflowErrors (corail_woodcutter 407, dankstorage 6, laserio 4): a mod serializer's
`super.fromJson` resolved to its own override. Already fixed for shaped, shapeless and single-item recipes before run 89 (none there). Now covered for every
vanilla serializer a mod extends: `@special` rows for cooking, crafting-special and both smithing serializers (fromJson, fromNetwork, toNetwork) parse with
the codec of the nearest game superclass (`RecipeSerializerCompat`), the Forge three-argument `fromJson` default goes to the two-argument one, and
`RecipeCompat` refuses a re-entry with the same serializer and data (a readable JsonParseException instead of a StackOverflowError).

**Recipe data (brief item 4).** 1,321 "Error parsing recipe" lines in run 89, by cause:

| Cause | Lines | Fix |
|---|---:|---|
| static `ShapedRecipe.itemStackFromJson` called through a mod subclass (StrictShapedRecipe 763, ShapedEnergyTransferRecipe 336, enderchests/endertanks 4) | 1,103 | Forge rewrite rules walk the ancestors of static calls too |
| reflective lookup of the `ShapedRecipe` statics (keyFromJson, patternFromJson, shrink, ...) (travelersbackpack) | 44 | `ReflectiveAdapters1201` stand-ins |
| `Ingredient.values[0]` of a custom ingredient (`forge:nbt`, alchemistry with productivebees inputs) | 55 | `$get$values` row: one ItemValue per matching stack |
| Forge `FluidStack.CODEC` (`FluidName`/`Amount`/`Tag`) (advanced_ae 21, theurgy 2) | 23 | `LegacyFluidStackCodec`, reads both forms |
| `RandomSpreadStructurePlacement.CODEC` read as `Codec`; 1.21.1 has a `MapCodec`, so the JVM binds the parent's dispatch codec (createoreexcavation) | 13 | GETSTATIC of a `Codec` field that is a `MapCodec` now reads the map codec and calls `.codec()` |
| **expected fixed** | **1,238** | |

Left (83), each with its cause:
- data names content that does not exist in the pack: thermal 23 (allthecompressed `*_block_Nx`, tconstruct items), supplementaries 9, FD/twilightdelight 7,
  cataclysm 1, thermal tree_extractor 3 (BOP block), tconstruct 6 (fluid `allthemodium:molten_*`), stored_enchantments 4 (enchantment, item-5 lane);
- forbidden_arcanus 11 (`fabric_value`/`forge_value` files lack the `type` key its own writer emits: fails on 1.20.1 too);
- apotheosis salvaging 11: custom ingredient `apotheosis:affix_item`; the legacy parse error is swallowed in `MiscCompat.legacyTypedIngredient`
  (probably a rarity registry load order), not fixed;
- one-offs: immersiveengineering cloche 2 (null), gateways 1, modularrouters 1, mob_grinding_utils 1, pneumaticcraft 1 (empty key), 2 other single lines.

Loot (for the record, not changed here): no `set_nbt` errors left. Left: `minecraft:alternative(s)` conditions in nethersdelight GLMs (renamed `any_of`
in 1.20), `mmlib:add_loot_table` 2, paraglider GLM with only `forge:false` conditions 1, apotheosis entry types 3, minecolonies 18 (own parser),
mythicbotany "Can't access registry enchantment" 1, missing enchantments.

Open: `RecipeCompat.idForSerializer` gives `legacyconnector:unknown` when KubeJS parses outside the recipe manager (44,377 duplicate warnings, harmless
but noisy); surface the swallowed legacy exception in `MiscCompat.legacyTypedIngredient`.

## 8. 2026-12-15: dungeon mobs, coremod anchors, worldgen codecs, enum wrappers, registry context

Evidence: the run-89 client log (whole ATM9 pack, translated 1.20.1 jars) and the run-41 / r7 logs of 2026-12-14. Nothing below was tested in a game
client or server; unit tests and offline checks only.

- **Dungeon mobs** (EvilCraft's dungeon feature): `DungeonHooks.getRandomDungeonMob` already reached NeoForge's `MonsterRoomHooks` through the
  forge-call-rewrites row, which throws while the `neoforge:monster_room_mobs` list is empty. `DungeonMobs1201.randomMob` falls back to Forge
  1.20.1's list (skeleton 100, zombie 200, spider 100, plus `addDungeonMob` weights); a mod generator never throws from it.
- **Coremod patch with a lost anchor** (`entityalpha.js`, NPE in `insertBefore`): 1.21.1's `EntityModel.renderToBuffer` takes one int colour
  where 1.20.1 took four floats, so the patch's anchor search finds nothing. The JS guard now skips such a patch (the real method untouched) with one
  warning. Loss: the patch's effect (entity transparency) is not applied; a stack-shape adapter for the changed colour arguments would be needed.
- **Codec fields that became MapCodec**: `getstatic X.CODEC:Codec` silently resolves to the superclass's dispatch codec when 1.21.1 made `X.CODEC`
  a `MapCodec` (UniformInt -> IntProvider.CODEC, WeightedStateProvider -> BlockStateProvider.CODEC, HeightRangePlacement, RandomSpreadStructurePlacement).
  The migration now reads the MapCodec and calls `codec()`. In run 89 this left out Aether's `quicksoil_shelf` (then four Aether biomes and the Aether
  dimension) and Twilight Forest's lantern/firefly trees; 7 reads in 4 jars of the cache.
- **Enum `create` through a mod's own wrapper** (Twilight Forest's grass colour modifiers): constants named only at the wrapper's callers are declared
  now (`EnumExtensions1201` wrapper pass, `EnumBind.declared` namespaced lookup). In run 89 the undeclared modifiers failed five Twilight Forest biomes,
  then its noise settings and dimension.
- **Mod enchantment "no registry yet" inside a world** (a client recipe-sync handler, Tombstone's soulbound in run 41): a world-less registry access
  (built-in registries only) remembered on the render thread outranked the client's registries. It is no longer remembered.
- **Already gone in run 89** (no change): Chipped `ModRecipeTypes` fields (run 41 had the native 1.21.1 Chipped next to translated Sophisticated
  Storage/Backpacks, a mixed set; run 89 runs Chipped translated and the fields link), `thermal:frost_melon_stem` unbound, `ars_elemental:natural_flashing_tree`,
  `Missing registry: minecraft:enchantment` (Tinkers' ModifierManager).

Still open, seen in run 89 (other lanes or later):
- KubeJS "result can't be empty" for 1.20.1 recipe JSON (`{"item": ...}` results; KubeJS then falls back to vanilla): the recipe JSON lane.
- Twilight Forest `biome_layer_stack` entries and the remaining TF/Aether entries if the two fixes above do not cover all of them: needs a pack run.
- `Caps1201$1 cannot be cast to LivingEntity` (2,691 times; Shrink's size event through `Caps1201.attach` while an entity constructs).
- Shrink event and Tombstone `TamableType.init` errors on world load; `moonlight:map_markers` registry not found.

## 9. 2026-12-16: survey runs 28-33, one batch per launch

Evidence: full survey runs of the updated ATM9 test pack (395 translated 1.20.1 jars, performance mods on, 12 blocks + 12 items per mod, armor stands),
each log triaged offline and every fix found in it batched into one commit before the next launch. Nothing below was tested by playing in a game
client; the runs are scripted shot surveys, and the fixes have unit tests.

| run | ERROR groups | shots | end |
|---|---|---|---|
| 28 | 763 | | |
| 29 | 168 | 198 | crash: Tinkers' enchantment level StackOverflowError |
| 30 | 158 | 282 | crash: stand-in banner block entity state check |
| 31 | 141 | 441 | crash: GregTech tool `IGTTool.getAllEnchantments` NoSuchMethodError |
| 32 | 141 | 447 | crash: Botania armor model `renderToBuffer` StackOverflowError |
| 33 | 139 | 534 | completed (status 0), no crash |

Fixed (commits e50b6b1ea..3f055dbea; generic rules, no mod ids):
- **Enchantments**: stored levels read straight from the stack's component (the 1.20.1 hook path looped); enchantment tags hand out holders whose
  value is the legacy enchantment; enchantment instances made before a world exists resolve lazily; `minecraft:sweeping` names `sweeping_edge`;
  `getAllEnchantments` / `getEnchantmentLevel` called through a mod interface that extends Forge's item extension reach the mod's own method
  (NeoForge's `IItemExtension` has neither).
- **Bridges**: a bridge generated in a mixin class calls the mixin's own old method (`INVOKESPECIAL`). A mod subclass of the game class whose super call
  became the 1.21.1 form looped back into its own override before. A mod class's bridge stays virtual.
- **Data generation pass**: a method that builds and returns the jar's own run-time object (an advancement builder's `build()`) is kept; it had become
  `return null`, which left a mod's advancement triggers unregistered (9 advancements failed to parse, gone in run 31).
- **Block entities**: a translated mod's block entity built with another block's state skips 1.21.1's `validateBlockState` (1.20.1 never checked).
- **Jade**: a tool handler with no tools in this game answers nothing instead of failing the plugin's class init.
- **Data-driven registries**: entries a mod registers through a DeferredRegister for a data-pack registry become generated data files.
- **Mixins**: a single-`@At` injector (`@ModifyArg`, `@Redirect`, `@ModifyVariable`) gets the ordinal pin and repair the array form had.
- **Functions**: an item argument's NBT (`give @p id{...}`) becomes item components.
- **Networking**: Forge's login payload event classes exist (never posted), so subscribers of them link.
- Earlier in the stretch: bundled library classes, geometry locations, wrapped vertex pipelines, data fixer type, script class names, loot registry
  access, HUD overlays, recipe result keys, zero-use tiers, strict ingredients, JEI callbacks, tab maps, brewing, a damageable stack's tag.

Link audit (`tools/dev/LinkAudit.java`; cache of run 32, translated at faf89062b; platform list with the pack's native Scala runtime first, since the
pack's two Scala mods otherwise show 1008 false `scala/*` rows):

| check | base (run-89 cache, edc4954fd) | now |
|---|---|---|
| A abstract methods | 1221 | 827 |
| B missing members | 2497 | 2457 |
| C lambda interfaces | 51 | 21 |
| D mixin-package references | 15 | 25 |
| E missing classes (informational) | 702 | 738 |
| F class shape | 8 | 0 |

The mod sets differ (407 jars then, 395 now; the pack was updated), so the counts compare sets, not only fixes. D's 10 new rows are mods' own code
casting to their own (or a dependency's) mixin accessor interfaces (a dispenser minecart, two stove block entities); none failed in runs 31-32, but
the survey probably does not reach those code paths. Most of B is still data generation code that never runs in game.

Still open (seen in runs 31-32):
- `moonlight:map_markers` data-pack registry missing when a command registers. The listener class is registered on the mod bus the same way as
  `moonlight:soft_fluids`, which works; no contained failure is logged. The layer now logs every data-pack registry a legacy mod adds
  (`LegacyConnector/Registries`); the next run shows whether the listener ran.
- Apotheosis-style socketing recipe `assemble` IndexOutOfBounds in JEI; late enchantment info warnings (cosmetic).
- A recycling recipe generator's duplicate key (the cached recipe list merges recipe-manager recipes with generated ones by id; check whether the
  layer hands generated recipes out twice); a fuel query with no world (returns empty, same on 1.20.1 when no world is loaded).
- A Jade 11 callback class (`JadeBeforeRenderCallback$ColorSetting`) and the wider Jade 11 -> 15 gap; a sprite loader mixin needing a cross-class
  retarget; item display context names built in a helper (enum extender).
- Judged not layer gaps: survey `/setblock` / `/fill` before a block entity exists, a native shader mod targeting a newer signature of another mod,
  multipart blockstates naming a property the block does not have (in every run).

