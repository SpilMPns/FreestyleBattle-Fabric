package com.freestyle.mod.registry;

import com.freestyle.mod.FreestyleMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class FreestyleSounds {
    public static final SoundEvent JUDGE_DRUMROLL = register("judge.drumroll");
    public static final SoundEvent JUDGE_BOOM = register("judge.boom");

    private FreestyleSounds() {}

    private static SoundEvent register(String path) {
        Identifier id = Identifier.of(FreestyleMod.MOD_ID, path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void register() {
        FreestyleMod.LOGGER.info("Registered FreestyleBattle sound events.");
    }
}
