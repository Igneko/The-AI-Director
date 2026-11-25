package com.igneko.aidirector.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** S2C: empieza (o corta) la música de la horda final. */
public record LastStandMusicPacket(boolean play) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(play);
    }

    public static LastStandMusicPacket decode(FriendlyByteBuf buf) {
        return new LastStandMusicPacket(buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.handleLastStandMusic(this));
        ctx.get().setPacketHandled(true);
    }
}
