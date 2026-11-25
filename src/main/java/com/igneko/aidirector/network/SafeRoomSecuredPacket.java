package com.igneko.aidirector.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** S2C: refugio asegurado (aviso lateral con el candado). {@code checkpoint}: el refugio es ahora el punto de reaparición. */
public record SafeRoomSecuredPacket(boolean checkpoint) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(checkpoint);
    }

    public static SafeRoomSecuredPacket decode(FriendlyByteBuf buf) {
        return new SafeRoomSecuredPacket(buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.handleSafeRoomSecured(this));
        ctx.get().setPacketHandled(true);
    }
}
