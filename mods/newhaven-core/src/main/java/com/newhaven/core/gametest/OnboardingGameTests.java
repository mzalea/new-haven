package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.newhaven.core.CalendarEvents;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.OnboardingStats;
import com.newhaven.core.WaypointCreatedPayload;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim;
import dev.ftb.mods.ftbquests.quest.task.StatTask;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundAwardStatsPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Opt-in pinned FTB gate. Real ServerPlayer/command/stats/FTB objects; only transport is headless. */
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class OnboardingGameTests {
    @GameTest(templateNamespace = "newhaven_onboarding", template = "newhavencoregametests.arena")
    public void waypointPayloadOnlyCompletesRewardFreeWaypoint(GameTestHelper helper) {
        var player = player(helper, new ArrayList<>());
        var file = ServerQuestFile.INSTANCE;
        var team = team(file, player);
        var task = (StatTask) file.getTask(0x20001102L);
        var quest = file.getQuest(0x20000102L);
        helper.assertTrue(quest.getRewards().isEmpty(), "client observation must have no reward");
        file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
        helper.assertFalse(team.isCompleted(task), "no creation observation means no completion");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            WaypointCreatedPayload.STREAM_CODEC.encode(buffer, WaypointCreatedPayload.INSTANCE);
            helper.assertTrue(buffer.readableBytes() == 0, "client cannot select a stat, quest or amount");
            var payload = WaypointCreatedPayload.STREAM_CODEC.decode(buffer);
            var context = (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(
                    IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("player")) return player;
                        throw new UnsupportedOperationException(method.getName());
                    });
            WaypointCreatedPayload.handle(payload, context);
            WaypointCreatedPayload.handle(payload, context);
        } finally {
            buffer.release();
        }
        helper.assertTrue(player.getStats().getValue(Stats.CUSTOM.get(OnboardingStats.WAYPOINT_CREATED.get())) == 1,
                "duplicate observations are idempotent");
        helper.assertTrue(player.getStats().getValue(Stats.CUSTOM.get(OnboardingStats.HELP_VIEWED.get())) == 0,
                "waypoint observation cannot award welcome bread");
        file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
        helper.assertTrue(team.isCompleted(task) && team.isCompleted(quest), "FTB resolves waypoint stat");
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 0, "no bread for waypoint");

        // Old checkbox completion has the same task ID and remains complete without a new observation.
        var oldPlayer = player(helper, new ArrayList<>());
        var legacy = team(file, oldPlayer);
        legacy.setProgress(task, 1);
        var restored = team(file, oldPlayer);
        restored.deserializeNBT(legacy.serializeNBT());
        file.withPlayerContext(oldPlayer, () -> task.submitTask(restored, oldPlayer, ItemStack.EMPTY));
        helper.assertTrue(restored.isCompleted(task), "existing completed task progress must never reset");
        helper.succeed();
    }

    @GameTest(templateNamespace = "newhaven_onboarding", template = "newhavencoregametests.arena")
    public void dawnOnlyCountsWhenMessageIsSent(GameTestHelper helper) throws ReflectiveOperationException {
        var server = helper.getLevel().getServer();
        var player = player(helper, new ArrayList<>());
        var level = server.overworld();
        long dayTime = level.getDayTime();
        boolean enabled = NewHavenCoreConfig.CALENDAR_ENABLED.get();
        boolean daily = NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.get();
        var calendar = Stats.CUSTOM.get(OnboardingStats.CALENDAR_SEEN.get());
        // GameTest has no sockets/login flow. Supply only the live player-list fixture used by
        // the real tick broadcast; do not replace CalendarEvents or the ServerPlayer stat logic.
        var playersField = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
        playersField.setAccessible(true);
        @SuppressWarnings("unchecked")
        var online = (List<ServerPlayer>) playersField.get(server.getPlayerList());
        NewHavenCoreConfig.CALENDAR_ENABLED.set(true);
        NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.set(false);
        online.add(player);
        level.setDayTime(dayTime + 24000);
        helper.runAfterDelay(25, () -> {
            try {
                helper.assertTrue(player.getStats().getValue(calendar) == 0, "disabled dawn must not count");
                NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.set(true);
                level.setDayTime(dayTime + 48000);
            } catch (RuntimeException error) {
                online.remove(player);
                NewHavenCoreConfig.CALENDAR_ENABLED.set(enabled);
                NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.set(daily);
                level.setDayTime(dayTime);
                throw error;
            }
            helper.runAfterDelay(25, () -> {
                try {
                    helper.assertTrue(player.getStats().getValue(calendar) == 1, "actual dawn broadcast must count");
                    helper.succeed();
                } finally {
                    online.remove(player);
                    NewHavenCoreConfig.CALENDAR_ENABLED.set(enabled);
                    NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.set(daily);
                    level.setDayTime(dayTime);
                }
            });
        });
    }

    @GameTest(templateNamespace = "newhaven_onboarding", template = "newhavencoregametests.arena")
    public void commandStatsQuestRewardAndPersistence(GameTestHelper helper) throws Exception {
        var server = helper.getLevel().getServer();
        var file = ServerQuestFile.INSTANCE;
        helper.assertTrue(file != null, "pinned FTB must actually be loaded");
        var welcome = file.getQuest(0x20000101L);
        helper.assertTrue(welcome != null, "shipped Getting Settled fixture must load");
        var task = (StatTask) file.getTask(0x20001101L);
        var reward = (ItemReward) file.getReward(0x20002101L);
        helper.assertTrue(reward.getAutoClaimType() == RewardAutoClaim.ENABLED, "FTB must decode auto-claim");
        helper.assertFalse(reward.isTeamReward(), "bread claim must remain per-player across teams");
        helper.assertTrue(reward.getItem().is(Items.BREAD) && reward.getCount() == 4, "exactly four bread");

        List<Packet<?>> packets = new ArrayList<>();
        var player = player(helper, packets);
        var team = team(file, player);
        var stat = Stats.CUSTOM.get(OnboardingStats.HELP_VIEWED.get());
        helper.assertTrue(BuiltInRegistries.CUSTOM_STAT.get(OnboardingStats.HELP_VIEWED.getId())
                == OnboardingStats.HELP_VIEWED.get(), "stat value must be registered, not just interned by StatType");
        file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
        helper.assertFalse(team.isCompleted(welcome), "no action must mean no welcome completion");
        var dispatcher = server.getCommands().getDispatcher();
        var source = player.createCommandSourceStack().withPermission(0);
        dispatcher.execute("help color", source);
        helper.assertTrue(player.getStats().getValue(stat) == 0, "lookup must not count as root help");
        helper.assertTrue(dispatcher.execute("help", source) == 1, "real root command executes");
        helper.assertTrue(player.getStats().getValue(stat) == 1, "real ServerPlayer awards registered stat");
        file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
        helper.assertTrue(team.isCompleted(task) && team.isCompleted(welcome), "FTB resolves stat and completes stable IDs");
        helper.assertTrue(team.isRewardClaimed(player.getUUID(), reward), "FTB auto-claim records existing reward ID");
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, "auto-claim actually gives four bread");
        dispatcher.execute("help", source);
        file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
        team.checkAutoCompletion(welcome);
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, "repeat help must not duplicate bread");

        // Real vanilla packet codec and disk stats loader catch unregistered stat failures.
        player.getStats().sendStats(player);
        var sent = packets.stream().filter(ClientboundAwardStatsPacket.class::isInstance)
                .map(ClientboundAwardStatsPacket.class::cast).findFirst().orElseThrow();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            ClientboundAwardStatsPacket.STREAM_CODEC.encode(buffer, sent);
            var decoded = ClientboundAwardStatsPacket.STREAM_CODEC.decode(buffer);
            helper.assertTrue(decoded.stats().getInt(stat) == 1, "stat packet round trip");
        } finally {
            buffer.release();
        }
        player.getStats().save();
        var statsFile = server.getWorldPath(LevelResource.PLAYER_STATS_DIR)
                .resolve(player.getUUID() + ".json").toFile();
        var restoredStats = new ServerStatsCounter(server, statsFile);
        helper.assertTrue(restoredStats.getValue(stat) == 1, "vanilla stat survives disk save/reload");

        var restored = team(file, player);
        restored.deserializeNBT(team.serializeNBT());
        restored.checkAutoCompletion(welcome);
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, "reload must not re-grant");
        helper.assertTrue(restored.isRewardClaimed(player.getUUID(), reward), "old claim survives FTB NBT reload");
        var party = team(file, player, UUID.randomUUID());
        party.mergeData(restored); // FTB's player -> party path
        party.checkAutoCompletion(welcome);
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, "party join must not re-grant");
        var personal = team(file, player);
        personal.mergeClaimedRewards(party); // FTB's party -> player path (persistence mixin)
        personal.saveIfChanged();
        var reloadedPersonal = team(file, player);
        var savedPersonal = SNBT.read(server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA)
                .resolve(personal.getTeamId() + ".snbt"));
        helper.assertTrue(savedPersonal != null, "team-leave mixin must schedule a real disk save");
        reloadedPersonal.deserializeNBT(savedPersonal);
        file.withPlayerContext(player, () -> task.submitTask(reloadedPersonal, player, ItemStack.EMPTY));
        reloadedPersonal.checkAutoCompletion(welcome);
        helper.assertTrue(reloadedPersonal.isRewardClaimed(player.getUUID(), reward), "team-leave claim survives reload");
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, "reload/team transfers never re-grant bread");
        helper.succeed();
    }

    @GameTest(templateNamespace = "newhaven_onboarding", template = "newhavencoregametests.arena")
    public void calendarToggleAndIconsUseRealCodecs(GameTestHelper helper) {
        var player = player(helper, new ArrayList<>());
        var calendar = Stats.CUSTOM.get(OnboardingStats.CALENDAR_SEEN.get());
        boolean enabled = NewHavenCoreConfig.CALENDAR_ENABLED.get();
        boolean join = NewHavenCoreConfig.CALENDAR_JOIN_MESSAGE.get();
        try {
            NewHavenCoreConfig.CALENDAR_ENABLED.set(true);
            NewHavenCoreConfig.CALENDAR_JOIN_MESSAGE.set(false);
            CalendarEvents.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getStats().getValue(calendar) == 0, "disabled join message is not observed");
            NewHavenCoreConfig.CALENDAR_JOIN_MESSAGE.set(true);
            CalendarEvents.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getStats().getValue(calendar) == 1, "sent calendar is observed");
        } finally {
            NewHavenCoreConfig.CALENDAR_ENABLED.set(enabled);
            NewHavenCoreConfig.CALENDAR_JOIN_MESSAGE.set(join);
        }
        var file = ServerQuestFile.INSTANCE;
        var team = team(file, player);
        for (long id : new long[] {0x20001104L, 0x20001105L}) {
            var task = (StatTask) file.getTask(id);
            file.withPlayerContext(player, () -> task.submitTask(team, player, ItemStack.EMPTY));
            helper.assertTrue(team.isCompleted(task), "calendar must complete both FTB tasks");
        }
        var chapter = file.getChapter(0x20000001L);
        helper.assertTrue(chapter.getQuests().size() == 5, "preserve all five onboarding entries");
        var objects = new ArrayList<dev.ftb.mods.ftbquests.quest.QuestObjectBase>();
        objects.add(chapter);
        objects.addAll(chapter.getQuests());
        var expected = List.of(Items.MAP, Items.BREAD, Items.COMPASS, Items.RED_BED, Items.CLOCK, Items.FLOWERING_AZALEA);
        for (int i = 0; i < objects.size(); i++) {
            var object = objects.get(i);
            var nbt = new CompoundTag();
            object.writeData(nbt, helper.getLevel().registryAccess());
            var icon = ItemStack.parseOptional(helper.getLevel().registryAccess(), nbt.getCompound("icon"));
            helper.assertTrue(icon.is(expected.get(i)) && icon.getCount() == 1,
                    "FTB readData/writeData must retain renderable icon for " + object.getCodeString());
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            try {
                object.writeNetData(buffer);
                object.readNetData(buffer);
                var roundTrip = new CompoundTag();
                object.writeData(roundTrip, helper.getLevel().registryAccess());
                helper.assertTrue(ItemStack.parseOptional(helper.getLevel().registryAccess(), roundTrip.getCompound("icon"))
                        .is(expected.get(i)), "icon must survive FTB server/client network codec");
            } finally {
                buffer.release();
            }
        }
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, List<Packet<?>> packets) {
        var server = helper.getLevel().getServer();
        var player = new ServerPlayer(server, helper.getLevel(), new GameProfile(UUID.randomUUID(), "OnboardingTest"),
                ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet) { packets.add(packet); }
            @Override public boolean hasChannel(net.minecraft.resources.ResourceLocation id) { return false; }
        };
        return player;
    }

    private static TeamData team(ServerQuestFile file, ServerPlayer player) {
        return team(file, player, player.getUUID());
    }

    private static TeamData team(ServerQuestFile file, ServerPlayer player, UUID teamId) {
        // Headless fixture supplies online membership; all progress, claim and merge behavior is FTB's.
        return new TeamData(teamId, file) {
            @Override public Collection<ServerPlayer> getOnlineMembers() { return List.of(player); }
        };
    }
}
