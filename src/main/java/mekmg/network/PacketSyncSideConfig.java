package mekmg.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: current side configuration of an osmotic generator. */
public class PacketSyncSideConfig {

    private final BlockPos pos;
    private final int[] config;

    public PacketSyncSideConfig(BlockPos pos, int[] config) {
        this.pos = pos;
        this.config = config;
    }

    public static void encode(PacketSyncSideConfig msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarIntArray(msg.config);
    }

    public static PacketSyncSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSyncSideConfig(buf.readBlockPos(), buf.readVarIntArray(18));
    }

    public static void handle(PacketSyncSideConfig msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandler.handleSyncSideConfig(msg.pos, msg.config)));
        ctx.get().setPacketHandled(true);
    }
}
