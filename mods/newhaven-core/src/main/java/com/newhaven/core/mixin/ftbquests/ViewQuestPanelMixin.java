package com.newhaven.core.mixin.ftbquests;

import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.quests.QuestFirst;
import com.newhaven.core.quests.QuestFirstText;
import com.newhaven.core.quests.QuestFirstsClientCache;
import com.newhaven.core.quests.QuestFirstsPolicy;
import dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftblibrary.ui.BlankPanel;
import dev.ftb.mods.ftblibrary.ui.TextField;
import dev.ftb.mods.ftblibrary.ui.VerticalSpaceWidget;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Appends the quest's server-first line to the bottom of FTB's quest-detail panel. Client-only, and in a
 * {@code required:false} mixin config, so an absent FTB (target class missing) or a signature drift in a
 * future FTB build degrades to no line rather than a crash — the same posture as the pack's other
 * cross-mod mixins. The wording/colour come from the client mirror ({@link QuestFirstsClientCache}) that
 * the server syncs; the text itself is the unit-tested {@link QuestFirstText}.
 */
@Mixin(ViewQuestPanel.class)
public abstract class ViewQuestPanelMixin {

    @Shadow private BlankPanel panelText;

    @Inject(method = "addWidgets", at = @At(
            value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;getWidgets()Ljava/util/List;",
            ordinal = 6))
    private void newhaven_core$appendServerFirst(CallbackInfo ci) {
        if (!NewHavenCoreConfig.QUEST_FIRSTS_ENABLED.get()
                || !NewHavenCoreConfig.QUEST_FIRSTS_SHOW_LINE.get()) {
            return;
        }
        Quest quest = ((ViewQuestPanel) (Object) this).getViewedQuest();
        if (quest == null) {
            return;
        }
        if (QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains(quest.getChapter().getFilename())) {
            return;
        }
        Optional<QuestFirst> record = QuestFirstsClientCache.get(quest.getCodeString());
        ChatFormatting colour = record.map(f -> switch (f.actor()) {
            case PLAYER -> ChatFormatting.GOLD;
            case UNKNOWN -> ChatFormatting.GRAY;
            case PRE_RECORDS -> ChatFormatting.DARK_GRAY;
        }).orElse(ChatFormatting.DARK_GRAY);
        if (!panelText.getWidgets().isEmpty()) {
            panelText.add(new VerticalSpaceWidget(panelText, 7));
        }
        TextField field = new TextField(panelText)
                .setMaxWidth(panelText.width)
                .setSpacing(9)
                .setText(Component.literal(QuestFirstText.line(record)).withStyle(colour));
        field.setWidth(panelText.width);
        panelText.add(field);
    }
}
