package mekmg.network;

import mekmg.MekMG;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** Server -> client: current side configuration of a fuel cell generator. */
public record PacketSyncFuelCellSideConfig(BlockPos pos, int[] config) implements CustomPacketPayload {

    public static final Type<PacketSyncFuelCellSideConfig> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "sync_fuel_cell_side_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncFuelCellSideConfig> STREAM_CODEC =
            StreamCodec.of(PacketSyncFuelCellSideConfig::encode, PacketSyncFuelCellSideConfig::decode);

    @Override
    public @NotNull Type<PacketSyncFuelCellSideConfig> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketSyncFuelCellSideConfig msg) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarIntArray(msg.config);
    }

    public static PacketSyncFuelCellSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSyncFuelCellSideConfig(buf.readBlockPos(), buf.readVarIntArray(12));
    }

    public static void handle(PacketSyncFuelCellSideConfig msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandler.handleSyncFuelCellSideConfig(msg.pos, msg.config));
    }
}
