package com.newhaven.gooddog.trail;

import com.newhaven.gooddog.ModAttachments;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * The courier saddlebag (§5 C2): five slots, persistent on the dog, openable
 * while the dog walks with you — social logistics and extra pockets are the
 * same bag. Backed by an attachment; every mutation path (the hopper-layout
 * menu a player opens, the {@code /gooddog saddlebag} debug verbs, the
 * death spill) reads and writes the same {@link ItemContainerContents}.
 */
public final class Saddlebag {

    public static final int SIZE = 5;

    /** A live view over the attachment: writes back on every change. */
    public static SimpleContainer container(Wolf dog) {
        SimpleContainer container = new SimpleContainer(SIZE) {
            @Override
            public void setChanged() {
                super.setChanged();
                List<ItemStack> items = new ArrayList<>(SIZE);
                for (int i = 0; i < SIZE; i++) {
                    items.add(getItem(i));
                }
                dog.setData(ModAttachments.SADDLEBAG, ItemContainerContents.fromItems(items));
            }
        };
        ItemContainerContents contents = dog.getData(ModAttachments.SADDLEBAG);
        for (int i = 0; i < Math.min(SIZE, contents.getSlots()); i++) {
            container.setItem(i, contents.getStackInSlot(i).copy());
        }
        return container;
    }

    /** Open the bag for a player — the hopper layout is exactly five slots. */
    public static void open(Wolf dog, Player player) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new HopperMenu(id, inventory, container(dog)),
                Component.translatable("gui.gooddog.saddlebag", dog.getName())));
    }

    /** Everything in the bag, for status lines and delivery messages. */
    public static List<ItemStack> items(Wolf dog) {
        ItemContainerContents contents = dog.getData(ModAttachments.SADDLEBAG);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < contents.getSlots(); i++) {
            ItemStack stack = contents.getStackInSlot(i);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    /** Add a stack to the first free slot; returns false when the bag is full. */
    public static boolean add(Wolf dog, ItemStack stack) {
        SimpleContainer container = container(dog);
        for (int i = 0; i < SIZE; i++) {
            if (container.getItem(i).isEmpty()) {
                container.setItem(i, stack);
                container.setChanged();
                return true;
            }
        }
        return false;
    }

    /** Spill the bag on death (closes the Phase 3 satchel-drop stub). */
    public static void spill(Wolf dog, ServerLevel level) {
        for (ItemStack stack : items(dog)) {
            ItemEntity drop = new ItemEntity(level,
                    dog.getX(), dog.getY() + 0.2, dog.getZ(), stack.copy());
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        dog.setData(ModAttachments.SADDLEBAG, ItemContainerContents.EMPTY);
    }

    private Saddlebag() {}
}
