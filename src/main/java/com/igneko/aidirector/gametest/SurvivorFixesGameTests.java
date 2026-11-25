package com.igneko.aidirector.gametest;

import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.core.laststand.LastStandManager;
import com.igneko.aidirector.core.survivor.DefibService;
import com.igneko.aidirector.core.survivor.PinService;
import com.igneko.aidirector.core.survivor.PinType;
import com.igneko.aidirector.entity.infected.LurkerEntity;
import com.igneko.aidirector.registry.ModBlocks;
import com.igneko.aidirector.registry.ModEntities;
import com.igneko.aidirector.world.saferoom.CrescendoAlarmBlockEntity;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Arreglos tras las pruebas en multijugador: la reanimación desde el cuerpo deja la conexión en la entidad
 * nueva (antes se veía una imagen congelada), los disparos de un compañero no tocan al atrapado (van al
 * infectado), el Acechador atrapa de un salto a 6 bloques y la alarma de la cámara encuentra sola su puerta
 * por el marco.
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivorFixesGameTests {

    private SurvivorFixesGameTests() {}

    private static ServerPlayer player(ServerLevel level, String name, Vec3 pos) {
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.setPos(pos);
        p.setHealth(p.getMaxHealth());
        level.addNewPlayer(p);
        return p;
    }

    @GameTest(template = "empty", batch = "defib", timeoutTicks = 200)
    public static void defibReviveMovesTheConnectionToTheNewEntity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer dead = player(level, "defib-dead", helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        UUID id = dead.getUUID();
        dead.setHealth(0f);
        Vec3 body = helper.absoluteVec(new Vec3(4.5, 2, 4.5));
        boolean revived = DefibService.revive(dead, level, body, 90f, null);
        ServerPlayer fresh = level.getPlayerByUUID(id) instanceof ServerPlayer sp ? sp : null;
        boolean connectionOk = fresh != null && fresh.connection.player == fresh;
        double off = fresh == null ? 99 : fresh.position().distanceTo(body);
        if (fresh != null) level.getServer().getPlayerList().remove(fresh);
        helper.assertTrue(revived, "el desfibrilador debería reanimarlo");
        helper.assertTrue(fresh != null && fresh != dead, "debería haber una entidad nueva del jugador");
        helper.assertTrue(connectionOk, "la conexión debe controlar la entidad nueva, no la vieja (imagen congelada)");
        helper.assertTrue(off < 1.0, "reaparece donde estaba el cuerpo (a " + off + ")");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "pinshield", timeoutTicks = 200)
    public static void friendlyHitsGoToTheInfectedThatPinsYou(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer victim = player(level, "pinned", helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        ServerPlayer mate = player(level, "shooter", helper.absoluteVec(new Vec3(4.5, 2, 2.5)));
        Mob pinner = EntityType.ZOMBIE.create(level);
        pinner.moveTo(victim.getX(), victim.getY(), victim.getZ() + 0.5, 0, 0);
        pinner.setNoAi(true);
        level.addFreshEntity(pinner);
        helper.runAfterDelay(70, () -> {
            // Se lanza el evento de ataque directamente: con jugadores de prueba (que no tickean) el juego
            // descarta el golpe antes por la protección de aparición.
            boolean pinned = PinService.pin(victim, pinner, PinType.POUNCE);
            float pinnerBefore = pinner.getHealth();
            var hit = new net.minecraftforge.event.entity.living.LivingAttackEvent(victim, level.damageSources().playerAttack(mate), 6f);
            boolean blocked = net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(hit);
            float pinnerAfter = pinner.getHealth();
            PinService.release(victim);
            // Ya libre, el golpe del compañero vuelve a llegar con normalidad.
            var freeHit = new net.minecraftforge.event.entity.living.LivingAttackEvent(victim, level.damageSources().playerAttack(mate), 1f);
            boolean hurtFree = !net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(freeHit);
            pinner.discard();
            victim.serverLevel().removePlayerImmediately(victim, Entity.RemovalReason.DISCARDED);
            mate.serverLevel().removePlayerImmediately(mate, Entity.RemovalReason.DISCARDED);
            helper.assertTrue(pinned, "no se pudo atrapar al jugador");
            helper.assertTrue(blocked, "el atrapado no debe recibir el golpe del compañero");
            helper.assertTrue(pinnerAfter < pinnerBefore, "el golpe debería ir al infectado que lo atrapa");
            helper.assertTrue(hurtFree, "sin estar atrapado, el golpe sí llega");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "lurker", timeoutTicks = 260)
    public static void lurkerPouncesFromSixBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer prey = player(level, "prey", helper.absoluteVec(new Vec3(8.5, 2, 2.5)));
        LurkerEntity lurker = ModEntities.LURKER.get().create(level);
        Vec3 start = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        lurker.moveTo(start.x, start.y, start.z, -90, 0);
        level.addFreshEntity(lurker);
        long[] pinnedAt = {-1};
        for (int t = 5; t < 200; t += 5) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                if (pinnedAt[0] < 0 && lurker.isAlive()) {
                    lurker.setTarget(prey);
                    if (PinService.isPinned(prey)) pinnedAt[0] = tick;
                }
            });
        }
        helper.runAfterDelay(205, () -> {
            PinService.release(prey);
            lurker.discard();
            prey.serverLevel().removePlayerImmediately(prey, Entity.RemovalReason.DISCARDED);
            helper.assertTrue(pinnedAt[0] >= 0, "el Acechador debería atrapar de un salto a una presa a 6 bloques");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "laststand_clear")
    public static void vaultAlarmFindsItsDoorByTheFrame(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos alarmRel = new BlockPos(3, 2, 2);
        helper.setBlock(alarmRel, Blocks.AIR);
        helper.setBlock(alarmRel, ModBlocks.CRESCENDO_ALARM.get());
        // Hueco de la puerta a 12 bloques (en +z), coronado por el dintel de piedra negra dorada y con
        // pared a los lados; a los lados de la alarma, en ±x, hay más sitio libre (que antes confundía).
        for (int x = 0; x <= 7; x++) {
            for (int y = 2; y <= 6; y++) {
                boolean opening = x >= 2 && x <= 5 && y <= 5;
                helper.setBlock(new BlockPos(x, y, 14), opening ? Blocks.AIR : Blocks.POLISHED_DIORITE);
            }
        }
        for (int x = 2; x <= 5; x++) helper.setBlock(new BlockPos(x, 6, 14), Blocks.GILDED_BLACKSTONE);
        BlockPos alarmPos = helper.absolutePos(alarmRel);
        CrescendoAlarmBlockEntity alarm = (CrescendoAlarmBlockEntity) level.getBlockEntity(alarmPos);
        BlockPos door = alarm == null ? null : LastStandManager.doorOf(level, alarmPos, alarm);
        BlockPos expected = helper.absolutePos(new BlockPos(4, 2, 14));
        boolean stored = alarm != null && door != null && door.equals(alarm.door());
        for (int x = 0; x <= 7; x++) for (int y = 2; y <= 6; y++) helper.setBlock(new BlockPos(x, y, 14), Blocks.AIR);
        helper.setBlock(alarmRel, Blocks.AIR);
        helper.assertTrue(door != null && Math.abs(door.getX() - expected.getX()) <= 1 && door.getZ() == expected.getZ(),
                "la puerta debería estar en el hueco bajo el dintel " + expected + ", no en " + door);
        helper.assertTrue(stored, "la puerta encontrada se guarda en la alarma");
        helper.succeed();
    }
}
