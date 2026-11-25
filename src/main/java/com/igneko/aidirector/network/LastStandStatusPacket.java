package com.igneko.aidirector.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C: estado de la reunión en el círculo de la última resistencia. {@code needed < 0} borra el aviso;
 * {@code ticksLeft < 0} significa que la cuenta atrás no corre (falta alguien). {@code soloPresses}: en solitario,
 * clics dados en la alarma (3 = lobo solitario confirmado); -1 si sois un equipo.
 */
public record LastStandStatusPacket(int inside, int needed, int ticksLeft, int soloPresses) {

    public static LastStandStatusPacket clear() {
        return new LastStandStatusPacket(0, -1, -1, -1);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(inside);
        buf.writeVarInt(needed + 1);
        buf.writeVarInt(ticksLeft + 1);
        buf.writeVarInt(soloPresses + 1);
    }

    public static LastStandStatusPacket decode(FriendlyByteBuf buf) {
        return new LastStandStatusPacket(buf.readVarInt(), buf.readVarInt() - 1, buf.readVarInt() - 1, buf.readVarInt() - 1);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.handleLastStandStatus(this));
        ctx.get().setPacketHandled(true);
    }
}
