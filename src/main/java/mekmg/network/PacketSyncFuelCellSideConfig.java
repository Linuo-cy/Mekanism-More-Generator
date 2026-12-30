package mekmg.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: current side configuration of a fuel cell generator. */
public class PacketSyncFuelCellSideConfig {

    private final BlockPos pos;
    private final int[] config;

    public PacketSyncFuelCellSideConfig(BlockPos pos, int[] config) {
        this.pos = pos;
        this.config = config;
    }

    public static void encode(PacketSyncFuelCellSideConfig msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarIntArray(msg.config);
    }

    public static PacketSyncFuelCellSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSyncFuelCellSideConfig(buf.readBlockPos(), buf.readVarIntArray(12));
    }

    public static void handle(PacketSyncFuelCellSideConfig msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandler.handleSyncFuelCellSideConfig(msg.pos, msg.config)));
        ctx.get().setPacketHandled(true);
    }
}
