package com.freestyle.mod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Client-side controls and lightweight battle HUD. */
public final class FreestyleClient implements ClientModInitializer {
    private static KeyBinding toggleHud;
    private static KeyBinding toggleBeat;
    private static boolean hudVisible = true;

    @Override
    public void onInitializeClient() {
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

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("freestylebeat")
                .then(ClientCommandManager.literal("stop").executes(context -> {
                    BeatPlayer.stop();
                    context.getSource().sendFeedback(Text.literal("§7Метроном остановлен."));
                    return 1;
                }))
                .then(ClientCommandManager.argument("tier", IntegerArgumentType.integer(1, 5))
                    .executes(context -> {
                        int tier = IntegerArgumentType.getInteger(context, "tier");
                        BeatCatalog.Beat beat = BeatPlayer.startRandom(tier);
                        context.getSource().sendFeedback(Text.literal(
                            "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                        ));
                        return 1;
                    }))
                .executes(context -> {
                    BeatCatalog.Beat beat = BeatPlayer.startRandom(1);
                    context.getSource().sendFeedback(Text.literal(
                        "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                    ));
                    return 1;
                }))
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BeatPlayer.tick(client);
            while (toggleBeat.wasPressed()) {
                if (BeatPlayer.isPlaying()) {
                    BeatPlayer.stop();
                    if (client.player != null) client.player.sendMessage(Text.literal("§7Метроном остановлен."), true);
                } else {
                    BeatCatalog.Beat beat = BeatPlayer.startRandom(1);
                    if (client.player != null) client.player.sendMessage(Text.literal(
                        "§6Бит " + beat.id() + " §7— " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"
                    ), true);
                }
            }
            while (toggleHud.wasPressed()) {
                hudVisible = !hudVisible;
                if (client.player != null) {
                    client.player.sendMessage(Text.translatable(
                        hudVisible ? "message.freestyle.hud.enabled" : "message.freestyle.hud.disabled"
                    ), true);
                }
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!hudVisible || client.player == null || client.options.hudHidden) return;

            int x = 8;
            int y = 8;
            drawContext.fill(x - 3, y - 3, x + 184, y + 66, 0x90000000);
            drawContext.drawTextWithShadow(client.textRenderer,
                Text.literal("§6FreestyleBattle"), x, y, 0xFFFFFF);
            drawContext.drawTextWithShadow(client.textRenderer,
                Text.translatable("hud.freestyle.commands"), x, y + 13, 0xE0E0E0);
            drawContext.drawTextWithShadow(client.textRenderer,
                Text.literal("/freestyle status"), x, y + 26, 0xFFFFFF);
            drawContext.drawTextWithShadow(client.textRenderer,
                Text.literal("/freestyle battle start <ник>"), x, y + 38, 0xFFFFFF);
            drawContext.drawTextWithShadow(client.textRenderer,
                Text.translatable("hud.freestyle.toggle_hint"), x, y + 51, 0xAAAAAA);
            if (BeatPlayer.isPlaying() && BeatPlayer.current() != null) {
                BeatCatalog.Beat beat = BeatPlayer.current();
                drawContext.drawTextWithShadow(client.textRenderer,
                    Text.literal("♪ " + beat.id() + " · " + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM"),
                    x + 120, y, 0x55FFAA);
            }
        });
    }
}
