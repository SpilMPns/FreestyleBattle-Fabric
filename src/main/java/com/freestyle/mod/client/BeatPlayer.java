package com.freestyle.mod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;

/** Client metronome clock. Uses a vanilla click until the original beat tracks are available. */
public final class BeatPlayer {
    private static BeatCatalog.Beat current;
    private static long nextBeatNanos;
    private static long beatIndex;
    private static boolean playing;
    private static String previousId = "";

    private BeatPlayer() {}

    public static void start(BeatCatalog.Beat beat) {
        current = beat;
        previousId = beat.id();
        beatIndex = 0;
        nextBeatNanos = System.nanoTime() + 150_000_000L;
        playing = true;
    }

    public static BeatCatalog.Beat startRandom(int tier) {
        BeatCatalog.Beat beat = BeatCatalog.randomForTier(tier, previousId);
        start(beat);
        return beat;
    }

    public static void stop() {
        playing = false;
        current = null;
    }

    public static boolean isPlaying() { return playing; }
    public static BeatCatalog.Beat current() { return current; }
    public static long beatIndex() { return beatIndex; }

    public static void tick(MinecraftClient client) {
        if (!playing || current == null || client.player == null || client.world == null) return;
        long now = System.nanoTime();
        if (now < nextBeatNanos) return;

        // Avoid a burst of delayed clicks after a lag spike.
        nextBeatNanos = now + current.beatNanos();
        float pitch = beatIndex % current.beatsPerBar() == 0 ? 1.35F : 1.0F;
        client.getSoundManager().play(
            PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_HAT, pitch)
        );
        beatIndex++;
    }
}
