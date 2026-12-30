package mekmg.network;

import mekanism.api.RelativeSide;
import mekmg.machine.FuelCellGeneratorBlockEntity;
import mekmg.machine.FuelCellGeneratorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: change the side configuration of a fuel cell generator. */
public class PacketFuelCellSideConfig {

    private final BlockPos pos;
    private final RelativeSide side;
    private final FuelCellGeneratorBlockEntity.CapabilityType type;
    private final FuelCellGeneratorBlockEntity.SideMode mode;

    public PacketFuelCellSideConfig(
            BlockPos pos,
            RelativeSide side,
            FuelCellGeneratorBlockEntity.CapabilityType type,
            FuelCellGeneratorBlockEntity.SideMode mode) {
        this.pos = pos;
        this.side = side;
        this.type = type;
        this.mode = mode;
    }

    public static void encode(PacketFuelCellSideConfig msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeEnum(msg.side);
        buf.writeEnum(msg.type);
        buf.writeEnum(msg.mode);
    }

    public static PacketFuelCellSideConfig decode(FriendlyByteBuf buf) {
        return new PacketFuelCellSideConfig(
                buf.readBlockPos(),
                buf.readEnum(RelativeSide.class),
                buf.readEnum(FuelCellGeneratorBlockEntity.CapabilityType.class),
                buf.readEnum(FuelCellGeneratorBlockEntity.SideMode.class));
    }

    public static void handle(PacketFuelCellSideConfig msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender == null) {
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
                be.setSideMode(msg.side, msg.type, msg.mode);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
