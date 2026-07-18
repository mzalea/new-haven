package com.newhaven.tempo;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * The gestation state carried on a mother animal: the game time the baby is due and which
 * species to spawn. Serialized as an {@code AttachmentType} so an in-progress pregnancy
 * survives save/reload (the launch-defining hard part of the gestation feature).
 *
 * <p>Absence of a pregnancy is modeled by not holding the attachment at all; {@link #NONE} is
 * only the default returned to reads before anything is set, and {@link #isExpecting()}
 * distinguishes it.
 */
public record Expecting(long dueGameTime, ResourceLocation childType) {

    public static final ResourceLocation NO_CHILD = ResourceLocation.fromNamespaceAndPath(TempoMod.MOD_ID, "none");
    public static final Expecting NONE = new Expecting(Long.MIN_VALUE, NO_CHILD);

    public static final Codec<Expecting> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("due").forGetter(Expecting::dueGameTime),
            ResourceLocation.CODEC.fieldOf("child").forGetter(Expecting::childType)
    ).apply(instance, Expecting::new));

    /** True when this is a real pending pregnancy rather than the {@link #NONE} default. */
    public boolean isExpecting() {
        return dueGameTime != Long.MIN_VALUE;
    }
}
