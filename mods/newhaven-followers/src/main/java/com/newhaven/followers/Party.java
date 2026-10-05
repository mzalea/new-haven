package com.newhaven.followers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;

public final class Party {

    public enum Join { JOINED, FULL, ALREADY }

    public static void onTame(AnimalTameEvent event) {
        if (!(event.getTamer() instanceof ServerPlayer owner)) {
            return;
        }
        Followers.of(event.getAnimal()).ifPresent(f -> {
            if (join(owner, f) == Join.FULL) {
                f.anchor(Optional.of(here(f.mob())));
                FollowerGoals.apply(f);
                owner.displayClientMessage(Text.staysHere(Text.name(f.mob()), cap()), true);
            }
        });
    }

    public static Join join(ServerPlayer owner, Follower f) {
        List<UUID> party = owner.getData(FollowerAttachments.PARTY);
        UUID id = f.mob().getUUID();
        if (party.contains(id)) {
            return Join.ALREADY;
        }
        if (party.size() >= cap()) {
            return Join.FULL;
        }
        List<UUID> next = new ArrayList<>(party);
        next.add(id);
        owner.setData(FollowerAttachments.PARTY, List.copyOf(next));
        f.anchor(Optional.empty());
        f.setSitting(false);
        FollowerGoals.apply(f);
        owner.displayClientMessage(Text.joinedParty(Text.name(f.mob()), next.size(), cap()), true);
        return Join.JOINED;
    }

    public static void stay(ServerPlayer owner, Follower f) {
        remove(owner, f.mob().getUUID());
        f.anchor(Optional.of(here(f.mob())));
        f.mob().getNavigation().stop();
        FollowerGoals.apply(f);
        owner.displayClientMessage(Text.willStay(Text.name(f.mob())), true);
    }

    public static int count(ServerPlayer owner) {
        return owner.getData(FollowerAttachments.PARTY).size();
    }

    public static boolean inParty(ServerPlayer owner, Mob mob) {
        return owner.getData(FollowerAttachments.PARTY).contains(mob.getUUID());
    }

    public static boolean walking(Follower f) {
        return onlineOwner(f).map(owner -> inParty(owner, f.mob())).orElse(false);
    }

    public static Optional<ServerPlayer> onlineOwner(Follower f) {
        MinecraftServer server = f.mob().level().getServer();
        if (server == null) {
            return Optional.empty();
        }
        return f.ownerUuid().map(id -> server.getPlayerList().getPlayer(id));
    }

    static void remove(ServerPlayer owner, UUID id) {
        List<UUID> party = owner.getData(FollowerAttachments.PARTY);
        if (party.contains(id)) {
            owner.setData(FollowerAttachments.PARTY, party.stream().filter(u -> !u.equals(id)).toList());
        }
    }

    static int cap() {
        return FollowersConfig.MAX_PARTY.get();
    }

    static GlobalPos here(Mob mob) {
        return GlobalPos.of(mob.level().dimension(), mob.blockPosition());
    }

    private Party() {}
}
