package com.igneko.aidirector.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * S2C: arranca la cinemática de la última resistencia. Lleva el centro de la alarma, la puerta, la
 * dirección hacia ella y, por superviviente, dónde está durante el saludo y en la línea de defensa.
 */
public record LastStandCinematicPacket(double cx, double cy, double cz, double doorX, double doorY, double doorZ,
                                       double dirX, double dirZ, int fightSeconds, List<Member> members) {

    public record Member(int entityId, String name, double sx, double sy, double sz, float syaw,
                         double dx, double dy, double dz, float dyaw) {}

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(cx).writeDouble(cy).writeDouble(cz);
        buf.writeDouble(doorX).writeDouble(doorY).writeDouble(doorZ);
        buf.writeDouble(dirX).writeDouble(dirZ);
        buf.writeVarInt(fightSeconds);
        buf.writeVarInt(members.size());
        for (Member m : members) {
            buf.writeVarInt(m.entityId());
            buf.writeUtf(m.name(), 64);
            buf.writeDouble(m.sx()).writeDouble(m.sy()).writeDouble(m.sz()).writeFloat(m.syaw());
            buf.writeDouble(m.dx()).writeDouble(m.dy()).writeDouble(m.dz()).writeFloat(m.dyaw());
        }
    }

    public static LastStandCinematicPacket decode(FriendlyByteBuf buf) {
        double cx = buf.readDouble(), cy = buf.readDouble(), cz = buf.readDouble();
        double doorX = buf.readDouble(), doorY = buf.readDouble(), doorZ = buf.readDouble();
        double dirX = buf.readDouble(), dirZ = buf.readDouble();
        int fight = buf.readVarInt();
        int n = Math.min(buf.readVarInt(), 16);
        List<Member> members = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            members.add(new Member(buf.readVarInt(), buf.readUtf(64),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat()));
        }
        return new LastStandCinematicPacket(cx, cy, cz, doorX, doorY, doorZ, dirX, dirZ, fight, members);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.handleLastStandCinematic(this));
        ctx.get().setPacketHandled(true);
    }
}
