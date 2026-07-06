package com.newhaven.gooddog;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/**
 * The keepsake collar (§3.3). Dropped when a bonded dog is downed, carrying its
 * banked identity in a {@link ModComponents#KEEPSAKE} component. Use it (right
 * click) to lay it down and bring the dog back reset-but-whole. The validated
 * revival path is {@link Revival#revive}; the {@code /gooddog revive} command
 * drives the same code for headless/RCON testing.
 */
public class KeepsakeCollarItem extends Item {

    public KeepsakeCollarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.has(ModComponents.KEEPSAKE.get())) {
            return InteractionResultHolder.pass(stack);
        }
        if (level instanceof ServerLevel serverLevel) {
            Optional<Wolf> revived = Revival.revive(serverLevel, stack, player.position());
            if (revived.isPresent()) {
                player.displayClientMessage(Component.translatable(
                        "item.gooddog.keepsake_collar.revived", revived.get().getName()), true);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                return InteractionResultHolder.success(stack);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        KeepsakeData data = stack.get(ModComponents.KEEPSAKE.get());
        if (data != null) {
            String who = data.name().isEmpty() ? "A dog" : data.name();
            tooltip.add(Component.translatable("item.gooddog.keepsake_collar.tooltip",
                    who, data.training().level()));
        }
    }
}
