package com.newhaven.gooddog.signals;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

/**
 * The mod's one legibility language (§5), taught twice: <b>postures =
 * threats</b> (Patrol line), <b>barks = status</b> (Trail line) — reused
 * everywhere, never a third channel. Every signal is data here — channel,
 * sound event, repeats + spacing, pitch, and a pose key the client renderer
 * consumes in the feel pass — so G and C behaviors emit signals by enum and
 * never invent ad-hoc sounds.
 *
 * <p>Sounds are vanilla wolf sounds at distinct pitches/rhythms for now;
 * custom audio is a feel-pass swap inside this table, not a code change.
 */
public enum DogSignal {

    // --- postures: threat classes (§5 G1 Alert) ----------------------------
    /** Creeper-class sneaking threat: low crouch, long growl. */
    THREAT_SNEAK(Channel.POSTURE, () -> SoundEvents.WOLF_GROWL, 1, 0, 0.7f, "crouch"),
    /** Ranged threat (skeleton class): stiff ears, short growl. */
    THREAT_RANGED(Channel.POSTURE, () -> SoundEvents.WOLF_GROWL, 1, 0, 1.1f, "stiff"),
    /** Group of threats: forward stance, doubled growl. */
    THREAT_GROUP(Channel.POSTURE, () -> SoundEvents.WOLF_GROWL, 2, 8, 0.9f, "forward"),

    // --- barks: status reports (§5 C1 Scout et al.) -------------------------
    /** "Something here" — two sharp barks. */
    FOUND(Channel.BARK, () -> SoundEvents.WOLF_AMBIENT, 2, 6, 1.3f, null),
    /** "Can't path there" — a whine. */
    CANNOT_PATH(Channel.BARK, () -> SoundEvents.WOLF_WHINE, 1, 0, 1.0f, null),
    /** Courier run-in announcement — distant barks, spaced. */
    ARRIVAL(Channel.BARK, () -> SoundEvents.WOLF_AMBIENT, 3, 14, 1.0f, null),
    /** Pack Howl — rising group howl; audiovisual flourish, no buffs. */
    HOWL(Channel.BARK, () -> SoundEvents.WOLF_AMBIENT, 4, 20, 0.5f, null);

    /** Postures carry threat information; barks carry status. Only these two. */
    public enum Channel { POSTURE, BARK }

    private final Channel channel;
    private final Supplier<SoundEvent> sound;
    private final int repeats;
    private final int repeatSpacingTicks;
    private final float pitch;
    @Nullable
    private final String poseKey;

    DogSignal(Channel channel, Supplier<SoundEvent> sound, int repeats,
              int repeatSpacingTicks, float pitch, @Nullable String poseKey) {
        this.channel = channel;
        this.sound = sound;
        this.repeats = repeats;
        this.repeatSpacingTicks = repeatSpacingTicks;
        this.pitch = pitch;
        this.poseKey = poseKey;
    }

    public Channel channel() {
        return channel;
    }

    public SoundEvent sound() {
        return sound.get();
    }

    public int repeats() {
        return repeats;
    }

    public int repeatSpacingTicks() {
        return repeatSpacingTicks;
    }

    public float pitch() {
        return pitch;
    }

    /** Client-renderer pose hint (feel pass); null for pure-audio signals. */
    @Nullable
    public String poseKey() {
        return poseKey;
    }

    @Nullable
    public static DogSignal byName(String name) {
        for (DogSignal s : values()) {
            if (s.name().equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }
}
