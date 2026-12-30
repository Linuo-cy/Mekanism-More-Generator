package mekmg.fluid;

import mekmg.MekMG;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Liquid forms of the mod's gases (used by Rotary Condensentrator recipes and machines).
 */
public final class MekFluids {

    private MekFluids() {
    }

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, MekMG.MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, MekMG.MODID);

    public static final DeferredHolder<FluidType, FluidType> LIQUID_BENZENE_TYPE = FLUID_TYPES.register("liquid_benzene",
            () -> fluidType("liquid_benzene"));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_BENZENE = FLUIDS.register("liquid_benzene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_BENZENE_TYPE,
                    () -> MekFluids.LIQUID_BENZENE.get(),
                    () -> MekFluids.LIQUID_BENZENE_FLOWING.get()));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_BENZENE_FLOWING = FLUIDS.register("liquid_benzene_flowing",
            () -> new MekFlowingFluid.Flowing(
                    LIQUID_BENZENE_TYPE,
                    () -> MekFluids.LIQUID_BENZENE.get(),
                    () -> MekFluids.LIQUID_BENZENE_FLOWING.get()));

    public static final DeferredHolder<FluidType, FluidType> LIQUID_STYRENE_TYPE = FLUID_TYPES.register("liquid_styrene",
            () -> fluidType("liquid_styrene"));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_STYRENE = FLUIDS.register("liquid_styrene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_STYRENE_TYPE,
                    () -> MekFluids.LIQUID_STYRENE.get(),
                    () -> MekFluids.LIQUID_STYRENE_FLOWING.get()));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_STYRENE_FLOWING = FLUIDS.register("liquid_styrene_flowing",
            () -> new MekFlowingFluid.Flowing(
                    LIQUID_STYRENE_TYPE,
                    () -> MekFluids.LIQUID_STYRENE.get(),
                    () -> MekFluids.LIQUID_STYRENE_FLOWING.get()));

    public static final DeferredHolder<FluidType, FluidType> LIQUID_POLYSTYRENE_TYPE = FLUID_TYPES.register("liquid_polystyrene",
            () -> fluidType("liquid_polystyrene"));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_POLYSTYRENE = FLUIDS.register("liquid_polystyrene",
            () -> new MekFlowingFluid.Source(
                    LIQUID_POLYSTYRENE_TYPE,
                    () -> MekFluids.LIQUID_POLYSTYRENE.get(),
                    () -> MekFluids.LIQUID_POLYSTYRENE_FLOWING.get()));
    public static final DeferredHolder<Fluid, Fluid> LIQUID_POLYSTYRENE_FLOWING = FLUIDS.register("liquid_polystyrene_flowing",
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
