package com.newhaven.backpack;

import com.mojang.logging.LogUtils;
import com.mrcrayfish.backpacked.core.ModSyncedDataKeys;
import com.mrcrayfish.backpacked.item.BackpackItem;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Entry point for New Haven Backpack — moves MrCrayfish's Backpacked backpack into the Curios "back"
 * slot. The actual repoint is one Mixin ({@link com.newhaven.backpack.mixin.BackpackHelperMixin}); this
 * class supplies the two things a Mixin can't: the {@link CuriosCapability#ITEM} binding that makes the
 * backpack a valid curio, and a one-time migration of already-equipped backpacks into the slot on login.
 */
@Mod(NewHavenBackpack.MOD_ID)
public final class NewHavenBackpack {

    public static final String MOD_ID = "newhaven_backpack";
    /** Set once a player's legacy backpack has been moved, so migration never runs twice. */
    private static final String MIGRATED_TAG = "newhaven_backpack:migrated";

    private static final Logger LOGGER = LogUtils.getLogger();

    public NewHavenBackpack(IEventBus modBus, ModContainer container) {
        modBus.addListener(this::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(this::migrateOnLogin);
        NeoForge.EVENT_BUS.addListener(this::keepElytraOffChest);
    }

    /**
     * Server-authoritative backstop for the "elytra is worn in the back slot, not the chestplate slot"
     * rule. The {@code ArmorSlot}/{@code ElytraItem#use} mixins refuse to <em>place</em> an elytra in the
     * chest slot, but those checks also run client-side — a player on an out-of-date client could still
     * drop one in, and only the server can undo it. Whenever an elytra lands in a player's chest slot we
     * pop it straight back into their inventory (dropping at their feet if full), so it can never be worn
     * — or flown from — the armour slot regardless of client version. Setting the slot empty re-fires this
     * event with an empty {@code getTo()}, which the elytra guard below ignores, so there is no recursion.
     */
    private void keepElytraOffChest(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EquipmentSlot.CHEST || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack chest = event.getTo();
        if (!(chest.getItem() instanceof ElytraItem)) {
            return;
        }
        ItemStack evicted = chest.copy();
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        if (!player.getInventory().add(evicted)) {
            player.drop(evicted, false);
        }
    }

    /**
     * Binds {@link BackpackCurio} to every Backpacked backpack item so Curios treats it as a curio
     * (the slot itself is granted via data/newhaven_backpack/curios/entities/back.json and the item is
     * tagged #curios:back so it passes the slot's tag validator). Runs after registries are frozen, so
     * every backpack item — including any added by addons — is present to iterate.
     */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        int count = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof BackpackItem) {
                event.registerItem(CuriosCapability.ITEM, (stack, ctx) -> new BackpackCurio(stack), item);
                count++;
            }
        }
        LOGGER.info("[newhaven-backpack] registered Curios back-slot capability for {} backpack item(s)", count);
    }

    /**
     * Moves a pre-existing equipped backpack (stored in Backpacked's legacy synced-data keys, which the
     * repoint Mixin no longer reads) into the Curios back slot the first time a player logs in after the
     * update. Idempotent: the legacy keys are cleared once read, so it never double-fires; a player with
     * nothing equipped is a no-op. If the back slot is somehow already occupied, the legacy backpack is
     * handed back to the player's inventory rather than overwritten, so nothing is ever lost.
     */
    private void migrateOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        IDynamicStackHandler handler = BackSlotStacks.handler(player);
        if (handler == null || handler.getSlots() < 1) {
            // Curios inventory not resolvable yet — leave the legacy keys untouched and retry next login.
            return;
        }

        ItemStack legacy = takeLegacyBackpack(player);
        if (legacy.isEmpty()) {
            return;
        }

        if (handler.getStackInSlot(0).isEmpty()) {
            handler.setStackInSlot(0, legacy);
        } else if (!player.getInventory().add(legacy)) {
            player.drop(legacy, false);
        }
        player.getPersistentData().putBoolean(MIGRATED_TAG, true);
        LOGGER.info("[newhaven-backpack] migrated an equipped backpack into the Curios back slot for {}",
                player.getGameProfile().getName());
    }

    /**
     * Reads and clears Backpacked's legacy equipped-stack storage: the plural {@code BACKPACKS} list
     * (the live store pre-update) and the singular {@code BACKPACK} fallback. Clearing them is what makes
     * migration idempotent and stops the backpack from "double-existing" once it lives in the Curios slot.
     */
    private static ItemStack takeLegacyBackpack(ServerPlayer player) {
        ItemStack found = ItemStack.EMPTY;

        NonNullList<ItemStack> plural = ModSyncedDataKeys.BACKPACKS.getValue(player);
        if (plural != null) {
            for (ItemStack stack : plural) {
                if (!stack.isEmpty()) {
                    found = stack.copy();
                    break;
                }
            }
            ModSyncedDataKeys.BACKPACKS.setValue(player,
                    NonNullList.withSize(Math.max(1, plural.size()), ItemStack.EMPTY));
        }

        if (found.isEmpty()) {
            ItemStack singular = ModSyncedDataKeys.BACKPACK.getValue(player);
            if (singular != null && !singular.isEmpty()) {
                found = singular.copy();
                ModSyncedDataKeys.BACKPACK.setValue(player, ItemStack.EMPTY);
            }
        }

        return found;
    }
}
