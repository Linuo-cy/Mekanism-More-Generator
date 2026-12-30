package mekmg.chem;

import mekanism.api.MekanismAPI;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasBuilder;
import mekanism.api.chemical.gas.attribute.GasAttributes;
import mekanism.api.chemical.infuse.InfuseType;
import mekanism.api.chemical.infuse.InfuseTypeBuilder;
import mekanism.api.math.FloatingLong;
import mekmg.MekMG;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom Mekanism chemicals added by this mod:
 * one infuse type (fluorine) and eight gases.
 */
public final class MekChemicals {

    private MekChemicals() {
    }

    public static final DeferredRegister<Gas> GASES = DeferredRegister.create(MekanismAPI.GAS_REGISTRY_NAME, MekMG.MODID);
    public static final DeferredRegister<InfuseType> INFUSE_TYPES = DeferredRegister.create(MekanismAPI.INFUSE_TYPE_REGISTRY_NAME, MekMG.MODID);

    // Infuse types
    public static final RegistryObject<InfuseType> FLUORINE = INFUSE_TYPES.register("fluorine",
            () -> new InfuseType(InfuseTypeBuilder.builder().tint(0xA8D53D)));

    // Gases (in Mekanism 1.20.1, GasAttributes.Fuel takes (burnTicks, totalEnergyDensityPerMB = burnTicks * energyPerTick))
    public static final RegistryObject<Gas> BENZENE = GASES.register("benzene",
            () -> new Gas(GasBuilder.builder().tint(0xD9A441)
                    .with(new GasAttributes.Fuel(40, FloatingLong.createConst(40L * 850L)))));
    /**
     * Alkylation intermediate between benzene and styrene.
     * <p>
     * Lower heating value is nearly identical to benzene in reality (ethylbenzene 43.0 MJ/kg vs benzene 42.3 MJ/kg), so the per-tick energy
     * rate is kept just above benzene's 850 J/t, while the burn duration sits between benzene (40) and styrene (50).
     */
    public static final RegistryObject<Gas> ETHYLBENZENE = GASES.register("ethylbenzene",
            () -> new Gas(GasBuilder.builder().tint(0xD8BC7A)
                    .with(new GasAttributes.Fuel(45, FloatingLong.createConst(45L * 870L)))));
    public static final RegistryObject<Gas> STYRENE = GASES.register("styrene",
            () -> new Gas(GasBuilder.builder().tint(0xC9B458)
                    .with(new GasAttributes.Fuel(50, FloatingLong.createConst(50L * 700L)))));
    public static final RegistryObject<Gas> POLYSTYRENE = GASES.register("polystyrene",
            () -> new Gas(GasBuilder.builder().tint(0xE0DCD2)));
    public static final RegistryObject<Gas> CHLOROSULFURIC_ACID = GASES.register("chlorosulfuric_acid",
            () -> new Gas(GasBuilder.builder().tint(0xC7D2B0)));
    public static final RegistryObject<Gas> LIQUEFIED_COAL = GASES.register("liquefied_coal",
            () -> new Gas(GasBuilder.builder().tint(0x3B2A1E)
                    .with(new GasAttributes.Fuel(80, FloatingLong.createConst(80L * 2175L)))));
    public static final RegistryObject<Gas> COAL_SLURRY = GASES.register("coal_slurry",
            () -> new Gas(GasBuilder.builder().tint(0x4A4038)));
    public static final RegistryObject<Gas> HYDROGEN_RICH_SOLVENT = GASES.register("hydrogen_rich_solvent",
            () -> new Gas(GasBuilder.builder().tint(0x8FB8D8)));
}
