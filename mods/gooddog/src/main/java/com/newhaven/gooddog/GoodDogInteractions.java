package com.newhaven.gooddog;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Hands-on interaction with your own Good Dog:
 * <ul>
 *   <li><b>Shears</b> → dismiss it back to the wild, freeing a pack slot. The
 *       first shear opens a clickable confirm ([Release] / [Keep]); clicking
 *       either resolves it, or a second shear within the window also confirms.</li>
 * </ul>
 * A dog's home is its owner's bed (see {@link Homecoming}) — there's nothing to
 * set by hand. Plain right-click still does vanilla sit/stand.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogInteractions {

    /** owner UUID → the dog they were asked to dismiss + the tick the prompt lapses. In-memory only. */
    private record Pending(UUID dogEntityId, Component dogName, long expires) {}

    private static final Map<UUID, Pending> DISMISS_ARMED = new ConcurrentHashMap<>();
    private static final long CONFIRM_TICKS = 200; // 10 s to answer the prompt

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof Wolf dog)
                || !dog.isTame() || !dog.isOwnedBy(player)
                || !event.getItemStack().is(Items.SHEARS)) {
            return;
        }
        // Claim the interaction on both sides so vanilla shear never fires.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (player instanceof ServerPlayer owner
                && dog.getData(ModAttachments.DOG_ID).isPresent()) {
            armDismiss(owner, dog);
        }
    }

    /** First shear opens the clickable confirm; a second shear on the same dog commits. */
    private static void armDismiss(ServerPlayer owner, Wolf dog) {
        long now = dog.level().getGameTime();
        Pending armed = DISMISS_ARMED.get(owner.getUUID());
        if (armed != null && armed.dogEntityId().equals(dog.getUUID()) && now <= armed.expires()) {
            confirmDismiss(owner);
            return;
        }
        DISMISS_ARMED.put(owner.getUUID(), new Pending(dog.getUUID(), DogNames.of(dog), now + CONFIRM_TICKS));
        Component yes = Component.translatable("gooddog.dismiss_yes").withStyle(style -> style
                .withColor(ChatFormatting.GREEN).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/gooddog dismiss confirm"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Send this dog back to the wild"))));
        Component keep = Component.translatable("gooddog.dismiss_keep").withStyle(style -> style
                .withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/gooddog dismiss keep"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Keep this dog"))));
        owner.sendSystemMessage(Component.translatable("gooddog.dismiss_prompt", DogNames.of(dog))
                .withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("  ")).append(yes)
                .append(Component.literal(" ")).append(keep));
    }

    /** [Release] click (or a confirming second shear). True if a dog was actually dismissed. */
    static boolean confirmDismiss(ServerPlayer owner) {
        Pending armed = DISMISS_ARMED.remove(owner.getUUID());
        if (armed == null) {
            return false;
        }
        if (owner.level().getGameTime() > armed.expires()) {
            owner.displayClientMessage(Component.translatable("gooddog.dismiss_expired", armed.dogName())
                    .withStyle(ChatFormatting.GRAY), false);
            return false;
        }
        if (owner.serverLevel().getEntity(armed.dogEntityId()) instanceof Wolf dog
                && dog.isTame() && dog.isOwnedBy(owner)) {
            Component name = DogNames.of(dog);
            PackRoster.dismissToWild(owner, dog);
            owner.sendSystemMessage(Component.translatable("gooddog.dismissed", name)
                    .withStyle(ChatFormatting.GRAY));
            return true;
        }
        return false;
    }

    /** [Keep] click — clears the pending prompt, dog stays. */
    static void keepDog(ServerPlayer owner) {
        Pending armed = DISMISS_ARMED.remove(owner.getUUID());
        Component name = armed != null ? armed.dogName() : Component.translatable("gooddog.your_dog");
        owner.sendSystemMessage(Component.translatable("gooddog.kept", name)
                .withStyle(ChatFormatting.GREEN));
    }

    private GoodDogInteractions() {}
}
