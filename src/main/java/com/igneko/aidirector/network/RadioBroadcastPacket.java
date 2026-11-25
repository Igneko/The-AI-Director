package com.igneko.aidirector.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** S2C: la radio del refugio emite la transmisión de campo {@code clip} (audio + subtítulos). */
public record RadioBroadcastPacket(String clip) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(clip, 64);
    }

    public static RadioBroadcastPacket decode(FriendlyByteBuf buf) {
        return new RadioBroadcastPacket(buf.readUtf(64));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.handleRadioBroadcast(this));
        ctx.get().setPacketHandled(true);
    }
}
