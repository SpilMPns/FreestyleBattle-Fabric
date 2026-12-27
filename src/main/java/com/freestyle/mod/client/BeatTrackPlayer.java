package com.freestyle.mod.client;

import com.freestyle.mod.registry.FreestyleSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

/** Client-side streaming music playback controlled by the server's round state. */
public final class BeatTrackPlayer {
    private static String activeBeat = "";
    private static long scheduledStartNanos;
    private static boolean startPending;

    private BeatTrackPlayer() {}

    public static void start(String beatId, long startAtMillis) {
        if (BeatCatalog.byId(beatId) == null) return;
        stop();
        activeBeat = beatId.toLowerCase(java.util.Locale.ROOT);
        // Both clients target the same server-selected wall-clock instant instead of
        // starting a fresh relative delay when each packet happens to arrive.
        long delayMillis = Math.max(0L, startAtMillis - System.currentTimeMillis());
        scheduledStartNanos = System.nanoTime() + delayMillis * 1_000_000L;
        startPending = true;
    }

    public static void stop() {
        MinecraftClient client = MinecraftClient.getInstance();
        startPending = false;
        if (!activeBeat.isEmpty()) {
            client.getSoundManager().stopSounds(
                Identifier.of("freestyle", "beat." + activeBeat), SoundCategory.MUSIC
            );
        }
        BeatPlayer.stop();
        activeBeat = "";
    }

    public static void tick(MinecraftClient client) {
        if (!startPending || System.nanoTime() < scheduledStartNanos) return;
        startPending = false;
        if (client.player == null || client.world == null || activeBeat.isEmpty()) return;
        Identifier trackResource = Identifier.of("freestyle", "sounds/beats/" + activeBeat + ".ogg");
        if (client.getResourceManager().getResource(trackResource).isEmpty()) {
            // Keep the battle playable before optional audio assets are installed.
            BeatCatalog.Beat beat = BeatCatalog.byId(activeBeat);
            if (beat != null) BeatPlayer.start(beat);
            return;
        }
        SoundEvent event = FreestyleSounds.beat(activeBeat);
        if (event != null) client.getSoundManager().play(new LoopingBeatSound(event));
    }

    public static String activeBeat() {
        return activeBeat;
    }

    private static final class LoopingBeatSound extends AbstractSoundInstance {
        private LoopingBeatSound(SoundEvent event) {
            super(event, SoundCategory.MUSIC, Random.create());
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.75F;
            this.pitch = 1.0F;
            this.relative = true;
        }
    }
}
