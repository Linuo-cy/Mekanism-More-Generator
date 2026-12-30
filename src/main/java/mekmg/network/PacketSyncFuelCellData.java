package mekmg.network;

import mekmg.MekMG;
import mekmg.machine.FuelCellGeneratorBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Server -> client: live telemetry for an open FuelCellGeneratorMenu. */
public record PacketSyncFuelCellData(
        int containerId,
        int energy,
        int energyCapacity,
        @Nullable ResourceLocation fuelChemicalId,
        long fuelAmount,
        long oxygenAmount,
        long tankCapacity,
        int progress,
        int cycleTicks,
        int generationFe,
        boolean membraneLocked,
        FuelCellGeneratorBlockEntity.Status status) implements CustomPacketPayload {

    public static final Type<PacketSyncFuelCellData> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "sync_fuel_cell_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncFuelCellData> STREAM_CODEC =
            StreamCodec.of(PacketSyncFuelCellData::encode, PacketSyncFuelCellData::decode);

    @Override
    public @NotNull Type<PacketSyncFuelCellData> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketSyncFuelCellData msg) {
        buf.writeInt(msg.containerId);
        buf.writeInt(msg.energy);
        buf.writeInt(msg.energyCapacity);
        buf.writeBoolean(msg.fuelChemicalId != null);
        if (msg.fuelChemicalId != null) {
            buf.writeResourceLocation(msg.fuelChemicalId);
        }
        buf.writeLong(msg.fuelAmount);
        buf.writeLong(msg.oxygenAmount);
        buf.writeLong(msg.tankCapacity);
        buf.writeInt(msg.progress);
        buf.writeInt(msg.cycleTicks);
        buf.writeInt(msg.generationFe);
        buf.writeBoolean(msg.membraneLocked);
        buf.writeEnum(msg.status);
    }

    public static PacketSyncFuelCellData decode(FriendlyByteBuf buf) {
        int containerId = buf.readInt();
        int energy = buf.readInt();
        int energyCapacity = buf.readInt();
        ResourceLocation fuelId = buf.readBoolean() ? buf.readResourceLocation() : null;
        long fuelAmount = buf.readLong();
        long oxygenAmount = buf.readLong();
        long tankCapacity = buf.readLong();
        int progress = buf.readInt();
        int cycleTicks = buf.readInt();
        int generationFe = buf.readInt();
        boolean membraneLocked = buf.readBoolean();
        FuelCellGeneratorBlockEntity.Status status = buf.readEnum(FuelCellGeneratorBlockEntity.Status.class);
        return new PacketSyncFuelCellData(containerId, energy, energyCapacity, fuelId,
                fuelAmount, oxygenAmount, tankCapacity, progress, cycleTicks,
                generationFe, membraneLocked, status);
    }

    public static void handle(PacketSyncFuelCellData msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandler.handleSyncFuelCellData(
                msg.containerId,
                msg.energy,
                msg.energyCapacity,
                msg.fuelChemicalId,
                msg.fuelAmount,
                msg.oxygenAmount,
                msg.tankCapacity,
                msg.progress,
                msg.cycleTicks,
                msg.generationFe,
                msg.membraneLocked,
                msg.status));
    }
}
