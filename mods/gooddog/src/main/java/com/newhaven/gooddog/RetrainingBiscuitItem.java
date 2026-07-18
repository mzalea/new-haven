package com.newhaven.gooddog;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Feed to your own tamed dog to start the retraining ceremony (§5): the
 * biscuit requests the change, and it completes after one night's sleep at
 * home — career points refunded, learned commands kept. All logic lives in
 * {@link Retraining}, the same path {@code /gooddog retrain} drives.
 */
public class RetrainingBiscuitItem extends Item {

    public RetrainingBiscuitItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player,
                                                  LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Wolf dog) || !dog.isTame() || !dog.isOwnedBy(player)) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide) {
            Retraining.RequestResult result = Retraining.request(dog);
            player.displayClientMessage(Component.translatable(switch (result) {
                case REQUESTED -> "item.gooddog.retraining_biscuit.requested";
                case NO_CAREER -> "item.gooddog.retraining_biscuit.no_career";
                case ALREADY_PENDING -> "item.gooddog.retraining_biscuit.pending";
            }, dog.getName()), true);
            if (result == Retraining.RequestResult.REQUESTED
                    && !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
