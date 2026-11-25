package com.igneko.aidirector.core.laststand;

import com.igneko.aidirector.compat.enhancedhordes.EnhancedHordesCompat;
import com.igneko.aidirector.core.director.CrescendoManager;
import com.igneko.aidirector.core.survivor.ReviveManager;
import com.igneko.aidirector.core.survivor.SurvivorCapability;
import com.igneko.aidirector.core.survivor.SurvivorHealthData;
import com.igneko.aidirector.core.survivor.SurvivorService;
import com.igneko.aidirector.network.LastStandCinematicPacket;
import com.igneko.aidirector.network.LastStandMusicPacket;
import com.igneko.aidirector.network.LastStandStatusPacket;
import com.igneko.aidirector.network.ModNetwork;
import com.igneko.aidirector.registry.ModEntities;
import com.igneko.aidirector.registry.ModSounds;
import com.igneko.aidirector.world.saferoom.CrescendoAlarmBlock;
import com.igneko.aidirector.world.saferoom.CrescendoAlarmBlockEntity;
import com.igneko.aidirector.world.structure.MetroInfested;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.event.common.GunMeleeEvent;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * La "última resistencia" de la cámara de Olympia.
 *
 * <ol>
 *   <li><b>Reunión:</b> al pulsar la alarma, todos los supervivientes de la cámara deben ponerse dentro del
 *   círculo de 5 × 5 que la rodea y aguantar ahí {@value LastStandScript#GATHER_SECONDS} segundos.</li>
 *   <li><b>Cinemática:</b> la pantalla se va a negro y se presenta al equipo. Mientras dura, los
 *   supervivientes no pueden hacer nada, no reciben daño y nada ni nadie puede acercarse a menos de
 *   {@value LastStandScript#BUBBLE_RADIUS} bloques: se apartan los mobs y jugadores, se destruyen los
 *   proyectiles y se anulan las explosiones y las apariciones.</li>
 *   <li><b>Horda final:</b> empieza la música y un Crescendo de {@value LastStandScript#FIGHT_SECONDS} segundos
 *   con oleadas que entran por la puerta. Si alguien sigue en pie al final, las cajas se abren.</li>
 * </ol>
 */
public final class LastStandManager {

    enum Phase { GATHERING, CINEMATIC, FIGHT }

    /** Distancia (horizontal) a la alarma a la que un superviviente cuenta como "en la cámara". */
    private static final double ROOM_RANGE = 20;
    /** Sin nadie cerca durante un minuto, la alarma se desarma. */
    private static final int IDLE_LIMIT = 60 * 20;
    private static final String HORDE_TAG = "aidirector_last_stand";
    /** Mientras os reunís, ningún infectado puede acercarse a menos de esto del círculo. */
    static final double GATHER_GUARD_RADIUS = 10.0;
    /** Al superar la horda final desaparecen los infectados de un cubo de 35 × 35 × 35 alrededor de la alarma. */
    static final double VICTORY_CLEAR_HALF = 17.5;
    /** Clics en la alarma para luchar en solitario (lobo solitario). */
    static final int SOLO_PRESSES = 3;
    /** Armas que se sacan al final de la cinemática (además de las armas de TaCZ). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> WEAPONS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, new net.minecraft.resources.ResourceLocation("aidirector", "last_stand_weapons"));
    private static final DustParticleOptions RING_YELLOW = new DustParticleOptions(new Vector3f(1f, 0.8f, 0.1f), 1.2f);
    private static final DustParticleOptions RING_RED = new DustParticleOptions(new Vector3f(1f, 0.15f, 0.1f), 1.2f);

    static final class Session {
        final BlockPos alarm;
        final BlockPos door;
        final double cx, cy, cz, dx, dz;
        Phase phase = Phase.GATHERING;
        int gatherTicks, idleTicks;
        long phaseStart;
        final List<UUID> participants = new ArrayList<>();
        LastStandScript.Plan plan;
        final Set<Mob> frozen = new HashSet<>();
        int specials;
        /** Clics en la alarma desde que se armó (el primero la arma). */
        int presses = 1;
        boolean soloConfirmed, drawn;

        Session(BlockPos alarm, BlockPos door) {
            this.alarm = alarm.immutable();
            this.door = door.immutable();
            cx = alarm.getX() + 0.5;
            cy = alarm.getY();
            cz = alarm.getZ() + 0.5;
            double ex = door.getX() + 0.5 - cx, ez = door.getZ() + 0.5 - cz;
            double len = Math.sqrt(ex * ex + ez * ez);
            dx = len < 1e-3 ? 0 : ex / len;
            dz = len < 1e-3 ? 1 : ez / len;
        }
    }

    private static final Map<Level, Session> SESSIONS = new HashMap<>();

    public LastStandManager() {}

    // ------------------------------------------------------------------ consultas

    /** ¿Es esta la alarma de una última resistencia? (marcada al generarse, o cualquier alarma de Olympia en metros antiguos) */
    public static boolean isLastStandAlarm(ServerLevel level, BlockPos pos, CrescendoAlarmBlockEntity alarm) {
        return alarm.isLastStand() || MetroInfested.isOlympia(level, pos);
    }

    /** ¿Está el jugador en plena cinemática (sin control, intocable)? */
    public static boolean isLocked(Player player) {
        Session s = SESSIONS.get(player.level());
        return s != null && s.phase == Phase.CINEMATIC && s.participants.contains(player.getUUID());
    }

    static Phase phase(ServerLevel level) {
        Session s = SESSIONS.get(level);
        return s == null ? null : s.phase;
    }

    @Nullable
    static Session session(ServerLevel level) {
        return SESSIONS.get(level);
    }

    // ------------------------------------------------------------------ alarma

    /** Alguien pulsa la alarma de la última resistencia. */
    public static void press(ServerLevel level, BlockPos pos, CrescendoAlarmBlockEntity alarm, ServerPlayer player) {
        if (alarm.isCompleted()) {
            player.displayClientMessage(Component.translatable("message.aidirector.laststand.done").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        Session current = SESSIONS.get(level);
        if (current != null && current.alarm.equals(pos) && current.phase == Phase.GATHERING) {
            current.presses++;
            if (survivorsNear(level, current).size() <= 1) {
                if (current.presses >= SOLO_PRESSES && !current.soloConfirmed) {
                    current.soloConfirmed = true;
                    level.playSound(null, pos, ModSounds.LAST_STAND_BOOM.get(), SoundSource.BLOCKS, 2f, 0.7f);
                    player.displayClientMessage(Component.translatable("message.aidirector.laststand.solo_go").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
                } else if (!current.soloConfirmed) {
                    player.displayClientMessage(Component.translatable("message.aidirector.laststand.solo_hint",
                            current.presses, SOLO_PRESSES).withStyle(ChatFormatting.RED), true);
                }
                return;
            }
            player.displayClientMessage(Component.translatable("message.aidirector.laststand.gather").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (current != null || CrescendoManager.isActive(level)) {
            String key = current != null && current.alarm.equals(pos) && current.phase == Phase.GATHERING
                    ? "message.aidirector.laststand.gather" : "message.aidirector.alarm.busy";
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        BlockPos door = doorOf(level, pos, alarm);
        Session created = new Session(pos, door);
        SESSIONS.put(level, created);
        if (survivorsNear(level, created).size() <= 1) {
            player.displayClientMessage(Component.translatable("message.aidirector.laststand.solo_hint", 1, SOLO_PRESSES)
                    .withStyle(ChatFormatting.RED), true);
        }
        level.playSound(null, pos, ModSounds.ALARM_SIREN.get(), SoundSource.BLOCKS, 3f, 0.7f);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) < 32 * 32) {
                p.sendSystemMessage(Component.translatable("message.aidirector.laststand.armed").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            }
        }
    }

    /**
     * La puerta de la cámara: la que guardó la estructura o, si la alarma se colocó a mano o el metro es
     * antiguo, la que se encuentra por su marco (y se guarda en la alarma para la próxima vez).
     */
    public static BlockPos doorOf(ServerLevel level, BlockPos pos, CrescendoAlarmBlockEntity alarm) {
        if (alarm.door() != null) return alarm.door();
        BlockPos door = findDoorFrame(level, pos);
        if (door == null) door = findDoor(level, pos);
        alarm.setLastStand(door);
        return door;
    }

    /**
     * Busca el marco blanco de la puerta blindada: el dintel de piedra negra dorada que corona el hueco,
     * cuatro bloques por encima del suelo de la alarma. Devuelve el centro del hueco a ras de suelo.
     */
    @Nullable
    static BlockPos findDoorFrame(ServerLevel level, BlockPos alarm) {
        double sx = 0, sz = 0;
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 3; dy <= 5; dy++) {
            for (int dx = -24; dx <= 24; dx++) {
                for (int dz = -24; dz <= 24; dz++) {
                    p.set(alarm.getX() + dx, alarm.getY() + dy, alarm.getZ() + dz);
                    if (!level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.GILDED_BLACKSTONE)) continue;
                    // Bajo el dintel, el hueco de la puerta (aire) y a los lados las columnas blancas.
                    if (!level.getBlockState(p.below()).isAir() || !level.getBlockState(p.below(2)).isAir()) continue;
                    sx += p.getX() + 0.5;
                    sz += p.getZ() + 0.5;
                    n++;
                }
            }
            if (n >= 2) break;
            sx = sz = n = 0;
        }
        if (n < 2) return null;
        return BlockPos.containing(sx / n, alarm.getY(), sz / n);
    }

    /**
     * Último recurso: la puerta está en la dirección en la que, desde la alarma, hay más espacio libre a la
     * altura de una persona.
     */
    static BlockPos findDoor(ServerLevel level, BlockPos alarm) {
        Direction best = Direction.SOUTH;
        int bestLen = -1;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int len = 0;
            BlockPos.MutableBlockPos p = alarm.mutable();
            while (len < 48) {
                p.move(d);
                if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                        || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) break;
                len++;
            }
            if (len > bestLen) {
                bestLen = len;
                best = d;
            }
        }
        return alarm.relative(best, Math.max(1, bestLen));
    }

    // ------------------------------------------------------------------ ciclo

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Session s = SESSIONS.get(level);
        if (s == null) return;
        if (s.phase != Phase.FIGHT && (!level.isLoaded(s.alarm) || !(level.getBlockState(s.alarm).getBlock() instanceof CrescendoAlarmBlock))) {
            cancel(level, s);
            return;
        }
        switch (s.phase) {
            case GATHERING -> tickGathering(level, s);
            case CINEMATIC -> tickCinematic(level, s);
            case FIGHT -> { }
        }
    }

    /** Supervivientes vivos (no muertos ni en muerte aparente) en la cámara: los que tienen que entrar en el círculo. */
    private static List<ServerPlayer> survivorsNear(ServerLevel level, Session s) {
        List<ServerPlayer> needed = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (!SurvivorService.isManaged(p) || !p.isAlive()) continue;
            SurvivorHealthData d = SurvivorCapability.get(p).orElse(null);
            if (d != null && (d.isDead() || d.isLimbo())) continue;
            double hx = p.getX() - s.cx, hz = p.getZ() - s.cz;
            if (hx * hx + hz * hz > ROOM_RANGE * ROOM_RANGE || Math.abs(p.getY() - s.cy) > 6) continue;
            needed.add(p);
        }
        return needed;
    }

    private static void tickGathering(ServerLevel level, Session s) {
        long now = level.getGameTime();
        guardCircle(level, s);
        List<ServerPlayer> needed = survivorsNear(level, s);
        List<ServerPlayer> inside = new ArrayList<>();
        double r2 = LastStandScript.CIRCLE_RADIUS * LastStandScript.CIRCLE_RADIUS;
        for (ServerPlayer p : needed) {
            SurvivorHealthData d = SurvivorCapability.get(p).orElse(null);
            double hx = p.getX() - s.cx, hz = p.getZ() - s.cz;
            boolean standing = d == null || d.isAlive() && !d.isPinned();
            if (hx * hx + hz * hz <= r2 && Math.abs(p.getY() - s.cy) < 1.6 && standing) inside.add(p);
        }
        if (needed.isEmpty()) {
            s.gatherTicks = 0;
            if (++s.idleTicks > IDLE_LIMIT) cancel(level, s);
            return;
        }
        s.idleTicks = 0;
        // En solitario hace falta confirmarlo pulsando la alarma tres veces (lobo solitario).
        boolean solo = needed.size() == 1;
        boolean all = inside.size() == needed.size() && (!solo || s.soloConfirmed);
        s.gatherTicks = all ? s.gatherTicks + 1 : 0;
        int gather = LastStandScript.GATHER_SECONDS * 20;

        if (now % 5 == 0) {
            LastStandStatusPacket status = new LastStandStatusPacket(inside.size(), needed.size(), all ? gather - s.gatherTicks : -1,
                    solo ? (s.soloConfirmed ? SOLO_PRESSES : Math.min(s.presses, SOLO_PRESSES - 1)) : -1);
            for (ServerPlayer p : nearby(level, s, 28)) ModNetwork.sendTo(p, status);
        }
        if (now % 6 == 0) {
            for (int i = 0; i < 28; i++) {
                double a = Math.PI * 2 * i / 28 + now * 0.02;
                level.sendParticles(i % 2 == 0 ? RING_YELLOW : RING_RED, s.cx + Math.cos(a) * LastStandScript.CIRCLE_RADIUS,
                        s.cy + 0.15, s.cz + Math.sin(a) * LastStandScript.CIRCLE_RADIUS, 1, 0, 0, 0, 0);
            }
        }
        if (all && s.gatherTicks % 20 == 1) {
            float pitch = 0.8f + 0.6f * s.gatherTicks / gather;
            level.playSound(null, s.alarm, ModSounds.PIPEBOMB_BEEP.get(), SoundSource.BLOCKS, 1.5f, pitch);
        }
        if (s.gatherTicks >= gather) startCinematic(level, s, inside);
    }

    private static void startCinematic(ServerLevel level, Session s, List<ServerPlayer> team) {
        s.phase = Phase.CINEMATIC;
        s.phaseStart = level.getGameTime();
        s.participants.clear();
        for (ServerPlayer p : team) s.participants.add(p.getUUID());
        s.plan = LastStandScript.plan(team.size(), s.cx, s.cy, s.cz, s.dx, s.dz);

        List<LastStandCinematicPacket.Member> members = new ArrayList<>();
        for (int i = 0; i < team.size(); i++) {
            ServerPlayer p = team.get(i);
            LastStandScript.Spot st = s.plan.stage().get(i), df = s.plan.defense().get(i);
            members.add(new LastStandCinematicPacket.Member(p.getId(), p.getGameProfile().getName(),
                    st.x(), st.y(), st.z(), st.yaw(), df.x(), df.y(), df.z(), df.yaw()));
            ReviveManager.cancelAllInvolving(p);
            p.stopUsingItem();
            emptyHands(p);
            p.setDeltaMovement(Vec3.ZERO);
            place(level, p, st);
        }
        LastStandCinematicPacket packet = new LastStandCinematicPacket(s.cx, s.cy, s.cz,
                s.door.getX() + 0.5, s.door.getY(), s.door.getZ() + 0.5, s.dx, s.dz, LastStandScript.FIGHT_SECONDS, members);
        for (ServerPlayer p : nearby(level, s, 40)) ModNetwork.sendTo(p, LastStandStatusPacket.clear());
        for (ServerPlayer p : team) ModNetwork.sendTo(p, packet);
        bubble(level, s, team);
    }

    private static void tickCinematic(ServerLevel level, Session s) {
        long t = level.getGameTime() - s.phaseStart;
        List<ServerPlayer> team = participants(level, s);
        if (team.isEmpty()) {
            cancel(level, s);
            return;
        }
        int switchTick = (int) Math.round(LastStandScript.DEFENSE_SWITCH_SECONDS * 20);
        boolean defense = !s.plan.hasDap() || t >= switchTick;
        for (ServerPlayer p : team) {
            int i = s.participants.indexOf(p.getUUID());
            LastStandScript.Spot spot = (defense ? s.plan.defense() : s.plan.stage()).get(i);
            if (s.plan.hasDap() && t == switchTick || t % 4 == 0 && p.distanceToSqr(spot.x(), spot.y(), spot.z()) > 0.25) {
                place(level, p, spot);
            }
        }
        if (!s.drawn && t >= Math.round(LastStandScript.drawSeconds(s.participants.size()) * 20)) {
            s.drawn = true;
            for (ServerPlayer p : team) drawWeapon(p);
        }
        bubble(level, s, team);
        if (t >= LastStandScript.CINEMATIC_TICKS) startFight(level, s, team);
    }

    private static void startFight(ServerLevel level, Session s, List<ServerPlayer> team) {
        s.phase = Phase.FIGHT;
        unfreeze(s);
        if (!s.drawn) {
            s.drawn = true;
            for (ServerPlayer p : team) drawWeapon(p);
        }
        for (ServerPlayer p : team) place(level, p, s.plan.defense().get(s.participants.indexOf(p.getUUID())));
        CrescendoManager.start(level, s.alarm, LastStandScript.FIGHT_SECONDS, true);
        Set<ServerPlayer> listeners = new HashSet<>(team);
        listeners.addAll(nearby(level, s, 48));
        for (ServerPlayer p : listeners) ModNetwork.sendTo(p, new LastStandMusicPacket(true));
    }

    /** El Crescendo de la horda final ha terminado: {@code survived} si quedó alguien en pie. */
    public static void onCrescendoEnded(ServerLevel level, BlockPos alarm, boolean survived) {
        Session s = SESSIONS.get(level);
        if (s != null && s.alarm.equals(alarm)) SESSIONS.remove(level);
        if (survived) {
            if (level.getBlockEntity(alarm) instanceof CrescendoAlarmBlockEntity be) be.setCompleted(true);
            clearHorde(level, alarm);
            for (ServerPlayer p : level.players()) {
                if (!SurvivorService.isManaged(p) || !p.isAlive() || p.distanceToSqr(alarm.getX() + 0.5, alarm.getY(), alarm.getZ() + 0.5) > 64 * 64) continue;
                SurvivorHealthData d = SurvivorCapability.get(p).orElse(null);
                if (d == null || !d.isDead() && !d.isLimbo()) com.igneko.aidirector.core.achievement.Achievements.grant(p, "last_stand");
            }
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(alarm.getX() + 0.5, alarm.getY(), alarm.getZ() + 0.5) > 96 * 96) continue;
            ModNetwork.sendTo(p, new LastStandMusicPacket(false));
            p.sendSystemMessage(Component.translatable("message.aidirector.laststand.failed").withStyle(ChatFormatting.DARK_RED));
        }
    }

    private static void cancel(ServerLevel level, Session s) {
        unfreeze(s);
        SESSIONS.remove(level);
        for (ServerPlayer p : nearby(level, s, 40)) ModNetwork.sendTo(p, LastStandStatusPacket.clear());
    }

    /**
     * Tras superar la horda final: desaparecen (sin botín) los infectados de un cubo de 35 × 35 × 35 alrededor
     * de la alarma, para poder saquear y respirar.
     *
     * @return cuántos desaparecieron
     */
    public static int clearHorde(ServerLevel level, BlockPos alarm) {
        AABB area = new AABB(alarm.getX() + 0.5, alarm.getY() + 0.5, alarm.getZ() + 0.5,
                alarm.getX() + 0.5, alarm.getY() + 0.5, alarm.getZ() + 0.5).inflate(VICTORY_CLEAR_HALF);
        int n = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area, m -> m instanceof Enemy && m.isAlive())) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, mob.getX(), mob.getY() + mob.getBbHeight() / 2, mob.getZ(),
                    8, 0.3, 0.4, 0.3, 0.02);
            mob.discard();
            n++;
        }
        return n;
    }

    /** Al empezar la cinemática: la mano vacía (si hay un hueco libre en la barra rápida) para el saludo. */
    static void emptyHands(ServerPlayer p) {
        var inv = p.getInventory();
        if (inv.getSelected().isEmpty()) return;
        for (int i = 0; i < 9; i++) {
            if (inv.items.get(i).isEmpty()) {
                select(p, i);
                return;
            }
        }
    }

    /** Al prepararse para la horda: la primera arma de la barra rápida (de izquierda a derecha), si la hay. */
    static void drawWeapon(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (isWeapon(inv.items.get(i))) {
                select(p, i);
                return;
            }
        }
    }

    public static boolean isWeapon(net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty() && (com.igneko.aidirector.compat.tacz.TaczGuns.isGun(stack) || stack.is(WEAPONS));
    }

    private static void select(ServerPlayer p, int slot) {
        p.getInventory().selected = slot;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(slot));
    }

    private static void place(ServerLevel level, ServerPlayer p, LastStandScript.Spot spot) {
        p.teleportTo(level, spot.x(), spot.y(), spot.z(), spot.yaw(), 0f);
        p.setYHeadRot(spot.yaw());
        p.setYBodyRot(spot.yaw());
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    private static List<ServerPlayer> participants(ServerLevel level, Session s) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : s.participants) {
            if (level.getPlayerByUUID(id) instanceof ServerPlayer p && p.isAlive() && !p.hasDisconnected()) out.add(p);
        }
        return out;
    }

    private static List<ServerPlayer> nearby(ServerLevel level, Session s, double radius) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(s.cx, s.cy, s.cz) <= radius * radius) out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------------ escudo de la cinemática

    /** Nada ni nadie a menos de {@link LastStandScript#BUBBLE_RADIUS} bloques de los supervivientes. */
    static void bubble(ServerLevel level, Session s, List<ServerPlayer> team) {
        double r = LastStandScript.BUBBLE_RADIUS;
        AABB box = null;
        for (ServerPlayer p : team) box = box == null ? p.getBoundingBox() : box.minmax(p.getBoundingBox());
        if (box == null) return;
        for (Entity e : level.getEntities((Entity) null, box.inflate(r + 4), e -> true)) {
            if (e instanceof ServerPlayer sp && (s.participants.contains(sp.getUUID()) || sp.isSpectator())) continue;
            ServerPlayer near = null;
            double best = Double.MAX_VALUE;
            for (ServerPlayer p : team) {
                double d = p.distanceToSqr(e);
                if (d < best) {
                    best = d;
                    near = p;
                }
            }
            if (near == null || best >= (r + 0.5) * (r + 0.5)) continue;
            if (e instanceof Projectile || e instanceof PrimedTnt || e instanceof FallingBlockEntity
                    || e instanceof com.igneko.aidirector.entity.projectile.AcidPuddleEntity
                    || e instanceof com.igneko.aidirector.entity.projectile.FirePatchEntity) {
                e.discard();
            } else if (e instanceof Mob || e instanceof ServerPlayer) {
                pushOut(level, s, e, near.position(), r + 1.0);
            }
        }
    }

    /**
     * Mientras os reunís: ningún infectado (ni sus proyectiles) puede acercarse a menos de
     * {@link #GATHER_GUARD_RADIUS} bloques del círculo; los jugadores y sus balas pasan con normalidad.
     */
    static void guardCircle(ServerLevel level, Session s) {
        double r = GATHER_GUARD_RADIUS;
        Vec3 center = new Vec3(s.cx, s.cy, s.cz);
        AABB box = new AABB(s.cx - r - 2, s.cy - 4, s.cz - r - 2, s.cx + r + 2, s.cy + 6, s.cz + r + 2);
        for (Entity e : level.getEntities((Entity) null, box, e -> e instanceof Enemy || e instanceof Projectile)) {
            double hx = e.getX() - s.cx, hz = e.getZ() - s.cz;
            if (hx * hx + hz * hz >= r * r) continue;
            if (e instanceof Projectile proj) {
                if (!(proj.getOwner() instanceof Player)) e.discard();
            } else {
                pushOut(level, s, e, center, r + 1.0);
            }
        }
    }

    private static void pushOut(ServerLevel level, Session s, Entity e, Vec3 from, double radius) {
        double hx = e.getX() - from.x, hz = e.getZ() - from.z;
        double len = Math.sqrt(hx * hx + hz * hz);
        if (len < 1e-3) {
            hx = s.dx;
            hz = s.dz;
            len = 1;
        }
        hx /= len;
        hz /= len;
        if (e instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        for (int dy = 0; dy <= 2; dy++) {
            double tx = from.x + hx * radius, ty = e.getY() + dy, tz = from.z + hz * radius;
            AABB moved = e.getBoundingBox().move(tx - e.getX(), ty - e.getY(), tz - e.getZ());
            if (level.noCollision(e, moved)) {
                e.teleportTo(tx, ty, tz);
                e.setDeltaMovement(hx * 0.3, 0, hz * 0.3);
                return;
            }
        }
        // Sin sitio fuera (pared): se queda quieto donde está hasta que acabe la cinemática.
        if (e instanceof Mob mob && !mob.isNoAi()) {
            mob.setNoAi(true);
            s.frozen.add(mob);
        } else {
            e.setDeltaMovement(hx * 0.8, 0.2, hz * 0.8);
            e.hurtMarked = true;
        }
    }

    private static void unfreeze(Session s) {
        for (Mob mob : s.frozen) if (mob.isAlive()) mob.setNoAi(false);
        s.frozen.clear();
    }

    /** Durante la reunión, dentro de la guardia del círculo. */
    private static boolean nearGatheringCircle(Level level, double x, double y, double z) {
        Session s = SESSIONS.get(level);
        if (s == null || s.phase != Phase.GATHERING) return false;
        double hx = x - s.cx, hz = z - s.cz;
        return hx * hx + hz * hz < GATHER_GUARD_RADIUS * GATHER_GUARD_RADIUS && Math.abs(y - s.cy) < 8;
    }

    /** Cerca de alguien en cinemática (para anular apariciones y explosiones). */
    private static boolean nearLocked(Level level, double x, double y, double z, double radius) {
        Session s = SESSIONS.get(level);
        if (s == null || s.phase != Phase.CINEMATIC || !(level instanceof ServerLevel server)) return false;
        for (ServerPlayer p : participants(server, s)) {
            if (p.distanceToSqr(x, y, z) < radius * radius) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isLocked(p)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPlayerAttack(AttackEntityEvent event) {
        if (isLocked(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && isLocked(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onGunShoot(GunShootEvent event) {
        if (event.getShooter() instanceof Player p && isLocked(p)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onGunFire(GunFireEvent event) {
        if (event.getShooter() instanceof Player p && isLocked(p)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onGunReload(GunReloadEvent event) {
        if (event.getEntity() instanceof Player p && isLocked(p)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onGunMelee(GunMeleeEvent event) {
        if (event.getShooter() instanceof Player p && isLocked(p)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onExplosion(ExplosionEvent.Start event) {
        Vec3 c = event.getExplosion().getPosition();
        if (nearLocked(event.getLevel(), c.x, c.y, c.z, LastStandScript.BUBBLE_RADIUS + 6)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onJoin(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        if (event.loadedFromDisk() || event.getLevel().isClientSide()) return;
        if (!(e instanceof Enemy) && !(e instanceof Projectile)) return;
        if (nearLocked(event.getLevel(), e.getX(), e.getY(), e.getZ(), LastStandScript.BUBBLE_RADIUS + 1)) {
            event.setCanceled(true);
        } else if (nearGatheringCircle(event.getLevel(), e.getX(), e.getY(), e.getZ())
                && (e instanceof Enemy || e instanceof Projectile p && !(p.getOwner() instanceof Player))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }

    // ------------------------------------------------------------------ horda final

    /** Oleada de la horda final (la llama {@link CrescendoManager}): entra por la puerta. */
    public static void spawnWave(ServerLevel level, BlockPos alarm, long elapsedTicks) {
        Session s = SESSIONS.get(level);
        if (s == null || !s.alarm.equals(alarm)) {
            BlockPos door = level.getBlockEntity(alarm) instanceof CrescendoAlarmBlockEntity be ? doorOf(level, alarm, be) : findDoor(level, alarm);
            s = new Session(alarm, door);
            s.phase = Phase.FIGHT;
            SESSIONS.put(level, s);
        }
        List<ServerPlayer> survivors = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (SurvivorService.isManaged(p) && p.isAlive() && p.distanceToSqr(s.cx, s.cy, s.cz) < 48 * 48) survivors.add(p);
        }
        int alive = level.getEntitiesOfClass(Mob.class, new AABB(alarm).inflate(64), m -> m.getTags().contains(HORDE_TAG)).size();
        if (alive > 70) return;
        int n = Math.max(1, survivors.size());
        int count = 8 + 3 * n + (elapsedTicks > (LastStandScript.FIGHT_SECONDS - 30) * 20L ? 6 : 0);
        ServerPlayer target = survivors.isEmpty() ? null : survivors.get(level.random.nextInt(survivors.size()));
        BlockPos outside = BlockPos.containing(s.door.getX() + 0.5 + s.dx * 3, s.cy, s.door.getZ() + 0.5 + s.dz * 3);
        EnhancedHordesCompat.spawnArc(level, outside, s.dx, s.dz, count, 6, 24, target, mob -> {
            mob.addTag(HORDE_TAG);
            mob.setPersistenceRequired();
            if (level.random.nextFloat() < 0.35f) MetroInfested.equip(mob, 2, level.random);
        });

        // Especiales por momentos de la canción.
        long sec = elapsedTicks / 20;
        spawnSpecialOnce(level, s, 0, sec >= 40, ModEntities.RAMMER.get(), target);
        spawnSpecialOnce(level, s, 1, sec >= 75, ModEntities.LEECH.get(), target);
        spawnSpecialOnce(level, s, 2, sec >= 78, ModEntities.STRANGLER.get(), target);
        spawnSpecialOnce(level, s, 3, sec >= 105, ModEntities.CORRODER.get(), target);
        spawnSpecialOnce(level, s, 4, sec >= 108, ModEntities.LURKER.get(), target);
        spawnSpecialOnce(level, s, 5, sec >= 135, ModEntities.BEHEMOTH.get(), target);
        spawnSpecialOnce(level, s, 6, sec >= 155, ModEntities.RAMMER.get(), target);
        spawnSpecialOnce(level, s, 7, sec >= 158, ModEntities.BLOATER.get(), target);
    }

    private static void spawnSpecialOnce(ServerLevel level, Session s, int bit, boolean due, EntityType<? extends Mob> type,
                                         @Nullable ServerPlayer target) {
        if (!due || (s.specials & 1 << bit) != 0) return;
        s.specials |= 1 << bit;
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = Math.atan2(s.dz, s.dx) + (level.random.nextDouble() * 2 - 1) * Math.toRadians(60);
            double dist = 9 + level.random.nextDouble() * 12;
            int x = (int) Math.floor(s.door.getX() + 0.5 + Math.cos(angle) * dist);
            int z = (int) Math.floor(s.door.getZ() + 0.5 + Math.sin(angle) * dist);
            BlockPos pos = EnhancedHordesCompat.findGround(level, x, (int) s.cy, z, 6);
            if (pos == null || !level.noCollision(type.getAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) continue;
            Mob mob = type.create(level);
            if (mob == null) return;
            mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
            ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
            mob.addTag(HORDE_TAG);
            mob.setPersistenceRequired();
            if (!level.addFreshEntity(mob)) return;
            if (target != null) mob.setTarget(target);
            return;
        }
    }

    /** Hay algún superviviente en pie cerca de la alarma (para decidir si la horda final se superó). */
    public static boolean anyoneStanding(ServerLevel level, BlockPos alarm) {
        for (ServerPlayer p : level.players()) {
            if (!SurvivorService.isManaged(p) || !p.isAlive() || p.distanceToSqr(alarm.getX() + 0.5, alarm.getY(), alarm.getZ() + 0.5) > 64 * 64) continue;
            SurvivorHealthData d = SurvivorCapability.get(p).orElse(null);
            if (d == null || !d.isDead() && !d.isLimbo()) return true;
        }
        return false;
    }

    /** Para las pruebas: ¿en qué fase está la última resistencia del nivel? */
    public static String debugPhase(ServerLevel level) {
        Phase p = phase(level);
        return p == null ? "NONE" : p.name();
    }

    /** Para las pruebas: desarma la última resistencia del nivel. */
    public static void reset(ServerLevel level) {
        Session s = SESSIONS.get(level);
        if (s != null) cancel(level, s);
    }

    /** Para las pruebas: lo que tarda la reunión antes de la cinemática. */
    public static int gatherTicks() {
        return LastStandScript.GATHER_SECONDS * 20;
    }
}
