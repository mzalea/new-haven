package com.newhaven.followers;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * Every roster write goes through here, so the cap and the entity link are
 * enforced in one place. The roster is the truth; the entity's
 * {@link FollowerLink} is a copy kept in step by these writes and by
 * {@link Homecoming#reconcile}.
 */
public final class Roster {

    public enum Register { JOINED_PARTY, STAYING, ALREADY }

    public enum Mode { PARTY, STAY, PARTY_FULL, NOT_YOURS }

    public enum Recover { STARTED, NO_SUCH_FOLLOWER, IS_AWAY, STILL_LOADED }

    /**
     * A newly tamed or adopted animal joins the roster. It walks with the owner
     * while the party has room; otherwise it stays where it stands. Never refuses.
     */
    public static Register register(ServerPlayer owner, Follower f) {
        if (f.link().isPresent()) {
            return Register.ALREADY;
        }
        Mob mob = f.mob();
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        int cap = FollowersConfig.MAX_PARTY.get();
        boolean party = PartyRules.canJoin(roster.partyCount(), cap);
        FollowerMode mode = party ? FollowerMode.PARTY : FollowerMode.STAY;
        String name = mob.hasCustomName() ? mob.getCustomName().getString() : "";
        FollowerSlot slot = FollowerSlot.fresh(UUID.randomUUID(), EntityType.getKey(mob.getType()).toString(),
                name, mode, here(mob), mob.getUUID());
        owner.setData(FollowerAttachments.ROSTER, roster.withSlot(slot));
        f.link(Optional.of(slot.link()));
        FollowerGoals.apply(f);
        int partyNow = roster.partyCount() + (party ? 1 : 0);
        owner.displayClientMessage(party
                ? Text.joinedParty(FollowerNames.of(mob), partyNow, cap)
                : Text.staysHere(FollowerNames.of(mob), cap), true);
        return party ? Register.JOINED_PARTY : Register.STAYING;
    }

    /** Switch a follower's mode. Joining the party is the only cap-gated move. */
    public static Mode setMode(ServerPlayer owner, Follower f, FollowerMode mode) {
        Optional<FollowerLink> link = f.link();
        if (link.isEmpty() || !f.isOwnedBy(owner)) {
            return Mode.NOT_YOURS;
        }
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        Optional<FollowerSlot> slot = roster.byId(link.get().followerId());
        if (slot.isEmpty()) {
            return Mode.NOT_YOURS;
        }
        Mob mob = f.mob();
        int cap = FollowersConfig.MAX_PARTY.get();
        if (mode == FollowerMode.PARTY) {
            if (slot.get().inParty()) {
                return Mode.PARTY;
            }
            if (!PartyRules.canJoin(roster.partyCount(), cap)) {
                owner.displayClientMessage(Text.partyFull(roster.partyCount(), cap), true);
                return Mode.PARTY_FULL;
            }
            FollowerSlot next = slot.get().withMode(FollowerMode.PARTY, Optional.empty());
            owner.setData(FollowerAttachments.ROSTER, roster.withSlot(next));
            f.link(Optional.of(next.link()));
            f.setSitting(false);
            owner.displayClientMessage(Text.joinedParty(FollowerNames.of(mob), roster.partyCount() + 1, cap), true);
            return Mode.PARTY;
        }
        FollowerSlot next = slot.get().withMode(FollowerMode.STAY, Optional.of(here(mob)));
        owner.setData(FollowerAttachments.ROSTER, roster.withSlot(next));
        f.link(Optional.of(next.link()));
        mob.getNavigation().stop();
        owner.displayClientMessage(Text.willStay(FollowerNames.of(mob)), true);
        return Mode.STAY;
    }

    /** Runaway: flip the slot to AWAY with the follower's saved body. Idempotent. */
    public static void markAway(ServerPlayer owner, Follower f, long returnDay) {
        Optional<FollowerLink> link = f.link();
        if (link.isEmpty()) {
            return;
        }
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        Optional<FollowerSlot> slot = roster.byId(link.get().followerId());
        if (slot.isEmpty() || slot.get().isAway()) {
            return;
        }
        Mob mob = f.mob();
        String name = mob.hasCustomName() ? mob.getCustomName().getString() : slot.get().name();
        owner.setData(FollowerAttachments.ROSTER,
                roster.withSlot(slot.get().withName(name).awayUntil(returnDay, Optional.of(snapshot(f)))));
    }

    /**
     * The follower's full saved entity data, UUID included, so {@link Homecoming}
     * can load the same animal back in. The leash is dropped (the post is nowhere
     * near the bed) and so is any rider.
     */
    public static CompoundTag snapshot(Follower f) {
        CompoundTag body = f.mob().saveWithoutId(new CompoundTag());
        body.remove("leash");
        body.remove("Passengers");
        return body;
    }

    /** Homecoming: point the slot at the entity back in the world, staying at the bed. */
    public static void markHome(ServerPlayer owner, UUID id, UUID entity, GlobalPos bed) {
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        roster.byId(id).ifPresent(slot ->
                owner.setData(FollowerAttachments.ROSTER, roster.withSlot(slot.cameHome(entity, bed))));
    }

    /** Keep a live follower's link and goals in step with its slot. */
    static void sync(FollowerSlot slot, Follower f) {
        FollowerLink expected = slot.link();
        if (!f.link().map(expected::equals).orElse(false)) {
            f.link(Optional.of(expected));
        }
        FollowerGoals.apply(f);
    }

    /** Dismiss back to the wild: free the slot and untame the animal. */
    public static void dismissToWild(ServerPlayer owner, Follower f) {
        f.link().ifPresent(link -> {
            owner.setData(FollowerAttachments.ROSTER,
                    owner.getData(FollowerAttachments.ROSTER).without(link.followerId()));
            FollowerArchive.get(owner.server).remove(link.followerId());
        });
        f.link(Optional.empty());
        FollowerGoals.restore(f);
        f.untame();
        f.mob().setCustomName(null);
    }

    /**
     * An op's fix for a follower lost to something other than a runaway: send it
     * AWAY, due now, carrying its last archived copy ({@link FollowerArchive}), and
     * bring it home at once. Refuses while it is loaded anywhere or already away.
     * With no archived copy it comes home as a fresh animal with its name.
     */
    public static Recover recover(ServerPlayer owner, String name) {
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        Optional<FollowerSlot> slot = roster.byName(name);
        if (slot.isEmpty()) {
            return Recover.NO_SUCH_FOLLOWER;
        }
        if (slot.get().isAway()) {
            return Recover.IS_AWAY;
        }
        if (slot.get().entityUuid()
                .map(u -> FollowerArchive.findLoaded(owner.server, u) != null).orElse(false)) {
            return Recover.STILL_LOADED;
        }
        owner.setData(FollowerAttachments.ROSTER, roster.withSlot(slot.get().awayUntil(
                0L, FollowerArchive.get(owner.server).get(slot.get().id()))));
        Homecoming.bringHomeNow(owner, slot.get().id());
        return Recover.STARTED;
    }

    private static GlobalPos here(Mob mob) {
        return GlobalPos.of(mob.level().dimension(), mob.blockPosition());
    }

    private Roster() {}
}
