package com.freestyle.mod;

import com.freestyle.mod.command.FreestyleCommands;
import com.freestyle.mod.config.FreestyleConfig;
import com.freestyle.mod.registry.FreestyleSounds;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FreestyleMod implements ModInitializer {
    public static final String MOD_ID = "freestyle";
    public static final Logger LOGGER = LoggerFactory.getLogger("FreestyleBattle");

    @Override
    public void onInitialize() {
        FreestyleConfig.load();
        FreestyleSounds.register();
        FreestyleCommands.register();
        LOGGER.info("FreestyleBattle Fabric initialized for Minecraft 1.21.1");
    }
}
