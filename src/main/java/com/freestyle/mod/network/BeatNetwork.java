package com.freestyle.mod.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/** Registers and sends battle music synchronization packets. */
public final class BeatNetwork {
    private BeatNetwork() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(BeatPlaybackPayload.ID, BeatPlaybackPayload.CODEC);\n        PayloadTypeRegistry.playS2C().register(BattleUiPayload.ID, BattleUiPayload.CODEC);
    }

    public static void start(ServerPlayerEntity player, String beatId, long startAtMillis) {
        if (player != null && ServerPlayNetworking.canSend(player, BeatPlaybackPayload.ID)) {
            ServerPlayNetworking.send(player, new BeatPlaybackPayload("start", beatId, startAtMillis));
        }
    }

    public static void stop(ServerPlayerEntity player) {
        if (player != null && ServerPlayNetworking.canSend(player, BeatPlaybackPayload.ID)) {
            ServerPlayNetworking.send(player, new BeatPlaybackPayload("stop", "", 0L));
        }
    }
}
