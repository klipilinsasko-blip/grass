package grass;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Module menu and HUD editor. */
public class Menu extends Screen {
    private String selected;

    Menu() { super(Text.literal("GRASS CLIENT")); }

    private static String tr(String en, String ru) { return Grass.cfg.russian ? ru : en; }

    private void button(int row, String label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
            action.run();
            Grass.save();
            clearAndInit();
        }).dimensions(width / 2 - 80, 35 + row * 22, 160, 20).build());
    }

    @Override
    protected void init() {
        int row = 0;
        for (String[] m : Grass.MODULES)
            button(row++, tr(m[1], m[2]) + ": " + (Grass.on(m[0]) ? "ON" : "OFF"),
                () -> Grass.cfg.modules.put(m[0], !Grass.on(m[0])));
        button(row++, tr("Theme color", "Цвет темы"), () -> {
            Grass.cfg.theme = (Grass.cfg.theme + 1) % Grass.COLORS.length;
            Grass.cfg.hud.values().forEach(e -> e.color = Grass.cfg.theme);
        });
        button(row, "Language: " + (Grass.cfg.russian ? "Русский" : "English"),
            () -> Grass.cfg.russian = !Grass.cfg.russian);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int color = Grass.COLORS[Math.floorMod(Grass.cfg.theme, Grass.COLORS.length)];
        ctx.drawCenteredTextWithShadow(textRenderer, "GRASS CLIENT", width / 2, 12, color);
        ctx.drawCenteredTextWithShadow(textRenderer,
            tr("HUD: drag; wheel = size; right click = on/off; middle = color",
               "HUD: тащить; колесо = размер; ПКМ = вкл/выкл; СКМ = цвет"),
            width / 2, height - 14, 0xFFFFFFFF);
        Grass.cfg.hud.forEach((id, e) ->
            ctx.drawTextWithShadow(textRenderer, "+ " + id, e.x, e.y + 10, e.on ? color : 0xFF777777));
    }

    private String at(double x, double y) {
        for (var en : Grass.cfg.hud.entrySet()) {
            var e = en.getValue();
            if (x >= e.x && x <= e.x + 60 && y >= e.y && y <= e.y + 19) return en.getKey();
        }
        return null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        selected = at(click.x(), click.y());
        if (selected == null) return false;
        var e = Grass.cfg.hud.get(selected);
        if (click.button() == 1) e.on = !e.on;
        if (click.button() == 2) e.color = (e.color + 1) % Grass.COLORS.length;
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (selected == null || click.button() != 0) return super.mouseDragged(click, dx, dy);
        var e = Grass.cfg.hud.get(selected);
        e.x = Math.max(0, Math.min(width - 20, (int) click.x() - 5));
        e.y = Math.max(0, Math.min(height - 20, (int) click.y() - 12));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        selected = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        String id = at(x, y);
        if (id == null) return false;
        var e = Grass.cfg.hud.get(id);
        e.scale = Math.max(0.5f, Math.min(3f, e.scale + (float) vertical * 0.1f));
        return true;
    }

    @Override
    public void close() { Grass.save(); super.close(); }

    @Override
    public boolean shouldPause() { return false; }
}
