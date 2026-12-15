package pl.basefinder;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;

public class BaseFinderScreen extends Screen {
    public BaseFinderScreen() { super(Text.literal("BaseFinder")); }

    private ButtonWidget startBtn;

    private static class IntSlider extends SliderWidget {
        private final String label; private final int min, max; private final IntConsumer set;
        IntSlider(int x, int y, int w, String label, int min, int max, int cur, IntConsumer set) {
            super(x, y, w, 20, Text.empty(), (cur - min) / (double) (max - min));
            this.label = label; this.min = min; this.max = max; this.set = set;
            updateMessage();
        }
        private int val() { return min + (int) Math.round(value * (max - min)); }
        @Override protected void updateMessage() { setMessage(Text.literal(label + ": " + val())); }
        @Override protected void applyValue() { set.accept(val()); }
    }

    @Override
    protected void init() {
        int w = 200, x = width / 2 - w / 2, y = height / 2 - 100, s = 24;

        startBtn = addDrawableChild(ButtonWidget.builder(startText(), b -> { Bot.toggle(); b.setMessage(startText()); })
                .dimensions(x, y, w, 20).build());
        y += s;
        addDrawableChild(toggle(x, y, w, "ESP (skrzynki/shulkery)", () -> Config.esp, v -> Config.esp = v)); y += s;
        addDrawableChild(toggle(x, y, w, "Ludzkie ruchy", () -> Config.humanize, v -> Config.humanize = v)); y += s;
        addDrawableChild(toggle(x, y, w, "Stawianie blokow (lawa/woda)", () -> Config.autoPlace, v -> Config.autoPlace = v)); y += s;
        addDrawableChild(toggle(x, y, w, "Logout gdy gracz w poblizu", () -> Config.logoutOnPlayer, v -> Config.logoutOnPlayer = v)); y += s;
        addDrawableChild(toggle(x, y, w, "Dzwiek po znalezieniu", () -> Config.sound, v -> Config.sound = v)); y += s;
        addDrawableChild(new IntSlider(x, y, w, "Min. skrzynek w miejscu", 2, 30, Config.minChests, v -> Config.minChests = v)); y += s;
        addDrawableChild(new IntSlider(x, y, w, "Promien \"miejsca\"", 3, 24, Config.clusterRadius, v -> Config.clusterRadius = v)); y += s;
        addDrawableChild(new IntSlider(x, y, w, "Promien wykrycia gracza", 10, 100, Config.playerRadius, v -> Config.playerRadius = v)); y += s;
        addDrawableChild(new IntSlider(x, y, w, "Y konca kopania", -50, 40, Config.minY, v -> Config.minY = v)); y += s;
        addDrawableChild(ButtonWidget.builder(Text.literal("Zamknij alarm \"znaleziono\""), b -> Bot.dismissFound())
                .dimensions(x, y, w, 20).build());
    }

    private Text startText() { return Text.literal(Bot.running ? "STOP bota" : "START bota"); }

    private interface Getter { boolean get(); }
    private interface Setter { void set(boolean v); }

    private ButtonWidget toggle(int x, int y, int w, String name, Getter g, Setter s) {
        return ButtonWidget.builder(Text.literal(name + ": " + (g.get() ? "ON" : "OFF")), b -> {
            s.set(!g.get());
            b.setMessage(Text.literal(name + ": " + (g.get() ? "ON" : "OFF")));
        }).dimensions(x, y, w, 20).build();
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, "BaseFinder", width / 2, height / 2 - 118, 0xFFFFFF);
        if (!Bot.lastEvent.isEmpty())
            ctx.drawCenteredTextWithShadow(textRenderer, Bot.lastEvent, width / 2, height / 2 + 140, 0xAAAAAA);
        startBtn.setMessage(startText());
    }

    @Override public boolean shouldPause() { return false; }
}
