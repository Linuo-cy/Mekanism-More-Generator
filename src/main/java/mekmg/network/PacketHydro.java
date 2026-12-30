package mekmg.network;

import java.util.function.Supplier;
import mekmg.machine.hydro.HydroStatus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Read-only telemetry. Do not use vanilla short-sized container properties for FE or lifetime. */
public record PacketHydro(int containerId, HydroStatus status, int energy, int capacity, int generation,
                          int rotorId, int efficiency, int remaining, int life, int sources, int flows,
                          int falls, int cells, int loadPercent) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId).writeEnum(status);
        buf.writeVarInt(energy).writeVarInt(capacity).writeVarInt(generation);
        buf.writeVarInt(rotorId).writeVarInt(efficiency).writeVarInt(remaining).writeVarInt(life);
        buf.writeVarInt(sources).writeVarInt(flows).writeVarInt(falls).writeVarInt(cells).writeVarInt(loadPercent);
    }

    public static PacketHydro decode(FriendlyByteBuf b) {
        return new PacketHydro(b.readVarInt(), b.readEnum(HydroStatus.class), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandler.hydro(this)));
        context.get().setPacketHandled(true);
    }
}
