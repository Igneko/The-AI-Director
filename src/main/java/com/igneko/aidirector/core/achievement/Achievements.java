package com.igneko.aidirector.core.achievement;

import com.igneko.aidirector.api.event.ShoveEvent;
import com.igneko.aidirector.core.survivor.PinService;
import com.igneko.aidirector.core.survivor.PinType;
import com.igneko.aidirector.core.survivor.SurvivorCapability;
import com.igneko.aidirector.core.survivor.SurvivorHealthData;
import com.igneko.aidirector.core.survivor.SurvivorService;
import com.igneko.aidirector.entity.infected.BehemothEntity;
import com.igneko.aidirector.entity.infected.BloaterEntity;
import com.igneko.aidirector.entity.infected.CorroderEntity;
import com.igneko.aidirector.entity.infected.LeechEntity;
import com.igneko.aidirector.entity.infected.LurkerEntity;
import com.igneko.aidirector.entity.infected.RammerEntity;
import com.igneko.aidirector.entity.infected.StranglerEntity;
import com.igneko.aidirector.entity.infected.WailerEntity;
import com.igneko.aidirector.entity.projectile.AcidPuddleEntity;
import com.igneko.aidirector.entity.projectile.FirePatchEntity;
import com.igneko.aidirector.entity.projectile.PipeBombEntity;
import com.igneko.aidirector.item.MeleeWeaponItem;
import com.igneko.aidirector.world.structure.MetroInfested;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Logros del mod (avances de Minecraft en {@code data/aidirector/advancements}). Cada logro se
 * cumple con el criterio {@code aidirector:achievement} y un identificador; esta clase decide cuándo.
 *
 * <p>Muchos están inspirados en los retos del género: los que allí se hacen como infectado aquí se
 * "sufren" como superviviente cuando los especiales del Director se combinan contra ti. Los
 * contadores (bajas, reanimaciones...) se guardan en los datos persistentes del jugador, que
 * sobreviven a la muerte.
 */
public final class Achievements {

    private static final String PERSISTED = "PlayerPersisted";
    private static final String KEY = "aidirector_achievements";
    /** Marca de un Lamento que ya ha herido a alguien. */
    public static final String DREW_BLOOD = "aidirector_drew_blood";
    /** Marca de un Corrosivo que ya ha escupido. */
    public static final String SPAT = "aidirector_spat";
    private static final String BURNER = "aidirector_burner";
    private static final String PATCH = "aidirector_patch";

    private static final List<Class<? extends Mob>> SPECIALS = List.of(LurkerEntity.class, StranglerEntity.class,
            BloaterEntity.class, CorroderEntity.class, LeechEntity.class, RammerEntity.class, WailerEntity.class, BehemothEntity.class);
    private static final List<String> LANGUAGES = List.of("ru", "en", "de", "es");

    private record PinTrack(PinType type, long since, Vec3 from) {}

    private static final Map<UUID, PinTrack> PINS = new HashMap<>();
    private static final Map<UUID, Long> FLUNG = new HashMap<>();
    private static final Map<UUID, Integer> PATCH_KILLS = new HashMap<>();
    private static final Map<UUID, Integer> BOMB_KILLS = new HashMap<>();
    private static final Map<UUID, Deque<Long>> GUN_KILLS = new HashMap<>();

    public Achievements() {}

    // ------------------------------------------------------------------ base

