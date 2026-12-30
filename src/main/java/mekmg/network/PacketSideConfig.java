package mekmg.network;

import mekanism.api.RelativeSide;
import mekmg.MekMG;
import mekmg.machine.OsmoticGeneratorBlockEntity;
import mekmg.machine.OsmoticGeneratorMenu;
import mekmg.machine.OsmoticGeneratorTier;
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

/** Client -> server: change the side configuration of an osmotic generator. */
public record PacketSideConfig(
        BlockPos pos,
        RelativeSide side,
        OsmoticGeneratorBlockEntity.CapabilityType capabilityType,
        OsmoticGeneratorBlockEntity.SideMode mode) implements CustomPacketPayload {

    public static final Type<PacketSideConfig> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "side_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSideConfig> STREAM_CODEC =
            StreamCodec.of(PacketSideConfig::encode, PacketSideConfig::decode);

    @Override
    public @NotNull Type<PacketSideConfig> type() {
        return TYPE;
    }

    public static void encode(FriendlyByteBuf buf, PacketSideConfig msg) {
        buf.writeBlockPos(msg.pos);
        buf.writeEnum(msg.side);
        buf.writeEnum(msg.capabilityType);
        buf.writeEnum(msg.mode);
    }

    public static PacketSideConfig decode(FriendlyByteBuf buf) {
        return new PacketSideConfig(
                buf.readBlockPos(),
                buf.readEnum(RelativeSide.class),
                buf.readEnum(OsmoticGeneratorBlockEntity.CapabilityType.class),
                buf.readEnum(OsmoticGeneratorBlockEntity.SideMode.class));
    }

    public static void handle(PacketSideConfig msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sender)) {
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
                be.setSideMode(msg.side, msg.capabilityType, msg.mode);
            }
        });
    }
}
