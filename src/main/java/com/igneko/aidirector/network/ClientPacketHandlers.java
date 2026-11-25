package com.igneko.aidirector.network;

import com.igneko.aidirector.client.ClientCombatState;
import com.igneko.aidirector.core.survivor.SurvivorCapability;
import com.igneko.aidirector.core.survivor.SurvivorState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Manejadores exclusivos del cliente. Nunca se cargan en un servidor dedicado. */
@OnlyIn(Dist.CLIENT)
final class ClientPacketHandlers {

    private ClientPacketHandlers() {}

    static void handleSurvivorSync(SyncSurvivorPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(msg.entityId());
        if (!(entity instanceof Player player)) return;

        SurvivorCapability.get(player).ifPresent(d -> {
            d.restore(msg.perm(), msg.temp(), msg.state(), msg.incapCount(), msg.bleed(), msg.adrenalineTicks(),
                    msg.reviveProgress(), msg.beingRevived(), msg.limboTicks());
            d.setPin(msg.pinnerId(), msg.pinType());
        });

        // La pose se calcula localmente en cada tick: hay que forzarla también en el cliente.
        boolean lying = msg.state() == SurvivorState.INCAPACITATED || msg.state() == SurvivorState.LIMBO || msg.pinType().lying();
        player.setForcedPose(lying ? Pose.SWIMMING : null);
    }

    static void handleShoveCooldown(ShoveCooldownPacket msg) {
        ClientCombatState.onShove(msg.cooldownTicks(), msg.fatigued());
    }

    static void handleSquad(SquadSyncPacket msg) {
        com.igneko.aidirector.client.ClientSquadState.update(msg.entries());
    }

    static void handleDirectorStatus(DirectorStatusPacket msg) {
        com.igneko.aidirector.client.ClientSquadState.updateStatus(msg);
    }

    static void handleSafeRoomSecured(SafeRoomSecuredPacket msg) {
        com.igneko.aidirector.client.hud.SafeRoomNotification.show(msg.checkpoint());
    }

    static void handleLastStandStatus(LastStandStatusPacket msg) {
        com.igneko.aidirector.client.laststand.LastStandClient.onStatus(msg.inside(), msg.needed(), msg.ticksLeft(), msg.soloPresses());
    }

    static void handleLastStandCinematic(LastStandCinematicPacket msg) {
        com.igneko.aidirector.client.laststand.LastStandClient.start(msg);
    }

    static void handleLastStandMusic(LastStandMusicPacket msg) {
        com.igneko.aidirector.client.laststand.LastStandClient.music(msg.play());
    }

    static void handleRadioBroadcast(RadioBroadcastPacket msg) {
        com.igneko.aidirector.client.radio.RadioBroadcastClient.start(msg.clip());
    }
}
