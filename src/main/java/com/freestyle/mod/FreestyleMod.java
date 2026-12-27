package com.freestyle.mod;

import com.freestyle.mod.battle.BattleManager;
import com.freestyle.mod.battle.BattleRoundManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import com.freestyle.mod.command.FreestyleCommands;
import com.freestyle.mod.config.FreestyleConfig;
import com.freestyle.mod.registry.FreestyleSounds;
import com.freestyle.mod.network.BeatNetwork;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FreestyleMod implements ModInitializer {
    public static final String MOD_ID = "freestyle";
    public static final Logger LOGGER = LoggerFactory.getLogger("FreestyleBattle");

    @Override
    public void onInitialize() {
        FreestyleConfig.load();
        FreestyleSounds.register();
        BeatNetwork.register();
        FreestyleCommands.register();
        ServerTickEvents.END_SERVER_TICK.register(BattleRoundManager::onServerTick);

        // Do not leave an orphaned session when a participant disconnects.
        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> BattleManager.onDisconnect(handler.player)
        );

        LOGGER.info("FreestyleBattle Fabric initialized for Minecraft 1.21.1");
    }
}
