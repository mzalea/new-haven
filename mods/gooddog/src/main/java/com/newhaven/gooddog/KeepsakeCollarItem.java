package com.newhaven.gooddog;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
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

/**
 * The keepsake collar. Dropped when a registered dog dies, carrying its owner,
 * name, and home in a {@link ModComponents#KEEPSAKE} component. Use it (right
 * click) near the dog's home to bring it back — frail, at one heart, to be fed
 * back up with any meat. Away from home it won't take. The {@code /gooddog
 * revive} command drives the same {@link Revival#revive} path for headless/RCON
 * testing.
 */
public class KeepsakeCollarItem extends Item {

    public KeepsakeCollarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        KeepsakeData data = stack.get(ModComponents.KEEPSAKE.get());
        if (data == null) {
            return InteractionResultHolder.pass(stack);
        }
        if (level instanceof ServerLevel serverLevel) {
            Optional<BlockPos> home = data.home();
            int radius = GoodDogConfig.HOME_REVIVE_RADIUS.get();
            if (home.isPresent()
                    && !ReviveRules.withinHome(player.blockPosition().distSqr(home.get()), radius)) {
                player.displayClientMessage(Component.translatable(
                        "item.gooddog.keepsake_collar.too_far",
                        data.name().isEmpty() ? "The dog" : data.name()), true);
                return InteractionResultHolder.fail(stack);
            }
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
            tooltip.add(Component.translatable("item.gooddog.keepsake_collar.tooltip", who));
        }
    }
}
