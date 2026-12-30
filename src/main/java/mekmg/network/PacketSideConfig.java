package mekmg.network;

import mekanism.api.RelativeSide;
import mekmg.machine.OsmoticGeneratorBlockEntity;
import mekmg.machine.OsmoticGeneratorMenu;
import mekmg.machine.OsmoticGeneratorTier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: change the side configuration of an osmotic generator. */
public class PacketSideConfig {

    private final BlockPos pos;
    private final RelativeSide side;
    private final OsmoticGeneratorBlockEntity.CapabilityType type;
    private final OsmoticGeneratorBlockEntity.SideMode mode;

    public PacketSideConfig(
            BlockPos pos,
            RelativeSide side,
            OsmoticGeneratorBlockEntity.CapabilityType type,
            OsmoticGeneratorBlockEntity.SideMode mode) {
        this.pos = pos;
        this.side = side;
        this.type = type;
        this.mode = mode;
    }

    public static void encode(PacketSideConfig msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeEnum(msg.side);
        buf.writeEnum(msg.type);
        buf.writeEnum(msg.mode);
    }

    public static PacketSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSideConfig(
                buf.readBlockPos(),
                buf.readEnum(RelativeSide.class),
                buf.readEnum(OsmoticGeneratorBlockEntity.CapabilityType.class),
                buf.readEnum(OsmoticGeneratorBlockEntity.SideMode.class));
    }

    public static void handle(PacketSideConfig msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender == null) {
                return;
            }
            Level level = sender.level();
            if (!level.isInWorldBounds(msg.pos) || !level.isLoaded(msg.pos)) {
                return;
            }
            if (level.getBlockEntity(msg.pos) instanceof OsmoticGeneratorBlockEntity be
                    && be.tier == OsmoticGeneratorTier.NORMAL
                    && sender.containerMenu instanceof OsmoticGeneratorMenu menu
                    && menu.blockEntity == be
                    && menu.stillValid(sender)) {
                be.setSideMode(msg.side, msg.type, msg.mode);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
