package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A spawn egg: its damage is the legacy entity id of a mob registered with an egg ({@code EntityList.entityEggs}). */
public class ItemMonsterPlacer extends Item {
    public ItemMonsterPlacer(org.kylepitcock.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public ItemMonsterPlacer() {
        super();
        setHasSubtypes(true);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabMisc);
    }

    /** 1.7.10's vanilla egg ids ({@code EntityList.entityEggs} held them; here the vanilla eggs are modern items). */
    private static final int[] MCC_VANILLA_EGGS = {50, 51, 52, 54, 55, 56, 57, 58, 59, 60, 61, 62, 65, 66, 90, 91, 92, 93, 94, 95, 96, 98, 100, 120};

    /**
     * 1.7.10's listing, one egg per id of {@code EntityList.entityEggs}: the vanilla mobs' and the eggs mods put in the table. The vanilla
     * item lists only ids that become a modern egg (a mod's egg is its own modern item).
     */
    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        var ids = new java.util.LinkedHashSet<Integer>();
        for (int id : MCC_VANILLA_EGGS) ids.add(id);
        if (!mcc$vanillaShell()) ids.addAll(EntityList.entityEggs.keySet());
        for (int id : ids) {
            ItemStack stack = new ItemStack(item, 1, id);
            if (mcc$vanillaShell()) {
                var modern = stack.mcc$modern();
                if (modern.isEmpty() || !(modern.getItem() instanceof net.minecraft.world.item.SpawnEggItem)) continue;
            }
            list.add(stack);
        }
    }

    /**
     * 1.7.10: "Spawn" and the entity's name, or "Spawn" alone for an id with no entity (mods test for that name: Solaris's
     * Soul Cairn refunds the shot). Ids with an egg keep the modern egg's name.
     */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (mcc$vanilla == null || stack == null || org.kylepitcock.legacyconnector.v1_7_10.bridge.SpawnEggIds.eggOf(stack.getItemDamage()) != null) {
            return super.getItemStackDisplayName(stack);
        }
        String name = EntityList.getStringFromID(stack.getItemDamage());
        String out = "Spawn";
        if (name != null) out += " " + legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("entity." + name + ".name");
        return out;
    }

    private static final legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap EGG_ICONS =
            new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");

    /** 1.7.10's egg is drawn in two passes (shell, then spots), each tinted by {@code getColorFromItemStack}: a mod's egg item subclass inherits that. */
    @Override
    public boolean requiresMultipleRenderPasses() {
        return mcc$vanilla == null;
    }

    /**
     * 1.7.10's egg icons do not depend on the damage: the shell, and the spots on later passes. Mods with an egg item of their own borrow
     * them from the vanilla egg ({@code Items.spawn_egg.getIconFromDamageForRenderPass(theirId, pass)}, LOTR) and tint them; the vanilla
     * egg looked the id up as a vanilla mob and drew the placeholder (a barrier) for every id no vanilla mob has.
     */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            if (pass > 0) return EGG_ICONS.registerIcon("minecraft:spawn_egg_overlay");
            if (mcc$vanilla != null) return EGG_ICONS.registerIcon("minecraft:spawn_egg");
        }
        return super.getIconFromDamageForRenderPass(damage, pass);
    }

    /** Spawns the egg mob {@code id} at the position (random yaw, egg spawn data, living sound); null for ids without an egg. */
    public static Entity spawnCreature(World world, int id, double x, double y, double z) {
        if (world == null || !EntityList.entityEggs.containsKey(id)) return null;
        Entity entity = EntityList.createEntityByID(id, world);
        if (entity instanceof EntityLiving living) {
            float yaw = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F);
            entity.setLocationAndAngles(x, y, z, yaw, 0.0F);
            legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.mcc$set$rotationYawHead(living, yaw);
            living.onSpawnWithEgg(null);
            world.spawnEntityInWorld(entity);
            living.playLivingSound();
        }
        return entity;
    }

    /** Spawns the egg's mob against the clicked face (half a block up on fences). */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (world.isRemote) return true;
        legacyconnector.v1_7_10.net.minecraft.block.Block block = world.getBlock(x, y, z);
        int[][] offsets = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        if (side >= 0 && side < 6) {
            x += offsets[side][0];
            y += offsets[side][1];
            z += offsets[side][2];
        }
        double offset = side == 1 && block.getRenderType() == 11 ? 0.5D : 0.0D;
        Entity entity = spawnCreature(world, stack.getItemDamage(), x + 0.5D, y + offset, z + 0.5D);
        if (entity != null) {
            if (entity instanceof EntityLiving living && stack.hasDisplayName()) living.setCustomNameTag(stack.getDisplayName());
            if (!legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
                stack.mcc$setCount(stack.mcc$count() - 1);
            }
        }
        return true;
    }
}
