package com.igneko.aidirector.gametest;

import com.igneko.aidirector.compat.tacz.TaczGuns;
import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.core.director.CrescendoManager;
import com.igneko.aidirector.core.director.SupplyDirector;
import com.igneko.aidirector.core.laststand.LastStandManager;
import com.igneko.aidirector.core.laststand.LastStandScript;
import com.igneko.aidirector.registry.ModBlocks;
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
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * La última resistencia de principio a fin con dos jugadores de verdad: pulsan la alarma, se reúnen en el
 * círculo, la cinemática los coloca para el saludo y luego en la línea de defensa, son intocables, el escudo
 * aparta a un zombi y anula una flecha, y al terminar empieza la horda final. Va en su propio lote porque
 * los demás jugadores del nivel contarían como parte del equipo.
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LastStandGameTests {

    private LastStandGameTests() {}

    private static ServerPlayer player(ServerLevel level, String name, Vec3 pos) {
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.setPos(pos);
        p.setHealth(p.getMaxHealth());
        level.addNewPlayer(p);
        return p;
    }

    @GameTest(template = "empty", batch = "laststand", timeoutTicks = 1000)
    public static void lastStandFlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rel = new BlockPos(6, 2, 6);
        helper.setBlock(rel, Blocks.AIR);
        helper.setBlock(rel, ModBlocks.CRESCENDO_ALARM.get());
        BlockPos alarmPos = helper.absolutePos(rel);
        CrescendoAlarmBlockEntity alarm = (CrescendoAlarmBlockEntity) level.getBlockEntity(alarmPos);
        if (alarm == null) {
            helper.fail("no hay alarma");
            return;
        }
        alarm.setLastStand(alarmPos.south(13));
        double cx = alarmPos.getX() + 0.5, cz = alarmPos.getZ() + 0.5, y = alarmPos.getY();
        ServerPlayer a = player(level, "stand-a", new Vec3(cx + 1.5, y, cz));
        ServerPlayer b = player(level, "stand-b", new Vec3(cx - 1.5, y, cz + 0.5));
        // Un zombi quieto que ya estaba dentro: la cinemática debe apartarlo a 10 bloques.
        Mob guard = EntityType.ZOMBIE.create(level);
        guard.moveTo(cx - 4, y, cz - 2, 0, 0);
        guard.setNoAi(true);
        level.addFreshEntity(guard);
        // Barra rápida de A: un palo en la mano y una espada en la casilla 4.
        a.getInventory().items.set(0, new ItemStack(Items.STICK));
        a.getInventory().items.set(3, new ItemStack(Items.IRON_SWORD));
        a.getInventory().selected = 0;
        LastStandManager.press(level, alarmPos, alarm, a);
        String armed = LastStandManager.debugPhase(level);
        double[] gatherGuard = {0};
        helper.runAfterDelay(30, () -> gatherGuard[0] = Math.hypot(guard.getX() - cx, guard.getZ() - cz));

        helper.runAfterDelay(LastStandManager.gatherTicks() + 20, () -> {
            String phase = LastStandManager.debugPhase(level);
            int handDuringDap = a.getInventory().selected;
            boolean lockedA = LastStandManager.isLocked(a), lockedB = LastStandManager.isLocked(b);
            boolean hurt = a.hurt(level.damageSources().generic(), 5f);
            // Algo intenta colarse en plena cinemática.
            Mob zombie = EntityType.ZOMBIE.create(level);
            zombie.moveTo(cx + 4, y, cz, 0, 0);
            boolean zombieJoined = level.addFreshEntity(zombie);
            Arrow arrow = new Arrow(level, cx + 3, y + 1, cz);
            boolean arrowJoined = level.addFreshEntity(arrow);

            helper.runAfterDelay(10, () -> {
                double guardDist = Math.min(guard.distanceTo(a), guard.distanceTo(b));
                boolean guardOk = guardDist >= LastStandScript.BUBBLE_RADIUS;

                helper.runAfterDelay(LastStandScript.CINEMATIC_TICKS, () -> {
                    String fightPhase = LastStandManager.debugPhase(level);
                    boolean crescendo = CrescendoManager.isActiveAt(level, alarmPos);
                    double toDoorA = a.getZ() - cz;
                    int handAfter = a.getInventory().selected;
                    CrescendoManager.stop(level, false);
                    guard.discard();
                    for (ServerPlayer p : List.of(a, b)) p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
                    helper.setBlock(rel, Blocks.AIR);

                    helper.assertTrue("GATHERING".equals(armed), "al pulsar la alarma empieza la reunión, fase " + armed);
                    helper.assertTrue("CINEMATIC".equals(phase), "tras 10 s en el círculo debería empezar la cinemática, fase " + phase);
                    helper.assertTrue(lockedA && lockedB, "los dos supervivientes deberían estar bloqueados en la cinemática");
                    helper.assertTrue(!hurt, "en la cinemática nadie puede herirlos");
                    helper.assertTrue(!zombieJoined, "no pueden aparecer infectados a menos de 10 bloques");
                    helper.assertTrue(!arrowJoined, "los proyectiles cerca de la cinemática se anulan");
                    helper.assertTrue(guardOk, "el zombi que ya estaba dentro debería apartarse a 10 bloques (" + guardDist + ")");
                    helper.assertTrue("FIGHT".equals(fightPhase) || "NONE".equals(fightPhase), "tras la cinemática empieza la horda, fase " + fightPhase);
                    helper.assertTrue(crescendo, "tras la cinemática debería sonar la alarma de la horda final");
                    helper.assertTrue(toDoorA > 4.5 && toDoorA < 5.5, "en la línea de defensa, 5 bloques hacia la puerta: " + toDoorA);
                    helper.assertTrue(gatherGuard[0] >= 9.9, "mientras os reunís ningún zombi puede quedarse a menos de 10 bloques del círculo: " + gatherGuard[0]);
                    helper.assertTrue(handDuringDap == 1, "para el saludo, la mano vacía (casilla libre 2), no la " + (handDuringDap + 1));
                    helper.assertTrue(handAfter == 3, "al prepararse, la primera arma de la barra (casilla 4), no la " + (handAfter + 1));
                    helper.succeed();
                });
            });
        });
    }

    /** Solo: no arranca por estar en el círculo; hay que pulsar la alarma tres veces (lobo solitario). */
    @GameTest(template = "empty", batch = "lonewolf", timeoutTicks = 800)
    public static void loneWolfNeedsThreePresses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rel = new BlockPos(6, 2, 6);
        helper.setBlock(rel, Blocks.AIR);
        helper.setBlock(rel, ModBlocks.CRESCENDO_ALARM.get());
        BlockPos alarmPos = helper.absolutePos(rel);
        CrescendoAlarmBlockEntity alarm = (CrescendoAlarmBlockEntity) level.getBlockEntity(alarmPos);
        if (alarm == null) {
            helper.fail("no hay alarma");
            return;
        }
        alarm.setLastStand(alarmPos.south(13));
        ServerPlayer wolf = player(level, "lone-wolf", new Vec3(alarmPos.getX() + 2, alarmPos.getY(), alarmPos.getZ() + 0.5));
        LastStandManager.press(level, alarmPos, alarm, wolf);
        helper.runAfterDelay(LastStandManager.gatherTicks() + 20, () -> {
            String waiting = LastStandManager.debugPhase(level);
            LastStandManager.press(level, alarmPos, alarm, wolf);
            LastStandManager.press(level, alarmPos, alarm, wolf);
            helper.runAfterDelay(LastStandManager.gatherTicks() + 20, () -> {
                String started = LastStandManager.debugPhase(level);
                boolean locked = LastStandManager.isLocked(wolf);
                LastStandManager.reset(level);
                wolf.serverLevel().removePlayerImmediately(wolf, Entity.RemovalReason.DISCARDED);
                helper.setBlock(rel, Blocks.AIR);
                helper.assertTrue("GATHERING".equals(waiting), "solo no debería arrancar sin confirmar, fase " + waiting);
                helper.assertTrue("CINEMATIC".equals(started) && locked, "tras 3 pulsaciones y 10 s en el círculo: lobo solitario, fase " + started);
                helper.succeed();
            });
        });
    }

    /** Al superar la horda final desaparecen los infectados de 35 × 35 × 35 alrededor de la alarma (los de más lejos no). */
    @GameTest(template = "empty", batch = "laststand_clear")
    public static void victoryClearsTheHorde(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos alarm = helper.absolutePos(new BlockPos(4, 2, 4));
        Mob near = EntityType.ZOMBIE.create(level), far = EntityType.ZOMBIE.create(level);
        near.moveTo(alarm.getX() + 12.5, alarm.getY(), alarm.getZ() + 0.5, 0, 0);
        far.moveTo(alarm.getX() + 26.5, alarm.getY(), alarm.getZ() + 0.5, 0, 0);
        near.setNoAi(true);
        far.setNoAi(true);
        level.addFreshEntity(near);
        level.addFreshEntity(far);
        int cleared = LastStandManager.clearHorde(level, alarm);
        boolean nearGone = near.isRemoved(), farAlive = !far.isRemoved();
        far.discard();
        helper.assertTrue(cleared >= 1 && nearGone, "el zombi a 12 bloques debería desaparecer");
        helper.assertTrue(farAlive, "el zombi a 26 bloques (fuera del cubo de 35) no");
        helper.succeed();
    }

    /** Las cajas pesadas de Olympia: una minigun y munición en cajas llenas. */
    @GameTest(template = "empty", batch = "laststand")
    public static void heavyCrateHasMinigun(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = player(level, "heavy", helper.absoluteVec(new Vec3(1, 2, 1)));
        List<ItemStack> loot = SupplyDirector.rollHeavy(level, p, true);
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
        boolean minigun = loot.stream().anyMatch(s -> TaczGuns.gunId(s).map(SupplyDirector.HEAVY_GUN::equals).orElse(false));
        long boxes = loot.stream().filter(s -> s.getItem() instanceof com.tacz.guns.api.item.IAmmoBox).count();
        int rounds = loot.stream().filter(s -> s.getItem() instanceof com.tacz.guns.api.item.IAmmoBox box)
                .mapToInt(s -> ((com.tacz.guns.api.item.IAmmoBox) s.getItem()).getAmmoCount(s)).sum();
        helper.assertTrue(minigun, "la caja pesada debería traer la minigun: " + loot);
        helper.assertTrue(boxes == 3 && rounds >= 1000, "munición en cajas: " + boxes + " cajas, " + rounds + " balas");
        helper.succeed();
    }
}
