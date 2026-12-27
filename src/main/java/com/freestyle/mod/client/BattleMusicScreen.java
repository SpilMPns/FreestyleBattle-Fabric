package com.freestyle.mod.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** In-game selector for the battle's server-side music profile. */
public final class BattleMusicScreen extends Screen {
    private int tier = 1;
    private int beatIndex = 0;
    private String mode = "не изменён";
    private static final java.util.List<BeatCatalog.Beat> BEATS = BeatCatalog.all();

    public BattleMusicScreen() {
        super(Text.literal("Музыка баттла"));
    }

    @Override
    protected void init() {
        send("freestyle battle music status");
        int left = this.width / 2 - 150;
        int top = this.height / 2 - 92;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Случайный режим"), b -> setMode("random"))
            .dimensions(left, top, 96, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Выбранный бит"), b -> setMode("fixed"))
            .dimensions(left + 102, top, 96, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Без музыки"), b -> setMode("off"))
            .dimensions(left + 204, top, 96, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Уровень −"), b -> {
            tier = tier <= 1 ? 5 : tier - 1;
            send("freestyle battle music tier " + tier);
        }).dimensions(left, top + 32, 96, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Уровень +"), b -> {
            tier = tier >= 5 ? 1 : tier + 1;
            mode = "random";
            send("freestyle battle music tier " + tier);
        }).dimensions(left + 204, top + 32, 96, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Бит ◀"), b -> {
            beatIndex = (beatIndex + BEATS.size() - 1) % BEATS.size();
            selectBeat();
        }).dimensions(left, top + 62, 96, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Выбрать бит"), b -> selectBeat())
            .dimensions(left + 102, top + 62, 96, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Бит ▶"), b -> {
            beatIndex = (beatIndex + 1) % BEATS.size();
            selectBeat();
        }).dimensions(left + 204, top + 62, 96, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close())
            .dimensions(this.width / 2 - 50, top + 98, 100, 20).build());
    }

    private void setMode(String selected) {
        mode = selected;
        send("freestyle battle music mode " + selected);
    }

    private void selectBeat() {
        BeatCatalog.Beat beat = BEATS.get(beatIndex);
        tier = beat.tier();
        mode = "fixed";
        send("freestyle battle music beat " + beat.id());
    }

    private void send(String command) {
        if (this.client != null && this.client.player != null && this.client.player.networkHandler != null) {
            this.client.player.networkHandler.sendChatCommand(command);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        int center = this.width / 2;
        int top = this.height / 2 - 122;
        BeatCatalog.Beat beat = BEATS.get(beatIndex);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, center, top, 0xFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Последнее действие: " + mode + "  |  Уровень для выбора: " + tier), center, top + 18, 0xDDDDDD);
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Бит на экране: " + beat.id() + " · "
                + String.format(java.util.Locale.ROOT, "%.1f", beat.bpm()) + " BPM · tier " + beat.tier()),
            center, top + 42, 0x55FFAA);
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Открой /freestyle battle music status в чате для серверных настроек."),
            center, top + 132, 0xAAAAAA);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
