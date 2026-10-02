package com.newhaven.followers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Carries dogs over from the gooddog mod this one replaces. NeoForge drops
 * attachment data whose type is not registered, so the old {@code gooddog:roster}
 * and {@code gooddog:dog_id} types are registered here, under the old namespace on
 * purpose, read once, converted and removed. Home dogs join the party while it has
 * room (gooddog's cap was 3, the same as the default here); the rest stay at their
 * old home spot; away dogs stay away and come home as usual. The old pending and
 * archive files are folded into the new ones on server start. Once every active
 * player has logged in once this class can go.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class LegacyGoodDog {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "gooddog");

    /** gooddog's {@code DogSlot}, field for field. */
    public record LegacyDogSlot(UUID dogId, String name, Optional<GlobalPos> home, FollowerStatus status,
                                Optional<UUID> lastEntityUuid, long returnDay, Optional<CompoundTag> body) {

        public static final Codec<LegacyDogSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("dog_id").forGetter(LegacyDogSlot::dogId),
                Codec.STRING.optionalFieldOf("name", "").forGetter(LegacyDogSlot::name),
                GlobalPos.CODEC.optionalFieldOf("home").forGetter(LegacyDogSlot::home),
                FollowerStatus.CODEC.optionalFieldOf("status", FollowerStatus.HOME).forGetter(LegacyDogSlot::status),
                UUIDUtil.CODEC.optionalFieldOf("last_entity").forGetter(LegacyDogSlot::lastEntityUuid),
                Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(LegacyDogSlot::returnDay),
                CompoundTag.CODEC.optionalFieldOf("body").forGetter(LegacyDogSlot::body)
        ).apply(i, LegacyDogSlot::new));
    }

    public static final Supplier<AttachmentType<List<LegacyDogSlot>>> ROSTER =
            ATTACHMENTS.register("roster", () -> AttachmentType
                    .<List<LegacyDogSlot>>builder(() -> List.of())
                    .serialize(LegacyDogSlot.CODEC.listOf())
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<Optional<UUID>>> DOG_ID =
            ATTACHMENTS.register("dog_id", () -> AttachmentType
                    .<Optional<UUID>>builder(Optional::empty)
                    .serialize(UUIDUtil.CODEC.optionalFieldOf("id").codec())
                    .build());

    private static final String WOLF = "minecraft:wolf";

    /** Convert a player's old pack into follower slots. Returns how many moved. */
    public static int migrate(ServerPlayer owner) {
        if (!owner.hasData(ROSTER.get())) {
            return 0;
        }
        List<LegacyDogSlot> legacy = owner.getData(ROSTER.get());
        FollowerRoster roster = owner.getData(FollowerAttachments.ROSTER);
        int cap = FollowersConfig.MAX_PARTY.get();
        int moved = 0;
        for (LegacyDogSlot dog : legacy) {
            if (roster.byId(dog.dogId()).isPresent()) {
                continue;
            }
            boolean party = dog.status() == FollowerStatus.HOME && PartyRules.canJoin(roster.partyCount(), cap);
            roster = roster.withSlot(new FollowerSlot(dog.dogId(), WOLF, dog.name(),
                    party ? FollowerMode.PARTY : FollowerMode.STAY,
                    party ? Optional.empty() : dog.home(),
                    dog.status(), dog.lastEntityUuid(), dog.returnDay(), dog.body()));
            moved++;
        }
        owner.setData(FollowerAttachments.ROSTER, roster);
        owner.removeData(ROSTER.get());
        if (moved > 0) {
            NewHavenFollowersMod.LOGGER.info("migrated {} gooddog slot(s) for {}", moved, owner.getGameProfile().getName());
            owner.sendSystemMessage(Text.migrated());
        }
        return moved;
    }

    /**
     * Convert a wolf's old back-pointer into a link. Its mode comes from the
     * owner's roster when they're online; otherwise PARTY, which reconcile
     * corrects within a second of the owner logging in.
     */
    public static void migrate(Entity entity) {
        if (!entity.hasData(DOG_ID.get())) {
            return;
        }
        Optional<UUID> dogId = entity.getData(DOG_ID.get());
        entity.removeData(DOG_ID.get());
        if (dogId.isEmpty()) {
            return;
        }
        Followers.of(entity).ifPresent(f -> {
            FollowerLink link = new FollowerLink(dogId.get(), FollowerMode.PARTY, Optional.empty());
            if (entity.level().getServer() != null) {
                for (UUID ownerUuid : f.ownerUuid().stream().toList()) {
                    ServerPlayer owner = entity.level().getServer().getPlayerList().getPlayer(ownerUuid);
                    if (owner != null) {
                        link = owner.getData(FollowerAttachments.ROSTER).byId(dogId.get())
                                .map(FollowerSlot::link).orElse(link);
                    }
                }
            }
            f.link(Optional.of(link));
        });
    }

    /** Fold gooddog's pending queue and archive into ours, once, on server start. */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        migrateWorldData(event.getServer());
    }

    public static void migrateWorldData(MinecraftServer server) {
        DimensionDataStorage storage = server.overworld().getDataStorage();
        Pending oldPending = storage.get(Pending.factory(), "gooddog_pending");
        if (oldPending != null) {
            int moved = Pending.get(server).absorb(oldPending);
            if (moved > 0) {
                NewHavenFollowersMod.LOGGER.info("migrated {} pending gooddog runaway(s)", moved);
            }
        }
        FollowerArchive oldArchive = storage.get(FollowerArchive.factory(), "gooddog_archive");
        if (oldArchive != null) {
            int added = FollowerArchive.get(server).absorb(oldArchive);
            if (added > 0) {
                NewHavenFollowersMod.LOGGER.info("migrated {} archived gooddog dog(s)", added);
            }
        }
    }

    private LegacyGoodDog() {}
}
