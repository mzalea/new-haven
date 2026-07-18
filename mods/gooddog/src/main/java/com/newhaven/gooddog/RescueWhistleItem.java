package com.newhaven.gooddog;

import com.newhaven.gooddog.trail.LeadHome;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The rescue whistle (§5 C3, §5.5): a ritual object. Blowing it flags you as
 * lost, and dogs with ★Lead Home can be sent to find you — tracking is
 * consent-only, so this whistle IS the consent. Carrying one means your dogs
 * can always find you; blowing it just to watch your dog come find you is
 * the moment the mod is good.
 */
public class RescueWhistleItem extends Item {

    public RescueWhistleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) {
            LeadHome.blowWhistle(player.getUUID(), player.blockPosition(), level.getGameTime());
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.0f, 1.8f);
            player.displayClientMessage(
                    Component.translatable("item.gooddog.rescue_whistle.blown"), true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
