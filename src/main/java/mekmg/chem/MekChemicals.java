package mekmg.chem;

import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalBuilder;
import mekmg.MekMG;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom Mekanism chemicals added by this mod:
 * one infuse-type chemical (fluorine) and eight gaseous chemicals.
 * Fuel attributes and gaseous flags are declared via Mekanism 10.7 data maps and tags.
 */
public final class MekChemicals {

    private MekChemicals() {
    }

    public static final DeferredRegister<Chemical> CHEMICALS =
            DeferredRegister.create(MekanismAPI.CHEMICAL_REGISTRY_NAME, MekMG.MODID);

    // Infuse-type chemical
    public static final DeferredHolder<Chemical, Chemical> FLUORINE = CHEMICALS.register("fluorine",
            () -> new Chemical(ChemicalBuilder.infuseType().tint(0xA8D53D)));

    // Gaseous chemicals
    public static final DeferredHolder<Chemical, Chemical> BENZENE = CHEMICALS.register("benzene",
            () -> new Chemical(ChemicalBuilder.builder().tint(0xD9A441)));
    /**
     * Alkylation intermediate between benzene and styrene.
     * Fuel values are defined in data/mekanism/data_maps/mekanism/chemical/chemical_attribute_fuel.json.
     */
    public static final DeferredHolder<Chemical, Chemical> ETHYLBENZENE = CHEMICALS.register("ethylbenzene",
            () -> new Chemical(ChemicalBuilder.builder().tint(0xD8BC7A)));
    public static final DeferredHolder<Chemical, Chemical> STYRENE = CHEMICALS.register("styrene",
            () -> new Chemical(ChemicalBuilder.builder().tint(0xC9B458)));
    public static final DeferredHolder<Chemical, Chemical> POLYSTYRENE = CHEMICALS.register("polystyrene",
            () -> new Chemical(ChemicalBuilder.builder().tint(0xE0DCD2)));
    public static final DeferredHolder<Chemical, Chemical> CHLOROSULFURIC_ACID = CHEMICALS.register("chlorosulfuric_acid",
            () -> new Chemical(ChemicalBuilder.builder().tint(0xC7D2B0)));
    public static final DeferredHolder<Chemical, Chemical> LIQUEFIED_COAL = CHEMICALS.register("liquefied_coal",
            () -> new Chemical(ChemicalBuilder.builder().tint(0x3B2A1E)));
    public static final DeferredHolder<Chemical, Chemical> COAL_SLURRY = CHEMICALS.register("coal_slurry",
            () -> new Chemical(ChemicalBuilder.builder().tint(0x4A4038)));
    public static final DeferredHolder<Chemical, Chemical> HYDROGEN_RICH_SOLVENT = CHEMICALS.register("hydrogen_rich_solvent",
            () -> new Chemical(ChemicalBuilder.builder().tint(0x8FB8D8)));
}
