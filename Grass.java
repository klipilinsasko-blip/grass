package grass;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.*;
import org.lwjgl.glfw.GLFW;

public class Grass implements ClientModInitializer {
    public static class Element {
        public boolean on = true;
        public int x, y, color;
        public float scale = 1;
        Element() {}
        Element(int x, int y) { this.x = x; this.y = y; }
    }
    public static class Config {
        public boolean russian = true;
        public int theme = 0;
        public Map<String, Boolean> modules = new HashMap<>();
        public Map<String, Element> hud = new LinkedHashMap<>();
    }
    static final int[] COLORS = {0xFF55FF55, 0xFFAA55FF, 0xFF5599FF, 0xFFFF5555, 0xFFFF77CC, 0xFFFFFFFF};
    static final String[][] MODULES = {
        {"sprint", "Toggle Sprint", "Автоспринт"}, {"fullbright", "Fullbright", "Яркость"},
        {"autotool", "Auto Tool", "Автоинструмент"}, {"respawn", "Auto Respawn", "Автовозрождение"},
        {"antiafk", "Anti-AFK", "Анти-АФК"}};
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("grass.json");
    static Config cfg = new Config();
    private final Deque<Long> clicks = new ArrayDeque<>();
    private boolean mouseWasDown, addedVision;
    private int ticks;

    static boolean on(String id) { return cfg.modules.getOrDefault(id, false); }

    static void save() {
        try { Files.writeString(FILE, new Gson().toJson(cfg)); }
        catch (Exception e) { System.err.println("GRASS: config not saved: " + e); }
    }

    private static void load() {
        try {
            if (Files.exists(FILE)) {
                Config c = new Gson().fromJson(Files.readString(FILE), Config.class);
                if (c != null) cfg = c;
            }
        } catch (Exception e) { System.err.println("GRASS: bad config: " + e); }
        String[] ids = {"logo", "fps", "coords", "cps", "speed", "keys", "armor", "potions", "target"};
        for (int i = 0; i < ids.length; i++) cfg.hud.putIfAbsent(ids[i], new Element(5, 5 + i * 20));
    }

    @Override
    public void onInitializeClient() {
        load();
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding("GRASS Menu",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
            KeyBinding.Category.create(Identifier.of("grass", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.wasPressed()) mc.setScreen(new Menu());
            tick(mc);
        });
        HudElementRegistry.addLast(Identifier.of("grass", "hud"), (ctx, counter) -> hud(ctx));
    }

    private void tick(MinecraftClient mc) {
        var p = mc.player;
        if (p == null || mc.world == null) { addedVision = false; return; }
        ticks++;
        if (on("sprint") && mc.options.forwardKey.isPressed() && !p.isSneaking()
                && p.getHungerManager().getFoodLevel() > 6) p.setSprinting(true);
        if (on("fullbright")) {
            if (addedVision || !p.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
            addedVision = false;
        }
        if (on("respawn") && mc.currentScreen instanceof DeathScreen) {
            p.requestRespawn();
            mc.setScreen(null);
        }
        if (on("antiafk") && ticks % 1200 == 0 && p.isOnGround()) p.jump();
        if (on("autotool") && mc.options.attackKey.isPressed()
                && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = mc.world.getBlockState(hit.getBlockPos());
            var inv = p.getInventory();
            int best = inv.getSelectedSlot();
            for (int i = 0; i < 9; i++)
                if (inv.getStack(i).getMiningSpeedMultiplier(state) > inv.getStack(best).getMiningSpeedMultiplier(state)) best = i;
            inv.setSelectedSlot(best);
        }
    }

    private void hud(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hudHidden) return;
        long now = System.currentTimeMillis();
        boolean down = mc.currentScreen == null
            && GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down && !mouseWasDown) clicks.add(now);
        mouseWasDown = down;
        while (!clicks.isEmpty() && now - clicks.peek() > 1000) clicks.poll();

        draw(ctx, "logo", "GRASS CLIENT 1.0");
        draw(ctx, "fps", "FPS: " + mc.getCurrentFps());
        draw(ctx, "coords", String.format("XYZ: %.0f %.0f %.0f", p.getX(), p.getY(), p.getZ()));
        draw(ctx, "cps", "CPS: " + clicks.size());
        double dx = p.getX() - p.lastX, dz = p.getZ() - p.lastZ;
        draw(ctx, "speed", String.format("%.2f m/s", Math.sqrt(dx * dx + dz * dz) * 20));
        var o = mc.options;
        draw(ctx, "keys", key(o.forwardKey, "W") + key(o.leftKey, "A") + key(o.backKey, "S")
            + key(o.rightKey, "D") + key(o.jumpKey, "␣"));
        Element a = cfg.hud.get("armor");
        if (a.on) {
            int i = 0;
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                ctx.drawItem(p.getEquippedStack(s), a.x + 18 * i++, a.y);
        }
        StringJoiner fx = new StringJoiner(", ");
        for (var e : p.getStatusEffects())
            fx.add(e.getEffectType().value().getName().getString() + " " + e.getDuration() / 20 + "s");
        draw(ctx, "potions", fx.toString());
        if (mc.targetedEntity instanceof LivingEntity t)
            draw(ctx, "target", t.getName().getString() + String.format("  %.1f/%.1f HP", t.getHealth(), t.getMaxHealth()));
    }

    private static String key(KeyBinding k, String label) { return k.isPressed() ? "[" + label + "]" : " " + label + " "; }

    private static void draw(DrawContext ctx, String id, String text) {
        Element e = cfg.hud.get(id);
        if (!e.on || text.isEmpty()) return;
        var font = MinecraftClient.getInstance().textRenderer;
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(e.x, e.y);
        m.scale(e.scale, e.scale);
        ctx.fill(-2, -2, font.getWidth(text) + 2, 10, 0x90000000);
        ctx.drawTextWithShadow(font, text, 0, 0, COLORS[Math.floorMod(e.color, COLORS.length)]);
        m.popMatrix();
    }
}
