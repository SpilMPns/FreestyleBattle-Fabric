package com.freestyle.mod.client;

import com.freestyle.mod.network.BeatPlaybackPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Client-side controls and lightweight battle HUD. */
public class FreestyleClient implements ClientModInitializer {
    private static KeyBinding toggleHud;
    private static KeyBinding toggleBeat;
    private static KeyBinding openMusic;
    private static boolean hudVisible = true;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BeatPlaybackPayload.ID, (payload, context) -> {
            if (payload.action().equals("start")) {
                BeatTrackPlayer.start(payload.beatId(), payload.startAtMillis());
            } else if (payload.action().equals("stop")) {
                BeatTrackPlayer.stop();
            }
        });
        toggleHud = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.toggle_hud",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "category.freestyle.controls"
        ));
        toggleBeat = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.toggle_beat",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_N,
            "category.freestyle.controls"
        ));
        openMusic = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.freestyle.open_music",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            "category.freestyle.controls"
        ));

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!hudVisible || client.player == null || client.world == null) return;
            String beat = BeatTrackPlayer.activeBeat();
            if (!beat.isEmpty()) {
                drawContext.drawText(client.textRenderer, Text.literal("Freestyle beat: " + beat),
                    8, 8, 0xFFFFFF, true);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BeatPlayer.tick(client);
            BeatTrackPlayer.tick(client);
            while (openMusic.wasPressed()) {
                if (client.player != null) client.setScreen(new BattleMusicScreen());
            }
            while (toggleHud.wasPressed()) hudVisible = !hudVisible;
            while (toggleBeat.wasPressed()) {
                if (client.player != null) BeatPlayer.toggle();
            }
        });
    }
}
