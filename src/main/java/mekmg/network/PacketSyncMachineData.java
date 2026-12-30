package mekmg.network;

import mekmg.MekMG;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** Server -> client: full 32-bit machine telemetry for an open OsmoticGeneratorMenu. */
public record PacketSyncMachineData(
        int containerId,
        int energy,
        int energyCapacity,
        int brine,
        int water,
        int tankCapacity,
        int progress,
        int cycleTicks,
        int generationFe,
        boolean membraneLocked) implements CustomPacketPayload {

    public static final Type<PacketSyncMachineData> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "sync_machine_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncMachineData> STREAM_CODEC =
            StreamCodec.of(PacketSyncMachineData::encode, PacketSyncMachineData::decode);

    @Override
    public @NotNull Type<PacketSyncMachineData> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketSyncMachineData msg) {
        buf.writeInt(msg.containerId);
        buf.writeInt(msg.energy);
        buf.writeInt(msg.energyCapacity);
        buf.writeInt(msg.brine);
        buf.writeInt(msg.water);
        buf.writeInt(msg.tankCapacity);
        buf.writeInt(msg.progress);
        buf.writeInt(msg.cycleTicks);
        buf.writeInt(msg.generationFe);
        buf.writeBoolean(msg.membraneLocked);
    }

    public static PacketSyncMachineData decode(FriendlyByteBuf buf) {
        return new PacketSyncMachineData(
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readBoolean());
    }

    public static void handle(PacketSyncMachineData msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandler.handleSyncMachineData(
                msg.containerId,
                msg.energy,
                msg.energyCapacity,
                msg.brine,
                msg.water,
                msg.tankCapacity,
                msg.progress,
                msg.cycleTicks,
                msg.generationFe,
                msg.membraneLocked));
    }
}
