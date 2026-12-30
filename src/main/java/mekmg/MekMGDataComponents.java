package mekmg;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data components persisted on rotor items and dropped machine block items. */
public final class MekMGDataComponents {

    private MekMGDataComponents() {
    }

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MekMG.MODID);

    public record RotorData(int used, long wear, long point, long carry, long denominator) {
        public static final RotorData EMPTY = new RotorData(0, 0L, 0L, 0L, 0L);

        public static final Codec<RotorData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("used", 0).forGetter(RotorData::used),
                Codec.LONG.optionalFieldOf("wear", 0L).forGetter(RotorData::wear),
                Codec.LONG.optionalFieldOf("point", 0L).forGetter(RotorData::point),
                Codec.LONG.optionalFieldOf("carry", 0L).forGetter(RotorData::carry),
                Codec.LONG.optionalFieldOf("denominator", 0L).forGetter(RotorData::denominator)
        ).apply(instance, RotorData::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, RotorData> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, RotorData::used,
                ByteBufCodecs.VAR_LONG, RotorData::wear,
                ByteBufCodecs.VAR_LONG, RotorData::point,
                ByteBufCodecs.VAR_LONG, RotorData::carry,
                ByteBufCodecs.VAR_LONG, RotorData::denominator,
                RotorData::new
        );
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RotorData>> ROTOR_DATA =
            DATA_COMPONENTS.registerComponentType("rotor_data", builder -> builder
                    .persistent(RotorData.CODEC)
                    .networkSynchronized(RotorData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STORED_ENERGY =
            DATA_COMPONENTS.registerComponentType("stored_energy", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> BRINE_TANK =
            DATA_COMPONENTS.registerComponentType("brine_tank", builder -> builder
                    .persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> WATER_TANK =
            DATA_COMPONENTS.registerComponentType("water_tank", builder -> builder
                    .persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> MACHINE_ITEMS =
            DATA_COMPONENTS.registerComponentType("machine_items", builder -> builder
                    .persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> SIDE_CONFIG =
            DATA_COMPONENTS.registerComponentType("side_config", builder -> builder
                    .persistent(Codec.INT.listOf())
                    .networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChemicalStack>> FUEL_TANK =
            DATA_COMPONENTS.registerComponentType("fuel_tank", builder -> builder
                    .persistent(ChemicalStack.OPTIONAL_CODEC)
                    .networkSynchronized(ChemicalStack.OPTIONAL_STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChemicalStack>> OXYGEN_TANK =
            DATA_COMPONENTS.registerComponentType("oxygen_tank", builder -> builder
                    .persistent(ChemicalStack.OPTIONAL_CODEC)
                    .networkSynchronized(ChemicalStack.OPTIONAL_STREAM_CODEC));
}
