package com.igneko.aidirector.network;

import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** Canal de red único del mod. Todo paquete S2C es informativo; el servidor es la autoridad. */
public final class ModNetwork {

    private static final String PROTOCOL = "9";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TheAIDirector.MOD_ID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static int nextId = 0;

    private ModNetwork() {}

    /** ¿Tiene el jugador una conexión abierta a la que enviar paquetes? (no la tiene al desconectarse ni en las pruebas) */
    public static boolean reachable(net.minecraft.server.level.ServerPlayer player) {
        return player.connection != null && player.connection.connection.isConnected();
    }

    /** Envía un paquete a un jugador si tiene conexión (no la tienen los jugadores de las pruebas). */
    public static void sendTo(net.minecraft.server.level.ServerPlayer player, Object packet) {
        if (reachable(player)) CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void register() {
        CHANNEL.messageBuilder(SyncSurvivorPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncSurvivorPacket::encode)
                .decoder(SyncSurvivorPacket::decode)
                .consumerMainThread(SyncSurvivorPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShoveCooldownPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShoveCooldownPacket::encode)
                .decoder(ShoveCooldownPacket::decode)
                .consumerMainThread(ShoveCooldownPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShoveRequestPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShoveRequestPacket::encode)
                .decoder(ShoveRequestPacket::decode)
                .consumerMainThread(ShoveRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(SquadSyncPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SquadSyncPacket::encode)
                .decoder(SquadSyncPacket::decode)
                .consumerMainThread(SquadSyncPacket::handle)
                .add();
        CHANNEL.messageBuilder(DirectorStatusPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DirectorStatusPacket::encode)
                .decoder(DirectorStatusPacket::decode)
                .consumerMainThread(DirectorStatusPacket::handle)
                .add();
        CHANNEL.messageBuilder(UseHoldPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UseHoldPacket::encode)
                .decoder(UseHoldPacket::decode)
                .consumerMainThread(UseHoldPacket::handle)
                .add();
        CHANNEL.messageBuilder(RadioBroadcastPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RadioBroadcastPacket::encode)
                .decoder(RadioBroadcastPacket::decode)
                .consumerMainThread(RadioBroadcastPacket::handle)
                .add();
        CHANNEL.messageBuilder(SafeRoomSecuredPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SafeRoomSecuredPacket::encode)
                .decoder(SafeRoomSecuredPacket::decode)
                .consumerMainThread(SafeRoomSecuredPacket::handle)
                .add();
        CHANNEL.messageBuilder(LastStandStatusPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LastStandStatusPacket::encode)
                .decoder(LastStandStatusPacket::decode)
                .consumerMainThread(LastStandStatusPacket::handle)
                .add();
        CHANNEL.messageBuilder(LastStandCinematicPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LastStandCinematicPacket::encode)
                .decoder(LastStandCinematicPacket::decode)
                .consumerMainThread(LastStandCinematicPacket::handle)
                .add();
        CHANNEL.messageBuilder(LastStandMusicPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LastStandMusicPacket::encode)
                .decoder(LastStandMusicPacket::decode)
                .consumerMainThread(LastStandMusicPacket::handle)
                .add();
    }
}
