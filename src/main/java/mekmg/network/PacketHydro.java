package mekmg.network;

import mekmg.MekMG;
import mekmg.machine.hydro.HydroStatus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** Read-only telemetry. Do not use vanilla short-sized container properties for FE or lifetime. */
public record PacketHydro(int containerId, HydroStatus status, int energy, int capacity, int generation,
                          int rotorId, int efficiency, int remaining, int life, int sources, int flows,
                          int falls, int cells, int loadPercent) implements CustomPacketPayload {

    public static final Type<PacketHydro> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "hydro_telemetry"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketHydro> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> msg.encode(buf), PacketHydro::decode);

    @Override
    public @NotNull Type<PacketHydro> type() {
        return TYPE;
    }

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

    public static void handle(PacketHydro msg, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandler.hydro(msg));
    }
}
