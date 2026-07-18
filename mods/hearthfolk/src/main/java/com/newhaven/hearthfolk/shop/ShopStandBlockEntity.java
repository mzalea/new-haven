package com.newhaven.hearthfolk.shop;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The shop stand's storage and claim (spec §3.3). Deliberately dumb and
 * version-stable per Law 6 — it holds contents and an owner, nothing behavioral.
 * All economy logic lives server-side around it.
 *
 * <p><b>Protection is structural, not policed.</b> This BE never exposes an
 * {@code IItemHandler} capability, so hoppers and vanilla automation cannot pull
 * from it, and there is no player-facing extraction path — interacting only
 * shows the wares. Goods leave only through {@link #removeSoldResult} on a
 * completed trade. That deletes the theft-detection problem entirely (§3.3).
 */
public class ShopStandBlockEntity extends BlockEntity {

    /** Stand depth is gated by prosperity elsewhere; this is the hard ceiling. */
    public static final int SLOTS = 9;

    @Nullable
    private UUID owner;
    @Nullable
    private ResourceLocation role;

    private final ItemStackHandler contents = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            ShopStandBlockEntity.this.setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
            }
        }
    };

    public ShopStandBlockEntity(BlockPos pos, BlockState state) {
        super(HearthfolkBlockEntities.SHOP_STAND.get(), pos, state);
    }

    // --- claim -----------------------------------------------------------

    public boolean isClaimed() {
        return owner != null;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    @Nullable
    public ResourceLocation role() {
        return role;
    }

    public boolean isOwner(UUID candidate) {
        return owner != null && owner.equals(candidate);
    }

    /**
     * Claim an unclaimed stand. Returns true if this villager now owns it
     * (either it was free, or they already owned it). A claimed stand cannot be
     * taken from its owner.
     */
    public boolean claim(UUID villager, ResourceLocation forRole) {
        if (owner == null) {
            owner = villager;
            role = forRole;
            setChanged();
            return true;
        }
        return owner.equals(villager);
    }

    /** Release the claim (owner death / stand removed). Never an error (Law 4). */
    public void releaseClaim() {
        owner = null;
        role = null;
        setChanged();
    }

    // --- stock -----------------------------------------------------------

    /** Deposit a stack, returning whatever didn't fit. */
    public ItemStack deposit(ItemStack stack) {
        ItemStack remaining = stack.copy();
        for (int slot = 0; slot < contents.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = contents.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    /** Total count of a given item across the stand. */
    public int countOf(ItemStack like) {
        int total = 0;
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack in = contents.getStackInSlot(slot);
            if (ItemStack.isSameItemSameComponents(in, like)) {
                total += in.getCount();
            }
        }
        return total;
    }

    public boolean isEmpty() {
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            if (!contents.getStackInSlot(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Remove up to {@code result.getCount()} of the sold item — the effect of a
     * completed trade (§3.4). Returns the number actually removed (may be less
     * than requested if the stand ran low, which is fine: offers are rebuilt
     * from real contents on interact).
     */
    public int removeSoldResult(ItemStack result) {
        int toRemove = result.getCount();
        int removed = 0;
        for (int slot = 0; slot < contents.getSlots() && toRemove > 0; slot++) {
            ItemStack in = contents.getStackInSlot(slot);
            if (ItemStack.isSameItemSameComponents(in, result)) {
                int take = Math.min(in.getCount(), toRemove);
                contents.extractItem(slot, take, false);
                toRemove -= take;
                removed += take;
            }
        }
        return removed;
    }

    /** Read-only handle for building offers and dropping on break. */
    public ItemStackHandler contents() {
        return contents;
    }

    // --- persistence + sync ---------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("contents", contents.serializeNBT(registries));
        if (owner != null) {
            tag.putUUID("owner", owner);
        }
        if (role != null) {
            tag.putString("role", role.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("contents")) {
            contents.deserializeNBT(registries, tag.getCompound("contents"));
        }
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        role = tag.contains("role") ? ResourceLocation.tryParse(tag.getString("role")) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Contents as a plain container, for dropping when the stand is removed. */
    public SimpleContainer asDroppableContainer() {
        SimpleContainer c = new SimpleContainer(contents.getSlots());
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            c.setItem(slot, contents.getStackInSlot(slot));
        }
        return c;
    }
}
