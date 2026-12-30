package mekmg.network;

import mekanism.api.RelativeSide;
import mekmg.MekMG;
import mekmg.machine.FuelCellGeneratorBlockEntity;
import mekmg.machine.FuelCellGeneratorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** Client -> server: change the side configuration of a fuel cell generator. */
public record PacketFuelCellSideConfig(
        BlockPos pos,
        RelativeSide side,
        FuelCellGeneratorBlockEntity.CapabilityType capabilityType,
        FuelCellGeneratorBlockEntity.SideMode mode) implements CustomPacketPayload {

    public static final Type<PacketFuelCellSideConfig> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "fuel_cell_side_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketFuelCellSideConfig> STREAM_CODEC =
            StreamCodec.of(PacketFuelCellSideConfig::encode, PacketFuelCellSideConfig::decode);

    @Override
    public @NotNull Type<PacketFuelCellSideConfig> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketFuelCellSideConfig msg) {
        buf.writeBlockPos(msg.pos);
        buf.writeEnum(msg.side);
        buf.writeEnum(msg.capabilityType);
        buf.writeEnum(msg.mode);
    }

    public static PacketFuelCellSideConfig decode(FriendlyByteBuf buf) {
        return new PacketFuelCellSideConfig(
                buf.readBlockPos(),
                buf.readEnum(RelativeSide.class),
                buf.readEnum(FuelCellGeneratorBlockEntity.CapabilityType.class),
                buf.readEnum(FuelCellGeneratorBlockEntity.SideMode.class));
    }

    public static void handle(PacketFuelCellSideConfig msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sender)) {
                return;
            }
            Level level = sender.level();
            if (!level.isInWorldBounds(msg.pos) || !level.isLoaded(msg.pos)) {
                return;
            }
            if (level.getBlockEntity(msg.pos) instanceof FuelCellGeneratorBlockEntity be
                    && sender.containerMenu instanceof FuelCellGeneratorMenu menu
                    && menu.blockEntity == be
                    && menu.stillValid(sender)) {
                be.setSideMode(msg.side, msg.capabilityType, msg.mode);
            }
        });
    }
}
