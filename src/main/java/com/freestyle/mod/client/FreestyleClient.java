package com.freestyle.mod.client;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client entrypoint; HUD, keybinds and microphone integration are migrated in later stages. */
public final class FreestyleClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("FreestyleBattle");

    @Override
    public void onInitializeClient() {
        LOGGER.info("FreestyleBattle client initialized.");
    }
}
