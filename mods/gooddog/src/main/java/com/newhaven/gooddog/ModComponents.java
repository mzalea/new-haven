package com.newhaven.gooddog;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Item data components (1.21.1 uses components, not NBT). The keepsake collar
 * stores a downed dog's identity here so it rides along on the item.
 */
public final class ModComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, GoodDogMod.MOD_ID);

    public static final Supplier<DataComponentType<KeepsakeData>> KEEPSAKE =
            COMPONENTS.registerComponentType("keepsake", builder -> builder
                    .persistent(KeepsakeData.CODEC)
                    .networkSynchronized(KeepsakeData.STREAM_CODEC));

    private ModComponents() {}
}
