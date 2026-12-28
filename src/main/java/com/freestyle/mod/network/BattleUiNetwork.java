package com.freestyle.mod.network;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/** Sends authoritative battle state to the participant's dedicated GUI. */
public final class BattleUiNetwork {
    private BattleUiNetwork() {}

    public static void send(ServerPlayerEntity player, String action, String opponent, String verse,
                            int round, int playerScore, int mobScore, int secondsLeft,
                            boolean awaitingPlayer, boolean judging, String feedback) {
        if (player == null || !ServerPlayNetworking.canSend(player, BattleUiPayload.ID)) return;
        JsonObject data = new JsonObject();
        data.addProperty("action", action);
        data.addProperty("opponent", opponent == null ? "" : opponent);
        data.addProperty("verse", verse == null ? "" : verse);
        data.addProperty("round", round);
        data.addProperty("playerScore", playerScore);
        data.addProperty("mobScore", mobScore);
        data.addProperty("secondsLeft", secondsLeft);
        data.addProperty("awaitingPlayer", awaitingPlayer);
        data.addProperty("judging", judging);
        data.addProperty("feedback", feedback == null ? "" : feedback);
        ServerPlayNetworking.send(player, new BattleUiPayload(data.toString()));
    }

    public static void close(ServerPlayerEntity player) {
        send(player, "close", "", "", 0, 0, 0, 0, false, false, "");
    }
}
