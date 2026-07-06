package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.SkillTree;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Feed to your own tamed wolf to refund its skill points and forget its
 * skills, so it can be retrained. Simple item: all logic lives in
 * {@link SkillTree#reset}, the same path {@code /gooddog reset} uses.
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
            SkillTree.reset(dog);
            player.displayClientMessage(
                    Component.translatable("item.gooddog.retraining_biscuit.used",
                            dog.getName()), true);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
