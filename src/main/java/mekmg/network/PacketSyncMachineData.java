package mekmg.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: full 32-bit machine telemetry for an open OsmoticGeneratorMenu. */
public class PacketSyncMachineData {

    private final int containerId;
    private final int energy;
    private final int energyCapacity;
    private final int brine;
    private final int water;
    private final int tankCapacity;
    private final int progress;
    private final int cycleTicks;
    private final int generationFe;
    private final boolean membraneLocked;

    public PacketSyncMachineData(
            int containerId,
            int energy,
            int energyCapacity,
            int brine,
            int water,
            int tankCapacity,
            int progress,
            int cycleTicks,
            int generationFe,
            boolean membraneLocked) {
        this.containerId = containerId;
        this.energy = energy;
        this.energyCapacity = energyCapacity;
        this.brine = brine;
        this.water = water;
        this.tankCapacity = tankCapacity;
        this.progress = progress;
        this.cycleTicks = cycleTicks;
        this.generationFe = generationFe;
        this.membraneLocked = membraneLocked;
    }

    public static void encode(PacketSyncMachineData msg, FriendlyByteBuf buf) {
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

    public static void handle(PacketSyncMachineData msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandler.handleSyncMachineData(
                        msg.containerId,
                        msg.energy,
                        msg.energyCapacity,
                        msg.brine,
                        msg.water,
                        msg.tankCapacity,
                        msg.progress,
                        msg.cycleTicks,
                        msg.generationFe,
                        msg.membraneLocked)));
        ctx.get().setPacketHandled(true);
    }
}
