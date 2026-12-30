package mekmg.network;

import mekmg.machine.FuelCellGeneratorBlockEntity;
import mekmg.machine.FuelCellGeneratorMenu;
import mekmg.machine.OsmoticGeneratorBlockEntity;
import mekmg.machine.OsmoticGeneratorMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Client-only packet handlers isolated from common packet classes to prevent dedicated server classloading issues. */
public final class ClientPacketHandler {

    private ClientPacketHandler() {
    }

    public static void hydro(PacketHydro data) {
        Player player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof mekmg.machine.hydro.HydroGeneratorMenu menu) {
            menu.sync(data);
        }
    }

    public static void handleSyncSideConfig(BlockPos pos, int[] config) {
        Level clientLevel = Minecraft.getInstance().level;
        if (clientLevel != null && clientLevel.isLoaded(pos)
                && clientLevel.getBlockEntity(pos) instanceof OsmoticGeneratorBlockEntity be) {
            be.loadSideConfig(config);
        }
    }

    public static void handleSyncMachineData(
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
        Player player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof OsmoticGeneratorMenu menu
                && menu.containerId == containerId) {
            menu.applySyncedData(energy, energyCapacity, brine, water, tankCapacity,
                    progress, cycleTicks, generationFe, membraneLocked);
        }
    }

    public static void handleSyncFuelCellSideConfig(BlockPos pos, int[] config) {
        Level clientLevel = Minecraft.getInstance().level;
        if (clientLevel != null && clientLevel.isLoaded(pos)
                && clientLevel.getBlockEntity(pos) instanceof FuelCellGeneratorBlockEntity be) {
            be.loadSideConfig(config);
        }
    }

    public static void handleSyncFuelCellData(
            int containerId,
            int energy,
            int energyCapacity,
            @Nullable ResourceLocation fuelChemicalId,
            long fuelAmount,
            long oxygenAmount,
            long tankCapacity,
            int progress,
            int cycleTicks,
            int generationFe,
            boolean membraneLocked,
            FuelCellGeneratorBlockEntity.Status status) {
        Player player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof FuelCellGeneratorMenu menu
                && menu.containerId == containerId) {
            menu.applySyncedData(energy, energyCapacity, fuelChemicalId, fuelAmount, oxygenAmount,
                    tankCapacity, progress, cycleTicks, generationFe, membraneLocked, status);
        }
    }
}
