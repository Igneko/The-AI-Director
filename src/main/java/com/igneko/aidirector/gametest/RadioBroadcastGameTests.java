package com.igneko.aidirector.gametest;

import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.core.achievement.Achievements;
import com.igneko.aidirector.core.survivor.PinType;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import com.igneko.aidirector.registry.ModBlocks;
import com.igneko.aidirector.world.saferoom.RadioBroadcasts;
import com.igneko.aidirector.world.saferoom.SafeRoomRadioBlockEntity;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Transmisión de radio: un jugador de verdad pasa junto a una radio (lógica real de {@code SafeZoneManager})
 * y la radio emite una transmisión; un segundo intento en el mismo refugio no emite nada y otro refugio emite
 * una transmisión distinta. También comprueba que los logros se conceden de verdad (avances de Minecraft).
 *
 * <p>Va en su propio lote: cualquier otro jugador del nivel contaría como parte "del equipo" y el
 * refugio no se aseguraría hasta que entrase.</p>
 */
@GameTestHolder(TheAIDirector.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RadioBroadcastGameTests {

    private RadioBroadcastGameTests() {}

    @GameTest(template = "empty", batch = "radio", timeoutTicks = 800)
    public static void broadcastOncePerSafeRoom(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos radioPos = new BlockPos(2, 2, 2);
        // El mundo de pruebas persiste: se vacía antes para no heredar la radio (y su transmisión) de otra ejecución.
        helper.setBlock(radioPos, net.minecraft.world.level.block.Blocks.AIR);
        helper.setBlock(radioPos, ModBlocks.SAFE_ROOM_RADIO.get());

        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "radio-listener"));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.setPos(helper.absoluteVec(new Vec3(3.5, 2, 2.5)));
        level.addNewPlayer(p);

        helper.runAfterDelay(150, () -> {
            SafeRoomRadioBlockEntity radio = (SafeRoomRadioBlockEntity) level.getBlockEntity(helper.absolutePos(radioPos));
            String first = radio == null ? null : radio.broadcast();
            String again = radio == null ? null : RadioBroadcasts.broadcast(level, radio, List.of(p));

            BlockPos otherPos = new BlockPos(2, 2, 6);
            helper.setBlock(otherPos, net.minecraft.world.level.block.Blocks.AIR);
            helper.setBlock(otherPos, ModBlocks.SAFE_ROOM_RADIO.get());
            SafeRoomRadioBlockEntity other = (SafeRoomRadioBlockEntity) level.getBlockEntity(helper.absolutePos(otherPos));
            String second = other == null ? null : RadioBroadcasts.broadcast(level, other, List.of(p));
            boolean tuned = done(p, "explore/tuned_in");
            for (int i = 0; i < 5; i++) Achievements.onCrateOpened(p);
            boolean stash = done(p, "survival/stash");
            Achievements.onPinChanged(p, PinType.RIDE);

            helper.assertTrue(radio != null, "no hay radio");
            helper.assertTrue(first != null && RadioBroadcasts.CLIPS.contains(first),
                    "al asegurar el refugio la radio debería haber emitido una transmisión (emitió " + first + ")");
            helper.assertTrue(again == null, "el mismo refugio no debe volver a emitir (emitió " + again + ")");
            helper.assertTrue(second != null && !second.equals(first), "otro refugio debe emitir otra transmisión: " + first + " / " + second);
            helper.assertTrue(tuned, "quien oye la radio debería conseguir el logro Sintonizando");
            helper.assertTrue(stash, "abrir 5 cajas debería dar el logro Despensa llena");

            // Rodeo: 12 segundos montado por un Parásito y sigue en pie.
            helper.runAfterDelay(12 * 20 + 5, () -> {
                Achievements.onPinChanged(p, PinType.NONE);
                boolean rodeo = done(p, "specials/rodeo");
                p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
                helper.setBlock(radioPos, net.minecraft.world.level.block.Blocks.AIR);
                helper.setBlock(otherPos, net.minecraft.world.level.block.Blocks.AIR);
                helper.assertTrue(rodeo, "12 s montado deberían dar el logro Rodeo");
                helper.succeed();
            });
        });
    }

    private static boolean done(ServerPlayer p, String path) {
        Advancement adv = p.server.getAdvancements().getAdvancement(new ResourceLocation(TheAIDirector.MOD_ID, path));
        return adv != null && p.getAdvancements().getOrStartProgress(adv).isDone();
    }
}
