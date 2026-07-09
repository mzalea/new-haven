package com.newhaven.gooddog.client;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.network.OpenTrainingPayload;
import com.newhaven.gooddog.network.SpendPointPayload;
import com.newhaven.gooddog.skills.Skill;
import com.newhaven.gooddog.skills.SkillTree;
import com.newhaven.gooddog.skills.Skills;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Simple training screen: three branch columns of skill buttons plus a status
 * line. A pure view over a server snapshot — every click sends a
 * {@link SpendPointPayload} and the server answers with a fresh
 * {@link OpenTrainingPayload} that {@link #refresh} applies.
 */
public class TrainingScreen extends Screen {

    private static final int COL_WIDTH = 120;
    private static final int ROW_HEIGHT = 22;

    private int entityId;
    private int xp;
    private int level;
    private int points;
    private java.util.Optional<Skill.Line> career = java.util.Optional.empty();
    private final Set<ResourceLocation> owned = new HashSet<>();

    public TrainingScreen(OpenTrainingPayload data) {
        super(Component.translatable("gui.gooddog.training"));
        apply(data);
    }

    private void apply(OpenTrainingPayload data) {
        this.entityId = data.entityId();
        this.xp = data.xp();
        this.level = data.level();
        this.points = data.points();
        this.career = java.util.Optional.ofNullable(Skill.Line.byKey(data.career()));
        this.owned.clear();
        this.owned.addAll(data.skills());
    }

    public int entityId() {
        return entityId;
    }

    /** Update to a newer server snapshot and rebuild the buttons in place. */
    public void refresh(OpenTrainingPayload data) {
        apply(data);
        rebuildWidgets();
    }

    @Override
    protected void init() {
        Skill.Line[] lines = Skill.Line.values();
        int totalWidth = lines.length * COL_WIDTH;
        int startX = (this.width - totalWidth) / 2;
        int topY = 60;

        // Reconstruct the training state so unlock rules render identically to
        // the server's; cooldowns are irrelevant to the tree so pass an empty map.
        DogTraining snapshot = DogTraining.view(xp, level, points, Set.copyOf(owned), career);

        for (int c = 0; c < lines.length; c++) {
            int x = startX + c * COL_WIDTH;
            List<Skill> skills = Skills.byLine(lines[c]);
            for (int r = 0; r < skills.size(); r++) {
                Skill skill = skills.get(r);
                int y = topY + r * ROW_HEIGHT;
                Button button = Button.builder(labelFor(skill, snapshot),
                                b -> PacketDistributor.sendToServer(
                                        new SpendPointPayload(entityId, skill.id())))
                        .bounds(x, y, COL_WIDTH - 6, ROW_HEIGHT - 4)
                        .build();
                // Only an affordable, prereq-met, unowned node is clickable.
                button.active = SkillTree.check(snapshot, skill) == SkillTree.UnlockResult.OK;
                addRenderableWidget(button);
            }
        }
    }

    private Component labelFor(Skill skill, DogTraining snapshot) {
        Component name = Component.translatable("skill.gooddog." + skill.id().getPath());
        if (owned.contains(skill.id())) {
            return Component.literal("✔ ").append(name);
        }
        return name;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);

        Component status = Component.translatable("gui.gooddog.training.status", level, xp, points);
        graphics.drawCenteredString(this.font, status, this.width / 2, 40, 0xFFE070);

        // Line headers above each column; the declared career gets a ★.
        Skill.Line[] lines = Skill.Line.values();
        int startX = (this.width - lines.length * COL_WIDTH) / 2;
        for (int c = 0; c < lines.length; c++) {
            Component header = Component.translatable("line.gooddog." + lines[c].key());
            if (career.filter(lines[c]::equals).isPresent()) {
                header = Component.literal("★ ").append(header);
            }
            graphics.drawCenteredString(this.font, header, startX + c * COL_WIDTH + COL_WIDTH / 2, 52, 0xA0A0A0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
