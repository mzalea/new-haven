package com.newhaven.gooddog.signals;

import com.newhaven.gooddog.GoodDogMod;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Emits {@link DogSignal}s: plays the signal's sound rhythm (repeats spaced
 * over ticks), logs the enum per stimulus (the RCON-observable trace), and
 * remembers each dog's last signal transiently for the {@code /gooddog
 * signal} debug verb. Server side only; the pose hint is data on the enum
 * for the client feel pass and costs nothing here.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class DogSignals {

    private static final Logger LOGGER = LoggerFactory.getLogger("gooddog-signals");

    /** A dog's most recent signal + when; transient by design (status, not state). */
    public record Emitted(DogSignal signal, long gameTime) {}

    private static final Map<Wolf, Emitted> LAST = new WeakHashMap<>();
    private static final List<PendingSound> PENDING = new ArrayList<>();

    private record PendingSound(Wolf dog, DogSignal signal, int remaining, long dueGameTime) {}

    /**
     * Fire a signal from a dog: log the enum (with the stimulus that caused
     * it), play the first sound now, and queue the remaining repeats.
     */
    public static void emit(Wolf dog, DogSignal signal, String stimulus) {
        if (!(dog.level() instanceof ServerLevel level)) {
            return;
        }
        LOGGER.info("{} signal {} ({}) stimulus={}",
                dog.getName().getString(), signal, signal.channel(), stimulus);
        synchronized (PENDING) {
            LAST.put(dog, new Emitted(signal, level.getGameTime()));
        }
        play(level, dog, signal);
        if (signal.repeats() > 1) {
            synchronized (PENDING) {
                PENDING.add(new PendingSound(dog, signal, signal.repeats() - 1,
                        level.getGameTime() + signal.repeatSpacingTicks()));
            }
        }
    }

    /** The dog's most recent signal, or null if it has been quiet. */
    @Nullable
    public static Emitted last(Wolf dog) {
        synchronized (PENDING) {
            return LAST.get(dog);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<PendingSound> due = new ArrayList<>();
        synchronized (PENDING) {
            if (PENDING.isEmpty()) {
                return;
            }
            long now = level.getGameTime();
            for (Iterator<PendingSound> it = PENDING.iterator(); it.hasNext(); ) {
                PendingSound p = it.next();
                if (p.dog().level() != level) {
                    continue;
                }
                if (p.dog().isRemoved()) {
                    it.remove();
                } else if (now >= p.dueGameTime()) {
                    it.remove();
                    due.add(p);
                }
            }
            for (PendingSound p : due) {
                if (p.remaining() > 1) {
                    PENDING.add(new PendingSound(p.dog(), p.signal(), p.remaining() - 1,
                            level.getGameTime() + p.signal().repeatSpacingTicks()));
                }
            }
        }
        for (PendingSound p : due) {
            play(level, p.dog(), p.signal());
        }
    }

    private static void play(ServerLevel level, Wolf dog, DogSignal signal) {
        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                signal.sound(), SoundSource.NEUTRAL, 1.0f, signal.pitch());
    }

    private DogSignals() {}
}
