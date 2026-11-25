package com.igneko.aidirector.gametest;

import com.igneko.aidirector.config.AIDirectorConfig;
import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.core.survivor.DefibService;
import com.igneko.aidirector.core.survivor.SurvivorCapability;
import com.igneko.aidirector.core.survivor.SurvivorEventHandler;
import com.igneko.aidirector.core.survivor.SurvivorHealthData;
import com.igneko.aidirector.core.survivor.SurvivorRules;
import com.igneko.aidirector.core.survivor.SurvivorService;
import com.igneko.aidirector.core.survivor.SurvivorState;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Muerte aparente (LIMBO) con jugadores de verdad: la caída en Blanco y Negro mata al que está solo y deja
 * quince segundos de pantalla negra al que tiene un compañero cerca, que lo reanima con el desfibrilador.
 *
 * <p>Los jugadores se crean a mano porque el de {@code makeMockServerPlayerInLevel} no funciona con la red de
 * Forge (no tiene canal): aquí llevan una conexión sin canal, que descarta los paquetes.</p>
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivorLimboGameTests {

    private SurvivorLimboGameTests() {}

    private static ServerPlayer player(GameTestHelper helper, String name, double dx) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        Vec3 pos = helper.absoluteVec(new Vec3(2 + dx, 2, 2));
        p.setPos(pos);
        p.setHealth(p.getMaxHealth());
        level.addNewPlayer(p);
        return p;
    }

    private static void remove(ServerPlayer... players) {
        for (ServerPlayer p : players) p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }

    private static void blackAndWhite(Player p) {
        SurvivorCapability.get(p).orElseThrow().restore(50, 0, SurvivorState.ALIVE, AIDirectorConfig.rules().maxIncaps(), 0, 0, 0, false);
    }

    private static SurvivorHealthData data(Player p) {
        return SurvivorCapability.get(p).orElseThrow();
    }

    private static void strike(GameTestHelper helper, ServerPlayer p) {
        p.invulnerableTime = 0; // sin el margen de 10 ticks entre golpes
        p.hurt(helper.getLevel().damageSources().generic(), 1000f);
    }

    /** Ticks hasta que acaba la invulnerabilidad de aparición de un jugador recién creado. */
    private static final int SPAWN_PROTECTION = 70;

    /**
     * Las tres situaciones, una tras otra (los jugadores de una fase no pueden verse en las demás: el rescatador
     * cuenta si hay un compañero vivo cerca). Los jugadores no tickean solos en las pruebas, así que el tick de
     * servidor del evento se invoca a mano.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void limboFlow(GameTestHelper helper) {
        ServerPlayer solo = player(helper, "limbo-solo", 0);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            // 1) Solo: la caída en Blanco y Negro mata en el acto.
            blackAndWhite(solo);
            boolean rescuer = SurvivorService.hasRescuer(solo);
            strike(helper, solo);
            SurvivorState state = data(solo).state();
            boolean dead = solo.isDeadOrDying();
            remove(solo);
            helper.assertTrue(!rescuer, "no debería haber nadie que lo rescate");
            helper.assertTrue(state == SurvivorState.DEAD, "estado tras la caída en solitario: " + state);
            helper.assertTrue(dead, "el jugador solitario debería haber muerto de verdad");

            // 2) Con un compañero cerca: muerte aparente y desfibrilador.
            ServerPlayer down = player(helper, "limbo-down", 0);
            ServerPlayer mate = player(helper, "limbo-mate", 3);
            helper.runAfterDelay(SPAWN_PROTECTION, () -> {
                blackAndWhite(down);
                helper.assertTrue(SurvivorService.hasRescuer(down), "el compañero cercano debería contar como rescatador");
                strike(helper, down);
                SurvivorHealthData d = data(down);
                helper.assertTrue(d.isLimbo(), "debería estar en muerte aparente, está " + d.state());
                helper.assertTrue(!down.isDeadOrDying(), "en muerte aparente todavía no ha muerto de verdad");
                helper.assertTrue(d.limboTicks() == SurvivorRules.LIMBO_TICKS, "reloj inicial " + d.limboTicks());
                strike(helper, down);
                helper.assertTrue(d.isLimbo() && !down.isDeadOrDying(), "un golpe más en muerte aparente no debe matarlo");
                helper.assertTrue(DefibService.reviveFromLimbo(down, mate), "el desfibrilador debería reanimarlo");
                helper.assertTrue(d.isAlive() && d.incapCount() == 0, "estado tras reanimar: " + d.state() + " caídas " + d.incapCount());
                helper.assertTrue(d.permHealth() > 0, "debería volver con salud");

                // 3) Sin reanimación: al agotarse el reloj muere de verdad.
                blackAndWhite(down);
                strike(helper, down);
                helper.assertTrue(d.isLimbo(), "debería volver a entrar en muerte aparente, está " + d.state());
                d.restore(0, 0, SurvivorState.LIMBO, 0, 0, 0, 0, false, 1);
                new SurvivorEventHandler().onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, down));
                boolean died = d.isDead() || down.isDeadOrDying();
                SurvivorState finalState = d.state();
                remove(down, mate);
                helper.assertTrue(died, "debería haber muerto de verdad al agotarse el reloj, está " + finalState);
                helper.succeed();
            });
        });
    }
}
