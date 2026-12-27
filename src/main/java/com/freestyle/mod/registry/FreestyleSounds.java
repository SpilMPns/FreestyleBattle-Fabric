package com.freestyle.mod.registry;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.client.BeatCatalog;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class FreestyleSounds {
    public static final SoundEvent JUDGE_DRUMROLL = register("judge.drumroll");
    public static final SoundEvent JUDGE_BOOM = register("judge.boom");
    private static final Map<String, SoundEvent> BEATS = new ConcurrentHashMap<>();

    private FreestyleSounds() {}

    private static SoundEvent register(String path) {
        Identifier id = Identifier.of(FreestyleMod.MOD_ID, path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static SoundEvent beat(String beatId) {
        return BEATS.get(beatId.toLowerCase(java.util.Locale.ROOT));
    }

    public static void register() {
        for (BeatCatalog.Beat beat : BeatCatalog.all()) {
            BEATS.put(beat.id(), register("beat." + beat.id()));
        }
        FreestyleMod.LOGGER.info("Registered FreestyleBattle sound events, including {} beat slots.", BEATS.size());
    }
}
