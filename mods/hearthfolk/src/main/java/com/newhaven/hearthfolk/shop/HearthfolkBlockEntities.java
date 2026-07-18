package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkMod;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Block-entity type registration for the shop stand. */
public final class HearthfolkBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, HearthfolkMod.MOD_ID);

    public static final Supplier<BlockEntityType<ShopStandBlockEntity>> SHOP_STAND =
            BLOCK_ENTITIES.register("shop_stand", () -> BlockEntityType.Builder
                    .of(ShopStandBlockEntity::new, HearthfolkBlocks.SHOP_STAND.get())
                    .build(null));

    private HearthfolkBlockEntities() {}
}
