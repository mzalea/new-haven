package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.newhaven.core.ChatColors;
import com.newhaven.core.ChatColorsSavedData;
import com.newhaven.core.ChatPresentation;
import com.newhaven.core.NewHavenCoreMod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@net.neoforged.neoforge.gametest.GameTestHolder(NewHavenCoreMod.MOD_ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class ChatPresentationGameTests {
    @GameTest(template = "newhavencoregametests.arena")
    public void helpReplacesVanillaRootAndRetainsLookup(GameTestHelper helper) throws CommandSyntaxException {
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        Capture capture = new Capture();
        CommandSourceStack source = player(helper, "help").createCommandSourceStack()
                .withPermission(0).withSource(capture);
        dispatcher.execute("help", source);
        helper.assertTrue(capture.text().contains("Server commands"), "real /help executor must be replaced");
        helper.assertTrue(capture.text().contains("/color"), "curated root must discover /color");
        helper.assertFalse(capture.text().contains("/repopcal"), "player help must hide operator commands");
        helper.assertTrue(dispatcher.getRoot().getChild("newhaven") == null, "no branded navigation alias");
        capture.messages.clear();
        helper.assertTrue(dispatcher.execute("help color", source) > 0, "vanilla command lookup must survive");
        helper.assertTrue(capture.text().contains("/color [<name>]"),
                "lookup must show the optional color argument; got: " + capture.text());
        capture.messages.clear();
        dispatcher.execute("help", source.withPermission(2));
        helper.assertTrue(capture.text().contains("/repopcal"), "operator help must retain operator entries");
        helper.assertFalse(dispatcher.getRoot().getChild("repopcal").canUse(source),
                "help replacement must not grant operator permission");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void colorIsSelfOnlyValidatedAndPersistent(GameTestHelper helper) throws CommandSyntaxException {
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        ServerPlayer alice = player(helper, "color-a");
        ServerPlayer bob = player(helper, "color-b");
        var source = alice.createCommandSourceStack().withPermission(0).withSource(new Capture());
        var data = ChatColorsSavedData.get(helper.getLevel());
        data.set(bob.getUUID(), "gold");
        helper.assertTrue(dispatcher.execute("color AqUa", source) == 1, "ordinary player can use mixed case");
        helper.assertTrue(data.get(alice.getUUID()).equals("aqua"), "preference must be normalized");
        for (String invalid : List.of("black", "dark_blue", "dark_gray", "obfuscated", "#ffffff", "§k")) {
            helper.assertTrue(ChatColors.parse(invalid).isEmpty(), "unsafe palette input must fail: " + invalid);
        }
        helper.assertTrue(dispatcher.execute("color black", source) == 0, "invalid command must fail");
        helper.assertTrue(data.get(alice.getUUID()).equals("aqua"), "invalid input must not mutate preference");
        try {
            dispatcher.execute("color green @a", source);
            helper.fail("target arguments must not be accepted");
        } catch (CommandSyntaxException expected) {
            helper.assertTrue(data.get(bob.getUUID()).equals("gold"), "other player's preference must be intact");
        }
        helper.assertFalse(dispatcher.getRoot().getChild("color").canUse(
                helper.getLevel().getServer().createCommandSourceStack()), "console cannot set a player color");
        var restored = ChatColorsSavedData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        helper.assertTrue(data.isDirty(), "changes must schedule world persistence");
        helper.assertTrue(restored.get(alice.getUUID()).equals("aqua")
                && restored.get(bob.getUUID()).equals("gold"), "NBT round trip must preserve UUID isolation");
        helper.assertTrue(restored.effectiveColor(alice.getUUID()).equals("aqua"), "explicit choice overrides UUID default");
        helper.assertTrue(dispatcher.execute("color DEFAULT", source) == 1, "reset is case insensitive");
        var reset = ChatColorsSavedData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        helper.assertTrue(reset.get(alice.getUUID()).equals("default"), "reset must survive serialization");
        helper.assertTrue(reset.effectiveColor(alice.getUUID()).equals(ChatColors.defaultColor(alice.getUUID())),
                "reset restores UUID color after serialization");
        helper.assertFalse(data.save(new CompoundTag(), helper.getLevel().registryAccess()).getCompound("colors")
                .contains(alice.getUUID().toString()), "reset removes explicit entry rather than saving a default");
        data.set(bob.getUUID(), "default");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void decorationPreservesContentAndIdentityActions(GameTestHelper helper) {
        ServerPlayer player = player(helper, "chat-style");
        var data = ChatColorsSavedData.get(helper.getLevel());
        data.set(player.getUUID(), "aqua");
        var hover = new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("identity"));
        var name = Component.literal("Player").withStyle(style -> style.withHoverEvent(hover)
                .withInsertion("Player").withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/msg Player ")));
        var original = ChatType.bind(ChatType.CHAT, player.registryAccess(), name);
        var decorated = ChatPresentation.decorate(player, original);
        helper.assertTrue(decorated.chatType().is(ChatPresentation.CHAT), "embedded chat type must load");
        helper.assertTrue(decorated.name().getString().equals(name.getString()), "identity text must be preserved");
        helper.assertTrue(decorated.name().getStyle().getHoverEvent().equals(hover)
                && decorated.name().getStyle().getClickEvent().equals(name.getStyle().getClickEvent())
                && decorated.name().getStyle().getInsertion().equals("Player"), "identity actions must survive");
        helper.assertTrue(name.getStyle().getColor() == null, "original name must not be mutated");
        var nestedName = Component.empty().append(Component.literal("TeamPlayer").withStyle(ChatFormatting.GOLD));
        var nested = ChatPresentation.decorate(player, ChatType.bind(ChatType.CHAT, player.registryAccess(), nestedName));
        helper.assertTrue(nested.name().getSiblings().getFirst().getStyle().getColor()
                .equals(TextColor.fromLegacyFormat(ChatFormatting.AQUA)), "nested team style must not hide chosen color");
        helper.assertTrue(nestedName.getSiblings().getFirst().getStyle().getColor()
                .equals(TextColor.fromLegacyFormat(ChatFormatting.GOLD)), "team's source component must remain intact");
        var body = Component.literal("hello ").append(Component.literal("https://example.com")
                .withStyle(style -> style.withColor(ChatFormatting.YELLOW)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, "https://example.com"))));
        Component before = body.copy();
        List<Style> styles = new ArrayList<>();
        decorated.decorate(body).visit((style, text) -> {
            if (text.contains("hello")) styles.add(style);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        helper.assertTrue(!styles.isEmpty() && styles.getFirst().getColor().equals(TextColor.fromLegacyFormat(ChatFormatting.GRAY)),
                "plain body must inherit readable gray from the actual registry decoration");
        helper.assertTrue(body.equals(before), "body and explicit link styles must not be mutated");
        helper.assertTrue(decorated.decorateNarration(body).getString().equals(original.decorateNarration(body).getString()),
                "narration wording must remain vanilla");
        data.set(player.getUUID(), "default");
        helper.assertTrue(ChatPresentation.decorate(player, original).name().getStyle().getColor()
                .equals(TextColor.fromLegacyFormat(ChatColors.formatting(ChatColors.defaultColor(player.getUUID())))),
                "default renders the UUID color");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void uuidDefaultsAreStableReadableAndUnsaved(GameTestHelper helper) throws CommandSyntaxException {
        var preferences = new ChatColorsSavedData();
        var seen = new java.util.HashSet<String>();
        for (long bits : new long[] {0, 1, 2, 3, 4, 5, 6, -1, Integer.MIN_VALUE, Long.MIN_VALUE, Long.MAX_VALUE}) {
            UUID uuid = new UUID(0, bits);
            String color = preferences.effectiveColor(uuid);
            helper.assertTrue(ChatColors.CHOICES.contains(color) && !color.equals("default"), "default must be an actual readable color");
            helper.assertTrue(color.equals(new ChatColorsSavedData().effectiveColor(UUID.fromString(uuid.toString()))),
                    "fresh storage/session and reconstructed UUID must give the same color");
            seen.add(color);
        }
        helper.assertTrue(seen.size() == 7, "defaults must distribute across the palette, not collapse to one color");
        helper.assertFalse(preferences.isDirty(), "default reads must not schedule saves");
        helper.assertTrue(preferences.save(new CompoundTag(), helper.getLevel().registryAccess()).getCompound("colors").isEmpty(),
                "default reads must not create persisted entries");
        var player = player(helper, "uuid-preview");
        Capture capture = new Capture();
        helper.getLevel().getServer().getCommands().getDispatcher().execute("color",
                player.createCommandSourceStack().withPermission(0).withSource(capture));
        helper.assertTrue(capture.text().contains(ChatColors.defaultColor(player.getUUID()) + " (UUID default)"),
                "preview must identify the effective UUID color");
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    private static final class Capture implements CommandSource {
        private final List<Component> messages = new ArrayList<>();
        @Override public void sendSystemMessage(Component message) { messages.add(message); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
        String text() { return messages.stream().map(Component::getString).reduce("", (a, b) -> a + "\n" + b); }
    }
}
