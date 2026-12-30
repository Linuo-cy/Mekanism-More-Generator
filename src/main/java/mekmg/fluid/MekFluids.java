package mekmg.fluid;

import mekmg.MekMG;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Liquid forms of the mod's gases (used by Rotary Condensentrator recipes and machines).
 */
public final class MekFluids {

    private MekFluids() {
    }

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, MekMG.MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, MekMG.MODID);

    public static final RegistryObject<FluidType> LIQUID_BENZENE_TYPE = FLUID_TYPES.register("liquid_benzene",
            () -> fluidType("liquid_benzene"));
    public static final RegistryObject<Fluid> LIQUID_BENZENE = FLUIDS.register("liquid_benzene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_BENZENE_TYPE,
                    () -> MekFluids.LIQUID_BENZENE.get(),
                    () -> MekFluids.LIQUID_BENZENE_FLOWING.get()));
    public static final RegistryObject<Fluid> LIQUID_BENZENE_FLOWING = FLUIDS.register("liquid_benzene_flowing",
            () -> new MekFlowingFluid.Flowing(
                    LIQUID_BENZENE_TYPE,
                    () -> MekFluids.LIQUID_BENZENE.get(),
                    () -> MekFluids.LIQUID_BENZENE_FLOWING.get()));

    public static final RegistryObject<FluidType> LIQUID_STYRENE_TYPE = FLUID_TYPES.register("liquid_styrene",
            () -> fluidType("liquid_styrene"));
    public static final RegistryObject<Fluid> LIQUID_STYRENE = FLUIDS.register("liquid_styrene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_STYRENE_TYPE,
                    () -> MekFluids.LIQUID_STYRENE.get(),
                    () -> MekFluids.LIQUID_STYRENE_FLOWING.get()));
    public static final RegistryObject<Fluid> LIQUID_STYRENE_FLOWING = FLUIDS.register("liquid_styrene_flowing",
            () -> new MekFlowingFluid.Flowing(
                    LIQUID_STYRENE_TYPE,
                    () -> MekFluids.LIQUID_STYRENE.get(),
                    () -> MekFluids.LIQUID_STYRENE_FLOWING.get()));

    public static final RegistryObject<FluidType> LIQUID_POLYSTYRENE_TYPE = FLUID_TYPES.register("liquid_polystyrene",
            () -> fluidType("liquid_polystyrene"));
    public static final RegistryObject<Fluid> LIQUID_POLYSTYRENE = FLUIDS.register("liquid_polystyrene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_POLYSTYRENE_TYPE,
                    () -> MekFluids.LIQUID_POLYSTYRENE.get(),
                    () -> MekFluids.LIQUID_POLYSTYRENE_FLOWING.get()));
    public static final RegistryObject<Fluid> LIQUID_POLYSTYRENE_FLOWING = FLUIDS.register("liquid_polystyrene_flowing",
            () -> new MekFlowingFluid.Flowing(
                    LIQUID_POLYSTYRENE_TYPE,
                    () -> MekFluids.LIQUID_POLYSTYRENE.get(),
                    () -> MekFluids.LIQUID_POLYSTYRENE_FLOWING.get()));

    private static FluidType fluidType(String name) {
        return new MekFluidType(
                FluidType.Properties.create().descriptionId("fluid." + MekMG.MODID + "." + name),
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "fluid/" + name + "_still"),
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "fluid/" + name + "_flow"));
    }
}
