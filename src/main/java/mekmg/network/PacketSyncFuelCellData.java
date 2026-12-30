package mekmg.network;

import mekmg.machine.FuelCellGeneratorBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** Server -> client: live telemetry for an open FuelCellGeneratorMenu. */
public class PacketSyncFuelCellData {

    private final int containerId;
    private final int energy;
    private final int energyCapacity;
    private final @Nullable ResourceLocation fuelGasId;
    private final long fuelAmount;
    private final long oxygenAmount;
    private final long tankCapacity;
    private final int progress;
    private final int cycleTicks;
    private final int generationFe;
    private final boolean membraneLocked;
    private final FuelCellGeneratorBlockEntity.Status status;

    public PacketSyncFuelCellData(
            int containerId,
            int energy,
            int energyCapacity,
            @Nullable ResourceLocation fuelGasId,
            long fuelAmount,
            long oxygenAmount,
            long tankCapacity,
            int progress,
            int cycleTicks,
            int generationFe,
            boolean membraneLocked,
            FuelCellGeneratorBlockEntity.Status status) {
        this.containerId = containerId;
        this.energy = energy;
        this.energyCapacity = energyCapacity;
        this.fuelGasId = fuelGasId;
        this.fuelAmount = fuelAmount;
        this.oxygenAmount = oxygenAmount;
        this.tankCapacity = tankCapacity;
        this.progress = progress;
        this.cycleTicks = cycleTicks;
        this.generationFe = generationFe;
        this.membraneLocked = membraneLocked;
        this.status = status;
    }

    public static void encode(PacketSyncFuelCellData msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.containerId);
        buf.writeInt(msg.energy);
        buf.writeInt(msg.energyCapacity);
        buf.writeBoolean(msg.fuelGasId != null);
        if (msg.fuelGasId != null) {
            buf.writeResourceLocation(msg.fuelGasId);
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
        ResourceLocation fuelGasId = buf.readBoolean() ? buf.readResourceLocation() : null;
        long fuelAmount = buf.readLong();
        long oxygenAmount = buf.readLong();
        long tankCapacity = buf.readLong();
        int progress = buf.readInt();
        int cycleTicks = buf.readInt();
        int generationFe = buf.readInt();
        boolean membraneLocked = buf.readBoolean();
        FuelCellGeneratorBlockEntity.Status status = buf.readEnum(FuelCellGeneratorBlockEntity.Status.class);
        return new PacketSyncFuelCellData(containerId, energy, energyCapacity, fuelGasId,
                fuelAmount, oxygenAmount, tankCapacity, progress, cycleTicks,
                generationFe, membraneLocked, status);
    }

    public static void handle(PacketSyncFuelCellData msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandler.handleSyncFuelCellData(
                        msg.containerId,
                        msg.energy,
                        msg.energyCapacity,
                        msg.fuelGasId,
                        msg.fuelAmount,
                        msg.oxygenAmount,
                        msg.tankCapacity,
                        msg.progress,
                        msg.cycleTicks,
                        msg.generationFe,
                        msg.membraneLocked,
                        msg.status)));
        ctx.get().setPacketHandled(true);
    }
}
