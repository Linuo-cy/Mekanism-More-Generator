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

/** Server -> client: current side configuration of an osmotic generator. */
public record PacketSyncSideConfig(BlockPos pos, int[] config) implements CustomPacketPayload {

    public static final Type<PacketSyncSideConfig> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "sync_side_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncSideConfig> STREAM_CODEC =
            StreamCodec.of(PacketSyncSideConfig::encode, PacketSyncSideConfig::decode);

    @Override
    public @NotNull Type<PacketSyncSideConfig> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketSyncSideConfig msg) {
        buf.writeBlockPos(msg.pos);
        buf.writeVarIntArray(msg.config);
    }

    public static PacketSyncSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSyncSideConfig(buf.readBlockPos(), buf.readVarIntArray(18));
    }

    public static void handle(PacketSyncSideConfig msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandler.handleSyncSideConfig(msg.pos, msg.config));
    }
}