    public static void grant(ServerPlayer player, String id) {
        AchievementTrigger.INSTANCE.trigger(player, id);
    }

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(PERSISTED)) root.put(PERSISTED, new CompoundTag());
        CompoundTag persisted = root.getCompound(PERSISTED);
        if (!persisted.contains(KEY)) persisted.put(KEY, new CompoundTag());
        return persisted.getCompound(KEY);
    }

    /** Suma {@code amount} al contador y concede los logros cuyas metas se alcanzan. */
    static int count(ServerPlayer player, String counter, int amount, Object... goals) {
        CompoundTag tag = data(player);
        int value = tag.getInt(counter) + amount;
        tag.putInt(counter, value);
        for (int i = 0; i + 1 < goals.length; i += 2) {
            if (value >= (Integer) goals[i]) grant(player, (String) goals[i + 1]);
        }
        return value;
    }

    /** Marca un elemento de un conjunto (bits) y concede {@code id} al completar {@code size} elementos. */
    private static void mark(ServerPlayer player, String set, int bit, int size, String id) {
        CompoundTag tag = data(player);
        int mask = tag.getInt(set) | 1 << bit;
        tag.putInt(set, mask);
        if (Integer.bitCount(mask) >= size) grant(player, id);
    }

    private static void markString(ServerPlayer player, String set, String value, int size, String id) {
        CompoundTag tag = data(player);
        CompoundTag seen = tag.getCompound(set);
        seen.putBoolean(value, true);
        tag.put(set, seen);
        if (seen.size() >= size) grant(player, id);
    }

    // ------------------------------------------------------------------ bajas

    /** Prioridad máxima: el Estrangulador todavía sujeta a su víctima cuando muere. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !(victim instanceof Enemy)) return;
        DamageSource source = event.getSource();

        if (victim instanceof BehemothEntity) {
            for (ServerPlayer p : level.players()) {
                if (SurvivorService.isManaged(p) && p.isAlive() && p.distanceToSqr(victim) < 48 * 48) grant(p, "behemoth_down");
            }
        }
        countFireAndBombs(level, victim, source);

        if (!(source.getEntity() instanceof ServerPlayer killer)) return;
        Item held = killer.getMainHandItem().getItem();
        boolean melee = held instanceof MeleeWeaponItem && source.getDirectEntity() == killer;
        ResourceLocation heldId = ForgeRegistries.ITEMS.getKey(held);
        boolean gun = heldId != null && "tacz".equals(heldId.getNamespace()) && source.getDirectEntity() != killer;

        count(killer, "kills", 1, 1, "first_kill", 1000, "kills_1000", 10000, "kills_10000");
        if (melee) {
            count(killer, "melee_kills", 1, 200, "melee_200");
            if (heldId != null) markString(killer, "melee_types", heldId.getPath(), MeleeWeapons.count(), "melee_all");
        }
        if (gun) {
            Deque<Long> times = GUN_KILLS.computeIfAbsent(killer.getUUID(), id -> new ArrayDeque<>());
            long now = level.getGameTime();
            times.addLast(now);
            while (!times.isEmpty() && now - times.peekFirst() > 15 * 20) times.removeFirst();
            if (times.size() >= 25) grant(killer, "trigger_happy");
        }

        for (int i = 0; i < SPECIALS.size(); i++) {
            if (SPECIALS.get(i).isInstance(victim)) mark(killer, "specials", i, SPECIALS.size(), "collection");
        }
        if (victim instanceof RammerEntity rammer && melee && rammer.getState() == RammerEntity.STATE_CHARGE) grant(killer, "matador");
        if (victim instanceof WailerEntity && melee && !victim.getPersistentData().getBoolean(DREW_BLOOD)) grant(killer, "wailer_melee");
        if (victim instanceof BehemothEntity && melee) grant(killer, "behemoth_melee");
        if (victim instanceof LurkerEntity && !victim.onGround() && !victim.isInWater()) grant(killer, "skeet");
        if (victim instanceof CorroderEntity && !victim.getPersistentData().getBoolean(SPAT)) grant(killer, "no_spit");
        if (victim instanceof BloaterEntity && melee) grant(killer, "bloater_melee");
        if (victim instanceof StranglerEntity strangler && melee) {
            ServerPlayer held2 = PinService.victimOf(strangler);
            if (held2 != null && held2 != killer) grant(killer, "clean_cut");
        }
    }

    private static void countFireAndBombs(ServerLevel level, LivingEntity victim, DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof PipeBombEntity bomb && source.getEntity() instanceof ServerPlayer thrower) {
            int n = BOMB_KILLS.merge(bomb.getUUID(), 1, Integer::sum);
            if (n >= 15) grant(thrower, "fireworks");
            return;
        }
        // Molotov: muertos dentro del charco o, después, ardiendo por él.
        CompoundTag tag = victim.getPersistentData();
        UUID patch = direct instanceof FirePatchEntity p ? p.getUUID() : tag.hasUUID(PATCH) && source.is(DamageTypeTags.IS_FIRE) ? tag.getUUID(PATCH) : null;
        if (patch == null) return;
        ServerPlayer owner = source.getEntity() instanceof ServerPlayer sp ? sp
                : tag.hasUUID(BURNER) ? level.getServer().getPlayerList().getPlayer(tag.getUUID(BURNER)) : null;
        if (owner == null) return;
        if (PATCH_KILLS.merge(patch, 1, Integer::sum) >= 10) grant(owner, "barbecue");
    }

    /** Un charco de molotov alcanza a {@code burned}. */
    public static void onBurned(FirePatchEntity patch, @Nullable Entity owner, LivingEntity burned) {
        if (!(owner instanceof ServerPlayer player) || !(burned instanceof Enemy)) return;
        CompoundTag tag = burned.getPersistentData();
        boolean first = !tag.hasUUID(BURNER);
        tag.putUUID(BURNER, player.getUUID());
        tag.putUUID(PATCH, patch.getUUID());
        if (first) count(player, "burned", 1, 50, "pyromaniac");
    }

    // ------------------------------------------------------------------ especiales contra ti

    /** Ácido del Corrosivo sobre alguien que ya está atrapado por otro especial. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onAttacked(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !event.getSource().is(AcidPuddleEntity.ACID)) return;
        switch (PinService.pinType(victim)) {
            case RIDE -> grant(victim, "acid_ride");
            case DRAG, CHOKE -> grant(victim, "acid_choke");
            case POUNCE -> grant(victim, "acid_pounce");
            case CARRY, POUND -> grant(victim, "acid_pound");
            default -> { }
        }
    }

    /** Llamado por {@link PinService} cuando cambia el agarre de una víctima (NONE al soltarla). */
    public static void onPinChanged(ServerPlayer victim, PinType type) {
        long now = victim.level().getGameTime();
        PinTrack old = type == PinType.NONE ? PINS.remove(victim.getUUID())
                : PINS.put(victim.getUUID(), new PinTrack(type, now, victim.position()));
        if (old == null || old.type() == type) {
            if (old != null) PINS.put(victim.getUUID(), old); // mismo agarre: conserva el inicio
            return;
        }
        long held = now - old.since();
        boolean standing = SurvivorCapability.get(victim).map(SurvivorHealthData::isAlive).orElse(false);
        switch (old.type()) {
            case RIDE -> { if (held >= 12 * 20 && standing) grant(victim, "rodeo"); }
            case POUND -> { if (held >= 15 * 20) grant(victim, "tenderized"); }
            case CARRY -> {
                Vec3 d = victim.position().subtract(old.from());
                if (d.x * d.x + d.z * d.z >= 20 * 20) grant(victim, "express");
            }
            default -> { }
        }
    }

    /** Supervivientes alcanzados por una misma embestida (incluido el que lleva por delante). */
    public static void onChargeHits(Collection<ServerPlayer> hit, @Nullable ServerPlayer flung) {
        if (flung != null) FLUNG.put(flung.getUUID(), flung.level().getGameTime());
        if (hit.size() >= 2) hit.forEach(p -> grant(p, "bowling"));
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Long at = FLUNG.get(p.getUUID());
        if (at != null && p.level().getGameTime() - at < 100 && event.getDistance() >= 10) grant(p, "liftoff");
    }

    // ------------------------------------------------------------------ equipo

    public static void onRevive(ServerPlayer reviver, ServerPlayer target, boolean adrenaline) {
        grant(reviver, "helping_hand");
        if (adrenaline) count(reviver, "adrenaline_revives", 1, 10, "adrenaline_10");
        if (!reviver.serverLevel().getEntitiesOfClass(BehemothEntity.class, reviver.getBoundingBox().inflate(20), LivingEntity::isAlive).isEmpty()) {
            grant(reviver, "cold_blood");
        }
    }

    public static void onDefib(@Nullable ServerPlayer by, ServerPlayer target, boolean fromLimbo) {
        if (by != null) {
            grant(by, "helping_hand");
            count(by, "defib_revives", 1, 10, "defib_10");
        }
        if (fromLimbo) grant(target, "lazarus");
    }

    /** Al asegurar un refugio: quién estaba en Blanco y Negro y cuántos caídos volvieron. */
    public static void onSecured(Collection<ServerPlayer> team, Collection<ServerPlayer> blackAndWhite, int rescued) {
        blackAndWhite.forEach(p -> grant(p, "close_call"));
        for (ServerPlayer p : team) {
            if (team.size() >= 4) grant(p, "full_squad");
            if (rescued >= 2) grant(p, "no_one_left");
        }
    }

    public static void onCrescendoSurvived(Collection<ServerPlayer> players) {
        players.forEach(p -> grant(p, "crescendo"));
    }

    public static void onCrateOpened(ServerPlayer player) {
        count(player, "crates", 1, 5, "stash");
    }

    @SubscribeEvent
    public void onShove(ShoveEvent event) {
        if (event.getTarget() instanceof Enemy) count(event.getShover(), "shoves", 1, 100, "shove_100");
    }

    /** El jugador ha oído la transmisión de radio {@code clip} ({@code <idioma>_<indicativo>}). */
    public static void onBroadcastHeard(ServerPlayer player, String clip) {
        grant(player, "tuned_in");
        int lang = LANGUAGES.indexOf(clip.substring(0, Math.max(0, clip.indexOf('_'))));
        if (lang >= 0) mark(player, "radio_languages", lang, LANGUAGES.size(), "polyglot");
    }

    // ------------------------------------------------------------------ exploración

    /** Las tres estaciones del metro (los demás descubrimientos usan el criterio de ubicación vanilla). */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 40 != 0) return;
        int station = MetroInfested.stationAt(p.serverLevel(), p.blockPosition());
        if (station >= 0 && station < 31) mark(p, "metro_stations", station, 3, "metro_line");
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        PINS.remove(id);
        FLUNG.remove(id);
        GUN_KILLS.remove(id);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        PINS.clear();
        FLUNG.clear();
        PATCH_KILLS.clear();
        BOMB_KILLS.clear();
        GUN_KILLS.clear();
    }

    /** Armas cuerpo a cuerpo registradas (para "todas las armas"). */
    static final class MeleeWeapons {
        private static int count = -1;

        static int count() {
            if (count < 0) count = (int) ForgeRegistries.ITEMS.getValues().stream().filter(i -> i instanceof MeleeWeaponItem).count();
            return count;
        }
    }
}
