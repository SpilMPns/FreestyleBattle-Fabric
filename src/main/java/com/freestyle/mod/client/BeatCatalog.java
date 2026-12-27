package com.freestyle.mod.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Beat timing catalogue ported from the original 100-slot, five-tier layout.
 * The original licensed audio tracks are not bundled in this Fabric stage;
 * this catalogue drives the synchronized metronome preview until track assets
 * are integrated through an authorized distribution.
 */
public final class BeatCatalog {
    private static final double[] BPM = {
        80.814,80.000,81.865,82.002,80.986,81.695,82.998,83.022,84.626,84.152,
        85.026,83.997,88.013,87.228,88.027,87.999,89.369,88.635,91.506,92.492,
        92.021,91.999,93.751,94.104,94.004,93.991,92.301,93.397,93.878,96.075,
        96.999,97.007,98.226,98.780,99.885,99.072,100.848,102.012,104.548,103.751,
        106.631,106.274,108.051,108.250,108.512,108.521,112.472,111.124,113.050,113.731,
        113.432,113.143,114.764,114.344,116.148,116.775,117.098,118.005,122.002,119.720,
        122.580,122.118,125.308,126.057,126.072,126.072,129.892,130.020,131.295,131.392,
        132.202,134.447,133.464,134.030,135.351,134.907,135.694,138.091,138.080,135.194,
        140.009,140.010,142.991,141.012,144.020,143.072,145.003,145.143,147.628,147.959,
        150.012,151.303,151.249,150.204,149.979,156.107,161.659,158.510,162.019,160.009
    };

    private static final Random RANDOM = new Random();
    private BeatCatalog() {}

    public static List<Beat> all() {
        List<Beat> beats = new ArrayList<>(100);
        for (int i = 0; i < BPM.length; i++) {
            int number = i / 2 + 1;
            String id = String.format("%02d%s", number, (i & 1) == 1 ? "b" : "");
            beats.add(new Beat(id, i / 20 + 1, BPM[i], 4));
        }
        return List.copyOf(beats);
    }

    public static Beat randomForTier(int tier, String previousId) {
        List<Beat> pool = new ArrayList<>();
        for (Beat beat : all()) {
            if (beat.tier() == Math.max(1, Math.min(5, tier))) pool.add(beat);
        }
        if (pool.size() > 1) pool.removeIf(beat -> beat.id().equals(previousId));
        return pool.get(RANDOM.nextInt(pool.size()));
    }

    public static Beat byId(String id) {
        return all().stream().filter(beat -> beat.id().equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    public record Beat(String id, int tier, double bpm, int beatsPerBar) {
        public long beatNanos() { return Math.round(60_000_000_000.0 / bpm); }
    }
}
