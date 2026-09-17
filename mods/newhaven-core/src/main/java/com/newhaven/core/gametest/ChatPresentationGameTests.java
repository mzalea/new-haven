package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.newhaven.core.ChatColors;
import com.newhaven.core.ChatColorsSavedData;
import com.newhaven.core.ChatPresentation;
import com.newhaven.core.Glyph;
import com.newhaven.core.Msg;
import com.newhaven.core.NameColor;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.Palette;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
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
        helper.assertFalse(capture.text().contains("/repopcal"), "operator root help must stay compact");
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
        data.set(bob.getUUID(), "honey");
        helper.assertTrue(dispatcher.execute("color SeAgLaSs", source) == 1, "ordinary player can use mixed case");
        helper.assertTrue(data.get(alice.getUUID()).equals("seaglass"), "preference must be normalized");
        // The old vanilla color names are no longer part of the palette, and unsafe input still fails.
        for (String invalid : List.of("white", "gray", "aqua", "gold", "black", "dark_blue", "#ffffff", "§k")) {
            helper.assertTrue(ChatColors.parse(invalid).isEmpty(), "off-palette / unsafe input must fail: " + invalid);
        }
        helper.assertTrue(dispatcher.execute("color white", source) == 0, "off-palette command must fail");
        helper.assertTrue(data.get(alice.getUUID()).equals("seaglass"), "invalid input must not mutate preference");
        try {
            dispatcher.execute("color moss @a", source);
            helper.fail("target arguments must not be accepted");
        } catch (CommandSyntaxException expected) {
            helper.assertTrue(data.get(bob.getUUID()).equals("honey"), "other player's preference must be intact");
        }
        helper.assertFalse(dispatcher.getRoot().getChild("color").canUse(
                helper.getLevel().getServer().createCommandSourceStack()), "console cannot set a player color");
        var restored = ChatColorsSavedData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        helper.assertTrue(data.isDirty(), "changes must schedule world persistence");
        helper.assertTrue(restored.get(alice.getUUID()).equals("seaglass")
                && restored.get(bob.getUUID()).equals("honey"), "NBT round trip must preserve UUID isolation");
        helper.assertTrue(restored.effectiveColor(alice.getUUID()).equals("seaglass"), "explicit choice overrides UUID default");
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
    public void styledLinesComposeExpectedSegmentsAndColors(GameTestHelper helper) {
        ServerPlayer alice = player(helper, "line-a");
        ServerPlayer bob = player(helper, "line-b");
        var data = ChatColorsSavedData.get(helper.getLevel());
        data.set(alice.getUUID(), "harbor");
        data.set(bob.getUUID(), "moss");

        Component chat = Msg.chat(alice, "hello world");
        helper.assertTrue(chat.getString().equals("line-a" + Msg.SEP + "hello world"),
                "public chat must read 'name: body'; got: " + chat.getString());
        assertRunColor(helper, chat, "line-a", NameColor.HARBOR.rgb, "chat name must wear the chosen color");
        assertRunColor(helper, chat, "hello world", Palette.BODY, "chat body must use the body tone");
        assertRunColor(helper, chat, Msg.SEP, Palette.DIVIDER, "the separator must use the divider tone");

        Component whisper = Msg.whisper(alice, bob, "psst");
        helper.assertTrue(whisper.getString().equals("line-a" + Glyph.ARROW + "line-b" + Msg.SEP + "psst"),
                "whisper must read 'from → to: body'; got: " + whisper.getString());
        assertRunColor(helper, whisper, "line-b", NameColor.MOSS.rgb, "whisper recipient must wear their color");

        helper.assertTrue(Msg.join(alice).getString().equals("line-a joined the server"),
                "join line: " + Msg.join(alice).getString());
        helper.assertTrue(Msg.leave(alice).getString().equals("line-a left the server"),
                "leave line: " + Msg.leave(alice).getString());

        Component vanillaDeath = Component.literal("line-a was slain by a zombie");
        Component before = vanillaDeath.copy();
        Component death = Msg.death(vanillaDeath);
        helper.assertTrue(death.getString().equals("line-a was slain by a zombie"),
                "death line must keep vanilla wording; got: " + death.getString());
        helper.assertTrue(vanillaDeath.equals(before), "death wrap must not mutate the vanilla message");

        // the name carries the whisper affordance + shift-click insert (composed chat would drop these)
        Component nm = Msg.name(alice);
        helper.assertTrue(nm.getStyle().getClickEvent() != null
                        && nm.getStyle().getClickEvent().getValue().equals("/tell line-a "),
                "name click must suggest /tell");
        helper.assertTrue("line-a".equals(nm.getStyle().getInsertion()), "name must shift-click insert");
        helper.assertTrue(nm.getStyle().getHoverEvent() != null, "name must carry a hover");

        // a URL in the body becomes a clickable OPEN_URL link
        boolean linked = Msg.chat(alice, "see https://newhaven.example now").toFlatList().stream()
                .map(part -> part.getStyle().getClickEvent())
                .anyMatch(ce -> ce != null && ce.getAction() == ClickEvent.Action.OPEN_URL);
        helper.assertTrue(linked, "a URL in chat body must become an OPEN_URL link");

        data.set(alice.getUUID(), "default");
        data.set(bob.getUUID(), "default");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void whisperRecolorPreservesNameIdentityActions(GameTestHelper helper) {
        var hover = new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("identity"));
        var click = new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/msg Player ");
        var name = Component.literal("Player").withStyle(style -> style.withHoverEvent(hover)
                .withInsertion("Player").withClickEvent(click));
        var recolored = ChatPresentation.recolor(name, NameColor.HARBOR.rgb);
        helper.assertTrue(recolored.getString().equals("Player"), "identity text must be preserved");
        helper.assertTrue(recolored.getStyle().getHoverEvent().equals(hover)
                && recolored.getStyle().getClickEvent().equals(click)
                && "Player".equals(recolored.getStyle().getInsertion()), "identity actions must survive recolor");
        helper.assertTrue(recolored.getStyle().getColor().equals(TextColor.fromRgb(NameColor.HARBOR.rgb)),
                "recolor must apply the chosen truecolor");
        helper.assertTrue(name.getStyle().getColor() == null, "original name must not be mutated");

        var teamName = Component.empty().append(Component.literal("TeamPlayer").withStyle(ChatFormatting.GOLD));
        var recoloredTeam = ChatPresentation.recolor(teamName, NameColor.MOSS.rgb);
        helper.assertTrue(recoloredTeam.getSiblings().getFirst().getStyle().getColor()
                .equals(TextColor.fromRgb(NameColor.MOSS.rgb)), "team style must not hide the chosen color");
        helper.assertTrue(teamName.getSiblings().getFirst().getStyle().getColor()
                .equals(TextColor.fromLegacyFormat(ChatFormatting.GOLD)), "team's source component must remain intact");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void uuidDefaultsAreStableReadableAndUnsaved(GameTestHelper helper) throws CommandSyntaxException {
        var preferences = new ChatColorsSavedData();
        var seen = new java.util.HashSet<String>();
        for (long bits : new long[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, -1, Integer.MIN_VALUE, Long.MIN_VALUE, Long.MAX_VALUE}) {
            UUID uuid = new UUID(0, bits);
            String color = preferences.effectiveColor(uuid);
            helper.assertTrue(NameColor.KEYS.contains(color), "default must be an actual palette color: " + color);
            helper.assertTrue(color.equals(new ChatColorsSavedData().effectiveColor(UUID.fromString(uuid.toString()))),
                    "fresh storage/session and reconstructed UUID must give the same color");
            helper.assertTrue(preferences.nameColor(uuid) == NameColor.of(color).orElseThrow(),
                    "the effective NameColor must match the effective key");
            seen.add(color);
        }
        helper.assertTrue(seen.size() == NameColor.values().length,
                "defaults must distribute across the whole palette, not collapse");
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

    /** Assert that the sibling run whose text equals {@code needle} carries {@code rgb}. */
    private static void assertRunColor(GameTestHelper helper, Component line, String needle, int rgb, String why) {
        for (Component part : line.getSiblings()) {
            if (part.getString().equals(needle)) {
                TextColor color = part.getStyle().getColor();
                helper.assertTrue(color != null && color.equals(TextColor.fromRgb(rgb)),
                        why + " (run '" + needle + "' had color " + color + ")");
                return;
            }
        }
        helper.fail(why + " — run '" + needle + "' not found in: " + line.getString());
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
