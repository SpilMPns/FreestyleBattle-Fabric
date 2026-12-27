package com.freestyle.mod;

import com.freestyle.mod.battle.BattleManager;
import com.freestyle.mod.battle.MobChallengeManager;
import com.freestyle.mod.battle.BattleRoundManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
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

        // Both left-click attacks and right-click interactions can challenge a mob.
        AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)
                || !(target instanceof MobEntity mob)) return ActionResult.PASS;
            return MobChallengeManager.challenge(serverPlayer, mob)
                ? ActionResult.SUCCESS : ActionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)
                || !(target instanceof MobEntity mob)) return ActionResult.PASS;
            return MobChallengeManager.challenge(serverPlayer, mob)
                ? ActionResult.SUCCESS : ActionResult.PASS;
        });
        FreestyleSounds.register();
        BeatNetwork.register();
        FreestyleCommands.register();
        ServerTickEvents.END_SERVER_TICK.register(BattleRoundManager::onServerTick);
        ServerTickEvents.END_SERVER_TICK.register(MobChallengeManager::onServerTick);

        // Do not leave an orphaned session when a participant disconnects.
        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> {
                MobChallengeManager.onDisconnect(handler.player);
                BattleManager.onDisconnect(handler.player);
            }
        );

        LOGGER.info("FreestyleBattle Fabric initialized for Minecraft 1.21.1");
    }
}
