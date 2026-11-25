package com.igneko.aidirector.world.structure;

import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Los infectados del metro: más duros cuanto más se baja en la línea. Highfire (0) tiene a los soldados
 * que no lograron salir, con hierro; Prometeus (1), la seguridad de la estación, con diamante; Olympia (2),
 * la escolta de la cámara, con netherita. Se colocan al generar la estación y, además, los zombis que
 * aparecen solos en la oscuridad del metro salen equipados igual (casi siempre).
 */
public final class MetroInfested {

    /** Marca en los datos persistentes del infectado: nivel de la estación. */
    public static final String TAG = "aidirector_metro";
    static final ResourceKey<Structure> METRO = ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(TheAIDirector.MOD_ID, "metro"));

    private static final double[] HEALTH = {40, 55, 75}, DAMAGE = {4, 5, 6}, KNOCKBACK = {0.25, 0.4, 0.6}, SPEED = {1.0, 1.05, 1.1};
    /** Probabilidad de que un zombi que aparece solo en el metro salga equipado. */
    private static final float NATURAL_CHANCE = 0.5f;

    /** Prepara a un infectado del metro del nivel indicado (0 Highfire … 2 Olympia). */
    public static void equip(Mob mob, int tier, RandomSource r) {
        int t = Mth.clamp(tier, 0, 2);
        Item head, chest, legs, feet, weapon;
        switch (t) {
            case 0 -> {
                head = Items.IRON_HELMET;
                chest = r.nextFloat() < 0.3f ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE;
                legs = Items.IRON_LEGGINGS;
                feet = r.nextBoolean() ? Items.IRON_BOOTS : Items.CHAINMAIL_BOOTS;
                float w = r.nextFloat();
                weapon = w < 0.5f ? Items.IRON_SWORD : w < 0.8f ? Items.IRON_AXE : null;
            }
            case 1 -> {
                head = Items.DIAMOND_HELMET;
                chest = Items.DIAMOND_CHESTPLATE;
                legs = r.nextBoolean() ? Items.DIAMOND_LEGGINGS : Items.IRON_LEGGINGS;
                feet = r.nextBoolean() ? Items.DIAMOND_BOOTS : Items.IRON_BOOTS;
                float w = r.nextFloat();
                weapon = w < 0.5f ? Items.DIAMOND_SWORD : w < 0.8f ? Items.IRON_SWORD : null;
            }
            default -> {
                head = Items.NETHERITE_HELMET;
                chest = Items.NETHERITE_CHESTPLATE;
                legs = r.nextFloat() < 0.7f ? Items.NETHERITE_LEGGINGS : Items.DIAMOND_LEGGINGS;
                feet = r.nextFloat() < 0.7f ? Items.NETHERITE_BOOTS : Items.DIAMOND_BOOTS;
                float w = r.nextFloat();
                weapon = w < 0.5f ? Items.DIAMOND_SWORD : w < 0.75f ? Items.NETHERITE_SWORD : Items.NETHERITE_AXE;
            }
        }
        put(mob, EquipmentSlot.HEAD, new ItemStack(head));
        ItemStack body = new ItemStack(chest);
        if (t == 2 && r.nextBoolean()) body.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 2);
        put(mob, EquipmentSlot.CHEST, body);
        put(mob, EquipmentSlot.LEGS, new ItemStack(legs));
        put(mob, EquipmentSlot.FEET, new ItemStack(feet));
        put(mob, EquipmentSlot.MAINHAND, weapon == null ? ItemStack.EMPTY : new ItemStack(weapon));

        base(mob.getAttribute(Attributes.MAX_HEALTH), HEALTH[t]);
        base(mob.getAttribute(Attributes.ATTACK_DAMAGE), DAMAGE[t]);
        base(mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KNOCKBACK[t]);
        base(mob.getAttribute(Attributes.FOLLOW_RANGE), 48);
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() * SPEED[t]);
        mob.setHealth(mob.getMaxHealth());
        if (mob instanceof Zombie z) {
            z.setBaby(false);
            z.setCanPickUpLoot(false);
        }
        mob.setPersistenceRequired();
        mob.getPersistentData().putInt(TAG, t);
    }

    private static void put(Mob mob, EquipmentSlot slot, ItemStack stack) {
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, 0f);
    }

    private static void base(AttributeInstance attr, double value) {
        if (attr != null) attr.setBaseValue(value);
    }

    /** Estación del metro (0..2) en esa posición, bajo tierra, o −1 si no está dentro de ninguna. */
    /** ¿Está {@code pos} en la estación Olympia (la de la cámara sellada)? Sirve para metros generados antes de la última resistencia. */
    public static boolean isOlympia(ServerLevel level, BlockPos pos) {
        return stationAt(level, pos) == MetroBuilder.Station.OLYMPIA.ordinal();
    }

    public static int stationAt(ServerLevel level, BlockPos pos) {
        if (pos.getY() > level.getSeaLevel() - 8 || level.canSeeSky(pos)) return -1;
        Structure metro = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(METRO);
        if (metro == null) return -1;
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, metro);
        if (!start.isValid() || start.getPieces().isEmpty()) return -1;
        return start.getPieces().get(0) instanceof MetroPiece p ? p.station() : 0;
    }

    /**
     * Los zombis que aparecen solos dentro del metro salen como infectados de su estación. Va en la
     * prioridad más baja para respetar antes las cancelaciones de refugios y de la fase de calma.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL || event.isSpawnCancelled()) return;
        if (!(event.getEntity() instanceof Zombie zombie) || zombie instanceof Drowned) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        int station = stationAt(level, BlockPos.containing(event.getX(), event.getY(), event.getZ()));
        if (station < 0 || level.random.nextFloat() >= NATURAL_CHANCE) return;
        // Se completa aquí la preparación normal (sin crías ni jinetes de gallina) y se cancela la de Forge.
        zombie.finalizeSpawn(event.getLevel(), event.getDifficulty(), event.getSpawnType(), new Zombie.ZombieGroupData(false, false),
                event.getSpawnTag());
        equip(zombie, station, level.random);
        event.setCanceled(true);
    }
}
